// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import java.util.Locale

enum class MarkdownCodeTokenKind {
    KEYWORD,
    STRING,
    COMMENT,
    NUMBER,
    TYPE_OR_ANNOTATION,
    PROPERTY,
}

data class MarkdownCodeToken(
    val start: Int,
    val end: Int,
    val kind: MarkdownCodeTokenKind,
)

/**
 * Pure adaptive column-width solver shared by Desktop and Android Markdown table renderers.
 *
 * Goals:
 * 1. Every column shares an identical width across header and body rows.
 * 2. Compact label columns (e.g., 2-4 CJK chars) keep their natural width instead of stealing
 *    space from wide descriptive columns.
 * 3. Tables that fit inside the available bubble width render without premature wrapping, and
 *    medium-to-wide tables expand cleanly to align flush with the surrounding text width.
 * 4. Tables with many columns gracefully fall back to readable horizontal-scroll column widths.
 */
object MarkdownTableLayoutMath {

    fun computeColumnWidths(
        naturalWidthsPx: IntArray,
        availableInnerWidthPx: Int,
        minColumnWidthPx: Int,
        softMinColumnWidthPx: Int,
        maxScrollColumnWidthPx: Int,
        expandToFillThresholdRatio: Float = 0.48f,
    ): IntArray {
        val count = naturalWidthsPx.size
        if (count == 0) return IntArray(0)
        val safeMin = minColumnWidthPx.coerceAtLeast(1)
        val safeSoftMin = softMinColumnWidthPx.coerceAtLeast(safeMin)
        val safeMaxScroll = maxScrollColumnWidthPx.coerceAtLeast(safeSoftMin)

        val desired = IntArray(count) { idx ->
            naturalWidthsPx[idx].coerceAtLeast(safeMin)
        }
        if (availableInnerWidthPx <= 0) {
            return IntArray(count) { idx -> desired[idx].coerceAtMost(safeMaxScroll) }
        }

        val totalDesired = desired.sum()

        // Case 1: Everything fits naturally inside availableInnerWidthPx with zero forced wrapping.
        if (totalDesired <= availableInnerWidthPx) {
            val fillRatio = totalDesired.toFloat() / availableInnerWidthPx.toFloat()
            if (fillRatio < expandToFillThresholdRatio) {
                return desired
            }
            // Gently expand to fill the available container width, favoring wider columns so
            // short label columns stay crisp while content columns align flush with the bubble.
            val extra = availableInnerWidthPx - totalDesired
            if (extra <= 0) return desired
            val weights = LongArray(count) { idx ->
                val excess = (desired[idx] - safeMin).coerceAtLeast(0).toLong()
                if (desired[idx] <= safeSoftMin && count > 1) {
                    // Cap compact label column growth so it stays neat and compact.
                    (excess / 3L).coerceAtLeast(4L)
                } else {
                    (excess + safeMin.toLong()).coerceAtLeast(12L)
                }
            }
            val weightSum = weights.sum().coerceAtLeast(1L)
            val result = IntArray(count) { idx ->
                desired[idx] + ((extra.toLong() * weights[idx]) / weightSum).toInt()
            }
            val remainder = availableInnerWidthPx - result.sum()
            if (remainder > 0) {
                var widestIdx = 0
                for (i in 1 until count) {
                    if (desired[i] > desired[widestIdx]) widestIdx = i
                }
                result[widestIdx] += remainder
            }
            return result
        }

        // Case 2: Total natural width exceeds availableInnerWidthPx.
        // Try fitting all columns inside availableInnerWidthPx without horizontal scroll by
        // protecting compact columns at min(desired, softMin) and allocating the remainder
        // proportionally to wide columns.
        val protectedMin = IntArray(count) { idx ->
            minOf(desired[idx], safeSoftMin)
        }
        val protectedSum = protectedMin.sum()
        if (protectedSum <= availableInnerWidthPx) {
            val remaining = availableInnerWidthPx - protectedSum
            val flexDemand = LongArray(count) { idx ->
                (desired[idx] - protectedMin[idx]).coerceAtLeast(0).toLong()
            }
            val demandSum = flexDemand.sum()
            val result = IntArray(count) { idx ->
                if (demandSum > 0L) {
                    protectedMin[idx] + ((remaining.toLong() * flexDemand[idx]) / demandSum).toInt()
                } else {
                    protectedMin[idx]
                }
            }
            val remainder = availableInnerWidthPx - result.sum()
            if (remainder > 0) {
                var widestIdx = 0
                for (i in 1 until count) {
                    if (flexDemand[i] > flexDemand[widestIdx]) widestIdx = i
                }
                result[widestIdx] += remainder
            }
            return result
        }

        // Case 3: Too many columns to comfortably squeeze into availableInnerWidthPx.
        // Keep clean readable widths and allow smooth horizontal scrolling.
        return IntArray(count) { idx ->
            desired[idx].coerceIn(safeMin, safeMaxScroll)
        }
    }
}

/**
 * Fast, zero-dependency, single-pass syntax tokenizer for Markdown fenced code blocks.
 */
object MarkdownCodeHighlighter {

    private const val MAX_HIGHLIGHT_LEN = 24_000

    private val C_LIKE_KEYWORDS = setOf(
        "as", "async", "await", "break", "case", "catch", "class", "companion", "const",
        "continue", "data", "default", "defer", "do", "else", "enum", "export", "extends",
        "false", "final", "finally", "fn", "for", "from", "fun", "function", "go", "if",
        "impl", "implements", "import", "in", "init", "inline", "interface", "internal",
        "is", "let", "match", "mut", "new", "null", "object", "open", "operator", "override",
        "package", "private", "protected", "pub", "public", "readonly", "return", "sealed",
        "static", "struct", "super", "suspend", "switch", "this", "throw", "trait", "true",
        "try", "type", "typeof", "undefined", "use", "val", "var", "void", "when", "where",
        "while", "yield",
    )

    private val PYTHON_KEYWORDS = setOf(
        "and", "as", "assert", "async", "await", "break", "class", "continue", "def", "del",
        "elif", "else", "except", "False", "finally", "for", "from", "global", "if", "import",
        "in", "is", "lambda", "match", "None", "nonlocal", "not", "or", "pass", "raise",
        "return", "True", "try", "while", "with", "yield",
    )

    private val SHELL_KEYWORDS = setOf(
        "case", "do", "done", "elif", "else", "esac", "export", "fi", "for", "function", "if",
        "in", "local", "readonly", "return", "set", "then", "unset", "until", "while",
        "cd", "echo", "grep", "sed", "awk", "curl", "docker", "git", "sudo", "systemctl",
    )

    private val SQL_KEYWORDS = setOf(
        "select", "from", "where", "join", "left", "right", "inner", "outer", "on", "group",
        "by", "order", "having", "limit", "offset", "insert", "into", "values", "update",
        "set", "delete", "create", "table", "index", "alter", "drop", "as", "and", "or",
        "not", "null", "is", "in", "like", "distinct", "count", "sum", "avg", "min", "max",
        "case", "when", "then", "else", "end", "asc", "desc", "union", "all", "primary", "key",
    )

    private val YAML_JSON_LITERALS = setOf("true", "false", "null", "yes", "no")

    private val MERMAID_KEYWORDS = setOf(
        "graph", "flowchart", "sequencediagram", "statediagram", "statediagram-v2",
        "classdiagram", "erdiagram", "gantt", "pie", "journey", "gitgraph", "mindmap",
        "timeline", "subgraph", "end", "direction", "participant", "actor", "as",
        "activate", "deactivate", "note", "left", "right", "over", "of", "loop", "alt",
        "else", "opt", "par", "and", "critical", "option", "break", "rect", "autonumber",
        "style", "classdef", "class", "click", "linkstyle", "state", "title", "showdata",
        "td", "tb", "bt", "lr", "rl",
    )

    fun isMermaidLanguage(language: String): Boolean {
        val normalized = language.trim().lowercase(Locale.ROOT)
        return normalized == "mermaid" || normalized == "mmd"
    }

    fun tokenize(code: String, language: String): List<MarkdownCodeToken> {
        if (code.isEmpty() || code.length > MAX_HIGHLIGHT_LEN) return emptyList()
        val lang = language.trim().lowercase(Locale.ROOT)
        val isMermaid = isMermaidLanguage(lang)
        val isJson = lang == "json" || lang == "jsonc"
        val isYaml = lang == "yaml" || lang == "yml" || lang == "toml" || lang == "ini"
        val isPython = lang == "py" || lang == "python"
        val isShell = lang == "sh" || lang == "bash" || lang == "zsh" || lang == "shell" || lang == "powershell" || lang == "pwsh"
        val isSql = lang == "sql" || lang == "sqlite" || lang == "postgres" || lang == "mysql"
        val hashComments = isPython || isShell || isYaml || lang == "dockerfile" || lang == "ruby" || lang == "rb" || lang == "r" || lang == "perl" || lang == "makefile"
        val slashComments = !isPython && !isShell && !isYaml && !isSql && !isMermaid
        val keywords = when {
            isMermaid -> MERMAID_KEYWORDS
            isPython -> PYTHON_KEYWORDS
            isShell -> SHELL_KEYWORDS
            isSql -> SQL_KEYWORDS
            isJson || isYaml -> YAML_JSON_LITERALS
            else -> C_LIKE_KEYWORDS
        }

        val tokens = ArrayList<MarkdownCodeToken>(32)
        val len = code.length
        var i = 0

        while (i < len) {
            val ch = code[i]

            // Mermaid %% line comments
            if (isMermaid && ch == '%' && i + 1 < len && code[i + 1] == '%') {
                val start = i
                i += 2
                while (i < len && code[i] != '\n') i++
                tokens.add(MarkdownCodeToken(start, i, MarkdownCodeTokenKind.COMMENT))
                continue
            }

            // Line comments: // ...
            if (slashComments && ch == '/' && i + 1 < len && code[i + 1] == '/') {
                val start = i
                i += 2
                while (i < len && code[i] != '\n') i++
                tokens.add(MarkdownCodeToken(start, i, MarkdownCodeTokenKind.COMMENT))
                continue
            }

            // Block comments: /* ... */
            if (slashComments && ch == '/' && i + 1 < len && code[i + 1] == '*') {
                val start = i
                i += 2
                while (i + 1 < len && !(code[i] == '*' && code[i + 1] == '/')) i++
                i = if (i + 1 < len) i + 2 else len
                tokens.add(MarkdownCodeToken(start, i, MarkdownCodeTokenKind.COMMENT))
                continue
            }

            // SQL -- comments
            if (isSql && ch == '-' && i + 1 < len && code[i + 1] == '-') {
                val start = i
                i += 2
                while (i < len && code[i] != '\n') i++
                tokens.add(MarkdownCodeToken(start, i, MarkdownCodeTokenKind.COMMENT))
                continue
            }

            // Hash comments: # ...
            if (hashComments && ch == '#') {
                val start = i
                i++
                while (i < len && code[i] != '\n') i++
                tokens.add(MarkdownCodeToken(start, i, MarkdownCodeTokenKind.COMMENT))
                continue
            }

            // Strings: "...", '...', `...`
            if (ch == '"' || ch == '\'' || (ch == '`' && !isYaml && !isJson)) {
                val start = i
                val quote = ch
                i++
                while (i < len) {
                    val cur = code[i]
                    if (cur == '\\' && i + 1 < len) {
                        i += 2
                        continue
                    }
                    if (cur == quote) {
                        i++
                        break
                    }
                    if (cur == '\n' && quote != '`') break
                    i++
                }
                // JSON object key detection: `"key":`
                var lookahead = i
                while (lookahead < len && (code[lookahead] == ' ' || code[lookahead] == '\t')) lookahead++
                val kind = if (isJson && quote == '"' && lookahead < len && code[lookahead] == ':') {
                    MarkdownCodeTokenKind.PROPERTY
                } else {
                    MarkdownCodeTokenKind.STRING
                }
                tokens.add(MarkdownCodeToken(start, i, kind))
                continue
            }

            // Annotations / Decorators: @Identifier
            if (ch == '@' && i + 1 < len && (code[i + 1].isLetter() || code[i + 1] == '_')) {
                val start = i
                i++
                while (i < len && (code[i].isLetterOrDigit() || code[i] == '_')) i++
                tokens.add(MarkdownCodeToken(start, i, MarkdownCodeTokenKind.TYPE_OR_ANNOTATION))
                continue
            }

            // Numbers
            if (ch in '0'..'9' && (i == 0 || !isIdentChar(code[i - 1]))) {
                val start = i
                if (ch == '0' && i + 1 < len && (code[i + 1] == 'x' || code[i + 1] == 'X')) {
                    i += 2
                    while (i < len && (code[i] in '0'..'9' || code[i] in 'a'..'f' || code[i] in 'A'..'F' || code[i] == '_')) i++
                } else {
                    while (i < len && (code[i] in '0'..'9' || code[i] == '_')) i++
                    if (i + 1 < len && code[i] == '.' && code[i + 1] in '0'..'9') {
                        i++
                        while (i < len && (code[i] in '0'..'9' || code[i] == '_')) i++
                    }
                    if (i < len && (code[i] == 'e' || code[i] == 'E')) {
                        var exp = i + 1
                        if (exp < len && (code[exp] == '+' || code[exp] == '-')) exp++
                        if (exp < len && code[exp] in '0'..'9') {
                            i = exp
                            while (i < len && code[i] in '0'..'9') i++
                        }
                    }
                    // Common numeric suffixes like L, f, d, u
                    if (i < len && (code[i] == 'L' || code[i] == 'f' || code[i] == 'F' || code[i] == 'd' || code[i] == 'D' || code[i] == 'u' || code[i] == 'U')) {
                        i++
                    }
                }
                tokens.add(MarkdownCodeToken(start, i, MarkdownCodeTokenKind.NUMBER))
                continue
            }

            // Identifiers, keywords, YAML keys, PascalCase types
            if (ch.isLetter() || ch == '_') {
                val start = i
                while (i < len && (isIdentChar(code[i]) || ((isYaml || isMermaid) && code[i] == '-'))) i++
                val word = code.substring(start, i)
                var lookahead = i
                while (lookahead < len && (code[lookahead] == ' ' || code[lookahead] == '\t')) lookahead++
                val isLineStartYamlKey = isYaml && lookahead < len && code[lookahead] == ':' &&
                    (lookahead + 1 >= len || code[lookahead + 1] == ' ' || code[lookahead + 1] == '\t' || code[lookahead + 1] == '\n')
                val wordKey = if (isSql || isJson || isYaml || isMermaid) word.lowercase(Locale.ROOT) else word
                val kind = when {
                    isLineStartYamlKey -> MarkdownCodeTokenKind.PROPERTY
                    wordKey in keywords -> MarkdownCodeTokenKind.KEYWORD
                    word.length >= 2 && word[0] in 'A'..'Z' && word.any { it in 'a'..'z' } -> MarkdownCodeTokenKind.TYPE_OR_ANNOTATION
                    else -> null
                }
                if (kind != null) {
                    tokens.add(MarkdownCodeToken(start, i, kind))
                }
                continue
            }

            i++
        }
        return tokens
    }

    private fun isIdentChar(ch: Char): Boolean = ch.isLetterOrDigit() || ch == '_'
}
