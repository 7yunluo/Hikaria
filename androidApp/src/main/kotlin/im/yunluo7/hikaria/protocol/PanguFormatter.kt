// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

/**
 * Port of standard Pangu.js (v4.0.7) spacing and CJK punctuation rules.
 */
object PanguFormatter {

    private const val CJK =
        "\u2E80-\u2EFF\u2F00-\u2FDF\u3040-\u309F\u30A0-\u30FA\u30FC-\u30FF\u3100-\u312F\u3200-\u32FF\u3400-\u4DBF\u4E00-\u9FFF\uF900-\uFAFF"

    private val ANY_CJK = Regex("[$CJK]")

    private val CONVERT_TO_FULLWIDTH_CJK_SYMBOLS_CJK =
        Regex("([$CJK])[ ]*([:]+|\\.)[ ]*([$CJK])")
    private val CONVERT_TO_FULLWIDTH_CJK_SYMBOLS =
        Regex("([$CJK])[ ]*([~!;?,]+)[ ]*")
    private val DOTS_CJK =
        Regex("([.]{2,}|\u2026)([$CJK])")
    private val FIX_CJK_COLON_ANS =
        Regex("([$CJK]):([A-Z0-9()])")
    private val CJK_QUOTE =
        Regex("([$CJK])([`\"\u05F4])")
    private val QUOTE_CJK =
        Regex("([`\"\u05F4])([$CJK])")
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
    private val CJK_LEFT_BRACKET =
        Regex("([$CJK])([(\\[{<>\u201C])")
    private val RIGHT_BRACKET_CJK =
        Regex("([)\\]}<>\u201D])([$CJK])")
    private val FIX_LEFT_BRACKET_ANY_RIGHT_BRACKET =
        Regex("([(\\[{<\u201C]+)[ ]*(.+?)[ ]*([)\\]}>\u201D]+)")
    private val ANS_CJK_LEFT_BRACKET_ANY_RIGHT_BRACKET =
        Regex("([A-Za-z0-9$CJK])[ ]*(\u201C)([A-Za-z0-9$CJK\\-_ ]+)(\u201D)")
    private val LEFT_BRACKET_ANY_RIGHT_BRACKET_ANS_CJK =
        Regex("(\u201C)([A-Za-z0-9$CJK\\-_ ]+)(\u201D)[ ]*([A-Za-z0-9$CJK])")
    private val AN_LEFT_BRACKET =
        Regex("([A-Za-z0-9])([(\\[{])")
    private val RIGHT_BRACKET_AN =
        Regex("([)\\]}])([A-Za-z0-9])")
    private val CJK_ANS =
        Regex("([$CJK])([A-Za-z\u0370-\u03FF0-9@\\$%\\^&\\*\\-\\+\\\\=\\|/\u00A1-\u00FF\u2150-\u218F\u2700\u2014\u27BF])")
    private val ANS_CJK =
        Regex("([A-Za-z\u0370-\u03FF0-9~\\$%\\^&\\*\\-\\+\\\\=\\|/!;:,\\.?\\u00A1-\\u00FF\u2150-\u218F\u2700\u2014\u27BF])([$CJK])")
    private val S_A =
        Regex("(%)([A-Za-z])")
    private val MIDDLE_DOT =
        Regex("([ ]*)([\u00B7\u2022\u2027])([ ]*)")

    fun convertToFullwidth(symbols: String): String = buildString(symbols.length) {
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

    fun spacing(text: String): String {
        if (text.length <= 1 || !ANY_CJK.containsMatchIn(text)) {
            return text
        }
        var newText = text
        newText = CONVERT_TO_FULLWIDTH_CJK_SYMBOLS_CJK.replace(newText) { m ->
            "${m.groupValues[1]}${convertToFullwidth(m.groupValues[2])}${m.groupValues[3]}"
        }
        newText = CONVERT_TO_FULLWIDTH_CJK_SYMBOLS.replace(newText) { m ->
            "${m.groupValues[1]}${convertToFullwidth(m.groupValues[2])}"
        }
        newText = DOTS_CJK.replace(newText) { m ->
            "${m.groupValues[1]} ${m.groupValues[2]}"
        }
        newText = FIX_CJK_COLON_ANS.replace(newText) { m ->
            "${m.groupValues[1]}：${m.groupValues[2]}"
        }
        newText = CJK_QUOTE.replace(newText) { m ->
            "${m.groupValues[1]} ${m.groupValues[2]}"
        }
        newText = QUOTE_CJK.replace(newText) { m ->
            "${m.groupValues[1]} ${m.groupValues[2]}"
        }
        newText = FIX_QUOTE_ANY_QUOTE.replace(newText) { m ->
            "${m.groupValues[1]}${m.groupValues[2]}${m.groupValues[3]}"
        }
        newText = CJK_SINGLE_QUOTE_BUT_POSSESSIVE.replace(newText) { m ->
            "${m.groupValues[1]} ${m.groupValues[2]}"
        }
        newText = SINGLE_QUOTE_CJK.replace(newText) { m ->
            "${m.groupValues[1]} ${m.groupValues[2]}"
        }
        newText = FIX_POSSESSIVE_SINGLE_QUOTE.replace(newText) { m ->
            "${m.groupValues[1]}'s"
        }
        newText = HASH_ANS_CJK_HASH.replace(newText) { m ->
            "${m.groupValues[1]} ${m.groupValues[2]}${m.groupValues[3]}${m.groupValues[4]} ${m.groupValues[5]}"
        }
        newText = CJK_HASH.replace(newText) { m ->
            "${m.groupValues[1]} ${m.groupValues[2]}"
        }
        newText = HASH_CJK.replace(newText) { m ->
            "${m.groupValues[1]} ${m.groupValues[3]}"
        }
        newText = CJK_OPERATOR_ANS.replace(newText) { m ->
            "${m.groupValues[1]} ${m.groupValues[2]} ${m.groupValues[3]}"
        }
        newText = ANS_OPERATOR_CJK.replace(newText) { m ->
            "${m.groupValues[1]} ${m.groupValues[2]} ${m.groupValues[3]}"
        }
        newText = FIX_SLASH_AS.replace(newText) { m ->
            "${m.groupValues[1]}${m.groupValues[2]}"
        }
        newText = FIX_SLASH_AS_SLASH.replace(newText) { m ->
            "${m.groupValues[1]}${m.groupValues[2]}${m.groupValues[3]}"
        }
        newText = CJK_LEFT_BRACKET.replace(newText) { m ->
            "${m.groupValues[1]} ${m.groupValues[2]}"
        }
        newText = RIGHT_BRACKET_CJK.replace(newText) { m ->
            "${m.groupValues[1]} ${m.groupValues[2]}"
        }
        newText = FIX_LEFT_BRACKET_ANY_RIGHT_BRACKET.replace(newText) { m ->
            "${m.groupValues[1]}${m.groupValues[2]}${m.groupValues[3]}"
        }
        newText = ANS_CJK_LEFT_BRACKET_ANY_RIGHT_BRACKET.replace(newText) { m ->
            "${m.groupValues[1]} ${m.groupValues[2]}${m.groupValues[3]}${m.groupValues[4]}"
        }
        newText = LEFT_BRACKET_ANY_RIGHT_BRACKET_ANS_CJK.replace(newText) { m ->
            "${m.groupValues[1]}${m.groupValues[2]}${m.groupValues[3]} ${m.groupValues[4]}"
        }
        newText = AN_LEFT_BRACKET.replace(newText) { m ->
            "${m.groupValues[1]} ${m.groupValues[2]}"
        }
        newText = RIGHT_BRACKET_AN.replace(newText) { m ->
            "${m.groupValues[1]} ${m.groupValues[2]}"
        }
        newText = CJK_ANS.replace(newText) { m ->
            "${m.groupValues[1]} ${m.groupValues[2]}"
        }
        newText = ANS_CJK.replace(newText) { m ->
            "${m.groupValues[1]} ${m.groupValues[2]}"
        }
        newText = S_A.replace(newText) { m ->
            "${m.groupValues[1]} ${m.groupValues[2]}"
        }
        newText = MIDDLE_DOT.replace(newText) { "・" }
        return newText
    }
}
