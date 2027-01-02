// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.protocol.MarkdownAlertKind
import im.yunluo7.hikaria.protocol.MarkdownCodeHighlighter
import im.yunluo7.hikaria.protocol.MarkdownCodeTokenKind
import im.yunluo7.hikaria.protocol.MessageMarkdownParser

@Immutable
data class ComposerMarkdownVisualStyle(
    val textColor: Color,
    val accentColor: Color,
    val secondaryTextColor: Color = textColor.copy(alpha = 0.68f),
    val codeTextColor: Color = textColor,
    val codeBackgroundColor: Color = textColor.copy(alpha = 0.10f),
    val highlightBackgroundColor: Color = Color(0x55FACC15),
    val spoilerTextColor: Color = textColor.copy(alpha = 0.68f),
    val spoilerBackgroundColor: Color = textColor.copy(alpha = 0.18f),
    val quoteTextColor: Color = textColor.copy(alpha = 0.88f),
    val quotePrefixColor: Color = accentColor.copy(alpha = 0.75f),
    val headingColor: Color = textColor,
    val mathColor: Color = accentColor,
    val syntaxMarkerColor: Color = textColor.copy(alpha = 0.42f),
    val baseFontSizeSp: Float = 15f,
)

@Immutable
data class ComposerMarkdownEditOp(
    val originalStart: Int,
    val originalEnd: Int,
    val replacement: String,
)

@Immutable
data class ComposerMarkdownStyleSpan(
    val start: Int,
    val end: Int,
    val spanStyle: SpanStyle,
)

@Immutable
data class ComposerMarkdownParagraphSpan(
    val start: Int,
    val end: Int,
    val paragraphStyle: ParagraphStyle,
)

@Immutable
sealed interface ComposerMarkdownBlockDecoration {
    @Immutable
    data class Alert(
        val kind: MarkdownAlertKind,
        val startOffset: Int,
        val endOffset: Int,
        val headerLineOffset: Int,
    ) : ComposerMarkdownBlockDecoration

    @Immutable
    data class BlockQuote(
        val depth: Int,
        val startOffset: Int,
        val endOffset: Int,
    ) : ComposerMarkdownBlockDecoration

    @Immutable
    data class Details(
        val startOffset: Int,
        val endOffset: Int,
        val summaryEndOffset: Int,
    ) : ComposerMarkdownBlockDecoration

    @Immutable
    data class CodeBlock(
        val language: String,
        val isMermaid: Boolean,
        val startOffset: Int,
        val endOffset: Int,
        val headerEndOffset: Int,
        val hasHeader: Boolean,
    ) : ComposerMarkdownBlockDecoration

    @Immutable
    data class DisplayMath(
        val startOffset: Int,
        val endOffset: Int,
    ) : ComposerMarkdownBlockDecoration

    @Immutable
    data class HeadingUnderline(
        val lineOffset: Int,
    ) : ComposerMarkdownBlockDecoration

    @Immutable
    data class HorizontalRule(
        val lineOffset: Int,
    ) : ComposerMarkdownBlockDecoration

    @Immutable
    data class TaskCheckbox(
        val checked: Boolean,
        val lineOffset: Int,
        val indentLevel: Int,
    ) : ComposerMarkdownBlockDecoration

    @Immutable
    data class Table(
        val startOffset: Int,
        val endOffset: Int,
        val headerEndOffset: Int,
    ) : ComposerMarkdownBlockDecoration
}

@Immutable
sealed interface ComposerMarkdownInlineDecoration {
    val start: Int
    val end: Int

    @Immutable
    data class InlineCode(
        override val start: Int,
        override val end: Int,
    ) : ComposerMarkdownInlineDecoration

    @Immutable
    data class KeyboardKey(
        override val start: Int,
        override val end: Int,
    ) : ComposerMarkdownInlineDecoration

    @Immutable
    data class Highlight(
        override val start: Int,
        override val end: Int,
    ) : ComposerMarkdownInlineDecoration

    @Immutable
    data class Spoiler(
        override val start: Int,
        override val end: Int,
    ) : ComposerMarkdownInlineDecoration
}

@Immutable
enum class ComposerMarkdownFormatKind {
    BOLD,
    ITALIC,
    BOLD_UNDERLINE,
    UNDERLINE,
    STRIKETHROUGH,
    HIGHLIGHT,
    SPOILER,
    INLINE_CODE,
    INLINE_MATH,
    LINK,
    IMAGE,
    AUTOLINK,
    HTML_TAG,
    FENCED_BLOCK,
    DISPLAY_MATH_BLOCK,
}

@Immutable
data class ComposerMarkdownPairedFormat(
    val kind: ComposerMarkdownFormatKind,
    val openStart: Int,
    val openEnd: Int,
    val closeStart: Int,
    val closeEnd: Int,
    val depth: Int = 0,
) {
    val contentStart: Int get() = openEnd
    val contentEnd: Int get() = closeStart
}

@Immutable
data class ComposerMarkdownBlockPrefix(
    val start: Int,
    val end: Int,
)

@Immutable
data class ComposerMarkdownEscapedChar(
    val backslashStart: Int,
    val charEnd: Int,
)

@Immutable
data class ComposerMarkdownFormatStructure(
    val pairedFormats: List<ComposerMarkdownPairedFormat> = emptyList(),
    val blockPrefixes: List<ComposerMarkdownBlockPrefix> = emptyList(),
    val escapedChars: List<ComposerMarkdownEscapedChar> = emptyList(),
)

@Immutable
data class ComposerMarkdownTransformPlan(
    val originalText: String,
    val transformedText: String,
    val edits: List<ComposerMarkdownEditOp>,
    val spanStyles: List<ComposerMarkdownStyleSpan>,
    val offsetMapping: OffsetMapping,
    val structure: ComposerMarkdownFormatStructure = ComposerMarkdownFormatStructure(),
    val paragraphStyles: List<ComposerMarkdownParagraphSpan> = emptyList(),
    val blockDecorations: List<ComposerMarkdownBlockDecoration> = emptyList(),
    val inlineDecorations: List<ComposerMarkdownInlineDecoration> = emptyList(),
)

@Immutable
data class ComposerMarkdownDeleteResult(
    val text: String,
    val selectionStart: Int,
    val selectionEnd: Int,
)

@Immutable
data class ComposerMarkdownEditResult(
    val text: String,
    val selectionStart: Int,
    val selectionEnd: Int,
)

/**
 * Atomic Markdown deletion and Markdown-paste detection [InputTransformation] for Compose
 * Foundation's `BasicTextField(state = TextFieldState, ...)`.
 *
 * When live Markdown rendering hides raw delimiters, single-step Backspace / Forward Delete
 * hitting a hidden delimiter atomically peels one format layer at a time (outermost first)
 * without breaking syntax into half-markers, while leaving normal in-content editing untouched.
 * When [onMarkdownPasteDetected] is provided, multi-character insertions containing Markdown
 * syntax trigger the callback (without mutating the text buffer).
 */
@Immutable
class ComposerMarkdownInputTransformation(
    private val hasActiveComposition: (() -> Boolean)? = null,
    private val onMarkdownPasteDetected: ((String) -> Unit)? = null,
) : InputTransformation {

    @OptIn(ExperimentalFoundationApi::class)
    override fun TextFieldBuffer.transformInput() {
        if (hasActiveComposition?.invoke() == true) return
        if (changes.changeCount != 1) return

        val newRange = changes.getRange(0)
        // Never mutate insertions, replacements, paste, or IME character commits;
        // optionally notify paste banner callback for multi-char Markdown insertions.
        if (!newRange.collapsed) {
            val pasteCallback = onMarkdownPasteDetected
            if (pasteCallback != null && newRange.length >= 2) {
                val inserted = asCharSequence().subSequence(newRange.min, newRange.max).toString()
                if (MessageMarkdownParser.hasMarkdownSyntax(inserted)) {
                    pasteCallback(inserted)
                }
            }
            return
        }

        val origRange = changes.getOriginalRange(0)
        if (origRange.collapsed) return

        val beforeText = originalText.toString()
        if (beforeText.isEmpty()) return

        val result = ComposerMarkdownDeletionEngine.transformDeletion(
            beforeText = beforeText,
            beforeSelectionStart = originalSelection.min,
            beforeSelectionEnd = originalSelection.max,
            deletedStart = origRange.min,
            deletedEnd = origRange.max,
        ) ?: return

        val current = asCharSequence().toString()
        if (result.text != current) {
            var prefix = 0
            val minLen = minOf(current.length, result.text.length)
            while (prefix < minLen && current[prefix] == result.text[prefix]) prefix++
            var suffix = 0
            while (suffix < (minLen - prefix) &&
                current[current.length - 1 - suffix] == result.text[result.text.length - 1 - suffix]
            ) {
                suffix++
            }
            replace(
                prefix,
                current.length - suffix,
                result.text.substring(prefix, result.text.length - suffix),
            )
        }
        selection = TextRange(
            result.selectionStart.coerceIn(0, length),
            result.selectionEnd.coerceIn(0, length),
        )
    }

    override fun equals(other: Any?): Boolean =
        this === other || (
            other is ComposerMarkdownInputTransformation &&
                hasActiveComposition == other.hasActiveComposition &&
                onMarkdownPasteDetected == other.onMarkdownPasteDetected
            )

    override fun hashCode(): Int {
        var h = hasActiveComposition?.hashCode() ?: 31
        h = 31 * h + (onMarkdownPasteDetected?.hashCode() ?: 0)
        return h
    }
}

/**
 * Pure smart-editing engine for Markdown block continuation and clean block exit on newline.
 */
object ComposerMarkdownEditingEngine {

    private val ALERT_HEADER_ONLY_REGEX = Regex("""^(\s*>\s*)\[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION)]\s*$""", RegexOption.IGNORE_CASE)
    private val QUOTE_LINE_REGEX = Regex("""^(\s*(?:>\s*)+)(.*)$""")
    private val TASK_LINE_REGEX = Regex("""^(\s*)([-+*])\s+\[([ xX])](\s*)(.*)$""")
    private val UNORDERED_LIST_REGEX = Regex("""^(\s*)([-+*])(\s+)(.*)$""")
    private val ORDERED_LIST_REGEX = Regex("""^(\s*)(\d+)\.(\s+)(.*)$""")
    private val HORIZONTAL_RULE_REGEX = Regex("""^\s{0,3}(?:(?:\*\s*){3,}|(?:-\s*){3,}|(?:_\s*){3,})$""")
    private val FENCE_START_REGEX = Regex("""^\s{0,3}(`{3,}|~{3,})""")

    /**
     * Handles inserting a newline at collapsed [caret] inside a Markdown block prefix line
     * (alert header, blockquote, task list, unordered list, or ordered list).
     *
     * - Inside a non-empty block line: continues the prefix on the next line.
     * - Inside an empty prefix-only line (`> `, `- `, `- [ ] `, `1. `): strips the prefix and
     *   exits the block cleanly to a plain line.
     * - Returns `null` when inside a fenced code block or on a plain/heading line so standard
     *   newline insertion runs.
     */
    fun handleNewline(
        text: String,
        caret: Int,
    ): ComposerMarkdownEditResult? {
        if (text.isEmpty() || caret !in 0..text.length) return null

        val lineStart = text.lastIndexOf('\n', (caret - 1).coerceAtLeast(0)).let {
            if (caret == 0 || it < 0) 0 else it + 1
        }
        val rawLineEnd = text.indexOf('\n', caret).let { if (it < 0) text.length else it }
        val lineEnd = if (rawLineEnd > lineStart && text[rawLineEnd - 1] == '\r') rawLineEnd - 1 else rawLineEnd
        if (caret > lineEnd) return null

        // Never auto-continue Markdown list/quote prefixes inside an open fenced code block.
        if (isInsideOpenCodeFence(text, lineStart)) return null

        val line = text.substring(lineStart, lineEnd)
        val relCaret = caret - lineStart

        // 1. Alert header line (`> [!CAUTION]|`) -> continue with `\n> `
        val alertMatch = ALERT_HEADER_ONLY_REGEX.matchEntire(line)
        if (alertMatch != null) {
            if (relCaret < line.length) return null
            val rawPrefix = alertMatch.groupValues[1]
            val cont = if (rawPrefix.endsWith(' ')) rawPrefix else "$rawPrefix "
            val inserted = "\n$cont"
            val nextText = text.substring(0, caret) + inserted + text.substring(caret)
            val nextCaret = caret + inserted.length
            return ComposerMarkdownEditResult(nextText, nextCaret, nextCaret)
        }

        // 2. Blockquote line (`> ...` or `> > ...`)
        val quoteMatch = QUOTE_LINE_REGEX.matchEntire(line)
        if (quoteMatch != null) {
            val rawPrefix = quoteMatch.groupValues[1]
            val body = quoteMatch.groupValues[2]
            if (relCaret < rawPrefix.length) return null
            // Protect emoticons like `>_<`, `>= 10`
            if (body.isNotEmpty() && !rawPrefix.endsWith(' ') && !body.startsWith('>')) {
                val trimmedBody = body.trim()
                if (trimmedBody.endsWith('<') || trimmedBody.startsWith('=')) return null
            }
            if (body.isBlank()) {
                val nextText = text.substring(0, lineStart) + text.substring(lineEnd)
                return ComposerMarkdownEditResult(nextText, lineStart, lineStart)
            }
            val contPrefix = if (rawPrefix.endsWith(' ')) rawPrefix else "$rawPrefix "
            val inserted = "\n$contPrefix"
            val nextText = text.substring(0, caret) + inserted + text.substring(caret)
            val nextCaret = caret + inserted.length
            return ComposerMarkdownEditResult(nextText, nextCaret, nextCaret)
        }

        // 3. Task list line (`- [ ] ...` / `- [x] ...`)
        val taskMatch = TASK_LINE_REGEX.matchEntire(line)
        if (taskMatch != null) {
            val indent = taskMatch.groupValues[1]
            val marker = taskMatch.groupValues[2]
            val body = taskMatch.groupValues[5]
            val prefixEnd = taskMatch.groups[5]!!.range.first
            if (relCaret < prefixEnd) return null
            if (body.isBlank()) {
                val nextText = text.substring(0, lineStart) + text.substring(lineEnd)
                return ComposerMarkdownEditResult(nextText, lineStart, lineStart)
            }
            val inserted = "\n$indent$marker [ ] "
            val nextText = text.substring(0, caret) + inserted + text.substring(caret)
            val nextCaret = caret + inserted.length
            return ComposerMarkdownEditResult(nextText, nextCaret, nextCaret)
        }

        // 4. Unordered list line (`- ...`, `* ...`, `+ ...`)
        if (!HORIZONTAL_RULE_REGEX.matches(line)) {
            val ulMatch = UNORDERED_LIST_REGEX.matchEntire(line)
            if (ulMatch != null) {
                val indent = ulMatch.groupValues[1]
                val marker = ulMatch.groupValues[2]
                val body = ulMatch.groupValues[4]
                val prefixEnd = ulMatch.groups[4]!!.range.first
                if (relCaret < prefixEnd) return null
                val isNumericExpr = body.trim().let { it.isNotEmpty() && it.all { c -> c.isDigit() || c == '.' || c == '%' } }
                if (isNumericExpr) return null
                if (body.isBlank()) {
                    val nextText = text.substring(0, lineStart) + text.substring(lineEnd)
                    return ComposerMarkdownEditResult(nextText, lineStart, lineStart)
                }
                val inserted = "\n$indent$marker "
                val nextText = text.substring(0, caret) + inserted + text.substring(caret)
                val nextCaret = caret + inserted.length
                return ComposerMarkdownEditResult(nextText, nextCaret, nextCaret)
            }
        }

        // 5. Ordered list line (`1. ...`)
        val olMatch = ORDERED_LIST_REGEX.matchEntire(line)
        if (olMatch != null) {
            val indent = olMatch.groupValues[1]
            val num = olMatch.groupValues[2].toIntOrNull() ?: return null
            val body = olMatch.groupValues[4]
            val prefixEnd = olMatch.groups[4]!!.range.first
            if (relCaret < prefixEnd) return null
            if (body.isBlank()) {
                val nextText = text.substring(0, lineStart) + text.substring(lineEnd)
                return ComposerMarkdownEditResult(nextText, lineStart, lineStart)
            }
            val inserted = "\n$indent${num + 1}. "
            val nextText = text.substring(0, caret) + inserted + text.substring(caret)
            val nextCaret = caret + inserted.length
            return ComposerMarkdownEditResult(nextText, nextCaret, nextCaret)
        }

        return null
    }

    private fun isInsideOpenCodeFence(text: String, beforeOffset: Int): Boolean {
        if (beforeOffset <= 0) return false
        var openChar: Char? = null
        var openLen = 0
        var i = 0
        while (i < beforeOffset) {
            val nl = text.indexOf('\n', i).let { if (it < 0 || it > beforeOffset) beforeOffset else it }
            val end = if (nl > i && text[nl - 1] == '\r') nl - 1 else nl
            val line = text.substring(i, end)
            val trimmed = line.trim()
            if (openChar == null) {
                val m = FENCE_START_REGEX.find(line)
                if (m != null) {
                    val marker = m.groupValues[1]
                    if (marker[0] != '`' || !line.substring(m.range.last + 1).contains('`')) {
                        openChar = marker[0]
                        openLen = marker.length
                    }
                }
            } else {
                var count = 0
                while (count < trimmed.length && trimmed[count] == openChar) count++
                if (count >= openLen && count == trimmed.length) {
                    openChar = null
                    openLen = 0
                }
            }
            i = nl + 1
        }
        return openChar != null
    }
}

/**
 * Pure deletion-adjustment engine shared by [ComposerMarkdownInputTransformation] and unit tests.
 */
object ComposerMarkdownDeletionEngine {

    private val NEUTRAL_STYLE = ComposerMarkdownVisualStyle(
        textColor = Color.Black,
        accentColor = Color.Blue,
    )

    /**
     * Handles plain `Key.Backspace` when the caret is collapsed at a raw offset `caret > 0`
     * whose transformed offset is `0` (i.e. everything before [caret] is hidden Markdown syntax,
     * such as `# |Title`, `> |quote`, `==|Markdown==`, or `**==|Markdown==**`). Because Compose
     * BTF2 treats visual offset `0` as start-of-text and skips `InputTransformation`, callers can
     * invoke this in `onPreviewKeyEvent` before the key event is dropped.
     *
     * Returns `null` whenever `caret <= 0`, `originalToTransformed(caret) > 0`, or no hidden
     * delimiter/prefix sits before [caret].
     */
    fun handleCollapsedBackspaceAtVisualStart(
        text: String,
        caret: Int,
    ): ComposerMarkdownDeleteResult? {
        if (text.isEmpty() || caret <= 0 || caret > text.length) return null
        val plan = ComposerMarkdownTransformer.buildPlan(text, NEUTRAL_STYLE)
        if (plan.offsetMapping.originalToTransformed(caret) != 0) return null
        return transformDeletionWithStructure(
            beforeText = text,
            beforeSelectionStart = caret,
            beforeSelectionEnd = caret,
            deletedStart = caret - 1,
            deletedEnd = caret,
            structure = plan.structure,
        )
    }

    fun transformDeletion(
        beforeText: String,
        beforeSelectionStart: Int,
        beforeSelectionEnd: Int,
        deletedStart: Int,
        deletedEnd: Int,
    ): ComposerMarkdownDeleteResult? {
        val len = beforeText.length
        if (len == 0) return null
        val structure = ComposerMarkdownTransformer.buildPlan(beforeText, NEUTRAL_STYLE).structure
        return transformDeletionWithStructure(
            beforeText = beforeText,
            beforeSelectionStart = beforeSelectionStart,
            beforeSelectionEnd = beforeSelectionEnd,
            deletedStart = deletedStart,
            deletedEnd = deletedEnd,
            structure = structure,
        )
    }

    private fun transformDeletionWithStructure(
        beforeText: String,
        beforeSelectionStart: Int,
        beforeSelectionEnd: Int,
        deletedStart: Int,
        deletedEnd: Int,
        structure: ComposerMarkdownFormatStructure,
    ): ComposerMarkdownDeleteResult? {
        val len = beforeText.length
        if (len == 0) return null
        val rawDelStart = minOf(deletedStart, deletedEnd).coerceIn(0, len)
        val rawDelEnd = maxOf(deletedStart, deletedEnd).coerceIn(rawDelStart, len)
        if (rawDelStart >= rawDelEnd) return null

        if (structure.pairedFormats.isEmpty() &&
            structure.blockPrefixes.isEmpty() &&
            structure.escapedChars.isEmpty()
        ) {
            return null
        }

        val beforeSelMin = minOf(beforeSelectionStart, beforeSelectionEnd).coerceIn(0, len)
        val beforeSelMax = maxOf(beforeSelectionStart, beforeSelectionEnd).coerceIn(beforeSelMin, len)
        val isCollapsed = beforeSelMin == beforeSelMax
        val caret = beforeSelMin

        var delStart = rawDelStart
        var delEnd = rawDelEnd

        // 0. Collapsed wedge-overshoot protection:
        //    - Backspace left from `caret` (`hi |==Markdown==` or `==Markdown|==`) where BTF2
        //      expanded `delEnd` rightward across hidden delimiters/prefixes -> clamp `delEnd = caret`.
        //    - Forward Delete right from `caret` (`==Markdown==| hi` or `==|Markdown==`) where BTF2
        //      expanded `delStart` leftward across hidden delimiters -> clamp `delStart = caret`.
        if (isCollapsed && delStart < caret && delEnd > caret) {
            if (isCoveredByHiddenDelimiterOrPrefix(structure, caret, delEnd)) {
                delEnd = caret
            } else if (isCoveredByHiddenDelimiterOrPrefix(structure, delStart, caret)) {
                delStart = caret
            }
        }

        // 1. Wedge-expanded collapsed Backspace / Forward Delete at exact format/prefix boundaries:
        //    In Compose BTF2, `deleteMovement()` maps visual `[len-1, len)` across hidden closing
        //    wedges into `origRange = [contentEnd-1, closeEnd)` (e.g. `==Markdown==|` -> `[9, 12)`).
        if (isCollapsed && delEnd == caret && delStart < caret) {
            // 1a. Collapsed Backspace at `fmt.closeEnd`: peel single outermost format ending at `caret`.
            val closingFmt = findOutermostFormatEndingAt(structure.pairedFormats, caret)
            if (closingFmt != null) {
                val wedgeStart = walkLeftThroughClosingDelimiters(structure.pairedFormats, caret)
                if (isSingleClusterOrEmpty(beforeText, delStart, wedgeStart)) {
                    return unwrapSingleFormat(beforeText, closingFmt, hitOpen = false)
                }
            }

            // 1b. Collapsed Backspace at `fmt.openEnd` (e.g. `hi ==|Markdown==` with wedge `[2, 5)`):
            //     peel the immediately-preceding format so opening delimiter is never left dangling.
            val openingFmt = findInnermostFormatWithOpenEndAt(structure.pairedFormats, caret)
            if (openingFmt != null && delStart < openingFmt.openEnd) {
                val wedgeLeftStart = walkLeftThroughOpeningDelimiters(structure.pairedFormats, caret)
                if (isSingleClusterOrEmpty(beforeText, delStart, wedgeLeftStart)) {
                    return unwrapSingleFormat(beforeText, openingFmt, hitOpen = true)
                }
            }

            // 1c. Collapsed Backspace at `prefix.end` on line 2+ (e.g. `hello\n# |Title` with wedge `[5, 8)`):
            //     remove ONLY the block prefix first instead of merging lines immediately.
            val endingPrefix = structure.blockPrefixes.firstOrNull { it.end == caret }
            if (endingPrefix != null && isSingleClusterOrEmpty(beforeText, delStart, endingPrefix.start)) {
                val nextText = beforeText.substring(0, endingPrefix.start) + beforeText.substring(endingPrefix.end)
                val nextCaret = endingPrefix.start.coerceIn(0, nextText.length)
                return ComposerMarkdownDeleteResult(nextText, nextCaret, nextCaret)
            }
        } else if (isCollapsed && delStart == caret && delEnd > caret) {
            // 1d. Collapsed Forward Delete at `fmt.openStart`: peel single outermost format starting at `caret`.
            val openingFmt = findOutermostFormatStartingAt(structure.pairedFormats, caret)
            if (openingFmt != null) {
                val wedgeEnd = walkRightThroughOpeningDelimiters(structure.pairedFormats, caret)
                if (isSingleClusterOrEmpty(beforeText, wedgeEnd, delEnd)) {
                    return unwrapSingleFormat(beforeText, openingFmt, hitOpen = true)
                }
            }

            // 1e. Collapsed Forward Delete at `fmt.closeStart` (e.g. `==Markdown|== hi` with wedge `[10, 13)`):
            //     peel the immediately-following format so closing delimiter is never left dangling.
            val closingFmt = findInnermostFormatWithCloseStartAt(structure.pairedFormats, caret)
            if (closingFmt != null && delEnd > closingFmt.closeStart) {
                val wedgeRightEnd = walkRightThroughClosingDelimiters(structure.pairedFormats, caret)
                if (isSingleClusterOrEmpty(beforeText, wedgeRightEnd, delEnd)) {
                    return unwrapSingleFormat(beforeText, closingFmt, hitOpen = false)
                }
            }
        }

        // 2. Atomic single-layer format removal when deletion strictly hits a hidden delimiter
        //    (without deleting any visible content chars of that format).
        val delimiterHit = findAtomicDelimiterHit(structure.pairedFormats, delStart, delEnd)
        if (delimiterHit != null) {
            val hitOpen = delStart < delimiterHit.openEnd && delEnd > delimiterHit.openStart
            return unwrapSingleFormat(beforeText, delimiterHit, hitOpen = hitOpen)
        }

        // 3. Atomic block-prefix removal when a delimiter-only deletion hits a prefix
        //    (e.g. `# `, `> `, `> [!TIP]`, `- `, `- [ ] `, `1. `, `---`).
        val prefixHit = structure.blockPrefixes.firstOrNull { p ->
            delStart >= p.start && delEnd <= p.end
        }
        if (prefixHit != null && (delStart > prefixHit.start || delEnd < prefixHit.end)) {
            val nextText = beforeText.substring(0, prefixHit.start) + beforeText.substring(prefixHit.end)
            val nextCaret = prefixHit.start.coerceIn(0, nextText.length)
            return ComposerMarkdownDeleteResult(nextText, nextCaret, nextCaret)
        }

        // 4. Atomic escaped-punctuation removal (`\*` -> delete both `\` and `*` together,
        //    then still run empty-wrapper cleanup in case `\*` was the only char inside `*...*`).
        var effStart = delStart
        var effEnd = delEnd
        for (esc in structure.escapedChars) {
            val bs = esc.backslashStart
            val ce = esc.charEnd
            if (effStart < ce && effEnd > bs) {
                if (effStart > bs) effStart = bs
                if (effEnd < ce) effEnd = ce
            }
        }

        // 5. Selection / multi-char deletion partially touching block prefixes.
        for (p in structure.blockPrefixes) {
            if (effStart < p.end && effEnd > p.start) {
                if (effStart > p.start && effStart < p.end && effEnd >= p.end) {
                    effStart = p.start
                } else if (effStart <= p.start && effEnd > p.start && effEnd < p.end) {
                    effEnd = p.end
                }
            }
        }

        // 6. Full-content deletion & empty-wrapper collapse (iterates to fixed point for nested layers:
        //    e.g. deleting `M` from `**==M==**` or selecting all of `Markdown` in `==Markdown==`).
        var expanded = true
        while (expanded) {
            expanded = false
            for (fmt in structure.pairedFormats) {
                val coversContent = effStart <= fmt.contentStart && effEnd >= fmt.contentEnd
                if (coversContent && (effStart > fmt.openStart || effEnd < fmt.closeEnd)) {
                    effStart = minOf(effStart, fmt.openStart)
                    effEnd = maxOf(effEnd, fmt.closeEnd)
                    expanded = true
                }
            }
        }

        // 7. Preserve untouched delimiters on partially-split formatted spans by punching out
        //    the open/close delimiter ranges from the deletion interval(s).
        var intervals = listOf(effStart to effEnd)
        for (fmt in structure.pairedFormats) {
            val nextIntervals = ArrayList<Pair<Int, Int>>(intervals.size + 1)
            for ((a, b) in intervals) {
                if (a >= b) continue
                if (a <= fmt.openStart && b >= fmt.closeEnd) {
                    nextIntervals.add(a to b)
                    continue
                }
                if (b <= fmt.openStart || a >= fmt.closeEnd) {
                    nextIntervals.add(a to b)
                    continue
                }
                val splitsOpen = a < fmt.openEnd && b > fmt.contentStart && b < fmt.contentEnd
                val splitsClose = a > fmt.contentStart && a < fmt.contentEnd && b > fmt.closeStart
                when {
                    splitsOpen -> {
                        if (a < fmt.openStart) nextIntervals.add(a to fmt.openStart)
                        if (fmt.openEnd < b) nextIntervals.add(fmt.openEnd to b)
                    }
                    splitsClose -> {
                        if (a < fmt.closeStart) nextIntervals.add(a to fmt.closeStart)
                        if (fmt.closeEnd < b) nextIntervals.add(fmt.closeEnd to b)
                    }
                    else -> {
                        nextIntervals.add(a to b)
                    }
                }
            }
            intervals = nextIntervals
        }

        // Check if our final deletion plan is identical to the original [rawDelStart, rawDelEnd)
        if (intervals.size == 1 && intervals[0].first == rawDelStart && intervals[0].second == rawDelEnd) {
            return null
        }

        val sorted = intervals
            .filter { it.second > it.first }
            .sortedBy { it.first }
        if (sorted.isEmpty()) {
            val nextCaret = rawDelStart.coerceIn(0, len)
            return ComposerMarkdownDeleteResult(beforeText, nextCaret, nextCaret)
        }

        val sb = StringBuilder(len)
        var cursor = 0
        for ((a, b) in sorted) {
            val s = a.coerceIn(cursor, len)
            val e = b.coerceIn(s, len)
            if (s > cursor) sb.append(beforeText, cursor, s)
            cursor = e
        }
        if (cursor < len) sb.append(beforeText, cursor, len)

        val nextText = sb.toString()
        val nextCaret = sorted.first().first.coerceIn(0, nextText.length)
        return ComposerMarkdownDeleteResult(nextText, nextCaret, nextCaret)
    }

    private fun unwrapSingleFormat(
        beforeText: String,
        fmt: ComposerMarkdownPairedFormat,
        hitOpen: Boolean,
    ): ComposerMarkdownDeleteResult {
        val len = beforeText.length
        val nextText = buildString(len) {
            append(beforeText, 0, fmt.openStart)
            append(beforeText, fmt.openEnd, fmt.closeStart)
            append(beforeText, fmt.closeEnd, len)
        }
        val openLen = fmt.openEnd - fmt.openStart
        val nextCaret = if (hitOpen) {
            fmt.openStart
        } else {
            fmt.closeStart - openLen
        }.coerceIn(0, nextText.length)
        return ComposerMarkdownDeleteResult(nextText, nextCaret, nextCaret)
    }

    private fun findOutermostFormatEndingAt(
        pairedFormats: List<ComposerMarkdownPairedFormat>,
        offset: Int,
    ): ComposerMarkdownPairedFormat? {
        var best: ComposerMarkdownPairedFormat? = null
        for (fmt in pairedFormats) {
            if (fmt.closeEnd != offset) continue
            if (best == null ||
                fmt.depth < best.depth ||
                (fmt.depth == best.depth && (fmt.closeEnd - fmt.openStart) > (best.closeEnd - best.openStart))
            ) {
                best = fmt
            }
        }
        return best
    }

    private fun findOutermostFormatStartingAt(
        pairedFormats: List<ComposerMarkdownPairedFormat>,
        offset: Int,
    ): ComposerMarkdownPairedFormat? {
        var best: ComposerMarkdownPairedFormat? = null
        for (fmt in pairedFormats) {
            if (fmt.openStart != offset) continue
            if (best == null ||
                fmt.depth < best.depth ||
                (fmt.depth == best.depth && (fmt.closeEnd - fmt.openStart) > (best.closeEnd - best.openStart))
            ) {
                best = fmt
            }
        }
        return best
    }

    private fun findInnermostFormatWithOpenEndAt(
        pairedFormats: List<ComposerMarkdownPairedFormat>,
        offset: Int,
    ): ComposerMarkdownPairedFormat? {
        var best: ComposerMarkdownPairedFormat? = null
        for (fmt in pairedFormats) {
            if (fmt.openEnd != offset) continue
            if (best == null ||
                fmt.depth > best.depth ||
                (fmt.depth == best.depth && (fmt.closeEnd - fmt.openStart) < (best.closeEnd - best.openStart))
            ) {
                best = fmt
            }
        }
        return best
    }

    private fun findInnermostFormatWithCloseStartAt(
        pairedFormats: List<ComposerMarkdownPairedFormat>,
        offset: Int,
    ): ComposerMarkdownPairedFormat? {
        var best: ComposerMarkdownPairedFormat? = null
        for (fmt in pairedFormats) {
            if (fmt.closeStart != offset) continue
            if (best == null ||
                fmt.depth > best.depth ||
                (fmt.depth == best.depth && (fmt.closeEnd - fmt.openStart) < (best.closeEnd - best.openStart))
            ) {
                best = fmt
            }
        }
        return best
    }

    private fun walkLeftThroughClosingDelimiters(
        pairedFormats: List<ComposerMarkdownPairedFormat>,
        startOffset: Int,
    ): Int {
        var pos = startOffset
        var moved = true
        while (moved) {
            moved = false
            for (fmt in pairedFormats) {
                if (fmt.closeEnd == pos && fmt.closeStart < pos) {
                    pos = fmt.closeStart
                    moved = true
                }
            }
        }
        return pos
    }

    private fun walkLeftThroughOpeningDelimiters(
        pairedFormats: List<ComposerMarkdownPairedFormat>,
        startOffset: Int,
    ): Int {
        var pos = startOffset
        var moved = true
        while (moved) {
            moved = false
            for (fmt in pairedFormats) {
                if (fmt.openEnd == pos && fmt.openStart < pos) {
                    pos = fmt.openStart
                    moved = true
                }
            }
        }
        return pos
    }

    private fun walkRightThroughOpeningDelimiters(
        pairedFormats: List<ComposerMarkdownPairedFormat>,
        startOffset: Int,
    ): Int {
        var pos = startOffset
        var moved = true
        while (moved) {
            moved = false
            for (fmt in pairedFormats) {
                if (fmt.openStart == pos && fmt.openEnd > pos) {
                    pos = fmt.openEnd
                    moved = true
                }
            }
        }
        return pos
    }

    private fun walkRightThroughClosingDelimiters(
        pairedFormats: List<ComposerMarkdownPairedFormat>,
        startOffset: Int,
    ): Int {
        var pos = startOffset
        var moved = true
        while (moved) {
            moved = false
            for (fmt in pairedFormats) {
                if (fmt.closeStart == pos && fmt.closeEnd > pos) {
                    pos = fmt.closeEnd
                    moved = true
                }
            }
        }
        return pos
    }

    private fun isCoveredByHiddenDelimiterOrPrefix(
        structure: ComposerMarkdownFormatStructure,
        rangeStart: Int,
        rangeEnd: Int,
    ): Boolean {
        if (rangeStart >= rangeEnd) return true
        var pos = rangeStart
        while (pos < rangeEnd) {
            var nextPos = pos
            for (fmt in structure.pairedFormats) {
                if (fmt.openStart <= pos && fmt.openEnd > nextPos) {
                    nextPos = fmt.openEnd
                }
                if (fmt.closeStart <= pos && fmt.closeEnd > nextPos) {
                    nextPos = fmt.closeEnd
                }
            }
            for (p in structure.blockPrefixes) {
                if (p.start <= pos && p.end > nextPos) {
                    nextPos = p.end
                }
            }
            if (nextPos == pos) return false
            pos = nextPos
        }
        return true
    }

    private fun isSingleClusterOrEmpty(text: String, start: Int, end: Int): Boolean {
        if (start >= end) return true
        val len = end - start
        if (len == 1) return true
        if (len == 2 && text[start] == '\r' && text[start + 1] == '\n') return true
        var i = start
        var baseCount = 0
        while (i < end) {
            val ch = text[i]
            val step = if (ch.isHighSurrogate() && i + 1 < end && text[i + 1].isLowSurrogate()) 2 else 1
            val cp = if (step == 2) {
                ((ch.code - 0xD800) shl 10) + (text[i + 1].code - 0xDC00) + 0x10000
            } else {
                ch.code
            }
            val isTrailingModifier = cp == 0xFE0E || cp == 0xFE0F || cp == 0x200D ||
                cp in 0x0300..0x036F || cp in 0x1F3FB..0x1F3FF
            if (!isTrailingModifier) {
                baseCount++
                if (baseCount > 1) return false
            }
            i += step
        }
        return true
    }

    private fun findAtomicDelimiterHit(
        pairedFormats: List<ComposerMarkdownPairedFormat>,
        delStart: Int,
        delEnd: Int,
    ): ComposerMarkdownPairedFormat? {
        var best: ComposerMarkdownPairedFormat? = null
        for (fmt in pairedFormats) {
            val hitsOpen = delStart < fmt.openEnd && delEnd > fmt.openStart
            val hitsClose = delStart < fmt.closeEnd && delEnd > fmt.closeStart
            if (!hitsOpen && !hitsClose) continue
            val touchesContent = delStart < fmt.contentEnd && delEnd > fmt.contentStart
            if (touchesContent) continue
            if (best == null ||
                fmt.depth < best.depth ||
                (fmt.depth == best.depth && (fmt.closeEnd - fmt.openStart) > (best.closeEnd - best.openStart))
            ) {
                best = fmt
            }
        }
        return best
    }
}

/**
 * Live Markdown [OutputTransformation] for Compose Foundation's `BasicTextField(state = TextFieldState, ...)`.
 * Hides closed Markdown syntax delimiters while styling the visible text and paragraph indents in-place.
 */
@Immutable
class ComposerMarkdownOutputTransformation(
    val style: ComposerMarkdownVisualStyle,
) : OutputTransformation {

    override fun TextFieldBuffer.transformOutput() {
        if (length == 0) return
        val source = asCharSequence().toString()
        val plan = ComposerMarkdownTransformer.buildPlan(source, style)
        if (plan.edits.isEmpty() && plan.spanStyles.isEmpty() && plan.paragraphStyles.isEmpty()) return

        // Apply edits right-to-left so earlier original offsets remain exact.
        for (i in plan.edits.lastIndex downTo 0) {
            val op = plan.edits[i]
            val safeStart = op.originalStart.coerceIn(0, length)
            val safeEnd = op.originalEnd.coerceIn(safeStart, length)
            replace(safeStart, safeEnd, op.replacement)
        }

        val finalLen = length
        for (span in plan.spanStyles) {
            val s = span.start.coerceIn(0, finalLen)
            val e = span.end.coerceIn(s, finalLen)
            if (e > s) {
                addStyle(span.spanStyle, s, e)
            }
        }
        for (para in plan.paragraphStyles) {
            val s = para.start.coerceIn(0, finalLen)
            val e = para.end.coerceIn(s, finalLen)
            if (e > s) {
                addStyle(para.paragraphStyle, s, e)
            }
        }
    }

    override fun equals(other: Any?): Boolean =
        this === other || (other is ComposerMarkdownOutputTransformation && style == other.style)

    override fun hashCode(): Int = style.hashCode()
}

/**
 * Live Markdown [VisualTransformation] for legacy `BasicTextField(value = TextFieldValue, ...)`
 * and direct `OffsetMapping` verification.
 */
@Immutable
class ComposerMarkdownVisualTransformation(
    val style: ComposerMarkdownVisualStyle,
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty()) {
            return TransformedText(text, ClampingIdentityOffsetMapping(0))
        }
        val plan = ComposerMarkdownTransformer.buildPlan(raw, style)
        if (plan.edits.isEmpty() && plan.spanStyles.isEmpty() && plan.paragraphStyles.isEmpty()) {
            return TransformedText(text, plan.offsetMapping)
        }
        val annotated = buildAnnotatedString {
            append(plan.transformedText)
            val len = plan.transformedText.length
            for (span in plan.spanStyles) {
                val s = span.start.coerceIn(0, len)
                val e = span.end.coerceIn(s, len)
                if (e > s) {
                    addStyle(span.spanStyle, s, e)
                }
            }
            for (para in plan.paragraphStyles) {
                val s = para.start.coerceIn(0, len)
                val e = para.end.coerceIn(s, len)
                if (e > s) {
                    addStyle(para.paragraphStyle, s, e)
                }
            }
        }
        return TransformedText(annotated, plan.offsetMapping)
    }

    override fun equals(other: Any?): Boolean =
        this === other || (other is ComposerMarkdownVisualTransformation && style == other.style)

    override fun hashCode(): Int = style.hashCode()
}

private class ClampingIdentityOffsetMapping(
    private val length: Int,
) : OffsetMapping {
    override fun originalToTransformed(offset: Int): Int = offset.coerceIn(0, length)
    override fun transformedToOriginal(offset: Int): Int = offset.coerceIn(0, length)
}

object ComposerMarkdownTransformer {

    private const val MAX_INLINE_DEPTH = 16
    private const val EMOTICON_ADJACENT_CHARS = "=^<>~"
    private const val ZWSP = "\u200B"

    private val HEADING_LINE_REGEX = Regex("""^(\s{0,3})(#{1,6})(\s+)(.+)$""")
    private val HORIZONTAL_RULE_REGEX = Regex("""^\s{0,3}(?:(?:\*\s*){3,}|(?:-\s*){3,}|(?:_\s*){3,})$""")
    private val TASK_LIST_LINE_REGEX = Regex("""^(\s*)([-+*]\s+\[([ xX])]\s+)(.+)$""")
    private val UNORDERED_LIST_LINE_REGEX = Regex("""^(\s*)([-+*]\s+)(.+)$""")
    private val ORDERED_LIST_LINE_REGEX = Regex("""^(\s*)(\d+\.)(\s+)(.+)$""")
    private val ALERT_QUOTE_REGEX = Regex("""^(\s*>\s*\[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION)])(\s*.*)$""", RegexOption.IGNORE_CASE)
    private val DETAILS_OPEN_REGEX = Regex("""^\s{0,3}<details(?:\s+open(?:=(?:"[^"]*"|'[^']*'|[^\s>]+))?)?\s*>""", RegexOption.IGNORE_CASE)
    private val DETAILS_CLOSE_REGEX = Regex("""</details\s*>""", RegexOption.IGNORE_CASE)
    private val SUMMARY_OPEN_REGEX = Regex("""<summary\s*>""", RegexOption.IGNORE_CASE)
    private val SUMMARY_CLOSE_REGEX = Regex("""</summary\s*>""", RegexOption.IGNORE_CASE)
    private val TABLE_DELIMITER_REGEX = Regex("""^\s*\|?(?:\s*:?-{1,}:?\s*\|)+\s*(?::?-{1,}:?\s*\|?)?\s*$""")
    private val INLINE_HTML_OPEN_REGEX = Regex("""<(kbd|mark|sub|sup|u|ins|del|s|b|strong|i|em|code)\b\s*>""", RegexOption.IGNORE_CASE)
    private val EMAIL_AUTOLINK_REGEX = Regex("""^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$""")
    private val ICA_AT_REGEX = Regex("""<IcaAt\s+qq=["']?(\d+|all)["']?>([^<]*)</IcaAt>""", RegexOption.IGNORE_CASE)
    private val LEGACY_AT_REGEX = Regex("""<IcalinguaAt\s+qq=["']?(\d+|all)["']?>([\s\S]*?)</IcalinguaAt>""", RegexOption.IGNORE_CASE)
    private val FACE_REGEX = Regex("""\[Face:\s*\d+]""")
    private val QLOTTIE_REGEX = Regex("""\[QLottie:\s*\d+\s*,\s*\d+(?:\s*,\s*\d+)?]""")
    private val BARE_URL_REGEX = Regex("""https?://[^\s<>"'\u4e00-\u9fff\u3000-\u303f\uff00-\uffef]+""", RegexOption.IGNORE_CASE)
    private val ASCII_LOWERCASE_DUNDER_REGEX = Regex("""^[a-z][a-z0-9]*$""")
    private val TEX_FUNCTION_CALL_REGEX = Regex("""^[A-Za-z]\([^()\s]+\)$""")

    private data class PlannedEdit(
        val originalStart: Int,
        val originalEnd: Int,
        val replacement: String,
        val replacementStyle: SpanStyle? = null,
    )

    private data class RawSpan(
        val originalStart: Int,
        val originalEnd: Int,
        val spanStyle: SpanStyle,
    )

    private data class RawParagraphSpan(
        val originalStart: Int,
        val originalEnd: Int,
        val paragraphStyle: ParagraphStyle,
    )

    private sealed interface RawBlockDecoration {
        data class Alert(
            val kind: MarkdownAlertKind,
            val startOrig: Int,
            val endOrig: Int,
            val headerOrig: Int,
        ) : RawBlockDecoration

        data class BlockQuote(
            val depth: Int,
            val startOrig: Int,
            val endOrig: Int,
        ) : RawBlockDecoration

        data class Details(
            val startOrig: Int,
            val endOrig: Int,
            val summaryEndOrig: Int,
        ) : RawBlockDecoration

        data class CodeBlock(
            val language: String,
            val isMermaid: Boolean,
            val startOrig: Int,
            val endOrig: Int,
            val headerEndOrig: Int,
            val hasHeader: Boolean,
        ) : RawBlockDecoration

        data class DisplayMath(
            val startOrig: Int,
            val endOrig: Int,
        ) : RawBlockDecoration

        data class HeadingUnderline(
            val lineOrig: Int,
        ) : RawBlockDecoration

        data class HorizontalRule(
            val lineOrig: Int,
        ) : RawBlockDecoration

        data class TaskCheckbox(
            val checked: Boolean,
            val lineOrig: Int,
            val indentLevel: Int,
        ) : RawBlockDecoration

        data class Table(
            val startOrig: Int,
            val endOrig: Int,
            val headerEndOrig: Int,
        ) : RawBlockDecoration
    }

    private enum class RawInlineDecorationKind {
        INLINE_CODE,
        KEYBOARD_KEY,
        HIGHLIGHT,
        SPOILER,
    }

    private data class RawInlineDecoration(
        val kind: RawInlineDecorationKind,
        val startOrig: Int,
        val endOrig: Int,
    )

    private data class LineSlice(
        val start: Int,
        val end: Int, // excludes \r and \n
    )

    private data class FenceHeader(
        val char: Char,
        val length: Int,
        val fenceStart: Int,
        val langStart: Int,
        val langEnd: Int,
        val language: String,
    )

    private class PlanCollector(
        val source: String,
        val style: ComposerMarkdownVisualStyle,
    ) {
        val edits = ArrayList<PlannedEdit>()
        val rawSpans = ArrayList<RawSpan>()
        val rawParagraphs = ArrayList<RawParagraphSpan>()
        val rawBlockDecorations = ArrayList<RawBlockDecoration>()
        val rawInlineDecorations = ArrayList<RawInlineDecoration>()
        val pairedFormats = ArrayList<ComposerMarkdownPairedFormat>()
        val blockPrefixes = ArrayList<ComposerMarkdownBlockPrefix>()
        val escapedChars = ArrayList<ComposerMarkdownEscapedChar>()

        val isDarkSurface: Boolean = style.textColor.luminance() > 0.5f

        val boldStyle = SpanStyle(fontWeight = FontWeight.Bold)
        val italicStyle = SpanStyle(fontStyle = FontStyle.Italic)
        val boldItalicStyle = SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)
        val boldUnderlineStyle = SpanStyle(fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)
        val boldUnderlineItalicStyle = SpanStyle(
            fontWeight = FontWeight.Bold,
            fontStyle = FontStyle.Italic,
            textDecoration = TextDecoration.Underline,
        )
        val underlineStyle = SpanStyle(textDecoration = TextDecoration.Underline)
        val strikeStyle = SpanStyle(textDecoration = TextDecoration.LineThrough)
        val spoilerTextStyle = SpanStyle(color = style.spoilerTextColor)
        val inlineCodeStyle = SpanStyle(
            fontFamily = FontFamily.Monospace,
            color = style.codeTextColor,
            fontSize = (style.baseFontSizeSp * 0.87f).sp,
        )
        val codeBlockBodyStyle = SpanStyle(
            fontFamily = FontFamily.Monospace,
            color = style.codeTextColor,
            fontSize = (style.baseFontSizeSp * 0.86f).sp,
        )
        val kbdStyle = SpanStyle(
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            color = style.codeTextColor,
            fontSize = (style.baseFontSizeSp * 0.83f).sp,
        )
        val subStyle = SpanStyle(
            fontSize = (style.baseFontSizeSp * 0.75f).sp,
            baselineShift = BaselineShift(-0.22f),
        )
        val supStyle = SpanStyle(
            fontSize = (style.baseFontSizeSp * 0.75f).sp,
            baselineShift = BaselineShift(0.32f),
        )
        val linkStyle = SpanStyle(
            color = style.accentColor,
            textDecoration = TextDecoration.Underline,
        )
        val imageAltStyle = SpanStyle(
            color = style.accentColor,
            fontWeight = FontWeight.Medium,
        )
        val mathStyle = SpanStyle(
            color = style.mathColor,
            fontStyle = FontStyle.Italic,
        )
        val quoteBodyStyle = SpanStyle(
            color = style.quoteTextColor,
        )
        val detailsSummaryStyle = SpanStyle(
            color = style.textColor,
            fontWeight = FontWeight.Medium,
            fontSize = (style.baseFontSizeSp * 0.96f).sp,
        )
        val detailsBodyStyle = SpanStyle(
            color = style.textColor.copy(alpha = 0.92f),
            fontSize = (style.baseFontSizeSp * 0.96f).sp,
        )
        val listBulletStyle = SpanStyle(
            color = style.secondaryTextColor,
            fontWeight = FontWeight.SemiBold,
        )
        val listNumberStyle = SpanStyle(
            color = style.secondaryTextColor,
            fontWeight = FontWeight.Medium,
        )
        val checkedTaskStyle = SpanStyle(
            color = style.secondaryTextColor,
            textDecoration = TextDecoration.LineThrough,
        )
        val syntaxMarkerStyle = SpanStyle(
            color = style.syntaxMarkerColor,
            fontFamily = FontFamily.Monospace,
            fontSize = (style.baseFontSizeSp * 0.84f).sp,
        )
        val tableHeaderStyle = SpanStyle(
            fontWeight = FontWeight.SemiBold,
        )
        val tableDelimiterStyle = SpanStyle(
            color = style.syntaxMarkerColor,
            fontFamily = FontFamily.Monospace,
            fontSize = (style.baseFontSizeSp * 0.72f).sp,
        )
        val codeLangBadgeStyle = SpanStyle(
            color = style.secondaryTextColor,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            fontSize = (style.baseFontSizeSp * 0.78f).sp,
        )
        val mermaidBadgeStyle = SpanStyle(
            color = style.accentColor,
            fontWeight = FontWeight.SemiBold,
            fontSize = (style.baseFontSizeSp * 0.82f).sp,
        )

        val codeKeywordStyle = SpanStyle(
            color = if (isDarkSurface) Color(0xFF7DD3FC) else Color(0xFF2563EB),
            fontWeight = FontWeight.Medium,
        )
        val codeStringStyle = SpanStyle(
            color = if (isDarkSurface) Color(0xFF86EFAC) else Color(0xFF15803D),
        )
        val codeCommentStyle = SpanStyle(
            color = if (isDarkSurface) Color(0xFF94A3B8) else Color(0xFF64748B),
            fontStyle = FontStyle.Italic,
        )
        val codeNumberStyle = SpanStyle(
            color = if (isDarkSurface) Color(0xFFFCD34D) else Color(0xFFB45309),
        )
        val codeTypeStyle = SpanStyle(
            color = if (isDarkSurface) Color(0xFFC4B5FD) else Color(0xFF7C3AED),
        )
        val codePropertyStyle = SpanStyle(
            color = if (isDarkSurface) Color(0xFF67E8F9) else Color(0xFF0F766E),
        )

        val alertHeaderParagraph = ParagraphStyle(
            textIndent = TextIndent(firstLine = 34.sp, restLine = 13.sp),
        )
        val alertBodyParagraph = ParagraphStyle(
            textIndent = TextIndent(firstLine = 13.sp, restLine = 13.sp),
        )
        val codeCardParagraph = ParagraphStyle(
            textIndent = TextIndent(firstLine = 11.sp, restLine = 11.sp),
        )
        val detailsSummaryParagraph = ParagraphStyle(
            textIndent = TextIndent(firstLine = 24.sp, restLine = 11.sp),
        )
        val detailsBodyParagraph = ParagraphStyle(
            textIndent = TextIndent(firstLine = 11.sp, restLine = 11.sp),
        )
        val tableParagraph = ParagraphStyle(
            textIndent = TextIndent(firstLine = 8.sp, restLine = 8.sp),
        )

        fun hideRange(start: Int, end: Int) {
            if (end > start) {
                edits.add(PlannedEdit(start, end, ""))
            }
        }

        fun replaceRange(start: Int, end: Int, replacement: String, replacementStyle: SpanStyle? = null) {
            if (end > start || replacement.isNotEmpty()) {
                edits.add(PlannedEdit(start, end, replacement, replacementStyle))
            }
        }

        fun addSpan(start: Int, end: Int, spanStyle: SpanStyle) {
            if (end > start) {
                rawSpans.add(RawSpan(start, end, spanStyle))
            }
        }

        fun addParagraphStyle(start: Int, end: Int, paragraphStyle: ParagraphStyle) {
            if (end > start) {
                rawParagraphs.add(RawParagraphSpan(start, end, paragraphStyle))
            }
        }

        fun addBlockDecoration(decoration: RawBlockDecoration) {
            rawBlockDecorations.add(decoration)
        }

        fun addInlineDecoration(kind: RawInlineDecorationKind, start: Int, end: Int) {
            if (end > start) {
                rawInlineDecorations.add(RawInlineDecoration(kind, start, end))
            }
        }

        fun recordPairedFormat(
            kind: ComposerMarkdownFormatKind,
            openStart: Int,
            openEnd: Int,
            closeStart: Int,
            closeEnd: Int,
            depth: Int = 0,
        ) {
            if (openStart < openEnd && openEnd <= closeStart && closeStart < closeEnd) {
                pairedFormats.add(
                    ComposerMarkdownPairedFormat(
                        kind = kind,
                        openStart = openStart,
                        openEnd = openEnd,
                        closeStart = closeStart,
                        closeEnd = closeEnd,
                        depth = depth,
                    ),
                )
            }
        }

        fun recordBlockPrefix(start: Int, end: Int) {
            if (end > start) {
                blockPrefixes.add(ComposerMarkdownBlockPrefix(start, end))
            }
        }

        fun recordEscapedChar(backslashStart: Int) {
            if (backslashStart >= 0 && backslashStart + 2 <= source.length) {
                escapedChars.add(ComposerMarkdownEscapedChar(backslashStart, backslashStart + 2))
            }
        }

        fun headingStyle(level: Int): SpanStyle {
            val scale = when (level) {
                1 -> 1.30f
                2 -> 1.18f
                3 -> 1.10f
                4 -> 1.04f
                else -> 1.02f
            }
            return SpanStyle(
                color = style.headingColor,
                fontWeight = if (level <= 2) FontWeight.Bold else FontWeight.SemiBold,
                fontSize = (style.baseFontSizeSp * scale).sp,
            )
        }

        fun quoteParagraph(depth: Int): ParagraphStyle {
            val indentSp = (12 * depth.coerceIn(1, 4)).sp
            return ParagraphStyle(textIndent = TextIndent(firstLine = indentSp, restLine = indentSp))
        }

        fun taskParagraph(indentLevel: Int): ParagraphStyle {
            val indentSp = (indentLevel.coerceIn(0, 4) * 14 + 22).sp
            return ParagraphStyle(textIndent = TextIndent(firstLine = indentSp, restLine = indentSp))
        }

        fun listParagraph(indentLevel: Int, ordered: Boolean): ParagraphStyle {
            val base = indentLevel.coerceIn(0, 4) * 14
            val rest = base + if (ordered) 20 else 14
            return ParagraphStyle(textIndent = TextIndent(firstLine = base.sp, restLine = rest.sp))
        }
    }

    fun buildPlan(
        source: String,
        style: ComposerMarkdownVisualStyle,
    ): ComposerMarkdownTransformPlan {
        if (source.isEmpty() || !hasPotentialTrigger(source)) {
            return ComposerMarkdownTransformPlan(
                originalText = source,
                transformedText = source,
                edits = emptyList(),
                spanStyles = emptyList(),
                offsetMapping = ClampingIdentityOffsetMapping(source.length),
            )
        }

        val collector = PlanCollector(source, style)
        val lines = splitLineSlices(source)
        processBlocks(collector, lines)

        if (collector.edits.isEmpty() &&
            collector.rawSpans.isEmpty() &&
            collector.rawParagraphs.isEmpty() &&
            collector.rawBlockDecorations.isEmpty() &&
            collector.rawInlineDecorations.isEmpty() &&
            collector.pairedFormats.isEmpty() &&
            collector.blockPrefixes.isEmpty() &&
            collector.escapedChars.isEmpty()
        ) {
            return ComposerMarkdownTransformPlan(
                originalText = source,
                transformedText = source,
                edits = emptyList(),
                spanStyles = emptyList(),
                offsetMapping = ClampingIdentityOffsetMapping(source.length),
            )
        }

        return assemblePlan(source, collector)
    }

    private fun hasPotentialTrigger(source: String): Boolean {
        for (i in 0 until source.length) {
            when (source[i]) {
                '*', '_', '~', '=', '|', '+', '`', '\\', '[', '!', '<', '#', '>', '-', '$', '.' -> return true
                ':' -> {
                    if (i >= 4 && source.regionMatches(i - 4, "http://", 0, 7, ignoreCase = true)) return true
                    if (i >= 5 && source.regionMatches(i - 5, "https://", 0, 8, ignoreCase = true)) return true
                }
            }
        }
        return false
    }

    private fun splitLineSlices(source: String): List<LineSlice> {
        val out = ArrayList<LineSlice>()
        var start = 0
        var i = 0
        while (i < source.length) {
            if (source[i] == '\n') {
                val end = if (i > start && source[i - 1] == '\r') i - 1 else i
                out.add(LineSlice(start, end))
                start = i + 1
            }
            i++
        }
        val finalEnd = if (source.length > start && source[source.length - 1] == '\r') source.length - 1 else source.length
        out.add(LineSlice(start, finalEnd))
        return out
    }

    private fun processBlocks(collector: PlanCollector, lines: List<LineSlice>) {
        val source = collector.source
        var i = 0
        var sawContentLine = false

        while (i < lines.size) {
            val slice = lines[i]
            val lineText = source.substring(slice.start, slice.end)
            val firstNonWs = firstNonWhitespaceIndex(lineText)
            if (firstNonWs < 0) {
                i++
                continue
            }
            val firstChar = lineText[firstNonWs]

            // 1. Collapsible <details>...</details> block
            if (firstChar == '<' && firstNonWs <= 3) {
                val nextIdx = tryProcessDetailsBlock(collector, lines, i)
                if (nextIdx > i) {
                    i = nextIdx
                    sawContentLine = true
                    continue
                }
            }

            // 2. Fenced code block & Mermaid block (``` or ~~~)
            if ((firstChar == '`' || firstChar == '~') && firstNonWs <= 3) {
                val fence = matchFenceHeader(lineText)
                if (fence != null) {
                    var closingIdx = -1
                    for (j in (i + 1) until lines.size) {
                        val cand = source.substring(lines[j].start, lines[j].end)
                        if (isClosingFence(cand, fence)) {
                            closingIdx = j
                            break
                        }
                    }
                    val hasBodyLine = i + 1 < lines.size
                    if (closingIdx >= 0 || hasBodyLine) {
                        val isMermaid = MarkdownCodeHighlighter.isMermaidLanguage(fence.language)
                        val hasHeader: Boolean
                        if (isMermaid) {
                            collector.replaceRange(slice.start, slice.end, "Mermaid", collector.mermaidBadgeStyle)
                            collector.addParagraphStyle(slice.start, slice.end, collector.codeCardParagraph)
                            hasHeader = true
                        } else if (fence.language.isNotEmpty()) {
                            collector.hideRange(slice.start, slice.start + fence.langStart)
                            collector.addSpan(slice.start + fence.langStart, slice.end, collector.codeLangBadgeStyle)
                            collector.addParagraphStyle(slice.start + fence.langStart, slice.end, collector.codeCardParagraph)
                            hasHeader = true
                        } else if (closingIdx >= 0) {
                            collector.replaceRange(slice.start, slice.end, "代码", collector.codeLangBadgeStyle)
                            collector.addParagraphStyle(slice.start, slice.end, collector.codeCardParagraph)
                            hasHeader = true
                        } else {
                            collector.addSpan(slice.start, slice.end, collector.syntaxMarkerStyle)
                            collector.addParagraphStyle(slice.start, slice.end, collector.codeCardParagraph)
                            hasHeader = true
                        }

                        val bodyEndIdx = if (closingIdx >= 0) closingIdx else lines.size
                        val firstBodyLineIdx = i + 1
                        val lastBodyLineIdx = bodyEndIdx - 1
                        for (j in firstBodyLineIdx..lastBodyLineIdx) {
                            val bodySlice = lines[j]
                            if (bodySlice.end > bodySlice.start) {
                                collector.addSpan(bodySlice.start, bodySlice.end, collector.codeBlockBodyStyle)
                                collector.addParagraphStyle(bodySlice.start, bodySlice.end, collector.codeCardParagraph)
                            }
                        }
                        // Apply sent-message-aligned syntax highlighting across the code body
                        if (lastBodyLineIdx >= firstBodyLineIdx) {
                            val bodyStartOrig = lines[firstBodyLineIdx].start
                            val bodyEndOrig = lines[lastBodyLineIdx].end
                            if (bodyEndOrig > bodyStartOrig) {
                                val rawCode = source.substring(bodyStartOrig, bodyEndOrig)
                                val tokens = MarkdownCodeHighlighter.tokenize(rawCode, fence.language)
                                for (token in tokens) {
                                    val tokStyle = when (token.kind) {
                                        MarkdownCodeTokenKind.KEYWORD -> collector.codeKeywordStyle
                                        MarkdownCodeTokenKind.STRING -> collector.codeStringStyle
                                        MarkdownCodeTokenKind.COMMENT -> collector.codeCommentStyle
                                        MarkdownCodeTokenKind.NUMBER -> collector.codeNumberStyle
                                        MarkdownCodeTokenKind.TYPE_OR_ANNOTATION -> collector.codeTypeStyle
                                        MarkdownCodeTokenKind.PROPERTY -> collector.codePropertyStyle
                                    }
                                    collector.addSpan(bodyStartOrig + token.start, bodyStartOrig + token.end, tokStyle)
                                }
                            }
                        }

                        val cardEndOrig = if (lastBodyLineIdx >= firstBodyLineIdx) {
                            lines[lastBodyLineIdx].end
                        } else {
                            slice.end
                        }

                        if (closingIdx >= 0) {
                            val closeSlice = lines[closingIdx]
                            val openEnd = if (closingIdx > i + 1) lines[i + 1].start else slice.end
                            val closeHideStart = if (closingIdx > i + 1) lines[closingIdx - 1].end else slice.end
                            // Hide closing `\n``` ` completely (no literal `"───"` text!)
                            collector.hideRange(closeHideStart, closeSlice.end)
                            collector.recordPairedFormat(
                                kind = ComposerMarkdownFormatKind.FENCED_BLOCK,
                                openStart = slice.start,
                                openEnd = openEnd,
                                closeStart = closeHideStart,
                                closeEnd = closeSlice.end,
                                depth = 0,
                            )
                            i = closingIdx + 1
                        } else {
                            i = lines.size
                        }

                        collector.addBlockDecoration(
                            RawBlockDecoration.CodeBlock(
                                language = fence.language,
                                isMermaid = isMermaid,
                                startOrig = slice.start,
                                endOrig = cardEndOrig,
                                headerEndOrig = slice.end,
                                hasHeader = hasHeader,
                            ),
                        )
                        sawContentLine = true
                        continue
                    }
                }
            }

            // 3. Display math block ($$...$$ or \[...\])
            if ((firstChar == '$' || firstChar == '\\') && firstNonWs <= 3) {
                val mathBlock = matchDisplayMathBlock(source, lines, i)
                if (mathBlock != null) {
                    if (mathBlock.endLineIdx == i) {
                        collector.hideRange(mathBlock.openStart, mathBlock.openEnd)
                        collector.hideRange(mathBlock.closeStart, mathBlock.closeEnd)
                        collector.addSpan(mathBlock.openEnd, mathBlock.closeStart, collector.mathStyle)
                        collector.addParagraphStyle(mathBlock.openEnd, mathBlock.closeStart, collector.codeCardParagraph)
                        collector.addBlockDecoration(
                            RawBlockDecoration.DisplayMath(mathBlock.openEnd, mathBlock.closeStart),
                        )
                        collector.recordPairedFormat(
                            kind = ComposerMarkdownFormatKind.DISPLAY_MATH_BLOCK,
                            openStart = mathBlock.openStart,
                            openEnd = mathBlock.openEnd,
                            closeStart = mathBlock.closeStart,
                            closeEnd = mathBlock.closeEnd,
                            depth = 0,
                        )
                    } else {
                        val openLineOnly = mathBlock.endLineIdx > i + 1 &&
                            source.substring(mathBlock.openEnd, lines[i].end).isBlank()
                        val closeLineOnly = mathBlock.endLineIdx > i + 1 &&
                            source.substring(lines[mathBlock.endLineIdx].start, mathBlock.closeStart).isBlank()
                        val openBlockEnd = if (openLineOnly) lines[i + 1].start else mathBlock.openEnd
                        val closeBlockStart = if (closeLineOnly) lines[mathBlock.endLineIdx - 1].end else mathBlock.closeStart

                        collector.hideRange(mathBlock.openStart, openBlockEnd)
                        collector.hideRange(closeBlockStart, mathBlock.closeEnd)
                        collector.recordPairedFormat(
                            kind = ComposerMarkdownFormatKind.DISPLAY_MATH_BLOCK,
                            openStart = mathBlock.openStart,
                            openEnd = openBlockEnd,
                            closeStart = closeBlockStart,
                            closeEnd = mathBlock.closeEnd,
                            depth = 0,
                        )
                        var firstMathBody = -1
                        var lastMathBody = -1
                        for (j in i..mathBlock.endLineIdx) {
                            val s = maxOf(lines[j].start, openBlockEnd)
                            val e = minOf(lines[j].end, closeBlockStart)
                            if (e > s) {
                                if (firstMathBody < 0) firstMathBody = s
                                lastMathBody = e
                                collector.addSpan(s, e, collector.mathStyle)
                                collector.addParagraphStyle(s, e, collector.codeCardParagraph)
                            }
                        }
                        if (firstMathBody >= 0 && lastMathBody > firstMathBody) {
                            collector.addBlockDecoration(
                                RawBlockDecoration.DisplayMath(firstMathBody, lastMathBody),
                            )
                        }
                    }
                    i = mathBlock.endLineIdx + 1
                    sawContentLine = true
                    continue
                }
            }

            // 4. ATX Heading (# Title .. ###### Title)
            if (firstChar == '#' && firstNonWs <= 3) {
                val heading = HEADING_LINE_REGEX.matchEntire(lineText)
                if (heading != null && heading.groupValues[4].isNotBlank()) {
                    val level = heading.groupValues[2].length
                    val contentRelStart = heading.groups[4]!!.range.first
                    val contentStart = slice.start + contentRelStart
                    collector.hideRange(slice.start, contentStart)
                    collector.recordBlockPrefix(slice.start, contentStart)
                    collector.addSpan(contentStart, slice.end, collector.headingStyle(level))
                    if (level == 1) {
                        collector.addBlockDecoration(RawBlockDecoration.HeadingUnderline(contentStart))
                    }
                    processInlineContiguous(collector, contentStart, slice.end, depth = 0)
                    i++
                    sawContentLine = true
                    continue
                }
            }

            // 5. Horizontal rule (--- / *** / ___) -> ZWSP anchor + Canvas full-width rule
            if ((firstChar == '-' || firstChar == '*' || firstChar == '_') &&
                firstNonWs <= 3 &&
                lines.size > 1 &&
                HORIZONTAL_RULE_REGEX.matches(lineText)
            ) {
                val trimmed = lineText.trim()
                val isBareAsteriskCensorship = firstChar == '*' && trimmed.all { it == '*' }
                if (!isBareAsteriskCensorship && (sawContentLine || firstChar == '-' || firstChar == '_')) {
                    collector.replaceRange(slice.start, slice.end, ZWSP)
                    collector.recordBlockPrefix(slice.start, slice.end)
                    collector.addBlockDecoration(RawBlockDecoration.HorizontalRule(slice.start))
                    i++
                    continue
                }
            }

            // 6. Blockquote & GitHub Alert (> ...) — real ParagraphStyle + Canvas card, ZERO fake `▎` glyphs!
            if (firstChar == '>' && firstNonWs <= 3 && isMeaningfulQuoteStart(lineText, firstNonWs)) {
                val quoteBodySlices = ArrayList<Pair<Int, Int>>()
                var quoteIdx = i
                var firstQuoteLine = true
                var activeAlertKind: MarkdownAlertKind? = null
                val blockStartOrig = slice.start
                var blockEndOrig = slice.end
                var alertHeaderOrig = slice.start
                val quoteLineDepths = ArrayList<Triple<Int, Int, Int>>() // (depth, lineStartOrig, lineEndOrig)

                while (quoteIdx < lines.size) {
                    val qSlice = lines[quoteIdx]
                    val qText = source.substring(qSlice.start, qSlice.end)
                    val qFirst = firstNonWhitespaceIndex(qText)
                    if (qFirst < 0 || qFirst > 3 || qText[qFirst] != '>') break
                    blockEndOrig = qSlice.end

                    if (firstQuoteLine) {
                        val alertMatch = ALERT_QUOTE_REGEX.matchEntire(qText)
                        if (alertMatch != null) {
                            val kind = resolveAlertKind(alertMatch.groupValues[2])
                            activeAlertKind = kind
                            alertHeaderOrig = qSlice.start
                            val alertVisual = resolveMarkdownAlertVisualStyle(kind, collector.isDarkSurface)
                            val headerEndAbs = qSlice.start + alertMatch.groups[1]!!.range.last + 1
                            val labelStyle = SpanStyle(
                                color = alertVisual.accent,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = (collector.style.baseFontSizeSp * 0.90f).sp,
                            )
                            collector.replaceRange(qSlice.start, headerEndAbs, alertVisual.label, labelStyle)
                            collector.recordBlockPrefix(qSlice.start, headerEndAbs)
                            collector.addParagraphStyle(qSlice.start, qSlice.end, collector.alertHeaderParagraph)
                            if (qSlice.end > headerEndAbs) {
                                collector.addSpan(headerEndAbs, qSlice.end, collector.quoteBodyStyle)
                                processInlineContiguous(collector, headerEndAbs, qSlice.end, depth = 0)
                            }
                            firstQuoteLine = false
                            quoteIdx++
                            continue
                        }
                    }

                    firstQuoteLine = false
                    var rel = qFirst
                    var depth = 0
                    while (rel < qText.length && qText[rel] == '>') {
                        depth++
                        val barStart = qSlice.start + rel
                        var barEnd = barStart + 1
                        if (rel + 1 < qText.length && qText[rel + 1] == ' ') {
                            barEnd++
                            rel += 2
                        } else {
                            rel += 1
                        }
                        collector.recordBlockPrefix(barStart, barEnd)
                        while (rel < qText.length && qText[rel] == ' ' && rel + 1 < qText.length && qText[rel + 1] == '>') {
                            rel++
                        }
                    }
                    val effectiveDepth = depth.coerceAtLeast(1)
                    val bodyStart = qSlice.start + rel
                    val bodyEnd = qSlice.end
                    val paraStyle = if (activeAlertKind != null) {
                        collector.alertBodyParagraph
                    } else {
                        collector.quoteParagraph(effectiveDepth)
                    }

                    if (bodyEnd > bodyStart) {
                        collector.hideRange(qSlice.start, bodyStart)
                        collector.addSpan(bodyStart, bodyEnd, collector.quoteBodyStyle)
                        collector.addParagraphStyle(bodyStart, bodyEnd, paraStyle)
                        quoteBodySlices.add(bodyStart to bodyEnd)
                        quoteLineDepths.add(Triple(effectiveDepth, bodyStart, bodyEnd))
                    } else {
                        // Empty continuation line (`> ` or `>`): anchor with ZWSP so ParagraphStyle keeps
                        // caret neatly indented inside the Alert / BlockQuote card!
                        collector.replaceRange(qSlice.start, qSlice.end, ZWSP)
                        collector.addParagraphStyle(qSlice.start, qSlice.end, paraStyle)
                        flushVirtualInlineSlices(collector, quoteBodySlices)
                        quoteLineDepths.add(Triple(effectiveDepth, qSlice.start, qSlice.end))
                    }
                    quoteIdx++
                }
                flushVirtualInlineSlices(collector, quoteBodySlices)

                val alertKind = activeAlertKind
                if (alertKind != null) {
                    collector.addBlockDecoration(
                        RawBlockDecoration.Alert(
                            kind = alertKind,
                            startOrig = blockStartOrig,
                            endOrig = blockEndOrig,
                            headerOrig = alertHeaderOrig,
                        ),
                    )
                } else {
                    // Outer BlockQuote decoration across the entire contiguous quote block
                    collector.addBlockDecoration(
                        RawBlockDecoration.BlockQuote(
                            depth = 1,
                            startOrig = blockStartOrig,
                            endOrig = blockEndOrig,
                        ),
                    )
                    // Emit nested quote sub-blocks for depth >= 2
                    val maxDepth = quoteLineDepths.maxOfOrNull { it.first } ?: 1
                    for (d in 2..maxDepth) {
                        var subStart = -1
                        var subEnd = -1
                        for ((ld, ls, le) in quoteLineDepths) {
                            if (ld >= d) {
                                if (subStart < 0) subStart = ls
                                subEnd = le
                            } else if (subStart >= 0) {
                                collector.addBlockDecoration(RawBlockDecoration.BlockQuote(d, subStart, subEnd))
                                subStart = -1
                                subEnd = -1
                            }
                        }
                        if (subStart >= 0) {
                            collector.addBlockDecoration(RawBlockDecoration.BlockQuote(d, subStart, subEnd))
                        }
                    }
                }
                i = quoteIdx
                sawContentLine = true
                continue
            }

            // 7. Pipe Tables (`| a | b |\n| --- | --- |\n...`)
            if (i + 1 < lines.size && '|' in lineText) {
                val nextLineText = source.substring(lines[i + 1].start, lines[i + 1].end)
                if (TABLE_DELIMITER_REGEX.matches(nextLineText)) {
                    val headerSlice = lines[i]
                    val delimSlice = lines[i + 1]
                    collector.addSpan(headerSlice.start, headerSlice.end, collector.tableHeaderStyle)
                    collector.addParagraphStyle(headerSlice.start, headerSlice.end, collector.tableParagraph)
                    styleTableRowPipesAndInlines(collector, headerSlice.start, headerSlice.end)

                    collector.addSpan(delimSlice.start, delimSlice.end, collector.tableDelimiterStyle)
                    collector.addParagraphStyle(delimSlice.start, delimSlice.end, collector.tableParagraph)

                    var rowIdx = i + 2
                    var lastTableEnd = delimSlice.end
                    while (rowIdx < lines.size) {
                        val rSlice = lines[rowIdx]
                        val rText = source.substring(rSlice.start, rSlice.end)
                        val rFirst = firstNonWhitespaceIndex(rText)
                        if (rFirst < 0 || '|' !in rText) break
                        if (isBlockBoundaryLine(source, lines, rowIdx, rText, rFirst)) break
                        collector.addParagraphStyle(rSlice.start, rSlice.end, collector.tableParagraph)
                        styleTableRowPipesAndInlines(collector, rSlice.start, rSlice.end)
                        lastTableEnd = rSlice.end
                        rowIdx++
                    }

                    collector.addBlockDecoration(
                        RawBlockDecoration.Table(
                            startOrig = headerSlice.start,
                            endOrig = lastTableEnd,
                            headerEndOrig = headerSlice.end,
                        ),
                    )
                    i = rowIdx
                    sawContentLine = true
                    continue
                }
            }

            // 8. Task list / Unordered list / Ordered list (depth-aware + hanging indents + Canvas checkbox)
            if (firstChar == '-' || firstChar == '+' || firstChar == '*' || firstChar in '0'..'9') {
                val taskMatch = TASK_LIST_LINE_REGEX.matchEntire(lineText)
                if (taskMatch != null && taskMatch.groupValues[4].isNotBlank()) {
                    val indentStr = taskMatch.groupValues[1]
                    val indentLen = indentStr.length
                    val indentLevel = (indentationWidth(indentStr) / 2).coerceIn(0, 4)
                    val checked = taskMatch.groupValues[3].equals("x", ignoreCase = true)
                    val contentStart = slice.start + taskMatch.groups[4]!!.range.first
                    collector.hideRange(slice.start, contentStart)
                    collector.recordBlockPrefix(slice.start + indentLen, contentStart)
                    collector.addParagraphStyle(contentStart, slice.end, collector.taskParagraph(indentLevel))
                    collector.addBlockDecoration(
                        RawBlockDecoration.TaskCheckbox(
                            checked = checked,
                            lineOrig = contentStart,
                            indentLevel = indentLevel,
                        ),
                    )
                    if (checked) {
                        collector.addSpan(contentStart, slice.end, collector.checkedTaskStyle)
                    }
                    processInlineContiguous(collector, contentStart, slice.end, depth = 0)
                    i++
                    sawContentLine = true
                    continue
                }

                val unorderedMatch = UNORDERED_LIST_LINE_REGEX.matchEntire(lineText)
                if (unorderedMatch != null) {
                    val contentText = unorderedMatch.groupValues[3]
                    val isNumericExpr = contentText.trim().all { it.isDigit() || it == '.' || it == '%' }
                    if (contentText.isNotBlank() && !isNumericExpr) {
                        val indentStr = unorderedMatch.groupValues[1]
                        val indentLen = indentStr.length
                        val indentLevel = (indentationWidth(indentStr) / 2).coerceIn(0, 4)
                        val prefixRange = unorderedMatch.groups[2]!!.range
                        val contentStart = slice.start + unorderedMatch.groups[3]!!.range.first
                        val bulletGlyph = when (indentLevel) {
                            0 -> "• "
                            1 -> "◦ "
                            else -> "▪ "
                        }
                        if (indentLen > 0) {
                            collector.hideRange(slice.start, slice.start + indentLen)
                        }
                        collector.replaceRange(
                            slice.start + indentLen,
                            slice.start + prefixRange.last + 1,
                            bulletGlyph,
                            collector.listBulletStyle,
                        )
                        collector.recordBlockPrefix(slice.start + indentLen, contentStart)
                        collector.addParagraphStyle(slice.start + indentLen, slice.end, collector.listParagraph(indentLevel, ordered = false))
                        processInlineContiguous(collector, contentStart, slice.end, depth = 0)
                        i++
                        sawContentLine = true
                        continue
                    }
                }

                val orderedMatch = ORDERED_LIST_LINE_REGEX.matchEntire(lineText)
                if (orderedMatch != null && orderedMatch.groupValues[4].isNotBlank()) {
                    val indentStr = orderedMatch.groupValues[1]
                    val indentLen = indentStr.length
                    val indentLevel = (indentationWidth(indentStr) / 2).coerceIn(0, 4)
                    val numRange = orderedMatch.groups[2]!!.range
                    val contentStart = slice.start + orderedMatch.groups[4]!!.range.first
                    if (indentLen > 0) {
                        collector.hideRange(slice.start, slice.start + indentLen)
                    }
                    collector.addSpan(
                        slice.start + numRange.first,
                        slice.start + numRange.last + 1,
                        collector.listNumberStyle,
                    )
                    collector.recordBlockPrefix(slice.start + indentLen, contentStart)
                    collector.addParagraphStyle(slice.start + indentLen, slice.end, collector.listParagraph(indentLevel, ordered = true))
                    processInlineContiguous(collector, contentStart, slice.end, depth = 0)
                    i++
                    sawContentLine = true
                    continue
                }
            }

            // 9. Plain paragraph: coalesce consecutive non-blank, non-block lines so multi-line
            // inline formatting (*...*, **...**, ~~...~~, etc.) renders live across soft breaks!
            val paraStart = slice.start
            var paraEnd = slice.end
            var nextIdx = i + 1
            while (nextIdx < lines.size) {
                val nextSlice = lines[nextIdx]
                val nextText = source.substring(nextSlice.start, nextSlice.end)
                val nextFirst = firstNonWhitespaceIndex(nextText)
                if (nextFirst < 0) break
                if (isBlockBoundaryLine(source, lines, nextIdx, nextText, nextFirst)) break
                paraEnd = nextSlice.end
                nextIdx++
            }
            processInlineContiguous(collector, paraStart, paraEnd, depth = 0)
            i = nextIdx
            sawContentLine = true
        }
    }

    private fun tryProcessDetailsBlock(
        collector: PlanCollector,
        lines: List<LineSlice>,
        startIdx: Int,
    ): Int {
        val source = collector.source
        val firstSlice = lines[startIdx]
        val firstLine = source.substring(firstSlice.start, firstSlice.end)
        val openMatch = DETAILS_OPEN_REGEX.find(firstLine) ?: return startIdx
        val openTagStart = firstSlice.start + openMatch.range.first
        val openTagEnd = firstSlice.start + openMatch.range.last + 1

        // Find matching </details> balancing nested <details>
        var closeLineIdx = -1
        var closeTagStart = -1
        var closeTagEnd = -1

        val sameLineClose = DETAILS_CLOSE_REGEX.find(firstLine, startIndex = openMatch.range.last + 1)
        if (sameLineClose != null) {
            closeLineIdx = startIdx
            closeTagStart = firstSlice.start + sameLineClose.range.first
            closeTagEnd = firstSlice.start + sameLineClose.range.last + 1
        } else {
            var depth = 1
            var j = startIdx + 1
            while (j < lines.size) {
                val curSlice = lines[j]
                val curText = source.substring(curSlice.start, curSlice.end)
                if (DETAILS_OPEN_REGEX.containsMatchIn(curText)) {
                    depth++
                }
                val closeM = DETAILS_CLOSE_REGEX.find(curText)
                if (closeM != null) {
                    depth--
                    if (depth == 0) {
                        closeLineIdx = j
                        closeTagStart = curSlice.start + closeM.range.first
                        closeTagEnd = curSlice.start + closeM.range.last + 1
                        break
                    }
                }
                j++
            }
        }
        if (closeLineIdx < 0) return startIdx

        val openLineOnly = closeLineIdx > startIdx && source.substring(openTagEnd, firstSlice.end).isBlank()
        val closeLineOnly = closeLineIdx > startIdx && source.substring(lines[closeLineIdx].start, closeTagStart).isBlank()
        val effectiveOpenEnd = if (openLineOnly) lines[startIdx + 1].start else openTagEnd
        val effectiveCloseStart = if (closeLineOnly && closeLineIdx > startIdx) {
            lines[closeLineIdx - 1].end
        } else {
            closeTagStart
        }
        if (effectiveOpenEnd >= effectiveCloseStart) return startIdx

        // Hide <details> and </details> cleanly
        collector.hideRange(firstSlice.start, effectiveOpenEnd)
        collector.hideRange(effectiveCloseStart, lines[closeLineIdx].end)
        collector.recordPairedFormat(
            kind = ComposerMarkdownFormatKind.HTML_TAG,
            openStart = firstSlice.start,
            openEnd = effectiveOpenEnd,
            closeStart = effectiveCloseStart,
            closeEnd = lines[closeLineIdx].end,
            depth = 0,
        )

        val innerSlice = source.substring(effectiveOpenEnd, effectiveCloseStart)
        val sumOpen = SUMMARY_OPEN_REGEX.find(innerSlice)
        val sumClose = sumOpen?.let { SUMMARY_CLOSE_REGEX.find(innerSlice, startIndex = it.range.last + 1) }

        val summaryEndOrig: Int
        val bodyRangeStart: Int
        if (sumOpen != null && sumClose != null) {
            val sOpenStart = effectiveOpenEnd + sumOpen.range.first
            val sOpenEnd = effectiveOpenEnd + sumOpen.range.last + 1
            val sCloseStart = effectiveOpenEnd + sumClose.range.first
            val sCloseEnd = effectiveOpenEnd + sumClose.range.last + 1
            collector.hideRange(sOpenStart, sOpenEnd)
            collector.hideRange(sCloseStart, sCloseEnd)
            collector.recordPairedFormat(
                kind = ComposerMarkdownFormatKind.HTML_TAG,
                openStart = sOpenStart,
                openEnd = sOpenEnd,
                closeStart = sCloseStart,
                closeEnd = sCloseEnd,
                depth = 1,
            )
            if (sCloseStart > sOpenEnd) {
                collector.addSpan(sOpenEnd, sCloseStart, collector.detailsSummaryStyle)
                collector.addParagraphStyle(sOpenEnd, sCloseStart, collector.detailsSummaryParagraph)
                processInlineContiguous(collector, sOpenEnd, sCloseStart, depth = 1)
            }
            summaryEndOrig = sCloseStart
            bodyRangeStart = sCloseEnd
        } else {
            summaryEndOrig = effectiveOpenEnd
            bodyRangeStart = effectiveOpenEnd
        }

        // Style body lines inside <details>
        val bodyStartLine = if (openLineOnly) startIdx + 1 else startIdx
        val bodyEndLine = if (closeLineOnly) closeLineIdx - 1 else closeLineIdx
        for (j in bodyStartLine..bodyEndLine) {
            val ls = maxOf(lines[j].start, bodyRangeStart)
            val le = minOf(lines[j].end, effectiveCloseStart)
            if (le > ls && source.substring(ls, le).isNotBlank()) {
                collector.addSpan(ls, le, collector.detailsBodyStyle)
                collector.addParagraphStyle(ls, le, collector.detailsBodyParagraph)
                processInlineContiguous(collector, ls, le, depth = 1)
            }
        }

        collector.addBlockDecoration(
            RawBlockDecoration.Details(
                startOrig = effectiveOpenEnd,
                endOrig = effectiveCloseStart,
                summaryEndOrig = summaryEndOrig,
            ),
        )
        return closeLineIdx + 1
    }

    private fun styleTableRowPipesAndInlines(
        collector: PlanCollector,
        rowStart: Int,
        rowEnd: Int,
    ) {
        val source = collector.source
        var cellStart = rowStart
        var i = rowStart
        var inTicks = 0
        while (i < rowEnd) {
            val ch = source[i]
            if (ch == '`') {
                var ticks = 0
                while (i + ticks < rowEnd && source[i + ticks] == '`') ticks++
                inTicks = if (inTicks == 0) ticks else if (ticks == inTicks) 0 else inTicks
                i += ticks
                continue
            }
            if (ch == '\\' && i + 1 < rowEnd) {
                i += 2
                continue
            }
            if (ch == '|' && inTicks == 0) {
                if (i > cellStart) {
                    processInlineContiguous(collector, cellStart, i, depth = 0)
                }
                collector.addSpan(i, i + 1, collector.syntaxMarkerStyle)
                cellStart = i + 1
            }
            i++
        }
        if (rowEnd > cellStart) {
            processInlineContiguous(collector, cellStart, rowEnd, depth = 0)
        }
    }

    private fun isBlockBoundaryLine(
        source: String,
        lines: List<LineSlice>,
        lineIdx: Int,
        lineText: String,
        firstNonWs: Int,
    ): Boolean {
        val ch = lineText[firstNonWs]
        return when (ch) {
            '#' -> firstNonWs <= 3 && HEADING_LINE_REGEX.matches(lineText)
            '>' -> firstNonWs <= 3 && isMeaningfulQuoteStart(lineText, firstNonWs)
            '<' -> firstNonWs <= 3 && DETAILS_OPEN_REGEX.containsMatchIn(lineText)
            '`', '~' -> firstNonWs <= 3 && matchFenceHeader(lineText) != null
            '$', '\\' -> firstNonWs <= 3 && matchDisplayMathBlock(source, lines, lineIdx) != null
            '-', '+', '*' -> {
                (firstNonWs <= 3 && HORIZONTAL_RULE_REGEX.matches(lineText)) ||
                    TASK_LIST_LINE_REGEX.matches(lineText) ||
                    UNORDERED_LIST_LINE_REGEX.matchEntire(lineText)?.let {
                        val body = it.groupValues[3].trim()
                        body.isNotEmpty() && !body.all { c -> c.isDigit() || c == '.' || c == '%' }
                    } == true
            }
            '_' -> firstNonWs <= 3 && HORIZONTAL_RULE_REGEX.matches(lineText)
            in '0'..'9' -> ORDERED_LIST_LINE_REGEX.matches(lineText)
            else -> lineIdx + 1 < lines.size && '|' in lineText &&
                TABLE_DELIMITER_REGEX.matches(source.substring(lines[lineIdx + 1].start, lines[lineIdx + 1].end))
        }
    }

    private fun flushVirtualInlineSlices(
        collector: PlanCollector,
        slices: MutableList<Pair<Int, Int>>,
    ) {
        if (slices.isEmpty()) return
        if (slices.size == 1) {
            processInlineContiguous(collector, slices[0].first, slices[0].second, depth = 0)
            slices.clear()
            return
        }
        val totalChars = slices.sumOf { it.second - it.first } + (slices.size - 1)
        val sb = StringBuilder(totalChars)
        val vToOrig = IntArray(totalChars) { -1 }
        var pos = 0
        for ((idx, pair) in slices.withIndex()) {
            if (idx > 0) {
                sb.append('\n')
                vToOrig[pos++] = -1
            }
            for (origIdx in pair.first until pair.second) {
                sb.append(collector.source[origIdx])
                vToOrig[pos++] = origIdx
            }
        }
        processInlineVirtual(collector, sb.toString(), vToOrig, 0, sb.length, depth = 0)
        slices.clear()
    }

    private fun processInlineContiguous(
        collector: PlanCollector,
        rangeStart: Int,
        rangeEnd: Int,
        depth: Int,
    ) {
        if (rangeStart >= rangeEnd || depth >= MAX_INLINE_DEPTH) return
        val text = collector.source.substring(rangeStart, rangeEnd)
        processInlineVirtual(
            collector = collector,
            text = text,
            vToOrig = null,
            baseOffset = rangeStart,
            end = text.length,
            depth = depth,
        )
    }

    private fun processInlineVirtual(
        collector: PlanCollector,
        text: String,
        vToOrig: IntArray?,
        start: Int = 0,
        end: Int = text.length,
        baseOffset: Int = 0,
        depth: Int = 0,
    ) {
        if (start >= end || depth >= MAX_INLINE_DEPTH) return

        fun emitHide(vStart: Int, vEnd: Int) {
            if (vEnd <= vStart) return
            if (vToOrig == null) {
                collector.hideRange(baseOffset + vStart, baseOffset + vEnd)
                return
            }
            var runStart = -1
            var prevOrig = -1
            for (vi in vStart until vEnd) {
                val orig = vToOrig[vi]
                if (orig < 0) continue
                if (runStart < 0) {
                    runStart = orig
                    prevOrig = orig
                } else if (orig == prevOrig + 1) {
                    prevOrig = orig
                } else {
                    collector.hideRange(runStart, prevOrig + 1)
                    runStart = orig
                    prevOrig = orig
                }
            }
            if (runStart >= 0) {
                collector.hideRange(runStart, prevOrig + 1)
            }
        }

        fun emitSpan(vStart: Int, vEnd: Int, spanStyle: SpanStyle) {
            if (vEnd <= vStart) return
            if (vToOrig == null) {
                collector.addSpan(baseOffset + vStart, baseOffset + vEnd, spanStyle)
                return
            }
            var runStart = -1
            var prevOrig = -1
            for (vi in vStart until vEnd) {
                val orig = vToOrig[vi]
                if (orig < 0) continue
                if (runStart < 0) {
                    runStart = orig
                    prevOrig = orig
                } else if (orig == prevOrig + 1) {
                    prevOrig = orig
                } else {
                    collector.addSpan(runStart, prevOrig + 1, spanStyle)
                    runStart = orig
                    prevOrig = orig
                }
            }
            if (runStart >= 0) {
                collector.addSpan(runStart, prevOrig + 1, spanStyle)
            }
        }

        fun emitInlineDecor(kind: RawInlineDecorationKind, vStart: Int, vEnd: Int) {
            if (vEnd <= vStart) return
            if (vToOrig == null) {
                collector.addInlineDecoration(kind, baseOffset + vStart, baseOffset + vEnd)
                return
            }
            var runStart = -1
            var prevOrig = -1
            for (vi in vStart until vEnd) {
                val orig = vToOrig[vi]
                if (orig < 0) continue
                if (runStart < 0) {
                    runStart = orig
                    prevOrig = orig
                } else if (orig == prevOrig + 1) {
                    prevOrig = orig
                } else {
                    collector.addInlineDecoration(kind, runStart, prevOrig + 1)
                    runStart = orig
                    prevOrig = orig
                }
            }
            if (runStart >= 0) {
                collector.addInlineDecoration(kind, runStart, prevOrig + 1)
            }
        }

        fun resolveContiguousOrigRange(vStart: Int, vEnd: Int): Pair<Int, Int>? {
            if (vEnd <= vStart) return null
            if (vToOrig == null) return (baseOffset + vStart) to (baseOffset + vEnd)
            val first = vToOrig[vStart]
            val last = vToOrig[vEnd - 1]
            if (first < 0 || last < 0 || last - first != (vEnd - vStart) - 1) return null
            for (vi in vStart until vEnd) {
                if (vToOrig[vi] != first + (vi - vStart)) return null
            }
            return first to (last + 1)
        }

        fun emitPaired(
            kind: ComposerMarkdownFormatKind,
            vOpenStart: Int,
            vOpenEnd: Int,
            vCloseStart: Int,
            vCloseEnd: Int,
            layerDepth: Int,
        ) {
            val origOpen = resolveContiguousOrigRange(vOpenStart, vOpenEnd) ?: return
            val origClose = resolveContiguousOrigRange(vCloseStart, vCloseEnd) ?: return
            collector.recordPairedFormat(
                kind = kind,
                openStart = origOpen.first,
                openEnd = origOpen.second,
                closeStart = origClose.first,
                closeEnd = origClose.second,
                depth = layerDepth,
            )
        }

        fun emitEscaped(vBackslash: Int) {
            val orig = resolveContiguousOrigRange(vBackslash, vBackslash + 2) ?: return
            collector.recordEscapedChar(orig.first)
        }

        var i = start
        while (i < end) {
            val ch = text[i]
            when (ch) {
                '\\' -> {
                    if (i + 1 < end) {
                        val nextCh = text[i + 1]
                        if (nextCh == '(') {
                            val close = findLatexDelimiter(text, i + 2, end, "\\)", stopAtNewline = false)
                            if (close > i + 2) {
                                val expr = text.substring(i + 2, close)
                                if (expr.isNotBlank()) {
                                    emitHide(i, i + 2)
                                    emitHide(close, close + 2)
                                    emitSpan(i + 2, close, collector.mathStyle)
                                    emitPaired(ComposerMarkdownFormatKind.INLINE_MATH, i, i + 2, close, close + 2, depth)
                                    i = close + 2
                                    continue
                                }
                            }
                        }
                        if (isAsciiPunctuation(nextCh)) {
                            emitHide(i, i + 1)
                            emitEscaped(i)
                            i += 2
                            continue
                        }
                    }
                }

                '`' -> {
                    val code = readInlineCodeSpan(text, i, end)
                    if (code != null && code.contentEnd > code.contentStart) {
                        emitHide(i, code.contentStart)
                        emitHide(code.contentEnd, code.end)
                        emitSpan(code.contentStart, code.contentEnd, collector.inlineCodeStyle)
                        emitInlineDecor(RawInlineDecorationKind.INLINE_CODE, code.contentStart, code.contentEnd)
                        emitPaired(ComposerMarkdownFormatKind.INLINE_CODE, i, code.contentStart, code.contentEnd, code.end, depth)
                        i = code.end
                        continue
                    }
                }

                '$' -> {
                    val isDouble = i + 1 < end && text[i + 1] == '$'
                    val delim = if (isDouble) "$$" else "$"
                    val cStart = i + delim.length
                    if (cStart < end && (isDouble || !text[cStart].isWhitespace())) {
                        val close = findLatexDelimiter(text, cStart, end, delim, stopAtNewline = !isDouble)
                        if (close > cStart) {
                            val validClosing = isDouble ||
                                (!text[close - 1].isWhitespace() && (close + 1 >= end || !text[close + 1].isDigit()))
                            val expr = text.substring(cStart, close)
                            if (validClosing && (if (isDouble) expr.isNotBlank() else looksLikeInlineLatex(expr))) {
                                emitHide(i, cStart)
                                emitHide(close, close + delim.length)
                                emitSpan(cStart, close, collector.mathStyle)
                                emitPaired(ComposerMarkdownFormatKind.INLINE_MATH, i, cStart, close, close + delim.length, depth)
                                i = close + delim.length
                                continue
                            }
                        }
                    }
                    if (isDouble) {
                        i += 2
                        continue
                    }
                }

                '!' -> {
                    if (i + 1 < end && text[i + 1] == '[') {
                        val img = readMarkdownLinkSpan(text, i, end, isImage = true)
                        if (img != null && MessageMarkdownParser.sanitizeUrl(img.destination, imageOnly = true) != null) {
                            if (img.labelEnd > img.labelStart && text.substring(img.labelStart, img.labelEnd).isNotBlank()) {
                                emitHide(i, img.labelStart)
                                emitHide(img.labelEnd, img.end)
                                emitSpan(img.labelStart, img.labelEnd, collector.imageAltStyle)
                                emitPaired(ComposerMarkdownFormatKind.IMAGE, i, img.labelStart, img.labelEnd, img.end, depth)
                            } else {
                                emitSpan(i, img.end, collector.syntaxMarkerStyle)
                            }
                            i = img.end
                            continue
                        }
                    }
                }

                '[' -> {
                    val faceMatch = if (text.regionMatches(i, "[Face:", 0, 6)) FACE_REGEX.matchAt(text, i)
                    else if (text.regionMatches(i, "[QLottie:", 0, 9)) QLOTTIE_REGEX.matchAt(text, i)
                    else null
                    if (faceMatch != null && faceMatch.range.last + 1 <= end) {
                        i = faceMatch.range.last + 1
                        continue
                    }
                    val link = readMarkdownLinkSpan(text, i, end, isImage = false)
                    if (link != null &&
                        link.labelEnd > link.labelStart &&
                        MessageMarkdownParser.sanitizeUrl(link.destination, imageOnly = false) != null
                    ) {
                        emitHide(i, link.labelStart)
                        emitHide(link.labelEnd, link.end)
                        emitSpan(link.labelStart, link.labelEnd, collector.linkStyle)
                        emitPaired(ComposerMarkdownFormatKind.LINK, i, link.labelStart, link.labelEnd, link.end, depth)
                        processInlineVirtual(
                            collector = collector,
                            text = text,
                            vToOrig = vToOrig,
                            start = link.labelStart,
                            end = link.labelEnd,
                            baseOffset = baseOffset,
                            depth = depth + 1,
                        )
                        i = link.end
                        continue
                    }
                }

                '<' -> {
                    val mentionMatch = if (text.regionMatches(i, "<IcaAt", 0, 6, ignoreCase = true)) {
                        ICA_AT_REGEX.matchAt(text, i)
                    } else if (text.regionMatches(i, "<IcalinguaAt", 0, 12, ignoreCase = true)) {
                        LEGACY_AT_REGEX.matchAt(text, i)
                    } else {
                        null
                    }
                    if (mentionMatch != null && mentionMatch.range.last + 1 <= end) {
                        i = mentionMatch.range.last + 1
                        continue
                    }

                    val html = readInlineHtmlSpan(text, i, end)
                    if (html != null && html.innerEnd > html.innerStart) {
                        emitHide(i, html.innerStart)
                        emitHide(html.innerEnd, html.end)
                        emitPaired(ComposerMarkdownFormatKind.HTML_TAG, i, html.innerStart, html.innerEnd, html.end, depth)
                        val tagStyle = when (html.tag) {
                            "u", "ins" -> collector.underlineStyle
                            "del", "s" -> collector.strikeStyle
                            "b", "strong" -> collector.boldStyle
                            "i", "em" -> collector.italicStyle
                            "mark" -> null // rendered via Canvas rounded Highlight pill
                            "code" -> collector.inlineCodeStyle
                            "kbd" -> collector.kbdStyle
                            "sub" -> collector.subStyle
                            "sup" -> collector.supStyle
                            else -> null
                        }
                        if (tagStyle != null) {
                            emitSpan(html.innerStart, html.innerEnd, tagStyle)
                        }
                        when (html.tag) {
                            "mark" -> emitInlineDecor(RawInlineDecorationKind.HIGHLIGHT, html.innerStart, html.innerEnd)
                            "code" -> emitInlineDecor(RawInlineDecorationKind.INLINE_CODE, html.innerStart, html.innerEnd)
                            "kbd" -> emitInlineDecor(RawInlineDecorationKind.KEYBOARD_KEY, html.innerStart, html.innerEnd)
                        }
                        if (html.tag != "code" && html.tag != "kbd") {
                            processInlineVirtual(
                                collector = collector,
                                text = text,
                                vToOrig = vToOrig,
                                start = html.innerStart,
                                end = html.innerEnd,
                                baseOffset = baseOffset,
                                depth = depth + 1,
                            )
                        }
                        i = html.end
                        continue
                    }

                    val gt = text.indexOf('>', i + 1)
                    if (gt in (i + 2) until end) {
                        val dest = text.substring(i + 1, gt)
                        if (MessageMarkdownParser.sanitizeUrl(dest, imageOnly = false) != null ||
                            EMAIL_AUTOLINK_REGEX.matches(dest)
                        ) {
                            emitHide(i, i + 1)
                            emitHide(gt, gt + 1)
                            emitSpan(i + 1, gt, collector.linkStyle)
                            emitPaired(ComposerMarkdownFormatKind.AUTOLINK, i, i + 1, gt, gt + 1, depth)
                            i = gt + 1
                            continue
                        }
                    }
                }

                'h', 'H' -> {
                    val bareUrl = readBareUrlLength(text, i, end)
                    if (bareUrl > 0) {
                        emitSpan(i, i + bareUrl, collector.linkStyle)
                        i += bareUrl
                        continue
                    }
                }

                '*', '_', '~', '+', '=', '|' -> {
                    val fmt = matchInlineFormatSpan(text, i, end, collector)
                    if (fmt != null) {
                        emitHide(fmt.openStart, fmt.openEnd)
                        emitHide(fmt.closeStart, fmt.closeEnd)
                        if (fmt.spanStyle != null) {
                            emitSpan(fmt.openEnd, fmt.closeStart, fmt.spanStyle)
                        }
                        when (fmt.kind) {
                            ComposerMarkdownFormatKind.HIGHLIGHT ->
                                emitInlineDecor(RawInlineDecorationKind.HIGHLIGHT, fmt.openEnd, fmt.closeStart)
                            ComposerMarkdownFormatKind.SPOILER ->
                                emitInlineDecor(RawInlineDecorationKind.SPOILER, fmt.openEnd, fmt.closeStart)
                            else -> Unit
                        }
                        val nextDepth = if (fmt.isTriplePeel) {
                            emitPaired(
                                ComposerMarkdownFormatKind.ITALIC,
                                fmt.openStart,
                                fmt.openStart + 1,
                                fmt.closeEnd - 1,
                                fmt.closeEnd,
                                depth,
                            )
                            emitPaired(
                                fmt.kind,
                                fmt.openStart + 1,
                                fmt.openEnd,
                                fmt.closeStart,
                                fmt.closeEnd - 1,
                                depth + 1,
                            )
                            depth + 2
                        } else {
                            emitPaired(fmt.kind, fmt.openStart, fmt.openEnd, fmt.closeStart, fmt.closeEnd, depth)
                            depth + 1
                        }
                        processInlineVirtual(
                            collector = collector,
                            text = text,
                            vToOrig = vToOrig,
                            start = fmt.openEnd,
                            end = fmt.closeStart,
                            baseOffset = baseOffset,
                            depth = nextDepth,
                        )
                        i = fmt.closeEnd
                        continue
                    }
                }
            }
            i++
        }
    }

    private data class InlineFormatSpanMatch(
        val openStart: Int,
        val openEnd: Int,
        val closeStart: Int,
        val closeEnd: Int,
        val spanStyle: SpanStyle?,
        val kind: ComposerMarkdownFormatKind,
        val isTriplePeel: Boolean = false,
    )

    private fun matchInlineFormatSpan(
        text: String,
        index: Int,
        end: Int,
        collector: PlanCollector,
    ): InlineFormatSpanMatch? {
        val ch = text[index]
        if (ch == '*') {
            return matchStarFormatSpan(text, index, end, collector)
        }

        val candidates: List<Triple<String, SpanStyle?, ComposerMarkdownFormatKind>> = when (ch) {
            '_' -> listOf(
                Triple("___", collector.boldUnderlineItalicStyle, ComposerMarkdownFormatKind.BOLD_UNDERLINE),
                Triple("__", collector.boldUnderlineStyle, ComposerMarkdownFormatKind.BOLD_UNDERLINE),
                Triple("_", collector.italicStyle, ComposerMarkdownFormatKind.ITALIC),
            )
            '~' -> listOf(Triple("~~", collector.strikeStyle, ComposerMarkdownFormatKind.STRIKETHROUGH))
            '+' -> listOf(Triple("++", collector.underlineStyle, ComposerMarkdownFormatKind.UNDERLINE))
            '=' -> listOf(Triple("==", null, ComposerMarkdownFormatKind.HIGHLIGHT))
            '|' -> listOf(Triple("||", collector.spoilerTextStyle, ComposerMarkdownFormatKind.SPOILER))
            else -> return null
        }

        for ((delim, spanStyle, kind) in candidates) {
            if (index + delim.length > end || !text.regionMatches(index, delim, 0, delim.length)) continue
            val cStart = index + delim.length
            if (cStart >= end || text[cStart].isWhitespace()) continue

            when (ch) {
                '_' -> {
                    if (index > 0 && (isNonCjkWordChar(text[index - 1]) || text[index - 1] == '_' || text[index - 1] in EMOTICON_ADJACENT_CHARS)) {
                        continue
                    }
                    if (text[cStart] == '_') continue
                }
                '~' -> {
                    if ((index > 0 && text[index - 1] == '~') || text[cStart] == '~') continue
                }
                '+' -> {
                    if ((index > 0 && (text[index - 1] == '+' || isAsciiAlphaNum(text[index - 1]) || text[index - 1] == '_')) ||
                        text[cStart] == '+'
                    ) {
                        continue
                    }
                }
                '=' -> {
                    if ((index > 0 && (text[index - 1] == '=' || isAsciiAlphaNum(text[index - 1]) || text[index - 1] in "_!<>")) ||
                        text[cStart] == '='
                    ) {
                        continue
                    }
                }
                '|' -> {
                    if ((index > 0 && (text[index - 1] == '|' || isAsciiAlphaNum(text[index - 1]))) ||
                        text[cStart] == '|'
                    ) {
                        continue
                    }
                }
            }

            val closePos = findClosingSimple(text, cStart, end, delim)
            if (closePos > cStart) {
                val inner = text.substring(cStart, closePos)
                if ((delim == "__" || delim == "___") && ASCII_LOWERCASE_DUNDER_REGEX.matches(inner.trim())) {
                    continue
                }
                if (delim == "++" && !inner.any { it.isLetterOrDigit() }) {
                    continue
                }
                return InlineFormatSpanMatch(
                    openStart = index,
                    openEnd = cStart,
                    closeStart = closePos,
                    closeEnd = closePos + delim.length,
                    spanStyle = spanStyle,
                    kind = kind,
                    isTriplePeel = delim == "___",
                )
            }
        }
        return null
    }

    private fun matchStarFormatSpan(
        text: String,
        index: Int,
        end: Int,
        collector: PlanCollector,
    ): InlineFormatSpanMatch? {
        var runLen = 0
        while (index + runLen < end && text[index + runLen] == '*') runLen++
        if (runLen == 0 || runLen >= 4) return null

        val prevIsStar = index > 0 && text[index - 1] == '*'
        if (prevIsStar && (runLen >= 2 || (index >= 2 && text[index - 2] == '*'))) {
            return null
        }

        if (runLen == 3) {
            val cStart = index + 3
            if (cStart >= end || text[cStart].isWhitespace()) return null
            val close3 = findClosingTripleStar(text, cStart, end)
            if (close3 > cStart && !isAllChar(text, cStart, close3, '*')) {
                return InlineFormatSpanMatch(
                    openStart = index,
                    openEnd = cStart,
                    closeStart = close3,
                    closeEnd = close3 + 3,
                    spanStyle = collector.boldItalicStyle,
                    kind = ComposerMarkdownFormatKind.BOLD,
                    isTriplePeel = true,
                )
            }
            val closeOuter1 = findClosingSingleStar(text, index, cStart, end, initialDoubleDepth = 1)
            if (closeOuter1 > index + 1 && !isAllChar(text, index + 1, closeOuter1, '*')) {
                return InlineFormatSpanMatch(index, index + 1, closeOuter1, closeOuter1 + 1, collector.italicStyle, ComposerMarkdownFormatKind.ITALIC)
            }
            val closeOuter2 = findClosingDoubleStar(text, cStart, end, initialSingleDepth = 1)
            if (closeOuter2 > index + 2 && !isAllChar(text, index + 2, closeOuter2, '*')) {
                return InlineFormatSpanMatch(index, index + 2, closeOuter2, closeOuter2 + 2, collector.boldStyle, ComposerMarkdownFormatKind.BOLD)
            }
            return null
        }

        if (runLen == 2) {
            val cStart = index + 2
            if (cStart >= end || text[cStart].isWhitespace()) return null
            val close2 = findClosingDoubleStar(text, cStart, end, initialSingleDepth = 0)
            if (close2 > cStart && !isAllChar(text, cStart, close2, '*')) {
                return InlineFormatSpanMatch(index, cStart, close2, close2 + 2, collector.boldStyle, ComposerMarkdownFormatKind.BOLD)
            }
            return null
        }

        val cStart = index + 1
        if (cStart >= end || text[cStart].isWhitespace() || text[cStart] == '*') return null
        if (index > 0 && text[index - 1].isDigit() && text[cStart].isDigit()) return null
        val close1 = findClosingSingleStar(text, index, cStart, end, initialDoubleDepth = 0)
        if (close1 > cStart && !isAllChar(text, cStart, close1, '*')) {
            val inner = text.substring(cStart, close1)
            if (inner != "_") {
                return InlineFormatSpanMatch(index, cStart, close1, close1 + 1, collector.italicStyle, ComposerMarkdownFormatKind.ITALIC)
            }
        }
        return null
    }

    private fun findClosingTripleStar(text: String, contentStart: Int, end: Int): Int {
        var p = contentStart
        while (p <= end - 3) {
            val c = text[p]
            if (c == '\\' && p + 1 < end && isAsciiPunctuation(text[p + 1])) {
                p += 2
                continue
            }
            if (c == '`') {
                val code = readInlineCodeSpan(text, p, end)
                if (code != null) {
                    p = code.end
                    continue
                }
            }
            if (c == '*') {
                var rLen = 0
                while (p + rLen < end && text[p + rLen] == '*') rLen++
                if (rLen == 3 && !text[p - 1].isWhitespace()) return p
                p += rLen
                continue
            }
            p++
        }
        return -1
    }

    private fun findClosingDoubleStar(text: String, scanStart: Int, end: Int, initialSingleDepth: Int): Int {
        var p = scanStart
        var singleDepth = initialSingleDepth
        while (p <= end - 2) {
            val c = text[p]
            if (c == '\\' && p + 1 < end && isAsciiPunctuation(text[p + 1])) {
                p += 2
                continue
            }
            if (c == '`') {
                val code = readInlineCodeSpan(text, p, end)
                if (code != null) {
                    p = code.end
                    continue
                }
            }
            if (c == '*') {
                var rLen = 0
                while (p + rLen < end && text[p + rLen] == '*') rLen++
                val prevNotWs = p > 0 && !text[p - 1].isWhitespace()
                val nextNotWs = p + rLen < end && !text[p + rLen].isWhitespace()
                when (rLen) {
                    1 -> {
                        if (singleDepth > 0 && prevNotWs) singleDepth--
                        else if (nextNotWs) singleDepth++
                    }
                    2 -> if (prevNotWs) return p
                    3 -> if (prevNotWs) return if (singleDepth > 0) p + 1 else p
                }
                p += rLen
                continue
            }
            p++
        }
        return -1
    }

    private fun findClosingSingleStar(
        text: String,
        openIndex: Int,
        scanStart: Int,
        end: Int,
        initialDoubleDepth: Int,
    ): Int {
        val contentStart = openIndex + 1
        var p = scanStart
        var doubleDepth = initialDoubleDepth
        var fallbackClose = -1
        while (p < end) {
            val c = text[p]
            if (c == '\\' && p + 1 < end && isAsciiPunctuation(text[p + 1])) {
                p += 2
                continue
            }
            if (c == '`') {
                val code = readInlineCodeSpan(text, p, end)
                if (code != null) {
                    p = code.end
                    continue
                }
            }
            if (c == '*') {
                var rLen = 0
                while (p + rLen < end && text[p + rLen] == '*') rLen++
                val prevNotWs = p > 0 && !text[p - 1].isWhitespace()
                val nextNotWs = p + rLen < end && !text[p + rLen].isWhitespace()
                when (rLen) {
                    1 -> {
                        if (prevNotWs) {
                            val afterEnd = p + 1
                            val prevIsAsciiAlnum = openIndex > 0 && isAsciiAlphaNum(text[openIndex - 1])
                            val nextIsAsciiAlnum = afterEnd < end && isAsciiAlphaNum(text[afterEnd])
                            val inner = text.substring(contentStart, p)
                            val looksLikeMul = prevIsAsciiAlnum &&
                                (nextIsAsciiAlnum || text[contentStart].isDigit()) &&
                                isAsciiMathLike(inner)
                            if (looksLikeMul) {
                                return -1
                            }
                            if (inner != "_") {
                                if (doubleDepth == 0) return p
                                if (fallbackClose < 0 && initialDoubleDepth == 0) fallbackClose = p
                            }
                        }
                    }
                    2 -> {
                        if (doubleDepth > 0 && prevNotWs) doubleDepth--
                        else if (nextNotWs) doubleDepth++
                    }
                    3 -> {
                        if (doubleDepth > 0 && prevNotWs) return p + 2
                    }
                }
                p += rLen
                continue
            }
            p++
        }
        return fallbackClose
    }

    private fun findClosingSimple(text: String, contentStart: Int, end: Int, delim: String): Int {
        val delimChar = delim[0]
        val dLen = delim.length
        var p = contentStart
        while (p <= end - dLen) {
            val c = text[p]
            if (c == '\\' && p + 1 < end && isAsciiPunctuation(text[p + 1])) {
                p += 2
                continue
            }
            if (c == '`') {
                val code = readInlineCodeSpan(text, p, end)
                if (code != null) {
                    p = code.end
                    continue
                }
            }
            if (c == delimChar && text.regionMatches(p, delim, 0, dLen)) {
                val afterEnd = p + dLen
                if (!text[p - 1].isWhitespace()) {
                    val boundaryOk = when (delimChar) {
                        '_' -> text[p - 1] != '_' &&
                            (afterEnd >= end || (!isNonCjkWordChar(text[afterEnd]) && text[afterEnd] != '_' && text[afterEnd] !in EMOTICON_ADJACENT_CHARS))
                        '~' -> text[p - 1] != '~' && (afterEnd >= end || text[afterEnd] != '~')
                        '+' -> text[p - 1] != '+' &&
                            (afterEnd >= end || (text[afterEnd] != '+' && !isAsciiAlphaNum(text[afterEnd]) && text[afterEnd] != '_'))
                        '=' -> text[p - 1] != '=' &&
                            (afterEnd >= end || (text[afterEnd] != '=' && !isAsciiAlphaNum(text[afterEnd]) && text[afterEnd] != '_'))
                        '|' -> text[p - 1] != '|' &&
                            (afterEnd >= end || (text[afterEnd] != '|' && !isAsciiAlphaNum(text[afterEnd])))
                        else -> true
                    }
                    if (boundaryOk && !isAllChar(text, contentStart, p, delimChar)) {
                        return p
                    }
                }
                p = afterEnd
                continue
            }
            p++
        }
        return -1
    }

    private data class InlineCodeSpan(
        val contentStart: Int,
        val contentEnd: Int,
        val end: Int,
    )

    private fun readInlineCodeSpan(text: String, start: Int, end: Int): InlineCodeSpan? {
        var ticks = 0
        while (start + ticks < end && text[start + ticks] == '`') ticks++
        if (ticks == 0) return null
        val rawStart = start + ticks
        var cursor = rawStart
        while (cursor < end) {
            if (text[cursor] == '`') {
                var closeTicks = 0
                while (cursor + closeTicks < end && text[cursor + closeTicks] == '`') closeTicks++
                if (closeTicks == ticks) {
                    var cStart = rawStart
                    var cEnd = cursor
                    if (cEnd - cStart >= 2 && text[cStart] == ' ' && text[cEnd - 1] == ' ') {
                        var hasNonSpace = false
                        for (k in cStart until cEnd) {
                            if (text[k] != ' ') {
                                hasNonSpace = true
                                break
                            }
                        }
                        if (hasNonSpace) {
                            cStart++
                            cEnd--
                        }
                    }
                    return InlineCodeSpan(cStart, cEnd, cursor + closeTicks)
                }
                cursor += closeTicks
                continue
            }
            cursor++
        }
        return null
    }

    private data class LinkSpanMatch(
        val labelStart: Int,
        val labelEnd: Int,
        val destination: String,
        val end: Int,
    )

    private fun readMarkdownLinkSpan(text: String, start: Int, end: Int, isImage: Boolean): LinkSpanMatch? {
        val labelStart = start + if (isImage) 2 else 1
        var depth = 1
        var labelEnd = -1
        var scan = labelStart
        while (scan < end) {
            val ch = text[scan]
            if (ch == '\\') {
                scan += 2
                continue
            }
            if (ch == '[') depth++
            else if (ch == ']') {
                depth--
                if (depth == 0) {
                    if (scan + 1 < end && text[scan + 1] == '(') {
                        labelEnd = scan
                    }
                    break
                }
            }
            scan++
        }
        if (labelEnd < 0) return null

        val destStart = labelEnd + 2
        var parenDepth = 0
        var p = destStart
        while (p < end) {
            val ch = text[p]
            if (ch == '\\') {
                p += 2
                continue
            }
            if (ch == '(') {
                parenDepth++
            } else if (ch == ')') {
                if (parenDepth > 0) {
                    parenDepth--
                } else {
                    return LinkSpanMatch(
                        labelStart = labelStart,
                        labelEnd = labelEnd,
                        destination = text.substring(destStart, p).trim(),
                        end = p + 1,
                    )
                }
            }
            p++
        }
        return null
    }

    private data class InlineHtmlSpan(
        val tag: String,
        val innerStart: Int,
        val innerEnd: Int,
        val end: Int,
    )

    private fun readInlineHtmlSpan(text: String, start: Int, end: Int): InlineHtmlSpan? {
        val openMatch = INLINE_HTML_OPEN_REGEX.matchAt(text, start) ?: return null
        val innerStart = openMatch.range.last + 1
        if (innerStart >= end) return null
        val tag = openMatch.groupValues[1].lowercase()
        val closeToken = "</$tag>"
        var depth = 1
        var cursor = innerStart
        while (cursor < end) {
            if (text[cursor] == '<') {
                if (cursor + closeToken.length <= end &&
                    text.regionMatches(cursor, closeToken, 0, closeToken.length, ignoreCase = true)
                ) {
                    depth--
                    if (depth == 0) {
                        return InlineHtmlSpan(tag, innerStart, cursor, cursor + closeToken.length)
                    }
                    cursor += closeToken.length
                    continue
                }
                val nestedOpen = INLINE_HTML_OPEN_REGEX.matchAt(text, cursor)
                if (nestedOpen != null &&
                    nestedOpen.range.last + 1 <= end &&
                    nestedOpen.groupValues[1].equals(tag, ignoreCase = true)
                ) {
                    depth++
                    cursor = nestedOpen.range.last + 1
                    continue
                }
            }
            cursor++
        }
        return null
    }

    private fun readBareUrlLength(text: String, start: Int, end: Int): Int {
        if (start > 0) {
            val prev = text[start - 1]
            if (prev.isLetterOrDigit() || prev == '_') return 0
        }
        if (!text.regionMatches(start, "https://", 0, 8, ignoreCase = true) &&
            !text.regionMatches(start, "http://", 0, 7, ignoreCase = true)
        ) {
            return 0
        }
        val match = BARE_URL_REGEX.matchAt(text, start) ?: return 0
        val rawEnd = minOf(match.range.last + 1, end)
        var clean = text.substring(start, rawEnd)
        while (clean.isNotEmpty()) {
            val last = clean[clean.lastIndex]
            if (last == '.' || last == ',' || last == ';' || last == ':' || last == '!' || last == '?' || last == ']' || last == '}') {
                clean = clean.substring(0, clean.length - 1)
            } else if (last == ')' && clean.count { it == ')' } > clean.count { it == '(' }) {
                clean = clean.substring(0, clean.length - 1)
            } else {
                break
            }
        }
        if (clean.length <= 8) return 0
        return if (MessageMarkdownParser.sanitizeUrl(clean, imageOnly = false) != null) clean.length else 0
    }

    private data class DisplayMathSpan(
        val openStart: Int,
        val openEnd: Int,
        val closeStart: Int,
        val closeEnd: Int,
        val endLineIdx: Int,
    )

    private fun matchDisplayMathBlock(
        source: String,
        lines: List<LineSlice>,
        startIdx: Int,
    ): DisplayMathSpan? {
        val slice = lines[startIdx]
        val lineText = source.substring(slice.start, slice.end)
        val firstNonWs = firstNonWhitespaceIndex(lineText)
        if (firstNonWs < 0 || firstNonWs > 3) return null
        val openDelim: String
        val closeDelim: String
        when {
            lineText.startsWith("$$", firstNonWs) -> {
                openDelim = "$$"
                closeDelim = "$$"
            }
            lineText.startsWith("\\[", firstNonWs) -> {
                openDelim = "\\["
                closeDelim = "\\]"
            }
            else -> return null
        }
        val openStart = slice.start + firstNonWs
        val openEnd = openStart + openDelim.length

        val sameLineClose = findLatexDelimiter(source, openEnd, slice.end, closeDelim, stopAtNewline = true)
        if (sameLineClose > openEnd) {
            val afterClose = sameLineClose + closeDelim.length
            if (source.substring(afterClose, slice.end).isBlank() &&
                source.substring(openEnd, sameLineClose).isNotBlank()
            ) {
                return DisplayMathSpan(openStart, openEnd, sameLineClose, afterClose, startIdx)
            }
        }

        var hasContent = source.substring(openEnd, slice.end).isNotBlank()
        for (j in (startIdx + 1) until lines.size) {
            val curSlice = lines[j]
            val closePos = findLatexDelimiter(source, curSlice.start, curSlice.end, closeDelim, stopAtNewline = true)
            if (closePos >= curSlice.start) {
                val afterClose = closePos + closeDelim.length
                if (source.substring(afterClose, curSlice.end).isBlank()) {
                    if (closePos > curSlice.start && source.substring(curSlice.start, closePos).isNotBlank()) {
                        hasContent = true
                    }
                    if (hasContent) {
                        return DisplayMathSpan(openStart, openEnd, closePos, afterClose, j)
                    }
                    return null
                }
            }
            if (source.substring(curSlice.start, curSlice.end).isNotBlank()) {
                hasContent = true
            }
        }
        return null
    }

    private fun findLatexDelimiter(
        text: String,
        start: Int,
        end: Int,
        delimiter: String,
        stopAtNewline: Boolean,
    ): Int {
        var escaped = false
        var idx = start
        val limit = end - delimiter.length
        while (idx <= limit) {
            if (stopAtNewline && text[idx] == '\n') return -1
            if (escaped) {
                escaped = false
                idx++
                continue
            }
            if (text.regionMatches(idx, delimiter, 0, delimiter.length)) return idx
            if (text[idx] == '\\') escaped = true
            idx++
        }
        return -1
    }

    private fun looksLikeInlineLatex(expression: String): Boolean {
        val trimmed = expression.trim()
        if (trimmed.isEmpty()) return false
        if ('\\' in trimmed) return true
        if (TEX_FUNCTION_CALL_REGEX.matches(trimmed)) return true
        var hasMathOp = false
        var hasCjk = false
        for (ch in trimmed) {
            when {
                ch == '^' || ch == '_' || ch == '=' || ch == '+' || ch == '-' ||
                    ch == '*' || ch == '/' || ch == '<' || ch == '>' || ch == '{' ||
                    ch == '}' || ch == '|' -> hasMathOp = true
                isCjkChar(ch) -> hasCjk = true
            }
        }
        return hasMathOp && !hasCjk
    }

    private fun matchFenceHeader(line: String): FenceHeader? {
        val len = line.length
        var i = 0
        while (i < len && i < 3 && line[i].isWhitespace()) i++
        if (i >= len) return null
        val fenceChar = line[i]
        if (fenceChar != '`' && fenceChar != '~') return null
        val fenceStart = i
        while (i < len && line[i] == fenceChar) i++
        val fenceLen = i - fenceStart
        if (fenceLen < 3) return null
        while (i < len && line[i].isWhitespace()) i++
        val langStart = i
        while (i < len && !line[i].isWhitespace()) {
            if (fenceChar == '`' && line[i] == '`') return null
            i++
        }
        val langEnd = i
        if (fenceChar == '`') {
            while (i < len) {
                if (line[i] == '`') return null
                i++
            }
        }
        val lang = if (langEnd > langStart) line.substring(langStart, langEnd) else ""
        return FenceHeader(fenceChar, fenceLen, fenceStart, langStart, langEnd, lang)
    }

    private fun isClosingFence(line: String, fence: FenceHeader): Boolean {
        val len = line.length
        var i = 0
        while (i < len && i < 3 && line[i].isWhitespace()) i++
        if (i >= len || line[i] != fence.char) return false
        val start = i
        while (i < len && line[i] == fence.char) i++
        if (i - start < fence.length) return false
        while (i < len) {
            if (!line[i].isWhitespace()) return false
            i++
        }
        return true
    }

    private fun isMeaningfulQuoteStart(lineText: String, firstNonWs: Int): Boolean {
        if (firstNonWs + 1 >= lineText.length) return false
        if (!lineText[firstNonWs + 1].isWhitespace()) return false
        val body = lineText.substring(firstNonWs + 1).trim()
        if (body.isEmpty()) return false
        if (body.endsWith('<') && body.length <= 6) return false
        if (body.startsWith('>') || body.startsWith('#') || body.startsWith("[!")) return true
        return body.any { it.isLetterOrDigit() }
    }

    private fun resolveAlertKind(raw: String): MarkdownAlertKind = when (raw.uppercase()) {
        "TIP" -> MarkdownAlertKind.TIP
        "IMPORTANT" -> MarkdownAlertKind.IMPORTANT
        "WARNING" -> MarkdownAlertKind.WARNING
        "CAUTION" -> MarkdownAlertKind.CAUTION
        else -> MarkdownAlertKind.NOTE
    }

    private fun assemblePlan(
        source: String,
        collector: PlanCollector,
    ): ComposerMarkdownTransformPlan {
        val origLen = source.length

        // 1. Sort & strictly sanitize edits (non-overlapping, in bounds, coalesce adjacent pure deletions)
        val sortedEdits = collector.edits.sortedWith(
            compareBy<PlannedEdit>({ it.originalStart }, { it.originalEnd }),
        )
        val cleanEdits = ArrayList<PlannedEdit>(sortedEdits.size)
        var lastEnd = 0
        for (edit in sortedEdits) {
            val s = edit.originalStart.coerceIn(0, origLen)
            val e = edit.originalEnd.coerceIn(s, origLen)
            if (s < lastEnd) continue
            if (s == e && edit.replacement.isEmpty()) continue
            val prev = cleanEdits.lastOrNull()
            if (prev != null &&
                prev.originalEnd == s &&
                prev.replacement.isEmpty() &&
                edit.replacement.isEmpty()
            ) {
                cleanEdits[cleanEdits.lastIndex] = prev.copy(originalEnd = e)
            } else {
                cleanEdits.add(PlannedEdit(s, e, edit.replacement, edit.replacementStyle))
            }
            lastEnd = e
        }

        // 2. Build transformed string & piecewise offset arrays in one pass
        val k = cleanEdits.size
        val origStarts = IntArray(k)
        val origEnds = IntArray(k)
        val transStarts = IntArray(k)
        val transEnds = IntArray(k)

        val sb = StringBuilder(origLen)
        val finalSpans = ArrayList<ComposerMarkdownStyleSpan>(collector.rawSpans.size + k)
        var cursor = 0
        for (idx in 0 until k) {
            val op = cleanEdits[idx]
            if (op.originalStart > cursor) {
                sb.append(source, cursor, op.originalStart)
            }
            val tStart = sb.length
            if (op.replacement.isNotEmpty()) {
                sb.append(op.replacement)
            }
            val tEnd = sb.length
            origStarts[idx] = op.originalStart
            origEnds[idx] = op.originalEnd
            transStarts[idx] = tStart
            transEnds[idx] = tEnd
            if (op.replacementStyle != null && tEnd > tStart) {
                finalSpans.add(ComposerMarkdownStyleSpan(tStart, tEnd, op.replacementStyle))
            }
            cursor = op.originalEnd
        }
        if (cursor < origLen) {
            sb.append(source, cursor, origLen)
        }

        val transformedText = sb.toString()
        val transLen = transformedText.length
        val mapping: OffsetMapping = if (k == 0) {
            ClampingIdentityOffsetMapping(origLen)
        } else {
            PiecewiseOffsetMapping(
                originalLength = origLen,
                transformedLength = transLen,
                origStarts = origStarts,
                origEnds = origEnds,
                transStarts = transStarts,
                transEnds = transEnds,
            )
        }

        // 3. Map all raw original-coordinate style spans into transformed coordinates
        for (raw in collector.rawSpans) {
            val s = mapping.originalToTransformed(raw.originalStart.coerceIn(0, origLen))
            val e = mapping.originalToTransformed(raw.originalEnd.coerceIn(0, origLen))
            if (e > s && s >= 0 && e <= transLen) {
                finalSpans.add(ComposerMarkdownStyleSpan(s, e, raw.spanStyle))
            }
        }

        // 4. Map raw paragraph styles strictly onto distinct, non-overlapping transformed lines
        //    so Compose MultiParagraph never receives overlapping or empty ParagraphStyle ranges.
        val finalParagraphs = buildNormalizedParagraphSpans(transformedText, collector.rawParagraphs, mapping, origLen)

        // 5. Map block decorations into transformed coordinates
        val finalBlocks = ArrayList<ComposerMarkdownBlockDecoration>(collector.rawBlockDecorations.size)
        for (raw in collector.rawBlockDecorations) {
            when (raw) {
                is RawBlockDecoration.Alert -> {
                    val s = mapping.originalToTransformed(raw.startOrig.coerceIn(0, origLen))
                    val e = mapping.originalToTransformed(raw.endOrig.coerceIn(0, origLen)).coerceAtLeast(s)
                    val h = mapping.originalToTransformed(raw.headerOrig.coerceIn(0, origLen))
                    if (transLen > 0) {
                        finalBlocks.add(ComposerMarkdownBlockDecoration.Alert(raw.kind, s, e, h))
                    }
                }
                is RawBlockDecoration.BlockQuote -> {
                    val s = mapping.originalToTransformed(raw.startOrig.coerceIn(0, origLen))
                    val e = mapping.originalToTransformed(raw.endOrig.coerceIn(0, origLen)).coerceAtLeast(s)
                    if (transLen > 0) {
                        finalBlocks.add(ComposerMarkdownBlockDecoration.BlockQuote(raw.depth, s, e))
                    }
                }
                is RawBlockDecoration.Details -> {
                    val s = mapping.originalToTransformed(raw.startOrig.coerceIn(0, origLen))
                    val e = mapping.originalToTransformed(raw.endOrig.coerceIn(0, origLen)).coerceAtLeast(s)
                    val sumEnd = mapping.originalToTransformed(raw.summaryEndOrig.coerceIn(0, origLen)).coerceIn(s, e)
                    if (e > s) {
                        finalBlocks.add(ComposerMarkdownBlockDecoration.Details(s, e, sumEnd))
                    }
                }
                is RawBlockDecoration.CodeBlock -> {
                    val s = mapping.originalToTransformed(raw.startOrig.coerceIn(0, origLen))
                    val e = mapping.originalToTransformed(raw.endOrig.coerceIn(0, origLen)).coerceAtLeast(s)
                    val hEnd = mapping.originalToTransformed(raw.headerEndOrig.coerceIn(0, origLen)).coerceIn(s, e)
                    if (transLen > 0) {
                        finalBlocks.add(
                            ComposerMarkdownBlockDecoration.CodeBlock(
                                language = raw.language,
                                isMermaid = raw.isMermaid,
                                startOffset = s,
                                endOffset = e,
                                headerEndOffset = hEnd,
                                hasHeader = raw.hasHeader,
                            ),
                        )
                    }
                }
                is RawBlockDecoration.DisplayMath -> {
                    val s = mapping.originalToTransformed(raw.startOrig.coerceIn(0, origLen))
                    val e = mapping.originalToTransformed(raw.endOrig.coerceIn(0, origLen)).coerceAtLeast(s)
                    if (e > s) {
                        finalBlocks.add(ComposerMarkdownBlockDecoration.DisplayMath(s, e))
                    }
                }
                is RawBlockDecoration.HeadingUnderline -> {
                    val lo = mapping.originalToTransformed(raw.lineOrig.coerceIn(0, origLen)).coerceIn(0, transLen)
                    if (transLen > 0) {
                        finalBlocks.add(ComposerMarkdownBlockDecoration.HeadingUnderline(lo))
                    }
                }
                is RawBlockDecoration.HorizontalRule -> {
                    val lo = mapping.originalToTransformed(raw.lineOrig.coerceIn(0, origLen)).coerceIn(0, transLen)
                    if (transLen > 0) {
                        finalBlocks.add(ComposerMarkdownBlockDecoration.HorizontalRule(lo))
                    }
                }
                is RawBlockDecoration.TaskCheckbox -> {
                    val lo = mapping.originalToTransformed(raw.lineOrig.coerceIn(0, origLen)).coerceIn(0, transLen)
                    if (transLen > 0) {
                        finalBlocks.add(ComposerMarkdownBlockDecoration.TaskCheckbox(raw.checked, lo, raw.indentLevel))
                    }
                }
                is RawBlockDecoration.Table -> {
                    val s = mapping.originalToTransformed(raw.startOrig.coerceIn(0, origLen))
                    val e = mapping.originalToTransformed(raw.endOrig.coerceIn(0, origLen)).coerceAtLeast(s)
                    val hEnd = mapping.originalToTransformed(raw.headerEndOrig.coerceIn(0, origLen)).coerceIn(s, e)
                    if (e > s) {
                        finalBlocks.add(ComposerMarkdownBlockDecoration.Table(s, e, hEnd))
                    }
                }
            }
        }

        // 6. Map inline decorations into transformed coordinates
        val finalInlines = ArrayList<ComposerMarkdownInlineDecoration>(collector.rawInlineDecorations.size)
        for (raw in collector.rawInlineDecorations) {
            val s = mapping.originalToTransformed(raw.startOrig.coerceIn(0, origLen))
            val e = mapping.originalToTransformed(raw.endOrig.coerceIn(0, origLen))
            if (e > s && s >= 0 && e <= transLen) {
                val dec = when (raw.kind) {
                    RawInlineDecorationKind.INLINE_CODE -> ComposerMarkdownInlineDecoration.InlineCode(s, e)
                    RawInlineDecorationKind.KEYBOARD_KEY -> ComposerMarkdownInlineDecoration.KeyboardKey(s, e)
                    RawInlineDecorationKind.HIGHLIGHT -> ComposerMarkdownInlineDecoration.Highlight(s, e)
                    RawInlineDecorationKind.SPOILER -> ComposerMarkdownInlineDecoration.Spoiler(s, e)
                }
                finalInlines.add(dec)
            }
        }

        val publicEdits = cleanEdits.map {
            ComposerMarkdownEditOp(it.originalStart, it.originalEnd, it.replacement)
        }

        return ComposerMarkdownTransformPlan(
            originalText = source,
            transformedText = transformedText,
            edits = publicEdits,
            spanStyles = finalSpans,
            offsetMapping = mapping,
            structure = ComposerMarkdownFormatStructure(
                pairedFormats = collector.pairedFormats.toList(),
                blockPrefixes = collector.blockPrefixes.toList(),
                escapedChars = collector.escapedChars.toList(),
            ),
            paragraphStyles = finalParagraphs,
            blockDecorations = finalBlocks,
            inlineDecorations = finalInlines,
        )
    }

    private fun buildNormalizedParagraphSpans(
        transformedText: String,
        rawParagraphs: List<RawParagraphSpan>,
        mapping: OffsetMapping,
        origLen: Int,
    ): List<ComposerMarkdownParagraphSpan> {
        if (transformedText.isEmpty() || rawParagraphs.isEmpty()) return emptyList()
        val transLines = splitLineSlices(transformedText)
        if (transLines.isEmpty()) return emptyList()

        val perLineStyle = arrayOfNulls<ParagraphStyle>(transLines.size)
        for (raw in rawParagraphs) {
            val tStart = mapping.originalToTransformed(raw.originalStart.coerceIn(0, origLen))
            val tEnd = mapping.originalToTransformed(raw.originalEnd.coerceIn(0, origLen))
            if (tEnd <= tStart) continue
            for (lineIdx in transLines.indices) {
                val ls = transLines[lineIdx].start
                val le = transLines[lineIdx].end
                if (le <= ls) continue
                if (le <= tStart) continue
                if (ls >= tEnd) break
                if (perLineStyle[lineIdx] == null) {
                    perLineStyle[lineIdx] = raw.paragraphStyle
                }
            }
        }

        val result = ArrayList<ComposerMarkdownParagraphSpan>()
        for (lineIdx in transLines.indices) {
            val style = perLineStyle[lineIdx] ?: continue
            val ls = transLines[lineIdx].start
            val le = transLines[lineIdx].end
            if (le > ls) {
                result.add(ComposerMarkdownParagraphSpan(ls, le, style))
            }
        }
        return result
    }

    private class PiecewiseOffsetMapping(
        private val originalLength: Int,
        private val transformedLength: Int,
        private val origStarts: IntArray,
        private val origEnds: IntArray,
        private val transStarts: IntArray,
        private val transEnds: IntArray,
    ) : OffsetMapping {

        private val count = origStarts.size

        override fun originalToTransformed(offset: Int): Int {
            val o = offset.coerceIn(0, originalLength)
            if (count == 0) return o

            var lo = 0
            var hi = count - 1
            var idx = -1
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                if (origStarts[mid] <= o) {
                    idx = mid
                    lo = mid + 1
                } else {
                    hi = mid - 1
                }
            }
            if (idx < 0) return o.coerceIn(0, transformedLength)

            val oStart = origStarts[idx]
            val oEnd = origEnds[idx]
            val tStart = transStarts[idx]
            val tEnd = transEnds[idx]
            val result = if (o < oEnd) {
                val rLen = tEnd - tStart
                if (rLen == 0) tStart else tStart + (o - oStart).coerceAtMost(rLen)
            } else {
                tEnd + (o - oEnd)
            }
            return result.coerceIn(0, transformedLength)
        }

        override fun transformedToOriginal(offset: Int): Int {
            val t = offset.coerceIn(0, transformedLength)
            if (count == 0) return t

            var lo = 0
            var hi = count - 1
            var idx = -1
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                if (transStarts[mid] <= t) {
                    idx = mid
                    lo = mid + 1
                } else {
                    hi = mid - 1
                }
            }
            if (idx < 0) return t.coerceIn(0, originalLength)

            val oStart = origStarts[idx]
            val oEnd = origEnds[idx]
            val tStart = transStarts[idx]
            val tEnd = transEnds[idx]
            val result = if (t < tEnd) {
                val oLen = oEnd - oStart
                if (oLen == 0) oStart else oStart + (t - tStart).coerceAtMost(oLen)
            } else {
                oEnd + (t - tEnd)
            }
            return result.coerceIn(0, originalLength)
        }
    }

    private fun firstNonWhitespaceIndex(line: String): Int {
        for (i in 0 until line.length) {
            if (!line[i].isWhitespace()) return i
        }
        return -1
    }

    private fun indentationWidth(indentation: String): Int {
        var width = 0
        for (ch in indentation) {
            width += if (ch == '\t') 4 else 1
        }
        return width
    }

    private fun isAllChar(text: String, start: Int, end: Int, ch: Char): Boolean {
        for (i in start until end) {
            if (text[i] != ch) return false
        }
        return true
    }

    private fun isAsciiAlphaNum(ch: Char): Boolean =
        ch in '0'..'9' || ch in 'a'..'z' || ch in 'A'..'Z'

    private fun isCjkChar(ch: Char): Boolean {
        val code = ch.code
        return code in 0x4E00..0x9FFF ||
            code in 0x3400..0x4DBF ||
            code in 0x3040..0x30FF ||
            code in 0xAC00..0xD7AF ||
            code in 0xF900..0xFAFF
    }

    private fun isNonCjkWordChar(ch: Char): Boolean =
        ch.isLetterOrDigit() && !isCjkChar(ch)

    private fun isAsciiPunctuation(ch: Char): Boolean =
        ch in '!'..'/' || ch in ':'..'@' || ch in '['..'`' || ch in '{'..'~'

    private fun isAsciiMathLike(text: String): Boolean {
        if (text.isEmpty()) return false
        for (ch in text) {
            if (!isAsciiAlphaNum(ch) && ch != '.' && ch != '+' && ch != '-' && ch != '*' && ch != '/' && ch != '=' && ch != '(' && ch != ')' && ch != ' ') {
                return false
            }
        }
        return true
    }
}
