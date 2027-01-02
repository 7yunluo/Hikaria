// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import androidx.compose.runtime.Immutable

@Immutable
enum class ComposerFormatAction(val label: String) {
    BOLD("粗体"),
    ITALIC("斜体"),
    UNDERLINE("下划线"),
    STRIKETHROUGH("删除线"),
    QUOTE("引用"),
    MONOSPACE("等宽"),
    SPOILER("遮罩"),
    HIGHLIGHT("高亮"),
    MATH("公式"),
    LINK("创建链接"),
    CLEAR_FORMATTING("清除格式"),
}

@Immutable
data class ComposerFormatResult(
    val text: String,
    val selectionStart: Int,
    val selectionEnd: Int,
)

object ComposerMarkdownFormatter {

    private val INLINE_WRAP_PAIRS: List<Pair<String, String>> = listOf(
        "***" to "***",
        "**" to "**",
        "__" to "__",
        "~~" to "~~",
        "++" to "++",
        "||" to "||",
        "==" to "==",
        "$$" to "$$",
        "<u>" to "</u>",
        "<ins>" to "</ins>",
        "<mark>" to "</mark>",
        "<del>" to "</del>",
        "<s>" to "</s>",
        "<b>" to "</b>",
        "<strong>" to "</strong>",
        "<i>" to "</i>",
        "<em>" to "</em>",
        "<code>" to "</code>",
        "`" to "`",
        "*" to "*",
        "_" to "_",
        "$" to "$",
    )

    private val STRIP_PATTERNS: List<Pair<Regex, String>> = listOf(
        Regex("""```[^\n]*\n([\s\S]*?)\n```""") to "$1",
        Regex("""~~~[^\n]*\n([\s\S]*?)\n~~~""") to "$1",
        Regex("""\$\$\s*\n([\s\S]*?)\n\s*\$\$""") to "$1",
        Regex("""\$\$([^$\n]+)\$\$""") to "$1",
        Regex("""\$([^$\n]+)\$""") to "$1",
        Regex("""\[([^\]]+)]\([^)]+\)""") to "$1",
        Regex("""<(u|ins|mark|del|s|b|strong|i|em|code|kbd|sub|sup)\s*>([\s\S]*?)</\1\s*>""", RegexOption.IGNORE_CASE) to "$2",
        Regex("""\*\*\*(?!\s)((?:(?!\n\n)[^*])*?(?<!\s))\*\*\*""") to "$1",
        Regex("""\*\*(?!\s)((?:(?!\n\n)[^*])*?(?<!\s))\*\*""") to "$1",
        Regex("""__(?!\s)((?:(?!\n\n)[^_])*?(?<!\s))__""") to "$1",
        Regex("""~~(?!\s)((?:(?!\n\n)[^~])*?(?<!\s))~~""") to "$1",
        Regex("""\+\+(?!\s)((?:(?!\n\n)[^+])*?(?<!\s))\+\+""") to "$1",
        Regex("""\|\|(?!\s)((?:(?!\n\n)[^|])*?(?<!\s))\|\|""") to "$1",
        Regex("""==(?!\s)((?:(?!\n\n)[^=])*?(?<!\s))==""") to "$1",
        Regex("""`((?:(?!\n\n)[^`])+)`""") to "$1",
        Regex("""\*(?!\s)((?:(?!\n\n)[^*])*?(?<!\s))\*""") to "$1",
        Regex("""(?<![A-Za-z0-9_])_(?!\s)((?:(?!\n\n)[^_])*?(?<!\s))_(?![A-Za-z0-9_])""") to "$1",
    )

    private val URI_SCHEME_PREFIX_REGEX = Regex("""^[A-Za-z][A-Za-z0-9+.-]*:""")
    private val HEADING_PREFIX_REGEX = Regex("""^(\s{0,3}#{1,6}\s+)""")
    private val QUOTE_PREFIX_REGEX = Regex("""^(\s*(?:>\s*)+)""")
    private val TASK_LIST_PREFIX_REGEX = Regex("""^(\s*[-+*]\s+\[[ xX]]\s+)""")
    private val LIST_PREFIX_REGEX = Regex("""^(\s*(?:[-+*]|\d+\.)\s+)""")
    private val HORIZONTAL_RULE_REGEX = Regex("""^\s{0,3}(?:(?:\*\s*){3,}|(?:-\s*){3,}|(?:_\s*){3,})$""")
    private val CODE_FENCE_LINE_REGEX = Regex("""^\s{0,3}(`{3,}|~{3,})""")
    private val ALERT_HEADER_LINE_REGEX = Regex("""^\s*>\s*\[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION)]\s*$""", RegexOption.IGNORE_CASE)
    private val TABLE_DELIMITER_LINE_REGEX = Regex("""^\s*\|?(?:\s*:?-{1,}:?\s*\|)+\s*(?::?-{1,}:?\s*\|?)?\s*$""")

    fun hasFormatting(
        fullText: String,
        selectionStart: Int,
        selectionEnd: Int,
    ): Boolean {
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, fullText.length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(start, fullText.length)
        if (start == end) return false

        val (baseStart, baseEnd) = expandAroundSurroundingDelimiters(fullText, start, end)
        val expanded = expandMultiSegmentAsymmetricEdges(fullText, baseStart, baseEnd)
        if (expanded.first < start || expanded.second > end) return true

        val selected = fullText.substring(start, end)
        if (hasAnyQuoteLine(selected) || hasAnyHeadingLine(selected)) return true
        return clearFormattingFromSlice(selected) != selected
    }

    fun applyAction(
        fullText: String,
        selectionStart: Int,
        selectionEnd: Int,
        action: ComposerFormatAction,
        linkUrl: String? = null,
    ): ComposerFormatResult {
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, fullText.length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(start, fullText.length)
        if (start == end) {
            return ComposerFormatResult(fullText, start, end)
        }

        return when (action) {
            ComposerFormatAction.BOLD -> toggleInlineFormat(fullText, start, end, "**", "**", isSingleStarItalic = false)
            ComposerFormatAction.ITALIC -> toggleInlineFormat(fullText, start, end, "*", "*", isSingleStarItalic = true)
            ComposerFormatAction.UNDERLINE -> toggleInlineFormat(fullText, start, end, "<u>", "</u>", isSingleStarItalic = false)
            ComposerFormatAction.STRIKETHROUGH -> toggleInlineFormat(fullText, start, end, "~~", "~~", isSingleStarItalic = false)
            ComposerFormatAction.SPOILER -> toggleInlineFormat(fullText, start, end, "||", "||", isSingleStarItalic = false)
            ComposerFormatAction.HIGHLIGHT -> toggleInlineFormat(fullText, start, end, "==", "==", isSingleStarItalic = false)
            ComposerFormatAction.MONOSPACE -> toggleMonospace(fullText, start, end)
            ComposerFormatAction.MATH -> toggleMath(fullText, start, end)
            ComposerFormatAction.QUOTE -> toggleQuoteLines(fullText, start, end)
            ComposerFormatAction.LINK -> applyLink(fullText, start, end, linkUrl)
            ComposerFormatAction.CLEAR_FORMATTING -> clearFormatting(fullText, start, end)
        }
    }

    fun normalizeLinkUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        val withScheme = if (URI_SCHEME_PREFIX_REGEX.containsMatchIn(trimmed)) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return MessageMarkdownParser.sanitizeUrl(withScheme, imageOnly = false)
    }

    private data class FormatSegment(
        val contentStart: Int, // relative to slice start
        val contentEnd: Int,   // relative to slice start
        val hasBlockPrefix: Boolean,
    )

    private fun trimSelectionBounds(fullText: String, start: Int, end: Int): Pair<Int, Int> {
        var s = start
        var e = end
        while (s < e && fullText[s].isWhitespace()) s++
        while (e > s && fullText[e - 1].isWhitespace()) e--
        return s to e
    }

    private fun toggleInlineFormat(
        fullText: String,
        start: Int,
        end: Int,
        prefix: String,
        suffix: String,
        isSingleStarItalic: Boolean,
    ): ComposerFormatResult {
        val (rawTrimStart, rawTrimEnd) = trimSelectionBounds(fullText, start, end)
        if (rawTrimStart >= rawTrimEnd) {
            return ComposerFormatResult(fullText, start, end)
        }

        val initialSlice = fullText.substring(rawTrimStart, rawTrimEnd)
        val initialSegments = parseFormattableSegments(initialSlice)
        if (initialSegments.isEmpty()) {
            return ComposerFormatResult(fullText, start, end)
        }

        val isSingleFullSegment = initialSegments.size == 1 &&
            !initialSegments[0].hasBlockPrefix &&
            initialSegments[0].contentStart == 0 &&
            initialSegments[0].contentEnd == initialSlice.length

        if (isSingleFullSegment) {
            return toggleSingleInlineSpan(
                fullText = fullText,
                start = rawTrimStart,
                end = rawTrimEnd,
                prefix = prefix,
                suffix = suffix,
                isSingleStarItalic = isSingleStarItalic,
            )
        }

        // Snap asymmetric delimiter edges on the first/last segment (common when drag-selecting
        // across multi-paragraph or quoted text with hidden live Markdown delimiters).
        val (trimmedStart, trimmedEnd) = expandMultiSegmentAsymmetricEdges(fullText, rawTrimStart, rawTrimEnd)
        val slice = fullText.substring(trimmedStart, trimmedEnd)
        val segments = parseFormattableSegments(slice)
        if (segments.isEmpty()) {
            return ComposerFormatResult(fullText, start, end)
        }

        // Multi-paragraph or block-prefixed selection: format/unwrap each segment cleanly.
        val allWrapped = segments.all { seg ->
            val segText = slice.substring(seg.contentStart, seg.contentEnd)
            isTextWrappedWith(segText, prefix, suffix, isSingleStarItalic)
        }

        val sb = StringBuilder(slice.length + segments.size * (prefix.length + suffix.length))
        var cursor = 0
        var firstContentNewStart = -1
        var firstContentNewEnd = -1

        for ((segIdx, seg) in segments.withIndex()) {
            if (seg.contentStart > cursor) {
                sb.append(slice, cursor, seg.contentStart)
            }
            val segText = slice.substring(seg.contentStart, seg.contentEnd)
            val replaced = if (allWrapped) {
                if (isTextWrappedWith(segText, prefix, suffix, isSingleStarItalic)) {
                    segText.substring(prefix.length, segText.length - suffix.length)
                } else {
                    segText
                }
            } else {
                if (isTextWrappedWith(segText, prefix, suffix, isSingleStarItalic)) {
                    segText
                } else {
                    prefix + segText + suffix
                }
            }
            val segOutStart = sb.length
            sb.append(replaced)
            if (segIdx == 0 && segments.size == 1) {
                if (!allWrapped && !isTextWrappedWith(segText, prefix, suffix, isSingleStarItalic)) {
                    firstContentNewStart = trimmedStart + segOutStart + prefix.length
                    firstContentNewEnd = firstContentNewStart + segText.length
                } else {
                    firstContentNewStart = trimmedStart + segOutStart
                    firstContentNewEnd = trimmedStart + segOutStart + replaced.length
                }
            }
            cursor = seg.contentEnd
        }
        if (cursor < slice.length) {
            sb.append(slice, cursor, slice.length)
        }

        val replacement = sb.toString()
        val next = fullText.substring(0, trimmedStart) + replacement + fullText.substring(trimmedEnd)
        return if (firstContentNewStart >= 0) {
            ComposerFormatResult(next, firstContentNewStart, firstContentNewEnd)
        } else {
            ComposerFormatResult(next, trimmedStart, trimmedStart + replacement.length)
        }
    }

    private fun toggleSingleInlineSpan(
        fullText: String,
        start: Int,
        end: Int,
        prefix: String,
        suffix: String,
        isSingleStarItalic: Boolean,
    ): ComposerFormatResult {
        val selected = fullText.substring(start, end)

        // Case 1: Selection itself includes matching prefix & suffix -> unwrap
        if (isTextWrappedWith(selected, prefix, suffix, isSingleStarItalic)) {
            val inner = selected.substring(prefix.length, selected.length - suffix.length)
            val next = fullText.substring(0, start) + inner + fullText.substring(end)
            return ComposerFormatResult(next, start, start + inner.length)
        }

        // Case 2: Immediately surrounded outside selection by prefix & suffix -> unwrap
        if (isRangeSurroundedWith(fullText, start, end, prefix, suffix, isSingleStarItalic)) {
            val next = fullText.substring(0, start - prefix.length) +
                selected +
                fullText.substring(end + suffix.length)
            val newStart = start - prefix.length
            return ComposerFormatResult(next, newStart, newStart + selected.length)
        }

        // Case 3a: Asymmetric left boundary (e.g. visual selection mapped to "**hello" before "**")
        if (selected.length > prefix.length &&
            startsWithTargetPrefix(selected, prefix, isSingleStarItalic) &&
            !endsWithTargetSuffix(selected, suffix, isSingleStarItalic) &&
            hasMatchingSuffixAt(fullText, end, suffix, isSingleStarItalic, prefixIncludedInSelection = true)
        ) {
            val inner = selected.substring(prefix.length)
            val next = fullText.substring(0, start) + inner + fullText.substring(end + suffix.length)
            return ComposerFormatResult(next, start, start + inner.length)
        }

        // Case 3b: Asymmetric right boundary (e.g. visual selection mapped to "hello**" after "**")
        if (selected.length > suffix.length &&
            !startsWithTargetPrefix(selected, prefix, isSingleStarItalic) &&
            endsWithTargetSuffix(selected, suffix, isSingleStarItalic) &&
            hasMatchingPrefixBefore(fullText, start, prefix, isSingleStarItalic, suffixIncludedInSelection = true)
        ) {
            val inner = selected.substring(0, selected.length - suffix.length)
            val newStart = start - prefix.length
            val next = fullText.substring(0, newStart) + inner + fullText.substring(end)
            return ComposerFormatResult(next, newStart, newStart + inner.length)
        }

        // Normalize asymmetric boundaries of OTHER delimiters before stacking a new format
        // (e.g. fullText = "**hello**", sel = "**hello" + Italic -> snap to inner "hello" -> "***hello***").
        val (normStart, normEnd) = normalizeAsymmetricForeignDelimiters(fullText, start, end)
        val normSelected = fullText.substring(normStart, normEnd)
        val next = fullText.substring(0, normStart) + prefix + normSelected + suffix + fullText.substring(normEnd)
        val newStart = normStart + prefix.length
        return ComposerFormatResult(next, newStart, newStart + normSelected.length)
    }

    private fun countStarsLeft(text: String, exclusiveEnd: Int): Int {
        var count = 0
        var i = exclusiveEnd - 1
        while (i >= 0 && text[i] == '*') {
            count++
            i--
        }
        return count
    }

    private fun countStarsRight(text: String, inclusiveStart: Int): Int {
        var count = 0
        var i = inclusiveStart
        while (i < text.length && text[i] == '*') {
            count++
            i++
        }
        return count
    }

    private fun isTextWrappedWith(
        text: String,
        prefix: String,
        suffix: String,
        isSingleStarItalic: Boolean,
    ): Boolean {
        if (text.length <= prefix.length + suffix.length) return false
        if (!text.startsWith(prefix) || !text.endsWith(suffix)) return false
        if (isSingleStarItalic) {
            val leadStars = countStarsRight(text, 0)
            val trailStars = countStarsLeft(text, text.length)
            return leadStars % 2 == 1 && trailStars % 2 == 1
        }
        return true
    }

    private fun isRangeSurroundedWith(
        fullText: String,
        start: Int,
        end: Int,
        prefix: String,
        suffix: String,
        isSingleStarItalic: Boolean,
    ): Boolean {
        if (start < prefix.length || end + suffix.length > fullText.length) return false
        if (!fullText.regionMatches(start - prefix.length, prefix, 0, prefix.length)) return false
        if (!fullText.regionMatches(end, suffix, 0, suffix.length)) return false
        if (isSingleStarItalic) {
            val leftStars = countStarsLeft(fullText, start)
            val rightStars = countStarsRight(fullText, end)
            return leftStars % 2 == 1 && rightStars % 2 == 1
        }
        return true
    }

    private fun startsWithTargetPrefix(
        selected: String,
        prefix: String,
        isSingleStarItalic: Boolean,
    ): Boolean {
        if (!selected.startsWith(prefix)) return false
        if (!isSingleStarItalic) return true
        return countStarsRight(selected, 0) % 2 == 1
    }

    private fun endsWithTargetSuffix(
        selected: String,
        suffix: String,
        isSingleStarItalic: Boolean,
    ): Boolean {
        if (!selected.endsWith(suffix)) return false
        if (!isSingleStarItalic) return true
        return countStarsLeft(selected, selected.length) % 2 == 1
    }

    private fun hasMatchingSuffixAt(
        fullText: String,
        end: Int,
        suffix: String,
        isSingleStarItalic: Boolean,
        prefixIncludedInSelection: Boolean,
    ): Boolean {
        if (end + suffix.length > fullText.length) return false
        if (!fullText.regionMatches(end, suffix, 0, suffix.length)) return false
        if (!isSingleStarItalic || !prefixIncludedInSelection) return true
        return countStarsRight(fullText, end) % 2 == 1
    }

    private fun hasMatchingPrefixBefore(
        fullText: String,
        start: Int,
        prefix: String,
        isSingleStarItalic: Boolean,
        suffixIncludedInSelection: Boolean,
    ): Boolean {
        if (start < prefix.length) return false
        if (!fullText.regionMatches(start - prefix.length, prefix, 0, prefix.length)) return false
        if (!isSingleStarItalic || !suffixIncludedInSelection) return true
        return countStarsLeft(fullText, start) % 2 == 1
    }

    private fun normalizeAsymmetricForeignDelimiters(
        fullText: String,
        start: Int,
        end: Int,
    ): Pair<Int, Int> {
        var s = start
        var e = end
        var changed = true
        while (changed) {
            changed = false
            for ((prefix, suffix) in INLINE_WRAP_PAIRS) {
                val len = e - s
                if (len > prefix.length &&
                    fullText.regionMatches(s, prefix, 0, prefix.length) &&
                    !fullText.regionMatches(e - suffix.length, suffix, 0, suffix.length) &&
                    e + suffix.length <= fullText.length &&
                    fullText.regionMatches(e, suffix, 0, suffix.length)
                ) {
                    s += prefix.length
                    changed = true
                    break
                }
                if (len > suffix.length &&
                    !fullText.regionMatches(s, prefix, 0, prefix.length) &&
                    fullText.regionMatches(e - suffix.length, suffix, 0, suffix.length) &&
                    s >= prefix.length &&
                    fullText.regionMatches(s - prefix.length, prefix, 0, prefix.length)
                ) {
                    e -= suffix.length
                    changed = true
                    break
                }
            }
        }
        return s to e
    }

    private fun expandMultiSegmentAsymmetricEdges(
        fullText: String,
        start: Int,
        end: Int,
    ): Pair<Int, Int> {
        var s = start
        var e = end
        var changed = true
        while (changed) {
            changed = false
            val slice = fullText.substring(s, e)
            val segs = parseFormattableSegments(slice)
            if (segs.isEmpty()) break

            val firstSeg = segs.first()
            if (firstSeg.contentStart == 0) {
                val firstText = slice.substring(firstSeg.contentStart, firstSeg.contentEnd)
                val leadStars = countStarsRight(firstText, 0)
                val trailStars = countStarsLeft(firstText, firstText.length)
                if (trailStars > leadStars && leadStars + trailStars < firstText.length) {
                    val missing = trailStars - leadStars
                    val avail = countStarsLeft(fullText, s)
                    val take = minOf(missing, avail)
                    if (take > 0) {
                        s -= take
                        changed = true
                        continue
                    }
                }
                for ((prefix, suffix) in INLINE_WRAP_PAIRS) {
                    if (prefix[0] == '*') continue
                    if (firstText.length > suffix.length &&
                        !firstText.startsWith(prefix) &&
                        firstText.endsWith(suffix) &&
                        s >= prefix.length &&
                        fullText.regionMatches(s - prefix.length, prefix, 0, prefix.length)
                    ) {
                        s -= prefix.length
                        changed = true
                        break
                    }
                }
                if (changed) continue
            }

            val lastSeg = segs.last()
            if (lastSeg.contentEnd == slice.length) {
                val lastText = slice.substring(lastSeg.contentStart, lastSeg.contentEnd)
                val leadStars = countStarsRight(lastText, 0)
                val trailStars = countStarsLeft(lastText, lastText.length)
                if (leadStars > trailStars && leadStars + trailStars < lastText.length) {
                    val missing = leadStars - trailStars
                    val avail = countStarsRight(fullText, e)
                    val take = minOf(missing, avail)
                    if (take > 0) {
                        e += take
                        changed = true
                        continue
                    }
                }
                for ((prefix, suffix) in INLINE_WRAP_PAIRS) {
                    if (prefix[0] == '*') continue
                    if (lastText.length > prefix.length &&
                        lastText.startsWith(prefix) &&
                        !lastText.endsWith(suffix) &&
                        e + suffix.length <= fullText.length &&
                        fullText.regionMatches(e, suffix, 0, suffix.length)
                    ) {
                        e += suffix.length
                        changed = true
                        break
                    }
                }
            }
        }
        return s to e
    }

    private fun parseFormattableSegments(slice: String): List<FormatSegment> {
        val segments = mutableListOf<FormatSegment>()
        val lineRanges = splitLineRanges(slice)
        var inCodeFence: Char? = null
        var codeFenceLen = 0
        var inDisplayMath = false
        var plainParaStart = -1
        var plainParaEnd = -1

        fun flushPlainParagraph() {
            if (plainParaStart >= 0 && plainParaEnd > plainParaStart) {
                var s = plainParaStart
                var e = plainParaEnd
                while (s < e && slice[s].isWhitespace()) s++
                while (e > s && slice[e - 1].isWhitespace()) e--
                if (e > s) {
                    segments.add(FormatSegment(contentStart = s, contentEnd = e, hasBlockPrefix = false))
                }
            }
            plainParaStart = -1
            plainParaEnd = -1
        }

        for ((lineStart, lineEnd) in lineRanges) {
            val line = slice.substring(lineStart, lineEnd)
            val trimmed = line.trim()

            // Track fenced code blocks so we never corrupt code inside them
            if (inCodeFence != null) {
                val closeChar = inCodeFence
                var count = 0
                var k = 0
                while (k < trimmed.length && trimmed[k] == closeChar) {
                    count++
                    k++
                }
                if (count >= codeFenceLen && k == trimmed.length) {
                    inCodeFence = null
                    codeFenceLen = 0
                }
                continue
            }
            val fenceMatch = CODE_FENCE_LINE_REGEX.find(line)
            if (fenceMatch != null) {
                flushPlainParagraph()
                val marker = fenceMatch.groupValues[1]
                inCodeFence = marker[0]
                codeFenceLen = marker.length
                continue
            }

            // Track display math blocks $$ ... $$
            if (inDisplayMath) {
                if (trimmed == "$$") {
                    inDisplayMath = false
                }
                continue
            }
            if (trimmed == "$$") {
                flushPlainParagraph()
                inDisplayMath = true
                continue
            }

            if (trimmed.isEmpty()) {
                flushPlainParagraph()
                continue
            }

            if (HORIZONTAL_RULE_REGEX.matches(line) ||
                ALERT_HEADER_LINE_REGEX.matches(line) ||
                TABLE_DELIMITER_LINE_REGEX.matches(line)
            ) {
                flushPlainParagraph()
                continue
            }

            val prefixMatch = HEADING_PREFIX_REGEX.find(line)
                ?: QUOTE_PREFIX_REGEX.find(line)
                ?: TASK_LIST_PREFIX_REGEX.find(line)
                ?: LIST_PREFIX_REGEX.find(line)
            if (prefixMatch != null) {
                flushPlainParagraph()
                var s = lineStart + prefixMatch.range.last + 1
                var e = lineEnd
                while (s < e && slice[s].isWhitespace()) s++
                while (e > s && slice[e - 1].isWhitespace()) e--
                if (e > s) {
                    segments.add(FormatSegment(contentStart = s, contentEnd = e, hasBlockPrefix = true))
                }
                continue
            }

            if (plainParaStart < 0) {
                plainParaStart = lineStart
            }
            plainParaEnd = lineEnd
        }

        flushPlainParagraph()
        return segments
    }

    private fun splitLineRanges(text: String): List<Pair<Int, Int>> {
        val result = mutableListOf<Pair<Int, Int>>()
        var start = 0
        var i = 0
        while (i < text.length) {
            if (text[i] == '\n') {
                val end = if (i > start && text[i - 1] == '\r') i - 1 else i
                result.add(start to end)
                start = i + 1
            }
            i++
        }
        val finalEnd = if (text.length > start && text[text.length - 1] == '\r') text.length - 1 else text.length
        result.add(start to finalEnd)
        return result
    }

    private fun toggleSymmetricWrap(
        fullText: String,
        start: Int,
        end: Int,
        prefix: String,
        suffix: String,
    ): ComposerFormatResult {
        val selected = fullText.substring(start, end)
        // Case 1: Selection itself includes prefix & suffix -> unwrap
        if (selected.length > prefix.length + suffix.length &&
            selected.startsWith(prefix) &&
            selected.endsWith(suffix)
        ) {
            val inner = selected.substring(prefix.length, selected.length - suffix.length)
            val next = fullText.substring(0, start) + inner + fullText.substring(end)
            return ComposerFormatResult(next, start, start + inner.length)
        }
        // Case 2: Immediately surrounded by prefix & suffix outside selection -> unwrap
        if (start >= prefix.length &&
            end + suffix.length <= fullText.length &&
            fullText.regionMatches(start - prefix.length, prefix, 0, prefix.length) &&
            fullText.regionMatches(end, suffix, 0, suffix.length)
        ) {
            val next = fullText.substring(0, start - prefix.length) +
                selected +
                fullText.substring(end + suffix.length)
            val newStart = start - prefix.length
            return ComposerFormatResult(next, newStart, newStart + selected.length)
        }
        // Case 3: Wrap and keep inner text selected so user can stack or toggle off cleanly
        val next = fullText.substring(0, start) + prefix + selected + suffix + fullText.substring(end)
        val newStart = start + prefix.length
        return ComposerFormatResult(next, newStart, newStart + selected.length)
    }

    private fun toggleMonospace(
        fullText: String,
        start: Int,
        end: Int,
    ): ComposerFormatResult {
        val (s, e) = trimSelectionBounds(fullText, start, end)
        if (s >= e) return ComposerFormatResult(fullText, start, end)
        val selected = fullText.substring(s, e)
        // Handle language-tagged fenced block unwrap (```lang\n...\n```)
        val fencedMatch = Regex("""^```[^\n]*\n([\s\S]*)\n```$""").matchEntire(selected)
        if (fencedMatch != null) {
            val inner = fencedMatch.groupValues[1]
            val next = fullText.substring(0, s) + inner + fullText.substring(e)
            return ComposerFormatResult(next, s, s + inner.length)
        }
        return if ('\n' in selected) {
            toggleSymmetricWrap(fullText, s, e, "```\n", "\n```")
        } else {
            toggleSingleInlineSpan(fullText, s, e, "`", "`", isSingleStarItalic = false)
        }
    }

    private fun toggleMath(
        fullText: String,
        start: Int,
        end: Int,
    ): ComposerFormatResult {
        val (s, e) = trimSelectionBounds(fullText, start, end)
        if (s >= e) return ComposerFormatResult(fullText, start, end)
        val selected = fullText.substring(s, e)
        return if ('\n' in selected) {
            toggleSymmetricWrap(fullText, s, e, "$$\n", "\n$$")
        } else {
            toggleSingleInlineSpan(fullText, s, e, "$", "$", isSingleStarItalic = false)
        }
    }

    private fun toggleQuoteLines(
        fullText: String,
        start: Int,
        end: Int,
    ): ComposerFormatResult {
        // Expand to full line boundaries so quote prefix applies cleanly per line
        val lineStart = fullText.lastIndexOf('\n', (start - 1).coerceAtLeast(0)).let {
            if (start == 0 || it < 0) 0 else it + 1
        }
        val effectiveEnd = if (end > start && fullText[end - 1] == '\n') end - 1 else end
        val lineEnd = fullText.indexOf('\n', effectiveEnd).let { if (it < 0) fullText.length else it }
        val block = fullText.substring(lineStart, lineEnd)
        val lines = block.split('\n')
        val allQuoted = isQuoteBlock(block)
        val transformed = if (allQuoted) {
            lines.joinToString("\n") { line ->
                val trimmedStart = line.trimStart()
                when {
                    trimmedStart.startsWith("> ") -> trimmedStart.substring(2)
                    trimmedStart.startsWith(">") -> trimmedStart.substring(1)
                    else -> line
                }
            }
        } else {
            lines.joinToString("\n") { line ->
                if (line.isBlank()) ">" else "> $line"
            }
        }
        val next = fullText.substring(0, lineStart) + transformed + fullText.substring(lineEnd)
        return ComposerFormatResult(next, lineStart, lineStart + transformed.length)
    }

    private fun applyLink(
        fullText: String,
        start: Int,
        end: Int,
        rawUrl: String?,
    ): ComposerFormatResult {
        val safeUrl = rawUrl?.let(::normalizeLinkUrl) ?: return ComposerFormatResult(fullText, start, end)
        val (s, e) = trimSelectionBounds(fullText, start, end)
        if (s >= e) return ComposerFormatResult(fullText, start, end)
        val selected = fullText.substring(s, e)
        val replacement = "[$selected]($safeUrl)"
        val next = fullText.substring(0, s) + replacement + fullText.substring(e)
        return ComposerFormatResult(next, s, s + replacement.length)
    }

    private fun clearFormatting(
        fullText: String,
        start: Int,
        end: Int,
    ): ComposerFormatResult {
        val (baseStart, baseEnd) = expandAroundSurroundingDelimiters(fullText, start, end)
        val (expandedStart, expandedEnd) = expandMultiSegmentAsymmetricEdges(fullText, baseStart, baseEnd)
        val rawSlice = fullText.substring(expandedStart, expandedEnd)
        var cleaned = rawSlice
        // Strip blockquote and heading prefixes line-by-line
        if (hasAnyQuoteLine(cleaned) || hasAnyHeadingLine(cleaned)) {
            cleaned = cleaned.split('\n').joinToString("\n") { line ->
                var cur = line
                while (cur.trimStart().startsWith(">")) {
                    val trimmed = cur.trimStart()
                    cur = if (trimmed.startsWith("> ")) trimmed.substring(2) else trimmed.substring(1)
                }
                val heading = HEADING_PREFIX_REGEX.find(cur)
                if (heading != null) {
                    cur = cur.substring(heading.range.last + 1)
                }
                cur
            }
        }
        cleaned = clearFormattingFromSlice(cleaned)
        val next = fullText.substring(0, expandedStart) + cleaned + fullText.substring(expandedEnd)
        return ComposerFormatResult(next, expandedStart, expandedStart + cleaned.length)
    }

    private fun clearFormattingFromSlice(slice: String): String {
        var current = slice
        repeat(4) {
            var next = current
            for ((regex, replacement) in STRIP_PATTERNS) {
                next = regex.replace(next, replacement)
            }
            if (next == current) return current
            current = next
        }
        return current
    }

    private fun expandAroundSurroundingDelimiters(
        fullText: String,
        start: Int,
        end: Int,
    ): Pair<Int, Int> {
        var s = start
        var e = end
        val multiLinePairs = listOf("```\n" to "\n```", "$$\n" to "\n$$")
        var changed = true
        while (changed) {
            changed = false
            for ((prefix, suffix) in multiLinePairs) {
                if (s >= prefix.length &&
                    e + suffix.length <= fullText.length &&
                    fullText.regionMatches(s - prefix.length, prefix, 0, prefix.length) &&
                    fullText.regionMatches(e, suffix, 0, suffix.length)
                ) {
                    s -= prefix.length
                    e += suffix.length
                    changed = true
                    break
                }
            }
            if (changed) continue
            for ((prefix, suffix) in INLINE_WRAP_PAIRS) {
                // Symmetric outside
                if (s >= prefix.length &&
                    e + suffix.length <= fullText.length &&
                    fullText.regionMatches(s - prefix.length, prefix, 0, prefix.length) &&
                    fullText.regionMatches(e, suffix, 0, suffix.length)
                ) {
                    s -= prefix.length
                    e += suffix.length
                    changed = true
                    break
                }
                // Asymmetric left: selection starts with prefix and immediately followed by suffix
                if (e - s > prefix.length &&
                    fullText.regionMatches(s, prefix, 0, prefix.length) &&
                    !fullText.regionMatches(e - suffix.length, suffix, 0, suffix.length) &&
                    e + suffix.length <= fullText.length &&
                    fullText.regionMatches(e, suffix, 0, suffix.length)
                ) {
                    e += suffix.length
                    changed = true
                    break
                }
                // Asymmetric right: selection preceded by prefix and ends with suffix
                if (e - s > suffix.length &&
                    !fullText.regionMatches(s, prefix, 0, prefix.length) &&
                    fullText.regionMatches(e - suffix.length, suffix, 0, suffix.length) &&
                    s >= prefix.length &&
                    fullText.regionMatches(s - prefix.length, prefix, 0, prefix.length)
                ) {
                    s -= prefix.length
                    changed = true
                    break
                }
            }
        }
        return s to e
    }

    private fun isQuoteBlock(text: String): Boolean {
        val nonBlank = text.split('\n').filter { it.isNotBlank() }
        return nonBlank.isNotEmpty() && nonBlank.all { it.trimStart().startsWith(">") }
    }

    private fun hasAnyQuoteLine(text: String): Boolean =
        text.split('\n').any { line ->
            val trimmed = line.trimStart()
            if (trimmed == ">") return@any true
            if (!trimmed.startsWith("> ")) return@any false
            val body = trimmed.substring(2).trim()
            body.isNotEmpty() && !(body.endsWith('<') && body.length <= 6) && body.any { it.isLetterOrDigit() }
        }

    private fun hasAnyHeadingLine(text: String): Boolean =
        text.split('\n').any { HEADING_PREFIX_REGEX.containsMatchIn(it) }
}
