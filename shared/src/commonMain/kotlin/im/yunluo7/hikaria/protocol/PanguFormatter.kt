// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

/**
 * Port of standard Pangu.js (v4.0.7) spacing and CJK punctuation rules.
 */
object PanguFormatter {

    private const val MAX_CACHE_ENTRIES = 512
    private const val MAX_CACHEABLE_LENGTH = 2048
    private const val MAX_IDENTITY_CACHEABLE_LENGTH = 256

    private const val FLAG_CJK = 1 shl 0
    private const val FLAG_COLON_DOT = 1 shl 1
    private const val FLAG_FULLWIDTH_SYM = 1 shl 2
    private const val FLAG_DOT_ELLIPSIS = 1 shl 3
    private const val FLAG_COLON = 1 shl 4
    private const val FLAG_QUOTE = 1 shl 5
    private const val FLAG_SINGLE_QUOTE = 1 shl 6
    private const val FLAG_HASH = 1 shl 7
    private const val FLAG_OPERATOR = 1 shl 8
    private const val FLAG_SLASH = 1 shl 9
    private const val FLAG_BRACKET = 1 shl 10
    private const val FLAG_CURLY_QUOTES = 1 shl 11
    private const val FLAG_ASCII_ALNUM = 1 shl 12
    private const val FLAG_ANS = 1 shl 13
    private const val FLAG_PERCENT = 1 shl 14
    private const val FLAG_MIDDLE_DOT = 1 shl 15

    private const val ALL_RULE_TRIGGERS =
        FLAG_COLON_DOT or FLAG_FULLWIDTH_SYM or FLAG_DOT_ELLIPSIS or FLAG_COLON or
            FLAG_QUOTE or FLAG_SINGLE_QUOTE or FLAG_HASH or FLAG_OPERATOR or
            FLAG_SLASH or FLAG_BRACKET or FLAG_CURLY_QUOTES or FLAG_ANS or
            FLAG_PERCENT or FLAG_MIDDLE_DOT

    private val spacingCache = BoundedLruCache<String, String>(
        maxEntries = MAX_CACHE_ENTRIES,
        maxWeightBytes = 512L * 1024L,
        weightOf = { k, v ->
            if (k === v) 64L + estimateStringBytes(k) else 64L + estimateStringBytes(k) + estimateStringBytes(v)
        },
    )

    internal fun trimCaches(aggressive: Boolean) {
        spacingCache.trim(aggressive)
    }

    private const val CJK =
        "\u2E80-\u2EFF\u2F00-\u2FDF\u3040-\u309F\u30A0-\u30FA\u30FC-\u30FF\u3100-\u312F\u3200-\u32FF\u3400-\u4DBF\u4E00-\u9FFF\uF900-\uFAFF"

    private val CONVERT_TO_FULLWIDTH_CJK_SYMBOLS_CJK =
        Regex("([$CJK])[ ]*([:]+|\\.)[ ]*([$CJK])")
    private val CONVERT_TO_FULLWIDTH_CJK_SYMBOLS =
        Regex("([$CJK])[ ]*([~!;?,]+)[ ]*")
    private val FIX_QUOTE_ANY_QUOTE =
        Regex("([`\"\u05F4]+)[ ]*(.+?)[ ]*([`\"\u05F4]+)")
    private val CJK_SINGLE_QUOTE_BUT_POSSESSIVE =
        Regex("([$CJK])('[^s])")
    private val SINGLE_QUOTE_CJK =
        Regex("(')([$CJK])")
    private val FIX_POSSESSIVE_SINGLE_QUOTE =
        Regex("([A-Za-z0-9$CJK])( )('s)")
    private val HASH_ANS_CJK_HASH =
        Regex("([$CJK])(#)([$CJK]+)(#)([$CJK])")
    private val CJK_HASH =
        Regex("([$CJK])(#([^ ]))")
    private val HASH_CJK =
        Regex("(([^ ])#)([$CJK])")
    private val CJK_OPERATOR_ANS =
        Regex("([$CJK])([+\\-*/=&|<>])([A-Za-z0-9])")
    private val ANS_OPERATOR_CJK =
        Regex("([A-Za-z0-9])([+\\-*/=&|<>])([$CJK])")
    private val FIX_SLASH_AS =
        Regex("(/)[ ]([a-z\\-_./]+)")
    private val FIX_SLASH_AS_SLASH =
        Regex("([/.])([A-Za-z\\-_./]+) (/)")
    private val FIX_LEFT_BRACKET_ANY_RIGHT_BRACKET =
        Regex("([(\\[{<\u201C]+)[ ]*(.+?)[ ]*([)\\]}>\u201D]+)")
    private val ANS_CJK_LEFT_BRACKET_ANY_RIGHT_BRACKET =
        Regex("([A-Za-z0-9$CJK])[ ]*(\u201C)([A-Za-z0-9$CJK\\-_ ]+)(\u201D)")
    private val LEFT_BRACKET_ANY_RIGHT_BRACKET_ANS_CJK =
        Regex("(\u201C)([A-Za-z0-9$CJK\\-_ ]+)(\u201D)[ ]*([A-Za-z0-9$CJK])")

    private fun isCjk(ch: Char): Boolean {
        val c = ch.code
        if (c < 0x2E80) return false
        if (c in 0x4E00..0x9FFF) return true
        return c in 0x3040..0x309F ||
            c in 0x30A0..0x30FA ||
            c in 0x30FC..0x30FF ||
            c in 0x3400..0x4DBF ||
            c in 0x2E80..0x2EFF ||
            c in 0x2F00..0x2FDF ||
            c in 0x3100..0x312F ||
            c in 0x3200..0x32FF ||
            c in 0xF900..0xFAFF
    }

    private fun isAsciiAlphaNum(ch: Char): Boolean =
        ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9'

    private fun isCjkAnsRight(ch: Char): Boolean {
        val c = ch.code
        if (c <= 0x7F) {
            return (ch in 'A'..'Z') || (ch in 'a'..'z') || (ch in '0'..'9') ||
                ch == '@' || ch == '$' || ch == '%' || ch == '^' || ch == '&' ||
                ch == '*' || ch == '-' || ch == '+' || ch == '\\' || ch == '=' ||
                ch == '|' || ch == '/'
        }
        return c in 0x00A1..0x00FF ||
            c in 0x0370..0x03FF ||
            c in 0x2150..0x218F ||
            c in 0x2700..0x27BF
    }

    private fun isAnsCjkLeft(ch: Char): Boolean {
        val c = ch.code
        if (c <= 0x7F) {
            return (ch in 'A'..'Z') || (ch in 'a'..'z') || (ch in '0'..'9') ||
                ch == '~' || ch == '$' || ch == '%' || ch == '^' || ch == '&' ||
                ch == '*' || ch == '-' || ch == '+' || ch == '\\' || ch == '=' ||
                ch == '|' || ch == '/' || ch == '!' || ch == ';' || ch == ':' ||
                ch == ',' || ch == '.' || ch == '?'
        }
        return c in 0x00A1..0x00FF ||
            c in 0x0370..0x03FF ||
            c in 0x2150..0x218F ||
            c in 0x2700..0x27BF
    }

    private fun isQuoteChar(ch: Char): Boolean = ch == '`' || ch == '"' || ch == '\u05F4'

    private fun isCjkLeftBracket(ch: Char): Boolean =
        ch == '(' || ch == '[' || ch == '{' || ch == '<' || ch == '>' || ch == '\u201C'

    private fun isRightBracketCjk(ch: Char): Boolean =
        ch == ')' || ch == ']' || ch == '}' || ch == '<' || ch == '>' || ch == '\u201D'

    private fun isMiddleDot(ch: Char): Boolean = ch == '\u00B7' || ch == '\u2022' || ch == '\u2027'

    private fun scanFlags(text: String): Int {
        var flags = 0
        var hasOpenCurly = false
        var hasCloseCurly = false
        for (i in 0 until text.length) {
            val ch = text[i]
            val c = ch.code
            if (c >= 0x2E80) {
                if (isCjk(ch)) flags = flags or FLAG_CJK
                continue
            }
            if (c <= 0x7F) {
                if (ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9') {
                    flags = flags or FLAG_ASCII_ALNUM or FLAG_ANS
                } else {
                    when (ch) {
                        ':' -> flags = flags or FLAG_COLON_DOT or FLAG_COLON or FLAG_ANS
                        '.' -> flags = flags or FLAG_COLON_DOT or FLAG_DOT_ELLIPSIS or FLAG_ANS
                        '~', '!', ';', '?', ',' -> flags = flags or FLAG_FULLWIDTH_SYM or FLAG_ANS
                        '`', '"' -> flags = flags or FLAG_QUOTE
                        '\'' -> flags = flags or FLAG_SINGLE_QUOTE
                        '#' -> flags = flags or FLAG_HASH
                        '/' -> flags = flags or FLAG_OPERATOR or FLAG_SLASH or FLAG_ANS
                        '+', '-', '*', '=', '&', '|' -> flags = flags or FLAG_OPERATOR or FLAG_ANS
                        '<', '>' -> flags = flags or FLAG_OPERATOR or FLAG_BRACKET
                        '(', ')', '[', ']', '{', '}' -> flags = flags or FLAG_BRACKET
                        '%' -> flags = flags or FLAG_PERCENT or FLAG_ANS
                        '@', '$', '^', '\\' -> flags = flags or FLAG_ANS
                    }
                }
            } else {
                when (ch) {
                    '\u2026' -> flags = flags or FLAG_DOT_ELLIPSIS
                    '\u05F4' -> flags = flags or FLAG_QUOTE
                    '\u201C' -> {
                        flags = flags or FLAG_BRACKET
                        hasOpenCurly = true
                    }
                    '\u201D' -> {
                        flags = flags or FLAG_BRACKET
                        hasCloseCurly = true
                    }
                    '\u00B7' -> flags = flags or FLAG_MIDDLE_DOT or FLAG_ANS
                    '\u2022', '\u2027' -> flags = flags or FLAG_MIDDLE_DOT
                    else -> {
                        if (c in 0x00A1..0x00FF || c in 0x0370..0x03FF || c in 0x2150..0x218F || c in 0x2700..0x27BF) {
                            flags = flags or FLAG_ANS
                        }
                    }
                }
            }
        }
        if (hasOpenCurly && hasCloseCurly) {
            flags = flags or FLAG_CURLY_QUOTES
        }
        return flags
    }

    fun convertToFullwidth(symbols: String): String {
        var needsChange = false
        for (i in 0 until symbols.length) {
            when (symbols[i]) {
                '~', '!', ';', ':', ',', '.', '?' -> {
                    needsChange = true
                    break
                }
            }
        }
        if (!needsChange) return symbols
        return buildString(symbols.length) {
            for (ch in symbols) {
                when (ch) {
                    '~' -> append('～')
                    '!' -> append('！')
                    ';' -> append('；')
                    ':' -> append('：')
                    ',' -> append('，')
                    '.' -> append('。')
                    '?' -> append('？')
                    else -> append(ch)
                }
            }
        }
    }

    fun spacing(text: String): String {
        if (text.length <= 1) return text
        if (text.length <= MAX_CACHEABLE_LENGTH) {
            spacingCache.get(text)?.let { return it }
        }
        val result = spacingUncached(text)
        if (text.length <= MAX_CACHEABLE_LENGTH && (result !== text || text.length <= MAX_IDENTITY_CACHEABLE_LENGTH)) {
            spacingCache.put(text, result)
        }
        return result
    }

    private fun spacingUncached(text: String): String {
        val flags = scanFlags(text)
        if ((flags and FLAG_CJK) == 0 || (flags and ALL_RULE_TRIGGERS) == 0) {
            return text
        }

        var newText = text

        if ((flags and FLAG_COLON_DOT) != 0) {
            newText = CONVERT_TO_FULLWIDTH_CJK_SYMBOLS_CJK.replace(newText) { m ->
                "${m.groupValues[1]}${convertToFullwidth(m.groupValues[2])}${m.groupValues[3]}"
            }
        }
        if ((flags and FLAG_FULLWIDTH_SYM) != 0) {
            newText = CONVERT_TO_FULLWIDTH_CJK_SYMBOLS.replace(newText) { m ->
                "${m.groupValues[1]}${convertToFullwidth(m.groupValues[2])}"
            }
        }
        if ((flags and FLAG_DOT_ELLIPSIS) != 0) {
            newText = applyDotsCjk(newText)
        }
        if ((flags and FLAG_COLON) != 0) {
            newText = applyFixCjkColonAns(newText)
        }
        if ((flags and FLAG_QUOTE) != 0) {
            newText = applyCjkQuoteSpacing(newText)
            newText = FIX_QUOTE_ANY_QUOTE.replace(newText) { m ->
                "${m.groupValues[1]}${m.groupValues[2]}${m.groupValues[3]}"
            }
        }
        if ((flags and FLAG_SINGLE_QUOTE) != 0) {
            newText = CJK_SINGLE_QUOTE_BUT_POSSESSIVE.replace(newText) { m ->
                "${m.groupValues[1]} ${m.groupValues[2]}"
            }
            newText = SINGLE_QUOTE_CJK.replace(newText) { m ->
                "${m.groupValues[1]} ${m.groupValues[2]}"
            }
            newText = FIX_POSSESSIVE_SINGLE_QUOTE.replace(newText) { m ->
                "${m.groupValues[1]}'s"
            }
        }
        if ((flags and FLAG_HASH) != 0) {
            newText = HASH_ANS_CJK_HASH.replace(newText) { m ->
                "${m.groupValues[1]} ${m.groupValues[2]}${m.groupValues[3]}${m.groupValues[4]} ${m.groupValues[5]}"
            }
            newText = CJK_HASH.replace(newText) { m ->
                "${m.groupValues[1]} ${m.groupValues[2]}"
            }
            newText = HASH_CJK.replace(newText) { m ->
                "${m.groupValues[1]} ${m.groupValues[3]}"
            }
        }
        if ((flags and FLAG_OPERATOR) != 0 && (flags and FLAG_ASCII_ALNUM) != 0) {
            newText = CJK_OPERATOR_ANS.replace(newText) { m ->
                "${m.groupValues[1]} ${m.groupValues[2]} ${m.groupValues[3]}"
            }
            newText = ANS_OPERATOR_CJK.replace(newText) { m ->
                "${m.groupValues[1]} ${m.groupValues[2]} ${m.groupValues[3]}"
            }
        }
        if ((flags and FLAG_SLASH) != 0) {
            newText = FIX_SLASH_AS.replace(newText) { m ->
                "${m.groupValues[1]}${m.groupValues[2]}"
            }
            newText = FIX_SLASH_AS_SLASH.replace(newText) { m ->
                "${m.groupValues[1]}${m.groupValues[2]}${m.groupValues[3]}"
            }
        }
        if ((flags and FLAG_BRACKET) != 0) {
            newText = applyCjkBracketSpacing(newText)
            newText = FIX_LEFT_BRACKET_ANY_RIGHT_BRACKET.replace(newText) { m ->
                "${m.groupValues[1]}${m.groupValues[2]}${m.groupValues[3]}"
            }
            if ((flags and FLAG_CURLY_QUOTES) != 0) {
                newText = ANS_CJK_LEFT_BRACKET_ANY_RIGHT_BRACKET.replace(newText) { m ->
                    "${m.groupValues[1]} ${m.groupValues[2]}${m.groupValues[3]}${m.groupValues[4]}"
                }
                newText = LEFT_BRACKET_ANY_RIGHT_BRACKET_ANS_CJK.replace(newText) { m ->
                    "${m.groupValues[1]}${m.groupValues[2]}${m.groupValues[3]} ${m.groupValues[4]}"
                }
            }
            if ((flags and FLAG_ASCII_ALNUM) != 0) {
                newText = applyAnBracketSpacing(newText)
            }
        }
        if ((flags and FLAG_ANS) != 0) {
            newText = applyCjkAnsSpacing(newText)
        }
        if ((flags and FLAG_PERCENT) != 0 && (flags and FLAG_ASCII_ALNUM) != 0) {
            newText = applyPercentAlphaSpacing(newText)
        }
        if ((flags and FLAG_MIDDLE_DOT) != 0) {
            newText = applyMiddleDotNormalization(newText)
        }
        return newText
    }

    private fun applyDotsCjk(text: String): String {
        val len = text.length
        var sb: StringBuilder? = null
        var lastCopy = 0
        var i = 0
        while (i < len - 1) {
            val ch = text[i]
            if (ch == '\u2026') {
                if (isCjk(text[i + 1])) {
                    val out = sb ?: StringBuilder(len + 8).also { sb = it }
                    out.append(text, lastCopy, i + 1).append(' ')
                    lastCopy = i + 1
                }
                i++
            } else if (ch == '.') {
                val start = i
                while (i < len && text[i] == '.') i++
                if (i - start >= 2 && i < len && isCjk(text[i])) {
                    val out = sb ?: StringBuilder(len + 8).also { sb = it }
                    out.append(text, lastCopy, i).append(' ')
                    lastCopy = i
                }
            } else {
                i++
            }
        }
        val out = sb ?: return text
        out.append(text, lastCopy, len)
        return out.toString()
    }

    private fun applyFixCjkColonAns(text: String): String {
        val len = text.length
        var sb: StringBuilder? = null
        var lastCopy = 0
        var i = 1
        while (i < len - 1) {
            if (text[i] == ':' && isCjk(text[i - 1])) {
                val next = text[i + 1]
                if (next in 'A'..'Z' || next in '0'..'9' || next == '(' || next == ')') {
                    val out = sb ?: StringBuilder(len).also { sb = it }
                    out.append(text, lastCopy, i).append('：')
                    lastCopy = i + 1
                }
            }
            i++
        }
        val out = sb ?: return text
        out.append(text, lastCopy, len)
        return out.toString()
    }

    private fun applyCjkQuoteSpacing(text: String): String {
        val len = text.length
        var sb: StringBuilder? = null
        var lastCopy = 0
        for (i in 0 until len - 1) {
            val a = text[i]
            val b = text[i + 1]
            if ((isCjk(a) && isQuoteChar(b)) || (isQuoteChar(a) && isCjk(b))) {
                val out = sb ?: StringBuilder(len + 8).also { sb = it }
                out.append(text, lastCopy, i + 1).append(' ')
                lastCopy = i + 1
            }
        }
        val out = sb ?: return text
        out.append(text, lastCopy, len)
        return out.toString()
    }

    private fun applyCjkBracketSpacing(text: String): String {
        val len = text.length
        var sb: StringBuilder? = null
        var lastCopy = 0
        for (i in 0 until len - 1) {
            val a = text[i]
            val b = text[i + 1]
            if ((isCjk(a) && isCjkLeftBracket(b)) || (isRightBracketCjk(a) && isCjk(b))) {
                val out = sb ?: StringBuilder(len + 8).also { sb = it }
                out.append(text, lastCopy, i + 1).append(' ')
                lastCopy = i + 1
            }
        }
        val out = sb ?: return text
        out.append(text, lastCopy, len)
        return out.toString()
    }

    private fun applyAnBracketSpacing(text: String): String {
        val len = text.length
        var sb: StringBuilder? = null
        var lastCopy = 0
        for (i in 0 until len - 1) {
            val a = text[i]
            val b = text[i + 1]
            val matchLeft = isAsciiAlphaNum(a) && (b == '(' || b == '[' || b == '{')
            val matchRight = (a == ')' || a == ']' || a == '}') && isAsciiAlphaNum(b)
            if (matchLeft || matchRight) {
                val out = sb ?: StringBuilder(len + 8).also { sb = it }
                out.append(text, lastCopy, i + 1).append(' ')
                lastCopy = i + 1
            }
        }
        val out = sb ?: return text
        out.append(text, lastCopy, len)
        return out.toString()
    }

    private fun applyCjkAnsSpacing(text: String): String {
        val len = text.length
        var sb: StringBuilder? = null
        var lastCopy = 0
        for (i in 0 until len - 1) {
            val a = text[i]
            val b = text[i + 1]
            if ((isCjk(a) && isCjkAnsRight(b)) || (isAnsCjkLeft(a) && isCjk(b))) {
                val out = sb ?: StringBuilder(len + 8).also { sb = it }
                out.append(text, lastCopy, i + 1).append(' ')
                lastCopy = i + 1
            }
        }
        val out = sb ?: return text
        out.append(text, lastCopy, len)
        return out.toString()
    }

    private fun applyPercentAlphaSpacing(text: String): String {
        val len = text.length
        var sb: StringBuilder? = null
        var lastCopy = 0
        for (i in 0 until len - 1) {
            if (text[i] == '%') {
                val next = text[i + 1]
                if (next in 'A'..'Z' || next in 'a'..'z') {
                    val out = sb ?: StringBuilder(len + 4).also { sb = it }
                    out.append(text, lastCopy, i + 1).append(' ')
                    lastCopy = i + 1
                }
            }
        }
        val out = sb ?: return text
        out.append(text, lastCopy, len)
        return out.toString()
    }

    private fun applyMiddleDotNormalization(text: String): String {
        val len = text.length
        var sb: StringBuilder? = null
        var lastCopy = 0
        var i = 0
        while (i < len) {
            if (isMiddleDot(text[i])) {
                var start = i
                while (start > lastCopy && text[start - 1] == ' ') start--
                var end = i + 1
                while (end < len && text[end] == ' ') end++
                val out = sb ?: StringBuilder(len).also { sb = it }
                out.append(text, lastCopy, start).append('・')
                lastCopy = end
                i = end
            } else {
                i++
            }
        }
        val out = sb ?: return text
        out.append(text, lastCopy, len)
        return out.toString()
    }
}
