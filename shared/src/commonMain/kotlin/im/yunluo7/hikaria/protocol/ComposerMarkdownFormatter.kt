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
        Regex("""~~~\s*[^\n]*\n([\s\S]*?)\n~~~""") to "$1",
        Regex("""\$\$\s*\n([\s\S]*?)\n\s*\$\$""") to "$1",
        Regex("""\$\$([^$\n]+)\$\$""") to "$1",
        Regex("""\$([^$\n]+)\$""") to "$1",
        Regex("""\[([^\]]+)]\([^)]+\)""") to "$1",
        Regex("""<(u|ins|mark|del|s|b|strong|i|em|code|kbd|sub|sup)\s*>([\s\S]*?)</\1\s*>""", RegexOption.IGNORE_CASE) to "$2",
        Regex("""\*\*\*([^\n*]+)\*\*\*""") to "$1",
        Regex("""\*\*([^\n*]+)\*\*""") to "$1",
        Regex("""__([^\n_]+)__""") to "$1",
        Regex("""~~([^\n~]+)~~""") to "$1",
        Regex("""\|\|([^\n|]+)\|\|""") to "$1",
        Regex("""==([^\n=]+)==""") to "$1",
        Regex("""`([^`\n]+)`""") to "$1",
        Regex("""\*([^\n*]+)\*""") to "$1",
        Regex("""(?<![A-Za-z0-9_])_([^\n_]+)_(?![A-Za-z0-9_])""") to "$1",
    )

    fun hasFormatting(
        fullText: String,
        selectionStart: Int,
        selectionEnd: Int,
    ): Boolean {
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, fullText.length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(start, fullText.length)
        if (start == end) return false

        val expanded = expandAroundSurroundingDelimiters(fullText, start, end)
        if (expanded.first < start || expanded.second > end) return true

        val selected = fullText.substring(start, end)
        if (isQuoteBlock(selected)) return true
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
            ComposerFormatAction.BOLD -> toggleSymmetricWrap(fullText, start, end, "**", "**")
            ComposerFormatAction.ITALIC -> toggleItalicWrap(fullText, start, end)
            ComposerFormatAction.UNDERLINE -> toggleSymmetricWrap(fullText, start, end, "<u>", "</u>")
            ComposerFormatAction.STRIKETHROUGH -> toggleSymmetricWrap(fullText, start, end, "~~", "~~")
            ComposerFormatAction.SPOILER -> toggleSymmetricWrap(fullText, start, end, "||", "||")
            ComposerFormatAction.HIGHLIGHT -> toggleSymmetricWrap(fullText, start, end, "==", "==")
            ComposerFormatAction.MONOSPACE -> toggleMonospace(fullText, start, end)
            ComposerFormatAction.MATH -> toggleMath(fullText, start, end)
            ComposerFormatAction.QUOTE -> toggleQuoteLines(fullText, start, end)
            ComposerFormatAction.LINK -> applyLink(fullText, start, end, linkUrl)
            ComposerFormatAction.CLEAR_FORMATTING -> clearFormatting(fullText, start, end)
        }
    }

    private val URI_SCHEME_PREFIX_REGEX = Regex("""^[A-Za-z][A-Za-z0-9+.-]*:""")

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

    private fun toggleItalicWrap(
        fullText: String,
        start: Int,
        end: Int,
    ): ComposerFormatResult {
        val selected = fullText.substring(start, end)
        // Avoid misinterpreting `**bold**` as `*italic*`
        val surroundedBySingleStar = start >= 1 &&
            end + 1 <= fullText.length &&
            fullText[start - 1] == '*' &&
            fullText[end] == '*' &&
            !(start >= 2 && end + 2 <= fullText.length && fullText[start - 2] == '*' && fullText[end + 1] == '*' &&
                !(start >= 3 && end + 3 <= fullText.length && fullText[start - 3] == '*' && fullText[end + 2] == '*'))
        if (surroundedBySingleStar) {
            val next = fullText.substring(0, start - 1) + selected + fullText.substring(end + 1)
            return ComposerFormatResult(next, start - 1, start - 1 + selected.length)
        }
        if (selected.length > 2 &&
            selected.startsWith('*') &&
            selected.endsWith('*') &&
            !(selected.startsWith("**") && selected.endsWith("**") && !selected.startsWith("***"))
        ) {
            val inner = selected.substring(1, selected.length - 1)
            val next = fullText.substring(0, start) + inner + fullText.substring(end)
            return ComposerFormatResult(next, start, start + inner.length)
        }
        val next = fullText.substring(0, start) + "*" + selected + "*" + fullText.substring(end)
        return ComposerFormatResult(next, start + 1, start + 1 + selected.length)
    }

    private fun toggleMonospace(
        fullText: String,
        start: Int,
        end: Int,
    ): ComposerFormatResult {
        val selected = fullText.substring(start, end)
        return if ('\n' in selected) {
            toggleSymmetricWrap(fullText, start, end, "```\n", "\n```")
        } else {
            toggleSymmetricWrap(fullText, start, end, "`", "`")
        }
    }

    private fun toggleMath(
        fullText: String,
        start: Int,
        end: Int,
    ): ComposerFormatResult {
        val selected = fullText.substring(start, end)
        return if ('\n' in selected) {
            toggleSymmetricWrap(fullText, start, end, "$$\n", "\n$$")
        } else {
            toggleSymmetricWrap(fullText, start, end, "$", "$")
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
        val lineEnd = fullText.indexOf('\n', end).let { if (it < 0) fullText.length else it }
        val block = fullText.substring(lineStart, lineEnd)
        val lines = block.split('\n')
        val allQuoted = isQuoteBlock(block)
        val transformed = if (allQuoted) {
            lines.joinToString("\n") { line ->
                val trimmedStart = line.trimStart()
                if (trimmedStart.startsWith("> ")) {
                    trimmedStart.substring(2)
                } else if (trimmedStart.startsWith(">")) {
                    trimmedStart.substring(1)
                } else {
                    line
                }
            }
        } else {
            lines.joinToString("\n") { line -> "> $line" }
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
        val selected = fullText.substring(start, end)
        val replacement = "[$selected]($safeUrl)"
        val next = fullText.substring(0, start) + replacement + fullText.substring(end)
        return ComposerFormatResult(next, start, start + replacement.length)
    }

    private fun clearFormatting(
        fullText: String,
        start: Int,
        end: Int,
    ): ComposerFormatResult {
        val (expandedStart, expandedEnd) = expandAroundSurroundingDelimiters(fullText, start, end)
        val rawSlice = fullText.substring(expandedStart, expandedEnd)
        var cleaned = rawSlice
        // Strip blockquote prefixes line-by-line if quoted
        if (isQuoteBlock(cleaned)) {
            cleaned = cleaned.split('\n').joinToString("\n") { line ->
                var cur = line
                while (cur.trimStart().startsWith(">")) {
                    val trimmed = cur.trimStart()
                    cur = if (trimmed.startsWith("> ")) trimmed.substring(2) else trimmed.substring(1)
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
        // Also check surrounding fenced block ```\n...\n``` or $$\n...\n$$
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
        }
        return s to e
    }

    private fun isQuoteBlock(text: String): Boolean {
        val nonBlank = text.split('\n').filter { it.isNotBlank() }
        return nonBlank.isNotEmpty() && nonBlank.all { it.trimStart().startsWith(">") }
    }
}
