// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.RichCardInfo
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder

@Immutable
enum class MarkdownAlertKind(val displayLabel: String) {
    NOTE("Note"),
    TIP("Tip"),
    IMPORTANT("Important"),
    WARNING("Warning"),
    CAUTION("Caution"),
}

@Immutable
data class MarkdownFootnoteItem(
    val label: String,
    val displayIndex: Int,
    val blocks: List<MarkdownBlock>,
)

@Immutable
sealed interface MarkdownBlock {
    @Immutable
    data class Heading(
        val level: Int,
        val inlines: List<MarkdownInline>,
    ) : MarkdownBlock

    @Immutable
    data class Paragraph(
        val lines: List<List<MarkdownInline>>,
    ) : MarkdownBlock

    @Immutable
    data class BlockQuote(
        val blocks: List<MarkdownBlock>,
    ) : MarkdownBlock

    @Immutable
    data class Alert(
        val kind: MarkdownAlertKind,
        val blocks: List<MarkdownBlock>,
    ) : MarkdownBlock

    @Immutable
    data class Details(
        val summary: List<MarkdownInline>,
        val blocks: List<MarkdownBlock>,
        val initiallyOpen: Boolean = false,
    ) : MarkdownBlock

    @Immutable
    data class BulletList(
        val ordered: Boolean,
        val startNumber: Int = 1,
        val items: List<MarkdownListItem>,
    ) : MarkdownBlock

    @Immutable
    data class CodeBlock(
        val language: String,
        val code: String,
    ) : MarkdownBlock

    @Immutable
    data class MermaidDiagram(
        val code: String,
    ) : MarkdownBlock

    @Immutable
    data object HorizontalRule : MarkdownBlock

    @Immutable
    data object Spacer : MarkdownBlock

    @Immutable
    data class DisplayMath(
        val nodes: List<MarkdownTexNode>,
        val rawExpression: String,
    ) : MarkdownBlock

    @Immutable
    data class Table(
        val headers: List<List<MarkdownInline>>,
        val rows: List<List<List<MarkdownInline>>>,
        val alignments: List<MarkdownTableAlignment> = emptyList(),
    ) : MarkdownBlock

    @Immutable
    data class FootnoteSection(
        val items: List<MarkdownFootnoteItem>,
    ) : MarkdownBlock
}

@Immutable
enum class MarkdownTableAlignment {
    LEFT,
    CENTER,
    RIGHT,
}

@Immutable
data class MarkdownListItem(
    val lines: List<List<MarkdownInline>>,
    val nestedLists: List<MarkdownBlock.BulletList> = emptyList(),
    val checked: Boolean? = null,
)

@Immutable
sealed interface MarkdownInline {
    @Immutable
    data class Text(val text: String) : MarkdownInline

    @Immutable
    data class Code(val code: String) : MarkdownInline

    @Immutable
    data class Bold(val children: List<MarkdownInline>) : MarkdownInline

    @Immutable
    data class BoldUnderline(val children: List<MarkdownInline>) : MarkdownInline

    @Immutable
    data class Italic(val children: List<MarkdownInline>) : MarkdownInline

    @Immutable
    data class BoldItalic(val children: List<MarkdownInline>) : MarkdownInline

    @Immutable
    data class Strikethrough(val children: List<MarkdownInline>) : MarkdownInline

    @Immutable
    data class Underline(val children: List<MarkdownInline>) : MarkdownInline

    @Immutable
    data class Highlight(val children: List<MarkdownInline>) : MarkdownInline

    @Immutable
    data class Spoiler(val children: List<MarkdownInline>) : MarkdownInline

    @Immutable
    data class Subscript(val children: List<MarkdownInline>) : MarkdownInline

    @Immutable
    data class Superscript(val children: List<MarkdownInline>) : MarkdownInline

    @Immutable
    data class KeyboardKey(val text: String) : MarkdownInline

    @Immutable
    data class FootnoteRef(
        val label: String,
        val displayIndex: Int,
    ) : MarkdownInline

    @Immutable
    data object LineBreak : MarkdownInline

    @Immutable
    data class Link(
        val label: List<MarkdownInline>,
        val url: String,
    ) : MarkdownInline

    @Immutable
    data class Image(
        val alt: String,
        val url: String,
        val widthPx: Int? = null,
        val heightPx: Int? = null,
    ) : MarkdownInline

    @Immutable
    data class InlineMath(
        val nodes: List<MarkdownTexNode>,
        val rawExpression: String,
    ) : MarkdownInline

    @Immutable
    data class Mention(
        val qq: Long,
        val display: String,
    ) : MarkdownInline

    @Immutable
    data class Face(
        val id: Int,
        val label: String,
    ) : MarkdownInline
}

@Immutable
enum class MarkdownTexFontStyle {
    DEFAULT,
    UPRIGHT,
    SANS,
    MONOSPACE,
}

@Immutable
enum class MarkdownTexAccent {
    HAT,
    WIDEHAT,
    BAR,
    OVERLINE,
    UNDERLINE,
    VEC,
    OVER_RIGHT_ARROW,
    OVER_LEFT_ARROW,
    TILDE,
    WIDETILDE,
    DOT,
    DDOT,
    OVERBRACE,
    UNDERBRACE,
    OVERSET,
    UNDERSET,
    CANCEL,
}

@Immutable
enum class MarkdownTexMatrixAlignment {
    CENTER,
    LEFT,
    ALIGNED,
}

@Immutable
sealed interface MarkdownTexNode {
    @Immutable
    data class Text(val text: String) : MarkdownTexNode

    @Immutable
    data class Styled(
        val textColor: String? = null,
        val backgroundColor: String? = null,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val sizeScale: Float? = null,
        val fontStyle: MarkdownTexFontStyle = MarkdownTexFontStyle.DEFAULT,
        val children: List<MarkdownTexNode>,
    ) : MarkdownTexNode

    @Immutable
    data class Fraction(
        val numerator: List<MarkdownTexNode>,
        val denominator: List<MarkdownTexNode>,
        val showBar: Boolean = true,
        val openDelimiter: String = "",
        val closeDelimiter: String = "",
    ) : MarkdownTexNode

    @Immutable
    data class Radical(
        val index: List<MarkdownTexNode>? = null,
        val radicand: List<MarkdownTexNode>,
    ) : MarkdownTexNode

    @Immutable
    data class Script(
        val base: List<MarkdownTexNode>,
        val superscript: List<MarkdownTexNode>? = null,
        val subscript: List<MarkdownTexNode>? = null,
        val limitsStyle: Boolean = false,
    ) : MarkdownTexNode

    @Immutable
    data class Accent(
        val accent: MarkdownTexAccent,
        val body: List<MarkdownTexNode>,
        val annotation: List<MarkdownTexNode>? = null,
    ) : MarkdownTexNode

    @Immutable
    data class Delimited(
        val open: String,
        val close: String,
        val children: List<MarkdownTexNode>,
    ) : MarkdownTexNode

    @Immutable
    data class Matrix(
        val rows: List<List<List<MarkdownTexNode>>>,
        val openDelimiter: String = "",
        val closeDelimiter: String = "",
        val alignment: MarkdownTexMatrixAlignment = MarkdownTexMatrixAlignment.CENTER,
    ) : MarkdownTexNode
}

object MessageMarkdownParser {

    private const val MAX_CACHEABLE_SOURCE_LEN = 8192
    const val HIKARIA_MIRAI_PROTOCOL_VERSION = 1
    const val HIKARIA_MIRAI_MAX_MARKDOWN_CHARS = 8000
    const val HIKARIA_MIRAI_MAX_JSON_BYTES = 12288

    @Immutable
    data class OutgoingHikariaMarkdownPayload(
        val fallbackContent: String,
        val hikariaMarkdown: String,
    )

    private val parseCache = BoundedLruCache<String, List<MarkdownBlock>>(
        maxEntries = 192,
        maxWeightBytes = 2L * 1024L * 1024L,
        weightOf = { k, _ -> 64L + k.length.toLong() * 8L },
    )
    private val plainTextCache = BoundedLruCache<String, String>(
        maxEntries = 256,
        maxWeightBytes = 1024L * 1024L,
        weightOf = { k, v -> 64L + (k.length + v.length).toLong() * 2L },
    )
    private val markdownDetectCache = BoundedLruCache<String, Boolean>(
        maxEntries = 512,
        maxWeightBytes = 512L * 1024L,
        weightOf = { k, _ -> estimateStringBytes(k) + 16L },
    )

    internal fun trimCaches(aggressive: Boolean) {
        parseCache.trim(aggressive)
        plainTextCache.trim(aggressive)
        markdownDetectCache.trim(aggressive)
    }

    internal fun estimatedCacheEntriesForTest(): Int =
        parseCache.estimatedEntries() + plainTextCache.estimatedEntries() + markdownDetectCache.estimatedEntries()

    private val ALLOWED_LINK_SCHEMES = hashSetOf("http", "https", "mailto", "mqqapi", "qqapi", "icalingua", "hikaria")
    private val ALLOWED_IMAGE_SCHEMES = hashSetOf("http", "https")
    private val HEADING_REGEX = Regex("""^\s{0,3}(#{1,6})\s+(.+?)\s*$""")
    private val SETEXT_H1_REGEX = Regex("""^\s{0,3}={3,}\s*$""")
    private val HORIZONTAL_RULE_REGEX = Regex("""^\s{0,3}(?:(?:\*\s*){3,}|(?:-\s*){3,}|(?:_\s*){3,})$""")
    private val LIST_LINE_REGEX = Regex("""^(\s*)([-+*]|\d+\.)\s+(.+)$""")
    private val TASK_LIST_PREFIX_REGEX = Regex("""^\[([ xX])]\s+(.+)$""")
    private val GITHUB_ALERT_HEADER_REGEX = Regex("""^\s*\[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION)]\s*(.*)$""", RegexOption.IGNORE_CASE)
    private val DETAILS_OPEN_REGEX = Regex("""^\s{0,3}<details(?:\s+(open)(?:=(?:"[^"]*"|'[^']*'|[^\s>]+))?)?\s*>\s*(.*)$""", RegexOption.IGNORE_CASE)
    private val DETAILS_CLOSE_REGEX = Regex("""</details\s*>""", RegexOption.IGNORE_CASE)
    private val SUMMARY_PAIR_REGEX = Regex("""<summary\s*>([\s\S]*?)</summary\s*>""", RegexOption.IGNORE_CASE)
    private val FOOTNOTE_DEF_REGEX = Regex("""^\s{0,3}\[\^([^\s\]]+)]:\s*(.*)$""")
    private val FOOTNOTE_REF_REGEX = Regex("""\[\^([^\s\]]+)]""")
    private val REF_LINK_DEF_REGEX = Regex("""^\s{0,3}\[([^\^\]]+)]:\s*<?(\S+?)>?(?:\s+(?:"[^"]*"|'[^']*'|\([^)]*\)))?\s*$""")
    private val EMAIL_AUTOLINK_REGEX = Regex("""^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$""")
    private val BR_TAG_REGEX = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
    private val INLINE_HTML_OPEN_REGEX = Regex("""<(kbd|mark|sub|sup|u|ins|del|s|b|strong|i|em|code)\b\s*>""", RegexOption.IGNORE_CASE)
    private val TABLE_DELIMITER_REGEX = Regex("""^\s*\|?(?:\s*:?-{1,}:?\s*\|)+\s*(?::?-{1,}:?\s*\|?)?\s*$""")
    private val TABLE_DELIMITER_CELL_REGEX = Regex("""^:?-{1,}:?$""")
    private val IMAGE_DIMENSIONS_REGEX = Regex("""\s*#(\d+)px(?:\s+#(\d+)px)?\s*$""", RegexOption.IGNORE_CASE)
    private val TEX_COLOR_CMD_REGEX get() = MarkdownTexTables.TEX_COLOR_CMD_REGEX
    private val TEX_COMMAND_REGEX get() = MarkdownTexTables.TEX_COMMAND_REGEX
    private val TEX_BEGIN_ENV_REGEX get() = MarkdownTexTables.TEX_BEGIN_ENV_REGEX
    private val TEX_END_ENV_REGEX get() = MarkdownTexTables.TEX_END_ENV_REGEX
    private val TEX_ROW_SPACING_REGEX get() = MarkdownTexTables.TEX_ROW_SPACING_REGEX
    private val TEX_FUNCTION_CALL_REGEX get() = MarkdownTexTables.TEX_FUNCTION_CALL_REGEX
    private val ICA_AT_REGEX = Regex("""<IcaAt\s+qq=["']?(\d+|all)["']?>([^<]*)</IcaAt>""", RegexOption.IGNORE_CASE)
    private val LEGACY_AT_REGEX = Regex("""<IcalinguaAt\s+qq=["']?(\d+|all)["']?>([\s\S]*?)</IcalinguaAt>""", RegexOption.IGNORE_CASE)
    private val FACE_REGEX = Regex("""\[Face:\s*(\d+)]""")
    private val QLOTTIE_REGEX = Regex("""\[QLottie:\s*\d+\s*,\s*(\d+)(?:\s*,\s*\d+)?]""")
    private val BARE_URL_REGEX = Regex("""https?://[^\s<>"'\u4e00-\u9fff\u3000-\u303f\uff00-\uffef]+""", RegexOption.IGNORE_CASE)
    private val ASCII_DUNDER_IDENTIFIER_REGEX = Regex("""^[a-zA-Z][a-zA-Z0-9]*$""")
    private const val EMOTICON_ADJACENT_CHARS = "=^<>~"
    private const val MAX_TEX_RECURSION_DEPTH = 24

    private val BOLD_ITALIC_FORMAT = FormatDelimiter("***") { children -> MarkdownInline.BoldItalic(children) }
    private val BOLD_FORMAT = FormatDelimiter("**") { children -> MarkdownInline.Bold(children) }
    private val ITALIC_STAR_FORMAT = FormatDelimiter("*") { children -> MarkdownInline.Italic(children) }

    private val INLINE_FORMATS = listOf(
        BOLD_ITALIC_FORMAT,
        BOLD_FORMAT,
        FormatDelimiter("__") { children -> MarkdownInline.BoldUnderline(children) },
        FormatDelimiter("~~") { children -> MarkdownInline.Strikethrough(children) },
        FormatDelimiter("++") { children -> MarkdownInline.Underline(children) },
        FormatDelimiter("==") { children -> MarkdownInline.Highlight(children) },
        FormatDelimiter("||") { children -> MarkdownInline.Spoiler(children) },
        ITALIC_STAR_FORMAT,
        FormatDelimiter("_") { children -> MarkdownInline.Italic(children) },
    )

    private val TEX_SYMBOLS get() = MarkdownTexTables.TEX_SYMBOLS
    private val TEX_UPRIGHT_OPERATORS get() = MarkdownTexTables.TEX_UPRIGHT_OPERATORS
    private val TEX_LIMIT_OPERATOR_SYMBOLS get() = MarkdownTexTables.TEX_LIMIT_OPERATOR_SYMBOLS
    private val TEX_BIG_INTEGRAL_SYMBOLS get() = MarkdownTexTables.TEX_BIG_INTEGRAL_SYMBOLS
    private val TEX_DELIM_SIZE_MODIFIERS get() = MarkdownTexTables.TEX_DELIM_SIZE_MODIFIERS
    private val TEX_IGNORED_COMMANDS get() = MarkdownTexTables.TEX_IGNORED_COMMANDS

    // Lazily initialized by JVM classloader only when a TeX math expression is actually parsed.
    private object MarkdownTexTables {
        val TEX_COLOR_CMD_REGEX = Regex("""\\(colorbox|textcolor)\b\s*""")
        val TEX_COMMAND_REGEX = Regex("""\\([a-zA-Z]+|[^a-zA-Z\s])""")
        val TEX_BEGIN_ENV_REGEX = Regex("""\\begin\s*\{([^}]+)\}""")
        val TEX_END_ENV_REGEX = Regex("""\\end\s*\{([^}]+)\}""")
        val TEX_ROW_SPACING_REGEX = Regex("""\s*\[[^\]]*]""")
        val TEX_FUNCTION_CALL_REGEX = Regex("""^[A-Za-z]\([^()\s]+\)$""")

        val TEX_SYMBOLS = mapOf(
            // Binary operators & arithmetic
            "pm" to "±",
            "mp" to "∓",
            "times" to "×",
            "cdot" to "·",
            "cdots" to "⋯",
            "div" to "÷",
            "ast" to "∗",
            "star" to "⋆",
            "circ" to "∘",
            "bullet" to "•",
            "oplus" to "⊕",
            "ominus" to "⊖",
            "otimes" to "⊗",
            "oslash" to "⊘",
            "odot" to "⊙",
            "wedge" to "∧",
            "land" to "∧",
            "vee" to "∨",
            "lor" to "∨",
            "lnot" to "¬",
            "neg" to "¬",
            "setminus" to "∖",
            "wr" to "≀",
            "dagger" to "†",
            "ddagger" to "‡",
            "amalg" to "⨿",
            // Relations
            "le" to "≤",
            "leq" to "≤",
            "leqslant" to "⩽",
            "ge" to "≥",
            "geq" to "≥",
            "geqslant" to "⩾",
            "ne" to "≠",
            "neq" to "≠",
            "approx" to "≈",
            "equiv" to "≡",
            "sim" to "∼",
            "simeq" to "≃",
            "cong" to "≅",
            "propto" to "∝",
            "doteq" to "≐",
            "asymp" to "≍",
            "ll" to "≪",
            "gg" to "≫",
            "prec" to "≺",
            "succ" to "≻",
            "preceq" to "⪯",
            "succeq" to "⪰",
            "mid" to "∣",
            "nmid" to "∤",
            "vdash" to "⊢",
            "dashv" to "⊣",
            "models" to "⊨",
            "vDash" to "⊨",
            "perp" to "⊥",
            "parallel" to "∥",
            // Set & logic
            "forall" to "∀",
            "exists" to "∃",
            "nexists" to "∄",
            "in" to "∈",
            "notin" to "∉",
            "ni" to "∋",
            "subset" to "⊂",
            "subseteq" to "⊆",
            "subsetneq" to "⊊",
            "supset" to "⊃",
            "supseteq" to "⊇",
            "supsetneq" to "⊋",
            "sqsubseteq" to "⊑",
            "sqsupseteq" to "⊒",
            "cup" to "∪",
            "cap" to "∩",
            "sqcup" to "⊔",
            "sqcap" to "⊓",
            "emptyset" to "∅",
            "varnothing" to "∅",
            "top" to "⊤",
            "bot" to "⊥",
            "therefore" to "∴",
            "because" to "∵",
            // Arrows
            "to" to "→",
            "rightarrow" to "→",
            "leftarrow" to "←",
            "gets" to "←",
            "leftrightarrow" to "↔",
            "Rightarrow" to "⇒",
            "implies" to "⇒",
            "Leftarrow" to "⇐",
            "impliedby" to "⇐",
            "Leftrightarrow" to "⇔",
            "iff" to "⇔",
            "mapsto" to "↦",
            "longmapsto" to "⟼",
            "longrightarrow" to "⟶",
            "longleftarrow" to "⟵",
            "longleftrightarrow" to "⟷",
            "Longrightarrow" to "⟹",
            "Longleftarrow" to "⟸",
            "Longleftrightarrow" to "⟺",
            "uparrow" to "↑",
            "downarrow" to "↓",
            "updownarrow" to "↕",
            "Uparrow" to "⇑",
            "Downarrow" to "⇓",
            "Updownarrow" to "⇕",
            "nearrow" to "↗",
            "searrow" to "↘",
            "swarrow" to "↙",
            "nwarrow" to "↖",
            "hookrightarrow" to "↪",
            "hookleftarrow" to "↩",
            "rightharpoonup" to "⇀",
            "rightharpoondown" to "⇁",
            "rightleftharpoons" to "⇌",
            // Big operators & calculus
            "sum" to "∑",
            "prod" to "∏",
            "coprod" to "∐",
            "int" to "∫",
            "iint" to "∬",
            "iiint" to "∭",
            "oint" to "∮",
            "bigcup" to "⋃",
            "bigcap" to "⋂",
            "bigsqcup" to "⨆",
            "bigvee" to "⋁",
            "bigwedge" to "⋀",
            "bigoplus" to "⨁",
            "bigotimes" to "⨂",
            "bigodot" to "⨀",
            "partial" to "∂",
            "nabla" to "∇",
            "infty" to "∞",
            // Misc math & geometry
            "deg" to "°",
            "angle" to "∠",
            "measuredangle" to "∡",
            "triangle" to "△",
            "triangledown" to "▽",
            "triangleleft" to "◁",
            "triangleright" to "▷",
            "square" to "□",
            "blacksquare" to "■",
            "qed" to "∎",
            "diamond" to "◇",
            "lozenge" to "◊",
            "dots" to "…",
            "ldots" to "…",
            "vdots" to "⋮",
            "ddots" to "⋱",
            "aleph" to "ℵ",
            "hbar" to "ℏ",
            "ell" to "ℓ",
            "wp" to "℘",
            "Re" to "ℜ",
            "Im" to "ℑ",
            "imath" to "ı",
            "jmath" to "ȷ",
            "prime" to "′",
            "backprime" to "‵",
            "checkmark" to "✓",
            "S" to "§",
            "P" to "¶",
            "copyright" to "©",
            "pounds" to "£",
            "yen" to "¥",
            "euro" to "€",
            // Delimiters
            "langle" to "⟨",
            "rangle" to "⟩",
            "lfloor" to "⌊",
            "rfloor" to "⌋",
            "lceil" to "⌈",
            "rceil" to "⌉",
            "lvert" to "|",
            "rvert" to "|",
            "vert" to "|",
            "lVert" to "‖",
            "rVert" to "‖",
            "Vert" to "‖",
            "backslash" to "\\",
            "colon" to ":",
            // Greek lowercase
            "alpha" to "α",
            "beta" to "β",
            "gamma" to "γ",
            "delta" to "δ",
            "epsilon" to "ϵ",
            "varepsilon" to "ε",
            "zeta" to "ζ",
            "eta" to "η",
            "theta" to "θ",
            "vartheta" to "ϑ",
            "iota" to "ι",
            "kappa" to "κ",
            "lambda" to "λ",
            "mu" to "μ",
            "nu" to "ν",
            "xi" to "ξ",
            "pi" to "π",
            "varpi" to "ϖ",
            "rho" to "ρ",
            "varrho" to "ϱ",
            "sigma" to "σ",
            "varsigma" to "ς",
            "tau" to "τ",
            "upsilon" to "υ",
            "phi" to "ϕ",
            "varphi" to "φ",
            "chi" to "χ",
            "psi" to "ψ",
            "omega" to "ω",
            // Greek uppercase
            "Gamma" to "Γ",
            "Delta" to "Δ",
            "Theta" to "Θ",
            "Lambda" to "Λ",
            "Xi" to "Ξ",
            "Pi" to "Π",
            "Sigma" to "Σ",
            "Upsilon" to "Υ",
            "Phi" to "Φ",
            "Psi" to "Ψ",
            "Omega" to "Ω",
            // Spacing & escaped punctuation
            "," to "\u2009",
            ";" to " ",
            ":" to " ",
            "!" to "",
            " " to " ",
            "enspace" to " ",
            "thinspace" to "\u2009",
            "quad" to "  ",
            "qquad" to "    ",
            "{" to "{",
            "}" to "}",
            "%" to "%",
            "$" to "$",
            "&" to "&",
            "_" to "_",
            "#" to "#",
            "\\" to "\n",
        )

        val TEX_UPRIGHT_OPERATORS = hashSetOf(
            "sin", "cos", "tan", "cot", "sec", "csc",
            "arcsin", "arccos", "arctan",
            "sinh", "cosh", "tanh", "coth",
            "log", "ln", "lg", "exp",
            "det", "dim", "ker", "gcd", "lcm", "hom", "arg", "Pr",
            "lim", "limsup", "liminf", "max", "min", "sup", "inf",
            "mod", "bmod",
        )

        val TEX_LIMIT_OPERATOR_SYMBOLS = hashSetOf(
            "∑", "∏", "∐", "⋃", "⋂", "⨆", "⋁", "⋀", "⨁", "⨂", "⨀",
            "lim", "limsup", "liminf", "max", "min", "sup", "inf", "Pr", "det",
        )

        val TEX_BIG_INTEGRAL_SYMBOLS = hashSetOf(
            "∫", "∬", "∭", "∮",
        )

        val TEX_DELIM_SIZE_MODIFIERS = hashSetOf(
            "big", "Big", "bigg", "Bigg",
            "bigl", "Bigl", "biggl", "Biggl",
            "bigr", "Bigr", "biggr", "Biggr",
            "bigm", "Bigm", "biggm", "Biggm",
        )

        val TEX_IGNORED_COMMANDS = hashSetOf(
            "displaystyle", "textstyle", "scriptstyle", "scriptscriptstyle",
            "notag", "nonumber", "allowbreak", "mathstrut",
        )
    }

    private fun mapSuperscriptChar(c: Char): Char = when (c) {
        '0' -> '⁰'; '1' -> '¹'; '2' -> '²'; '3' -> '³'; '4' -> '⁴'
        '5' -> '⁵'; '6' -> '⁶'; '7' -> '⁷'; '8' -> '⁸'; '9' -> '⁹'
        '+' -> '⁺'; '-' -> '⁻'; '=' -> '⁼'; '(' -> '⁽'; ')' -> '⁾'
        'n' -> 'ⁿ'; 'i' -> 'ⁱ'
        else -> '\u0000'
    }

    private fun mapSubscriptChar(c: Char): Char = when (c) {
        '0' -> '₀'; '1' -> '₁'; '2' -> '₂'; '3' -> '₃'; '4' -> '₄'
        '5' -> '₅'; '6' -> '₆'; '7' -> '₇'; '8' -> '₈'; '9' -> '₉'
        '+' -> '₊'; '-' -> '₋'; '=' -> '₌'; '(' -> '₍'; ')' -> '₎'
        'a' -> 'ₐ'; 'e' -> 'ₑ'; 'h' -> 'ₕ'; 'i' -> 'ᵢ'; 'j' -> 'ⱼ'
        'k' -> 'ₖ'; 'l' -> 'ₗ'; 'm' -> 'ₘ'; 'n' -> 'ₙ'; 'o' -> 'ₒ'
        'p' -> 'ₚ'; 'r' -> 'ᵣ'; 's' -> 'ₛ'; 't' -> 'ₜ'; 'u' -> 'ᵤ'
        'v' -> 'ᵥ'; 'x' -> 'ₓ'
        else -> '\u0000'
    }

    private data class FormatDelimiter(
        val delimiter: String,
        val wrap: (List<MarkdownInline>) -> MarkdownInline,
    )

    private data class MarkdownLinkMatch(
        val label: String,
        val destination: String,
        val end: Int,
    )

    private data class ListMatch(
        val content: String,
        val indent: Int,
        val ordered: Boolean,
        val startNumber: Int,
    )

    private data class CodeFence(
        val character: Char,
        val length: Int,
        val language: String,
    )

    private data class TexGroup(
        val content: String,
        val end: Int,
    )

    private data class InlineLatexMatch(
        val expression: String,
        val end: Int,
    )

    private class ParseContext(
        val refLinks: Map<String, String> = emptyMap(),
        val footnoteDefs: LinkedHashMap<String, List<String>> = LinkedHashMap(),
        val footnoteIndices: LinkedHashMap<String, Int> = LinkedHashMap(),
    ) {
        fun registerFootnoteRef(label: String): Int? {
            if (!footnoteDefs.containsKey(label)) return null
            return footnoteIndices.getOrPut(label) { footnoteIndices.size + 1 }
        }
    }

    @JvmOverloads
    fun parse(source: String, cacheResult: Boolean = true): List<MarkdownBlock> {
        if (source.isEmpty()) return emptyList()
        if (cacheResult && source.length <= MAX_CACHEABLE_SOURCE_LEN) {
            return parseCache.getOrPut(source) { parseUncached(source) }
        }
        return parseUncached(source)
    }

    /**
     * Conservatively detects whether a normal chat message contains intentional Markdown
     * or LaTeX formatting while avoiding common chat false positives (dates, currency,
     * emoticons, snake_case / dunder identifiers, multiplication, bare URLs, QQ faces/mentions).
     */
    fun hasMarkdownSyntax(source: String): Boolean {
        if (source.length < 2) return false
        if (!hasPotentialMarkdownTrigger(source)) return false
        if (source.length <= MAX_CACHEABLE_SOURCE_LEN) {
            return markdownDetectCache.getOrPut(source) { hasMarkdownSyntaxUncached(source) }
        }
        return hasMarkdownSyntaxUncached(source)
    }

    fun resolveEffectiveMarkdownBody(
        message: Message,
        displayBody: String,
        antiRecallEnabled: Boolean = false,
    ): String {
        if (message.system) return displayBody
        if (message.deleted && !RecallInfoFormatter.isRecalledContentVisible(message, antiRecallEnabled)) {
            return displayBody
        }
        return message.hikariaMarkdown?.takeIf { it.isNotBlank() } ?: displayBody
    }

    fun isMarkdownRenderable(
        explicitMarkdown: Boolean,
        displayBody: String,
        hikariaMarkdown: String? = null,
    ): Boolean = !hikariaMarkdown.isNullOrBlank() ||
        (displayBody.isNotBlank() && (explicitMarkdown || hasMarkdownSyntax(displayBody)))

    fun canRenderMessageAsMarkdown(
        message: Message,
        displayBody: String,
        richCard: RichCardInfo? = null,
        antiRecallEnabled: Boolean = false,
    ): Boolean {
        if (message.system) return false
        if (message.deleted && !RecallInfoFormatter.isRecalledContentVisible(message, antiRecallEnabled)) {
            return false
        }
        val effectiveBody = resolveEffectiveMarkdownBody(message, displayBody, antiRecallEnabled)
        if (effectiveBody.isBlank()) return false
        if (message.files.any { it.isVideo } &&
            OutgoingMediaPolicy.isRedundantVideoFileNameContent(displayBody, message.files)
        ) {
            return false
        }
        if (richCard != null && MessageFormatter.isRedundantCardContent(displayBody, richCard, message.code)) {
            return false
        }
        return isMarkdownRenderable(
            explicitMarkdown = message.isMarkdown,
            displayBody = effectiveBody,
            hikariaMarkdown = message.hikariaMarkdown,
        )
    }

    fun canRenderMessageAsMarkdown(
        message: Message,
        antiRecallEnabled: Boolean = false,
    ): Boolean {
        if (message.system) return false
        if (message.deleted && !RecallInfoFormatter.isRecalledContentVisible(message, antiRecallEnabled)) {
            return false
        }
        val sanitized = RecallInfoFormatter.sanitizePreservedBody(message)
        if (sanitized.isBlank() && message.hikariaMarkdown.isNullOrBlank()) return false
        val forwardCard = MessageFormatter.parseForwardCard(sanitized, message.code)
        val richCard = if (forwardCard == null) MessageFormatter.parseRichCard(sanitized, message.code) else null
        val displayBody = if (forwardCard != null) MessageFormatter.stripForwardMarkers(sanitized) else sanitized
        return canRenderMessageAsMarkdown(
            message = message,
            displayBody = displayBody,
            richCard = richCard,
            antiRecallEnabled = antiRecallEnabled,
        )
    }

    /**
     * Converts Markdown source into a clean plain-text fallback for official QQ and legacy clients:
     * strips Markdown syntax markers while preserving clickable http(s) URLs, @mention display texts,
     * and `[Face: N]` tokens so the Bridge adapter still emits real QQ mentions and faces.
     */
    fun toFallbackPlainText(source: String): String {
        if (source.isEmpty()) return ""
        val blocks = parse(source)
        if (blocks.isEmpty()) return source.trim()
        return blocksToFallbackText(blocks).trim()
    }

    /**
     * Prepares an outgoing Hikaria private protocol payload (`mirai.hikaria`) when the connected
     * Bridge supports OICQ `mirai` sideband segments and [rawContent] contains Markdown syntax.
     * Returns `null` when private protocol should not be used (unsupported Bridge, non-Markdown text,
     * inline mid-text media offsets, oversized payload, or identical fallback).
     */
    fun buildOutgoingHikariaMarkdown(
        rawContent: String,
        supportsPrivateProtocol: Boolean,
        hasInlineMidTextMedia: Boolean = false,
    ): OutgoingHikariaMarkdownPayload? {
        if (!supportsPrivateProtocol || hasInlineMidTextMedia) return null
        if (rawContent.isBlank() || rawContent.length > HIKARIA_MIRAI_MAX_MARKDOWN_CHARS) return null
        if (!hasMarkdownSyntax(rawContent)) return null
        val wireJson = JSONObject()
            .put(
                "hikaria",
                JSONObject()
                    .put("v", HIKARIA_MIRAI_PROTOCOL_VERSION)
                    .put("markdown", rawContent),
            )
            .toString()
        if (wireJson.toByteArray(Charsets.UTF_8).size > HIKARIA_MIRAI_MAX_JSON_BYTES) return null
        val fallback = toFallbackPlainText(rawContent)
        if (fallback.isBlank() || fallback == rawContent.trim()) return null
        return OutgoingHikariaMarkdownPayload(
            fallbackContent = fallback,
            hikariaMarkdown = rawContent,
        )
    }

    private fun blocksToFallbackText(blocks: List<MarkdownBlock>): String {
        val parts = mutableListOf<String>()
        for (block in blocks) {
            when (block) {
                is MarkdownBlock.Heading -> {
                    val text = inlinesToFallbackText(block.inlines).trim()
                    if (text.isNotEmpty()) parts.add(text)
                }
                is MarkdownBlock.Paragraph -> {
                    val text = block.lines.joinToString("\n") { inlinesToFallbackText(it) }
                    if (text.isNotBlank()) parts.add(text)
                }
                is MarkdownBlock.BlockQuote -> {
                    val quoted = blocksToFallbackText(block.blocks)
                    if (quoted.isNotEmpty()) parts.add(quoted)
                }
                is MarkdownBlock.Alert -> {
                    val body = blocksToFallbackText(block.blocks)
                    if (body.isNotEmpty()) {
                        parts.add("[${block.kind.displayLabel}]\n$body")
                    } else {
                        parts.add("[${block.kind.displayLabel}]")
                    }
                }
                is MarkdownBlock.Details -> {
                    val summary = inlinesToFallbackText(block.summary).trim()
                    val body = blocksToFallbackText(block.blocks)
                    val combined = listOf(summary, body).filter { it.isNotEmpty() }.joinToString("\n")
                    if (combined.isNotEmpty()) parts.add(combined)
                }
                is MarkdownBlock.BulletList -> {
                    val itemsText = listToFallbackText(block)
                    if (itemsText.isNotEmpty()) parts.add(itemsText)
                }
                is MarkdownBlock.CodeBlock -> {
                    if (block.code.isNotEmpty()) parts.add(block.code)
                }
                is MarkdownBlock.MermaidDiagram -> {
                    if (block.code.isNotEmpty()) parts.add(block.code)
                }
                is MarkdownBlock.HorizontalRule -> Unit
                is MarkdownBlock.Spacer -> Unit
                is MarkdownBlock.DisplayMath -> {
                    val mathText = texNodesToPlainText(block.nodes).trim()
                    if (mathText.isNotEmpty()) parts.add(mathText)
                }
                is MarkdownBlock.Table -> {
                    val rows = mutableListOf<String>()
                    if (block.headers.isNotEmpty()) {
                        rows.add(block.headers.joinToString(" | ") { inlinesToFallbackText(it) })
                    }
                    block.rows.forEach { row ->
                        rows.add(row.joinToString(" | ") { inlinesToFallbackText(it) })
                    }
                    val tableText = rows.filter { it.isNotBlank() }.joinToString("\n")
                    if (tableText.isNotEmpty()) parts.add(tableText)
                }
                is MarkdownBlock.FootnoteSection -> {
                    val fnLines = block.items.mapNotNull { item ->
                        val body = blocksToFallbackText(item.blocks).trim()
                        if (body.isNotEmpty()) "[${item.displayIndex}] $body" else null
                    }
                    if (fnLines.isNotEmpty()) parts.add(fnLines.joinToString("\n"))
                }
            }
        }
        return parts.filter { it.isNotBlank() }.joinToString("\n")
    }

    private fun listToFallbackText(list: MarkdownBlock.BulletList): String {
        val lines = mutableListOf<String>()
        list.items.forEachIndexed { idx, item ->
            val prefix = when {
                item.checked == true -> "☑ "
                item.checked == false -> "☐ "
                list.ordered -> "${list.startNumber + idx}. "
                else -> "• "
            }
            val body = item.lines.joinToString(" ") { inlinesToFallbackText(it) }.trim()
            if (body.isNotEmpty()) lines.add("$prefix$body")
            item.nestedLists.forEach { nested ->
                val nestedText = listToFallbackText(nested)
                if (nestedText.isNotEmpty()) lines.add(nestedText)
            }
        }
        return lines.joinToString("\n")
    }

    private fun inlinesToFallbackText(inlines: List<MarkdownInline>): String = buildString {
        inlines.forEach { inline ->
            when (inline) {
                is MarkdownInline.Text -> append(inline.text)
                is MarkdownInline.Code -> append(inline.code)
                is MarkdownInline.Bold -> append(inlinesToFallbackText(inline.children))
                is MarkdownInline.BoldUnderline -> append(inlinesToFallbackText(inline.children))
                is MarkdownInline.Italic -> append(inlinesToFallbackText(inline.children))
                is MarkdownInline.BoldItalic -> append(inlinesToFallbackText(inline.children))
                is MarkdownInline.Strikethrough -> append(inlinesToFallbackText(inline.children))
                is MarkdownInline.Underline -> append(inlinesToFallbackText(inline.children))
                is MarkdownInline.Highlight -> append(inlinesToFallbackText(inline.children))
                is MarkdownInline.Spoiler -> append(inlinesToFallbackText(inline.children))
                is MarkdownInline.Subscript -> {
                    val plain = inlinesToFallbackText(inline.children)
                    append(mapSubscripts(plain) ?: plain)
                }
                is MarkdownInline.Superscript -> {
                    val plain = inlinesToFallbackText(inline.children)
                    append(mapSuperscripts(plain) ?: plain)
                }
                is MarkdownInline.KeyboardKey -> append("[${inline.text}]")
                is MarkdownInline.FootnoteRef -> append("[${inline.displayIndex}]")
                MarkdownInline.LineBreak -> append('\n')
                is MarkdownInline.Link -> {
                    val labelPlain = inlinesToFallbackText(inline.label).trim()
                    val isHttp = inline.url.startsWith("http://", ignoreCase = true) ||
                        inline.url.startsWith("https://", ignoreCase = true)
                    when {
                        labelPlain.isEmpty() -> append(inline.url)
                        labelPlain == inline.url -> append(inline.url)
                        isHttp -> append("$labelPlain (${inline.url})")
                        else -> append(labelPlain)
                    }
                }
                is MarkdownInline.Image -> {
                    val alt = inline.alt.trim()
                    if (alt.isNotEmpty() && !alt.equals("img", ignoreCase = true)) {
                        append("[$alt] (${inline.url})")
                    } else {
                        append("[图片] (${inline.url})")
                    }
                }
                is MarkdownInline.InlineMath -> append(texNodesToPlainText(inline.nodes))
                is MarkdownInline.Mention -> append(inline.display)
                is MarkdownInline.Face -> append("[Face: ${inline.id}]")
            }
        }
    }

    private fun hasPotentialMarkdownTrigger(source: String): Boolean {
        for (i in 0 until source.length) {
            when (source[i]) {
                '#', '`', '*', '_', '~', '[', '>', '|', '$', '\\', '-', '+', '.', '<', '=' -> return true
            }
        }
        return false
    }

    private fun hasMarkdownSyntaxUncached(source: String): Boolean {
        val normalized = normalizeSource(source)
        val rawLines = normalized.split('\n')
        val (lines, refLinks, footnoteDefs) = extractDocumentDefinitions(rawLines)
        val context = ParseContext(refLinks = refLinks, footnoteDefs = footnoteDefs)

        var sawContentBeforeHr = false
        var sawHrAfterContent = false
        var consecutiveListCount = 0
        var lastListOrdered: Boolean? = null
        val paragraphBuffer = mutableListOf<String>()
        var i = 0

        fun flushParagraphBuffer(): Boolean {
            if (paragraphBuffer.isEmpty()) return false
            val text = if (paragraphBuffer.size == 1) {
                paragraphBuffer[0]
            } else {
                paragraphBuffer.joinToString("\n")
            }
            paragraphBuffer.clear()
            return hasInlineMarkdownSyntax(text, context)
        }

        while (i < lines.size) {
            val line = lines[i]
            val firstNonWs = firstNonWhitespaceIndex(line)
            if (firstNonWs < 0) {
                if (flushParagraphBuffer()) return true
                i++
                continue
            }
            val firstChar = line[firstNonWs]
            val trimmed = if (firstNonWs == 0 && !line[line.lastIndex].isWhitespace()) line else line.trim()

            if (firstChar == '[' && isMetadataLine(trimmed)) {
                i++
                continue
            }

            if (firstChar == '<' && firstNonWs <= 3) {
                val detailsBlock = tryReadDetailsBlock(lines, i)
                if (detailsBlock != null) {
                    return true
                }
            }

            if (firstChar == '$' || firstChar == '\\') {
                val displayMath = readDisplayMathBlock(lines, i)
                if (displayMath != null && displayMath.first.isNotBlank()) {
                    return true
                }
            }

            if (firstChar == '#' && firstNonWs <= 3) {
                val heading = HEADING_REGEX.matchEntire(line)
                if (heading != null && heading.groupValues[2].trim().isNotEmpty()) {
                    return true
                }
            }

            if (i + 1 < lines.size && SETEXT_H1_REGEX.matches(lines[i + 1]) && trimmed.any { it.isLetterOrDigit() }) {
                return true
            }

            if ((firstChar == '`' || firstChar == '~') && firstNonWs <= 3) {
                val fence = matchCodeFence(line)
                if (fence != null) {
                    if (flushParagraphBuffer()) return true
                    var closingIdx = -1
                    var hasNonBlankBody = false
                    for (j in (i + 1) until lines.size) {
                        if (isClosingCodeFence(lines[j], fence)) {
                            closingIdx = j
                            break
                        }
                        if (lines[j].isNotBlank()) hasNonBlankBody = true
                    }
                    if (closingIdx >= 0) {
                        if (fence.character == '`' || hasNonBlankBody || MarkdownCodeHighlighter.isMermaidLanguage(fence.language)) {
                            return true
                        }
                        i = closingIdx + 1
                        continue
                    } else if (fence.language.isNotEmpty() && hasNonBlankBody) {
                        return true
                    }
                }
            }

            if ((firstChar == '-' || firstChar == '_' || firstChar == '*') &&
                firstNonWs <= 3 &&
                HORIZONTAL_RULE_REGEX.matches(line)
            ) {
                if (flushParagraphBuffer()) return true
                val isBareAsteriskCensorship = firstChar == '*' && trimmed.all { it == '*' }
                if (!isBareAsteriskCensorship && sawContentBeforeHr) {
                    sawHrAfterContent = true
                }
                consecutiveListCount = 0
                lastListOrdered = null
                i++
                continue
            }

            if (sawHrAfterContent) {
                return true
            }
            sawContentBeforeHr = true

            if (i + 1 < lines.size && '|' in line) {
                val table = tryParseTable(lines, i, context)
                if (table != null) {
                    val delimLine = lines[i + 1]
                    if (table.first.headers.size >= 2 || ("---" in delimLine && '|' in delimLine)) {
                        return true
                    }
                }
            }

            if (firstChar == '>' &&
                firstNonWs <= 3 &&
                firstNonWs + 1 < line.length &&
                line[firstNonWs + 1].isWhitespace()
            ) {
                val quoteBody = line.substring(firstNonWs + 1).trim()
                if (isMeaningfulBlockQuoteBody(quoteBody)) {
                    return true
                }
            }

            val listMatch = if (firstChar == '-' || firstChar == '+' || firstChar == '*' || firstChar in '0'..'9') {
                matchListLine(line)
            } else {
                null
            }
            if (listMatch != null) {
                if (flushParagraphBuffer()) return true
                if (!listMatch.ordered && TASK_LIST_PREFIX_REGEX.matches(listMatch.content)) {
                    return true
                }
                val isNumericPlusExpression = !listMatch.ordered &&
                    firstChar == '+' &&
                    listMatch.content.trim().all { it.isDigit() || it == '.' || it == '%' }
                if (!isNumericPlusExpression) {
                    if (lastListOrdered == listMatch.ordered) {
                        consecutiveListCount++
                    } else {
                        consecutiveListCount = 1
                        lastListOrdered = listMatch.ordered
                    }
                    if (consecutiveListCount >= 2) {
                        return true
                    }
                } else {
                    consecutiveListCount = 0
                    lastListOrdered = null
                }
                if (hasInlineMarkdownSyntax(listMatch.content, context)) {
                    return true
                }
                i++
                continue
            }

            consecutiveListCount = 0
            lastListOrdered = null

            paragraphBuffer.add(trimmed)
            i++
        }

        return flushParagraphBuffer()
    }

    private fun isMeaningfulBlockQuoteBody(quoteBody: String): Boolean {
        if (quoteBody.isEmpty()) return false
        if (quoteBody.endsWith('<') && quoteBody.length <= 6) return false
        if (quoteBody.startsWith('>') || quoteBody.startsWith('#')) return true
        return quoteBody.any { it.isLetterOrDigit() }
    }

    private fun hasInlineMarkdownSyntax(line: String, context: ParseContext = ParseContext()): Boolean {
        var index = 0
        val len = line.length
        while (index < len) {
            when (val ch = line[index]) {
                '\\' -> {
                    if (index + 1 < len) {
                        if (line[index + 1] == '(') {
                            val parenMath = readParenthesizedLatexMath(line, index)
                            if (parenMath != null && parenMath.expression.isNotBlank()) return true
                        }
                        index += 2
                        continue
                    }
                }
                '<' -> {
                    val mention = readMention(line, index)
                    if (mention != null) {
                        index = mention.second
                        continue
                    }
                    if (BR_TAG_REGEX.matchAt(line, index) != null) return true
                    val htmlInline = readInlineHtmlTag(line, index)
                    if (htmlInline != null && htmlInline.inner.isNotBlank()) return true
                    val end = line.indexOf('>', index + 1)
                    if (end > index + 1) {
                        val dest = line.substring(index + 1, end)
                        if (sanitizeUrl(dest, imageOnly = false) != null) return true
                        if (EMAIL_AUTOLINK_REGEX.matches(dest)) return true
                    }
                }
                'h', 'H' -> {
                    val bareUrl = readBareUrl(line, index)
                    if (bareUrl != null) {
                        index += bareUrl.length
                        continue
                    }
                    if (line.regionMatches(index, "https://", 0, 8, ignoreCase = true) ||
                        line.regionMatches(index, "http://", 0, 7, ignoreCase = true)
                    ) {
                        val rawUrlMatch = BARE_URL_REGEX.matchAt(line, index)
                        if (rawUrlMatch != null) {
                            index = rawUrlMatch.range.last + 1
                            continue
                        }
                    }
                }
                '[' -> {
                    val face = readFace(line, index)
                    if (face != null) {
                        index = face.second
                        continue
                    }
                    if (context.footnoteDefs.isNotEmpty() && index + 1 < len && line[index + 1] == '^') {
                        val fnRef = FOOTNOTE_REF_REGEX.matchAt(line, index)
                        if (fnRef != null && context.footnoteDefs.containsKey(fnRef.groupValues[1])) {
                            return true
                        }
                    }
                    val link = readMarkdownLink(line, index, isImage = false)
                    if (link != null) {
                        if (link.label.isNotBlank() && sanitizeUrl(link.destination, imageOnly = false) != null) {
                            return true
                        }
                        index = link.end
                        continue
                    }
                    if (context.refLinks.isNotEmpty()) {
                        val refLink = readReferenceLink(line, index, context.refLinks)
                        if (refLink != null) return true
                    }
                }
                '!' -> {
                    if (index + 1 < len && line[index + 1] == '[') {
                        val img = readMarkdownLink(line, index, isImage = true)
                        if (img != null) {
                            if (sanitizeUrl(img.destination, imageOnly = true) != null) {
                                return true
                            }
                            index = img.end
                            continue
                        }
                    }
                }
                '`' -> {
                    val code = readInlineCode(line, index)
                    if (code != null && code.first.isNotBlank()) return true
                }
                '$' -> {
                    val inlineMath = readInlineLatexMath(line, index)
                    if (inlineMath != null) {
                        val isDoubleDollar = line.startsWith("$$", index)
                        if (isDoubleDollar) {
                            if (inlineMath.expression.isNotBlank()) return true
                        } else if (looksLikeInlineLatex(inlineMath.expression)) {
                            return true
                        }
                        index = inlineMath.end
                        continue
                    }
                    if (index + 1 < len && line[index + 1] == '$') {
                        index += 2
                        continue
                    }
                }
                '*', '_', '~', '=', '|', '+' -> {
                    val matched = matchFormattingRaw(line, index)
                    if (matched != null) {
                        if (isStrongFormattingDetectionMatch(matched.delimiter, matched.inner)) {
                            return true
                        }
                        index = matched.end
                        continue
                    }
                }
            }
            index++
        }
        return false
    }

    private fun looksLikeInlineLatex(expression: String): Boolean {
        val trimmed = expression.trim()
        if (trimmed.isEmpty()) return false
        if ('\\' in trimmed) return true
        if (TEX_FUNCTION_CALL_REGEX.matches(trimmed)) return true
        var hasMathOperator = false
        var hasCjk = false
        for (ch in trimmed) {
            when {
                ch == '^' || ch == '_' || ch == '=' || ch == '+' || ch == '-' ||
                    ch == '*' || ch == '/' || ch == '<' || ch == '>' || ch == '{' ||
                    ch == '}' || ch == '|' -> hasMathOperator = true
                ch.code in 0x4E00..0x9FFF || ch.code in 0x3000..0x303F || ch.code in 0xFF00..0xFFEF -> hasCjk = true
            }
        }
        return hasMathOperator && !hasCjk
    }

    private fun isStrongFormattingDetectionMatch(delimiter: String, inner: String): Boolean {
        val trimmed = inner.trim()
        if (trimmed.isEmpty()) return false
        val delimChar = delimiter[0]
        if (trimmed.all { it == delimChar }) return false
        return when (delimiter) {
            "__" -> !ASCII_DUNDER_IDENTIFIER_REGEX.matches(trimmed)
            "*" -> trimmed != "_" && trimmed.any { it.isLetterOrDigit() }
            "_" -> trimmed.any { it.isLetter() }
            "++" -> trimmed.any { it.isLetterOrDigit() }
            else -> true
        }
    }

    private data class DocumentDefinitions(
        val bodyLines: List<String>,
        val refLinks: Map<String, String>,
        val footnoteDefs: LinkedHashMap<String, List<String>>,
    )

    private data class DetailsBlockMatch(
        val summary: List<MarkdownInline>,
        val bodyLines: List<String>,
        val initiallyOpen: Boolean,
        val nextIndex: Int,
    )

    private data class InlineHtmlMatch(
        val tag: String,
        val inner: String,
        val end: Int,
    )

    private data class ReferenceLinkMatch(
        val label: String,
        val url: String,
        val end: Int,
    )

    private fun extractDocumentDefinitions(lines: List<String>): DocumentDefinitions {
        var hasPotentialDef = false
        for (line in lines) {
            if ("]:" in line) {
                hasPotentialDef = true
                break
            }
        }
        if (!hasPotentialDef) {
            return DocumentDefinitions(lines, emptyMap(), LinkedHashMap())
        }
        val bodyLines = ArrayList<String>(lines.size)
        val refLinks = LinkedHashMap<String, String>()
        val footnoteDefs = LinkedHashMap<String, List<String>>()
        var openFence: CodeFence? = null
        var openMathClose: String? = null
        var i = 0

        while (i < lines.size) {
            val line = lines[i]
            if (openFence != null) {
                bodyLines.add(line)
                if (isClosingCodeFence(line, openFence)) {
                    openFence = null
                }
                i++
                continue
            }
            if (openMathClose != null) {
                bodyLines.add(line)
                val endIdx = findLatexDelimiter(line, 0, openMathClose)
                if (endIdx >= 0 && line.substring(endIdx + openMathClose.length).isBlank()) {
                    openMathClose = null
                }
                i++
                continue
            }
            val firstNonWs = firstNonWhitespaceIndex(line)
            if (firstNonWs in 0..3) {
                val ch = line[firstNonWs]
                if (ch == '`' || ch == '~') {
                    val fence = matchCodeFence(line)
                    if (fence != null) {
                        openFence = fence
                        bodyLines.add(line)
                        i++
                        continue
                    }
                } else if (ch == '$' || ch == '\\') {
                    val trimmed = line.trim()
                    val openPair = when {
                        trimmed.startsWith("$$") -> "$$" to "$$"
                        trimmed.startsWith("\\[") -> "\\[" to "\\]"
                        else -> null
                    }
                    if (openPair != null) {
                        val afterOpen = trimmed.substring(openPair.first.length)
                        val sameLineEnd = findLatexDelimiter(afterOpen, 0, openPair.second)
                        if (sameLineEnd < 0) {
                            openMathClose = openPair.second
                        }
                        bodyLines.add(line)
                        i++
                        continue
                    }
                } else if (ch == '[') {
                    val fnMatch = FOOTNOTE_DEF_REGEX.matchEntire(line)
                    if (fnMatch != null) {
                        val label = fnMatch.groupValues[1]
                        val defLines = mutableListOf<String>()
                        val firstBody = fnMatch.groupValues[2].trimEnd()
                        if (firstBody.isNotEmpty()) defLines.add(firstBody)
                        i++
                        while (i < lines.size) {
                            val nextLine = lines[i]
                            if (nextLine.isBlank()) {
                                // Only consume blank line if followed by an indented continuation line
                                val peek = lines.getOrNull(i + 1)
                                if (peek != null && peek.isNotBlank() && leadingIndent(peek) >= 2) {
                                    defLines.add("")
                                    i++
                                    continue
                                }
                                break
                            }
                            if (leadingIndent(nextLine) >= 2) {
                                defLines.add(stripUpToIndent(nextLine, 4))
                                i++
                            } else {
                                break
                            }
                        }
                        if (defLines.isNotEmpty()) {
                            footnoteDefs[label] = defLines
                        }
                        continue
                    }
                    val refMatch = REF_LINK_DEF_REGEX.matchEntire(line)
                    if (refMatch != null) {
                        val refKey = refMatch.groupValues[1].trim().lowercase()
                        val rawDest = refMatch.groupValues[2].trim()
                        val safeDest = sanitizeUrl(rawDest, imageOnly = false)
                        if (refKey.isNotEmpty() && safeDest != null) {
                            refLinks.putIfAbsent(refKey, safeDest)
                            i++
                            continue
                        }
                    }
                }
            }
            bodyLines.add(line)
            i++
        }

        return DocumentDefinitions(bodyLines, refLinks, footnoteDefs)
    }

    private fun stripUpToIndent(line: String, maxSpaces: Int): String {
        var idx = 0
        var removed = 0
        while (idx < line.length && removed < maxSpaces) {
            val ch = line[idx]
            if (ch == ' ') {
                removed += 1
                idx++
            } else if (ch == '\t') {
                removed += 4
                idx++
            } else {
                break
            }
        }
        return line.substring(idx)
    }

    private fun parseUncached(source: String): List<MarkdownBlock> {
        val normalized = normalizeSource(source)
        val rawLines = normalized.split('\n')
        val defs = extractDocumentDefinitions(rawLines)
        val context = ParseContext(refLinks = defs.refLinks, footnoteDefs = defs.footnoteDefs)
        val rawBlocks = parseBlocks(defs.bodyLines, context).toMutableList()
        if (defs.footnoteDefs.isNotEmpty()) {
            val orderedLabels = LinkedHashSet<String>()
            orderedLabels.addAll(context.footnoteIndices.keys)
            orderedLabels.addAll(defs.footnoteDefs.keys)
            val footnoteItems = orderedLabels.mapNotNull { label ->
                val fnLines = defs.footnoteDefs[label] ?: return@mapNotNull null
                val displayIndex = context.footnoteIndices.getOrPut(label) { context.footnoteIndices.size + 1 }
                val fnBlocks = normalizeSpacers(parseBlocks(fnLines, context))
                if (fnBlocks.isEmpty()) null else MarkdownFootnoteItem(label, displayIndex, fnBlocks)
            }.sortedBy { it.displayIndex }
            if (footnoteItems.isNotEmpty()) {
                rawBlocks.add(MarkdownBlock.FootnoteSection(footnoteItems))
            }
        }
        return normalizeSpacers(rawBlocks)
    }

    fun stripMetadataLines(source: String): String {
        if (source.isEmpty()) return ""
        if ("[](" !in source) return source
        val normalized = normalizeSource(source)
        return normalized.split('\n')
            .filterNot { isMetadataLine(it.trim()) }
            .joinToString("\n")
    }

    fun sanitizeUrl(rawUrl: String, imageOnly: Boolean): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        val colonIdx = trimmed.indexOf(':')
        if (colonIdx <= 0 || colonIdx > 16) return null
        val schemeLower = trimmed.substring(0, colonIdx).lowercase()
        val allowed = if (imageOnly) ALLOWED_IMAGE_SCHEMES else ALLOWED_LINK_SCHEMES
        if (schemeLower !in allowed) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        return if (scheme in allowed) trimmed else null
    }

    fun isSafeTexColor(color: String): Boolean {
        val trimmed = color.trim()
        val len = trimmed.length
        if (len == 0) return false
        if (trimmed[0] == '#') {
            val hexLen = len - 1
            if (hexLen != 3 && hexLen != 4 && hexLen != 6 && hexLen != 8) return false
            for (i in 1 until len) {
                val c = trimmed[i]
                if (c !in '0'..'9' && c !in 'a'..'f' && c !in 'A'..'F') return false
            }
            return true
        }
        for (i in 0 until len) {
            val c = trimmed[i]
            if (c !in 'a'..'z' && c !in 'A'..'Z') return false
        }
        return true
    }

    fun parseTexNodes(expression: String, displayMode: Boolean = false): List<MarkdownTexNode> {
        if (expression.isEmpty()) return emptyList()
        return parseTexSlice(expression.trim(), displayMode = displayMode, depth = 0)
    }

    fun hasStructuralTexNodes(nodes: List<MarkdownTexNode>): Boolean {
        for (node in nodes) {
            when (node) {
                is MarkdownTexNode.Fraction,
                is MarkdownTexNode.Radical,
                is MarkdownTexNode.Matrix,
                is MarkdownTexNode.Delimited,
                is MarkdownTexNode.Accent,
                -> return true
                is MarkdownTexNode.Script -> {
                    if (node.limitsStyle) return true
                    if (hasStructuralTexNodes(node.base)) return true
                    if (node.superscript != null && hasStructuralTexNodes(node.superscript)) return true
                    if (node.subscript != null && hasStructuralTexNodes(node.subscript)) return true
                }
                is MarkdownTexNode.Styled -> {
                    if (hasStructuralTexNodes(node.children)) return true
                }
                is MarkdownTexNode.Text -> Unit
            }
        }
        return false
    }

    fun texNodesToPlainText(nodes: List<MarkdownTexNode>): String = buildString {
        nodes.forEach { node ->
            when (node) {
                is MarkdownTexNode.Text -> append(node.text)
                is MarkdownTexNode.Styled -> append(texNodesToPlainText(node.children))
                is MarkdownTexNode.Fraction -> {
                    val numText = texNodesToPlainText(node.numerator).trim()
                    val denText = texNodesToPlainText(node.denominator).trim()
                    if (!node.showBar) {
                        append(node.openDelimiter.ifEmpty { "(" })
                        append(numText)
                        append(", ")
                        append(denText)
                        append(node.closeDelimiter.ifEmpty { ")" })
                    } else {
                        val wrapNum = numText.contains(' ') || numText.contains('+') || numText.contains('-')
                        val wrapDen = denText.contains(' ') || denText.contains('+') || denText.contains('-')
                        append(if (wrapNum) "($numText)" else numText)
                        append('/')
                        append(if (wrapDen) "($denText)" else denText)
                    }
                }
                is MarkdownTexNode.Radical -> {
                    val idxText = node.index?.let { texNodesToPlainText(it).trim() }.orEmpty()
                    val inner = texNodesToPlainText(node.radicand).trim()
                    val prefix = if (idxText.isNotEmpty()) {
                        "${mapSuperscripts(idxText) ?: idxText}√"
                    } else {
                        "√"
                    }
                    append("$prefix($inner)")
                }
                is MarkdownTexNode.Script -> {
                    append(texNodesToPlainText(node.base))
                    node.subscript?.let { sub ->
                        val subPlain = texNodesToPlainText(sub).trim()
                        val mapped = mapSubscripts(subPlain)
                        if (mapped != null) {
                            append(mapped)
                        } else if (subPlain.isNotEmpty()) {
                            append(if (subPlain.length > 1) "_($subPlain)" else "_$subPlain")
                        }
                    }
                    node.superscript?.let { sup ->
                        val supPlain = texNodesToPlainText(sup).trim()
                        val mapped = mapSuperscripts(supPlain)
                        if (mapped != null) {
                            append(mapped)
                        } else if (supPlain.isNotEmpty()) {
                            append(if (supPlain.length > 1) "^($supPlain)" else "^$supPlain")
                        }
                    }
                }
                is MarkdownTexNode.Accent -> {
                    val bodyPlain = texNodesToPlainText(node.body)
                    val notePlain = node.annotation?.let { texNodesToPlainText(it).trim() }.orEmpty()
                    when (node.accent) {
                        MarkdownTexAccent.HAT, MarkdownTexAccent.WIDEHAT -> {
                            append(bodyPlain)
                            if (bodyPlain.length == 1) append('\u0302')
                        }
                        MarkdownTexAccent.BAR, MarkdownTexAccent.OVERLINE -> {
                            append(bodyPlain)
                            if (bodyPlain.length == 1) append('\u0304')
                        }
                        MarkdownTexAccent.VEC, MarkdownTexAccent.OVER_RIGHT_ARROW -> {
                            append(bodyPlain)
                            if (bodyPlain.length == 1) append('\u20D7')
                        }
                        MarkdownTexAccent.TILDE, MarkdownTexAccent.WIDETILDE -> {
                            append(bodyPlain)
                            if (bodyPlain.length == 1) append('\u0303')
                        }
                        MarkdownTexAccent.DOT -> {
                            append(bodyPlain)
                            if (bodyPlain.length == 1) append('\u0307')
                        }
                        MarkdownTexAccent.DDOT -> {
                            append(bodyPlain)
                            if (bodyPlain.length == 1) append('\u0308')
                        }
                        MarkdownTexAccent.OVERSET -> {
                            append(bodyPlain)
                            if (notePlain.isNotEmpty()) append("($notePlain)")
                        }
                        MarkdownTexAccent.UNDERSET -> {
                            append(bodyPlain)
                            if (notePlain.isNotEmpty()) append("_($notePlain)")
                        }
                        MarkdownTexAccent.OVERBRACE, MarkdownTexAccent.UNDERBRACE -> {
                            append(bodyPlain)
                            if (notePlain.isNotEmpty()) append(" ($notePlain)")
                        }
                        MarkdownTexAccent.UNDERLINE, MarkdownTexAccent.OVER_LEFT_ARROW, MarkdownTexAccent.CANCEL -> {
                            append(bodyPlain)
                        }
                    }
                }
                is MarkdownTexNode.Delimited -> {
                    append(node.open)
                    append(texNodesToPlainText(node.children))
                    append(node.close)
                }
                is MarkdownTexNode.Matrix -> {
                    if (node.openDelimiter.isNotEmpty()) append(node.openDelimiter)
                    node.rows.forEachIndexed { rIdx, row ->
                        if (rIdx > 0) append('\n')
                        row.forEachIndexed { cIdx, cell ->
                            if (cIdx > 0) append(if (node.alignment == MarkdownTexMatrixAlignment.ALIGNED) " " else ", ")
                            append(texNodesToPlainText(cell).trim())
                        }
                    }
                    if (node.closeDelimiter.isNotEmpty()) append(node.closeDelimiter)
                }
            }
        }
    }

    fun toPlainText(source: String): String {
        if (source.isEmpty()) return ""
        if (source.length <= MAX_CACHEABLE_SOURCE_LEN) {
            return plainTextCache.getOrPut(source) {
                val blocks = parse(source)
                if (blocks.isEmpty()) "" else blocksToPlainText(blocks).trim()
            }
        }
        val blocks = parse(source)
        if (blocks.isEmpty()) return ""
        return blocksToPlainText(blocks).trim()
    }

    private fun blocksToPlainText(blocks: List<MarkdownBlock>): String {
        val parts = mutableListOf<String>()
        for (block in blocks) {
            when (block) {
                is MarkdownBlock.Heading -> parts.add(inlinesToPlainText(block.inlines))
                is MarkdownBlock.Paragraph -> {
                    val text = block.lines.joinToString("\n") { inlinesToPlainText(it) }
                    if (text.isNotEmpty()) parts.add(text)
                }
                is MarkdownBlock.BlockQuote -> {
                    val quoted = blocksToPlainText(block.blocks)
                    if (quoted.isNotEmpty()) parts.add(quoted)
                }
                is MarkdownBlock.Alert -> {
                    val body = blocksToPlainText(block.blocks)
                    if (body.isNotEmpty()) {
                        parts.add("[${block.kind.displayLabel}] $body")
                    } else {
                        parts.add("[${block.kind.displayLabel}]")
                    }
                }
                is MarkdownBlock.Details -> {
                    val summary = inlinesToPlainText(block.summary).trim()
                    val body = blocksToPlainText(block.blocks)
                    val combined = listOf(summary, body).filter { it.isNotEmpty() }.joinToString("\n")
                    if (combined.isNotEmpty()) parts.add(combined)
                }
                is MarkdownBlock.BulletList -> {
                    val itemsText = listToPlainText(block)
                    if (itemsText.isNotEmpty()) parts.add(itemsText)
                }
                is MarkdownBlock.CodeBlock -> {
                    if (block.code.isNotEmpty()) parts.add(block.code)
                }
                is MarkdownBlock.MermaidDiagram -> {
                    if (block.code.isNotEmpty()) parts.add(block.code)
                }
                is MarkdownBlock.HorizontalRule -> Unit
                is MarkdownBlock.Spacer -> Unit
                is MarkdownBlock.DisplayMath -> {
                    val mathText = texNodesToPlainText(block.nodes).trim()
                    if (mathText.isNotEmpty()) parts.add(mathText)
                }
                is MarkdownBlock.Table -> {
                    val rows = mutableListOf<String>()
                    if (block.headers.isNotEmpty()) {
                        rows.add(block.headers.joinToString(" | ") { inlinesToPlainText(it) })
                    }
                    block.rows.forEach { row ->
                        rows.add(row.joinToString(" | ") { inlinesToPlainText(it) })
                    }
                    val tableText = rows.filter { it.isNotBlank() }.joinToString("\n")
                    if (tableText.isNotEmpty()) parts.add(tableText)
                }
                is MarkdownBlock.FootnoteSection -> {
                    val fnLines = block.items.mapNotNull { item ->
                        val body = blocksToPlainText(item.blocks).trim()
                        if (body.isNotEmpty()) "[${item.displayIndex}] $body" else null
                    }
                    if (fnLines.isNotEmpty()) parts.add(fnLines.joinToString("\n"))
                }
            }
        }
        return parts.filter { it.isNotBlank() }.joinToString("\n")
    }

    private fun listToPlainText(list: MarkdownBlock.BulletList): String {
        val lines = mutableListOf<String>()
        list.items.forEachIndexed { idx, item ->
            val prefix = when {
                item.checked == true -> "☑ "
                item.checked == false -> "☐ "
                list.ordered -> "${list.startNumber + idx}. "
                else -> "• "
            }
            val body = item.lines.joinToString(" ") { inlinesToPlainText(it) }.trim()
            if (body.isNotEmpty()) lines.add("$prefix$body")
            item.nestedLists.forEach { nested ->
                val nestedText = listToPlainText(nested)
                if (nestedText.isNotEmpty()) lines.add(nestedText)
            }
        }
        return lines.joinToString("\n")
    }

    private fun inlinesToPlainText(inlines: List<MarkdownInline>): String = buildString {
        inlines.forEach { inline ->
            when (inline) {
                is MarkdownInline.Text -> append(inline.text)
                is MarkdownInline.Code -> append(inline.code)
                is MarkdownInline.Bold -> append(inlinesToPlainText(inline.children))
                is MarkdownInline.BoldUnderline -> append(inlinesToPlainText(inline.children))
                is MarkdownInline.Italic -> append(inlinesToPlainText(inline.children))
                is MarkdownInline.BoldItalic -> append(inlinesToPlainText(inline.children))
                is MarkdownInline.Strikethrough -> append(inlinesToPlainText(inline.children))
                is MarkdownInline.Underline -> append(inlinesToPlainText(inline.children))
                is MarkdownInline.Highlight -> append(inlinesToPlainText(inline.children))
                is MarkdownInline.Spoiler -> append(inlinesToPlainText(inline.children))
                is MarkdownInline.Subscript -> {
                    val plain = inlinesToPlainText(inline.children)
                    append(mapSubscripts(plain) ?: plain)
                }
                is MarkdownInline.Superscript -> {
                    val plain = inlinesToPlainText(inline.children)
                    append(mapSuperscripts(plain) ?: plain)
                }
                is MarkdownInline.KeyboardKey -> append("[${inline.text}]")
                is MarkdownInline.FootnoteRef -> append("[${inline.displayIndex}]")
                MarkdownInline.LineBreak -> append('\n')
                is MarkdownInline.Link -> append(inlinesToPlainText(inline.label))
                is MarkdownInline.Image -> {
                    val alt = inline.alt.trim()
                    append(if (alt.isNotEmpty() && !alt.equals("img", ignoreCase = true)) "[$alt]" else "[图片]")
                }
                is MarkdownInline.InlineMath -> append(texNodesToPlainText(inline.nodes))
                is MarkdownInline.Mention -> append(inline.display)
                is MarkdownInline.Face -> append("[${inline.label}]")
            }
        }
    }

    private fun normalizeSource(source: String): String {
        var hasCr = false
        var hasNul = false
        for (i in 0 until source.length) {
            val ch = source[i]
            if (ch == '\r') hasCr = true
            else if (ch == '\u0000') hasNul = true
        }
        if (!hasCr && !hasNul) return source
        var out = source
        if (hasCr) {
            out = out.replace("\r\n", "\n").replace('\r', '\n')
        }
        if (hasNul) {
            out = out.replace("\u0000", "")
        }
        return out
    }

    private fun normalizeSpacers(blocks: List<MarkdownBlock>): List<MarkdownBlock> {
        val out = mutableListOf<MarkdownBlock>()
        for (block in blocks) {
            if (block is MarkdownBlock.Spacer) {
                if (out.isEmpty() || out.last() is MarkdownBlock.Spacer) continue
            }
            out.add(block)
        }
        while (out.lastOrNull() is MarkdownBlock.Spacer) {
            out.removeAt(out.lastIndex)
        }
        return out
    }

    private fun parseBlocks(lines: List<String>, context: ParseContext = ParseContext()): List<MarkdownBlock> {
        val result = mutableListOf<MarkdownBlock>()
        var index = 0

        while (index < lines.size) {
            val line = lines[index]
            val firstNonWsIdx = firstNonWhitespaceIndex(line)
            if (firstNonWsIdx < 0) {
                result.add(MarkdownBlock.Spacer)
                index++
                continue
            }
            val firstChar = line[firstNonWsIdx]
            val trimmed = if (firstNonWsIdx == 0 && !line[line.lastIndex].isWhitespace()) line else line.trim()

            if (firstChar == '[' && isMetadataLine(trimmed)) {
                index++
                continue
            }

            if (firstChar == '<' && firstNonWsIdx <= 3) {
                val details = tryReadDetailsBlock(lines, index, context)
                if (details != null) {
                    result.add(
                        MarkdownBlock.Details(
                            summary = details.summary,
                            blocks = normalizeSpacers(parseBlocks(details.bodyLines, context)),
                            initiallyOpen = details.initiallyOpen,
                        ),
                    )
                    index = details.nextIndex
                    continue
                }
            }

            if (firstChar == '$' || firstChar == '\\') {
                val displayMath = readDisplayMathBlock(lines, index)
                if (displayMath != null) {
                    result.add(
                        MarkdownBlock.DisplayMath(
                            nodes = parseTexNodes(displayMath.first, displayMode = true),
                            rawExpression = displayMath.first,
                        ),
                    )
                    index = displayMath.second
                    continue
                }
            }

            if (firstChar == '#' && firstNonWsIdx <= 3) {
                val headingMatch = HEADING_REGEX.matchEntire(line)
                if (headingMatch != null) {
                    val level = headingMatch.groupValues[1].length
                    result.add(
                        MarkdownBlock.Heading(
                            level = level,
                            inlines = parseInlines(headingMatch.groupValues[2], context),
                        ),
                    )
                    index++
                    continue
                }
            }

            if ((firstChar == '*' || firstChar == '-' || firstChar == '_') && firstNonWsIdx <= 3 &&
                HORIZONTAL_RULE_REGEX.matches(line)
            ) {
                result.add(MarkdownBlock.HorizontalRule)
                index++
                continue
            }

            if ((firstChar == '`' || firstChar == '~') && firstNonWsIdx <= 3) {
                val fence = matchCodeFence(line)
                if (fence != null) {
                    val codeLines = mutableListOf<String>()
                    index++
                    while (index < lines.size && !isClosingCodeFence(lines[index], fence)) {
                        codeLines.add(lines[index])
                        index++
                    }
                    if (index < lines.size) index++
                    val codeBody = codeLines.joinToString("\n")
                    if (MarkdownCodeHighlighter.isMermaidLanguage(fence.language)) {
                        result.add(MarkdownBlock.MermaidDiagram(code = codeBody))
                    } else {
                        result.add(MarkdownBlock.CodeBlock(language = fence.language, code = codeBody))
                    }
                    continue
                }
            }

            if (firstChar == '>') {
                val quoteLines = mutableListOf<String>()
                while (index < lines.size && isBlockQuoteLine(lines[index])) {
                    quoteLines.add(stripBlockQuotePrefix(lines[index]))
                    index++
                }
                result.add(parseBlockQuoteOrAlert(quoteLines, context))
                continue
            }

            if ((firstChar == '-' || firstChar == '+' || firstChar == '*' || firstChar in '0'..'9') &&
                matchListLine(line) != null
            ) {
                val (listBlock, nextIndex) = parseList(lines, index, context)
                result.add(listBlock)
                index = nextIndex
                continue
            }

            if (index + 1 < lines.size && '|' in line) {
                val tableMatch = tryParseTable(lines, index, context)
                if (tableMatch != null) {
                    result.add(tableMatch.first)
                    index = tableMatch.second
                    continue
                }
            }

            if (index + 1 < lines.size && SETEXT_H1_REGEX.matches(lines[index + 1]) && trimmed.any { it.isLetterOrDigit() }) {
                result.add(MarkdownBlock.Heading(level = 1, inlines = parseInlines(trimmed, context)))
                index += 2
                continue
            }

            val paragraphLines = mutableListOf<String>()
            while (index < lines.size && firstNonWhitespaceIndex(lines[index]) >= 0 && !isBlockStart(lines, index)) {
                if (paragraphLines.isNotEmpty() && index + 1 < lines.size && SETEXT_H1_REGEX.matches(lines[index + 1])) {
                    break
                }
                val curTrimmed = lines[index].trim()
                if (curTrimmed[0] != '[' || !isMetadataLine(curTrimmed)) {
                    paragraphLines.add(curTrimmed)
                }
                index++
                if (index < lines.size && SETEXT_H1_REGEX.matches(lines[index])) {
                    break
                }
            }
            if (paragraphLines.size == 1 && index < lines.size && SETEXT_H1_REGEX.matches(lines[index])) {
                result.add(MarkdownBlock.Heading(level = 1, inlines = parseInlines(paragraphLines[0], context)))
                index++
                continue
            }
            if (paragraphLines.isEmpty()) {
                paragraphLines.add(trimmed)
                index++
            }
            result.add(MarkdownBlock.Paragraph(lines = parseParagraphLines(paragraphLines, context)))
        }

        return result
    }

    private fun parseBlockQuoteOrAlert(quoteLines: List<String>, context: ParseContext): MarkdownBlock {
        val firstNonBlankIdx = quoteLines.indexOfFirst { it.isNotBlank() }
        if (firstNonBlankIdx >= 0) {
            val alertMatch = GITHUB_ALERT_HEADER_REGEX.matchEntire(quoteLines[firstNonBlankIdx])
            if (alertMatch != null) {
                val kind = when (alertMatch.groupValues[1].uppercase()) {
                    "NOTE" -> MarkdownAlertKind.NOTE
                    "TIP" -> MarkdownAlertKind.TIP
                    "IMPORTANT" -> MarkdownAlertKind.IMPORTANT
                    "WARNING" -> MarkdownAlertKind.WARNING
                    "CAUTION" -> MarkdownAlertKind.CAUTION
                    else -> null
                }
                if (kind != null) {
                    val bodyLines = mutableListOf<String>()
                    val trailingOnHeader = alertMatch.groupValues[2].trim()
                    if (trailingOnHeader.isNotEmpty()) {
                        bodyLines.add(trailingOnHeader)
                    }
                    for (j in (firstNonBlankIdx + 1) until quoteLines.size) {
                        bodyLines.add(quoteLines[j])
                    }
                    return MarkdownBlock.Alert(
                        kind = kind,
                        blocks = normalizeSpacers(parseBlocks(bodyLines, context)),
                    )
                }
            }
        }
        return MarkdownBlock.BlockQuote(normalizeSpacers(parseBlocks(quoteLines, context)))
    }

    private fun tryReadDetailsBlock(
        lines: List<String>,
        start: Int,
        context: ParseContext = ParseContext(),
    ): DetailsBlockMatch? {
        val openMatch = DETAILS_OPEN_REGEX.matchEntire(lines[start]) ?: return null
        val initiallyOpen = openMatch.groupValues[1].isNotEmpty()
        val collected = mutableListOf<String>()
        val firstRemainder = openMatch.groupValues[2]

        // Single-line <details><summary>...</summary>...</details>
        val firstClose = DETAILS_CLOSE_REGEX.find(firstRemainder)
        if (firstClose != null) {
            collected.add(firstRemainder.substring(0, firstClose.range.first))
            return buildDetailsBlockMatch(collected, initiallyOpen, start + 1, context)
        }
        if (firstRemainder.isNotBlank()) {
            collected.add(firstRemainder)
        }

        var depth = 1
        var i = start + 1
        var closed = false
        while (i < lines.size) {
            val cur = lines[i]
            if (DETAILS_OPEN_REGEX.matches(cur)) {
                depth++
                collected.add(cur)
                i++
                continue
            }
            val closeMatch = DETAILS_CLOSE_REGEX.find(cur)
            if (closeMatch != null) {
                depth--
                if (depth == 0) {
                    val beforeClose = cur.substring(0, closeMatch.range.first)
                    if (beforeClose.isNotBlank()) {
                        collected.add(beforeClose)
                    }
                    closed = true
                    i++
                    break
                }
            }
            collected.add(cur)
            i++
        }
        if (!closed) return null
        return buildDetailsBlockMatch(collected, initiallyOpen, i, context)
    }

    private fun buildDetailsBlockMatch(
        innerLines: List<String>,
        initiallyOpen: Boolean,
        nextIndex: Int,
        context: ParseContext,
    ): DetailsBlockMatch {
        val joined = innerLines.joinToString("\n")
        val summaryMatch = SUMMARY_PAIR_REGEX.find(joined)
        val summaryInlines: List<MarkdownInline>
        val bodySource: String
        if (summaryMatch != null) {
            val rawSummary = summaryMatch.groupValues[1].trim()
            summaryInlines = if (rawSummary.isNotEmpty()) {
                parseInlines(rawSummary, context)
            } else {
                listOf(MarkdownInline.Text("详情"))
            }
            bodySource = (joined.substring(0, summaryMatch.range.first) + "\n" + joined.substring(summaryMatch.range.last + 1)).trim()
        } else {
            summaryInlines = listOf(MarkdownInline.Text("详情"))
            bodySource = joined.trim()
        }
        val bodyLines = if (bodySource.isEmpty()) emptyList() else bodySource.split('\n')
        return DetailsBlockMatch(
            summary = summaryInlines,
            bodyLines = bodyLines,
            initiallyOpen = initiallyOpen,
            nextIndex = nextIndex,
        )
    }

    private fun parseList(
        lines: List<String>,
        start: Int,
        context: ParseContext = ParseContext(),
    ): Pair<MarkdownBlock.BulletList, Int> {
        val first = matchListLine(lines[start])!!
        val items = mutableListOf<MarkdownListItem>()
        var index = start

        while (index < lines.size) {
            val current = matchListLine(lines[index]) ?: break
            if (current.indent != first.indent || current.ordered != first.ordered) break

            val taskMatch = if (!first.ordered) TASK_LIST_PREFIX_REGEX.matchEntire(current.content) else null
            val checked = taskMatch?.groupValues?.get(1)?.let { it.equals("x", ignoreCase = true) }
            val firstLineContent = taskMatch?.groupValues?.get(2) ?: current.content
            val rawItemLines = mutableListOf(firstLineContent)
            val nestedLists = mutableListOf<MarkdownBlock.BulletList>()
            index++

            while (index < lines.size) {
                val nested = matchListLine(lines[index])
                if (nested != null && nested.indent > first.indent) {
                    val (nestedList, nextIdx) = parseList(lines, index, context)
                    nestedLists.add(nestedList)
                    index = nextIdx
                    continue
                }
                if (nested != null || lines[index].trim().isEmpty() || leadingIndent(lines[index]) <= first.indent) {
                    break
                }
                val contTrimmed = lines[index].trim()
                if (!isMetadataLine(contTrimmed)) {
                    rawItemLines.add(contTrimmed)
                }
                index++
            }

            items.add(
                MarkdownListItem(
                    lines = parseParagraphLines(rawItemLines, context),
                    nestedLists = nestedLists,
                    checked = checked,
                ),
            )
        }

        return MarkdownBlock.BulletList(
            ordered = first.ordered,
            startNumber = first.startNumber,
            items = items,
        ) to index
    }

    private fun tryParseTable(
        lines: List<String>,
        start: Int,
        context: ParseContext = ParseContext(),
    ): Pair<MarkdownBlock.Table, Int>? {
        if (start + 1 >= lines.size) return null
        val headerLine = lines[start]
        val delimLine = lines[start + 1]
        if ('|' !in headerLine) return null
        if (!TABLE_DELIMITER_REGEX.matches(delimLine)) return null

        val headerCells = splitTableRow(headerLine)
        if (headerCells.isEmpty()) return null
        val delimCells = splitTableRow(delimLine)
        if (delimCells.isEmpty() || delimCells.any { !TABLE_DELIMITER_CELL_REGEX.matches(it) }) return null

        val columnCount = headerCells.size
        val headers = headerCells.map { parseInlines(it, context) }
        val alignments = List(columnCount) { col ->
            val raw = delimCells.getOrNull(col)?.trim().orEmpty()
            val leftColon = raw.startsWith(':')
            val rightColon = raw.endsWith(':')
            when {
                leftColon && rightColon -> MarkdownTableAlignment.CENTER
                rightColon -> MarkdownTableAlignment.RIGHT
                else -> MarkdownTableAlignment.LEFT
            }
        }
        val rows = mutableListOf<List<List<MarkdownInline>>>()
        var index = start + 2

        while (index < lines.size) {
            val rowLine = lines[index]
            if (rowLine.trim().isEmpty() || '|' !in rowLine) break
            if (isBlockStart(lines, index)) break
            val rawCells = splitTableRow(rowLine)
            val normalizedRow = List(columnCount) { col ->
                val raw = rawCells.getOrNull(col).orEmpty()
                parseInlines(raw, context)
            }
            rows.add(normalizedRow)
            index++
        }

        return MarkdownBlock.Table(headers = headers, rows = rows, alignments = alignments) to index
    }

    private fun splitTableRow(line: String): List<String> {
        var trimmed = line.trim()
        if (trimmed.startsWith('|')) trimmed = trimmed.substring(1)
        if (trimmed.endsWith('|') && !trimmed.endsWith("\\|")) {
            trimmed = trimmed.substring(0, trimmed.length - 1)
        }
        val cells = mutableListOf<String>()
        val current = StringBuilder()
        var i = 0
        var inCodeFenceLen = 0
        while (i < trimmed.length) {
            val ch = trimmed[i]
            if (ch == '`') {
                var ticks = 0
                while (i + ticks < trimmed.length && trimmed[i + ticks] == '`') ticks++
                if (inCodeFenceLen == 0) {
                    inCodeFenceLen = ticks
                } else if (ticks == inCodeFenceLen) {
                    inCodeFenceLen = 0
                }
                repeat(ticks) { current.append('`') }
                i += ticks
                continue
            }
            if (ch == '\\' && i + 1 < trimmed.length && trimmed[i + 1] == '|') {
                current.append('|')
                i += 2
                continue
            }
            if (ch == '|' && inCodeFenceLen == 0) {
                cells.add(current.toString().trim())
                current.clear()
                i++
                continue
            }
            current.append(ch)
            i++
        }
        cells.add(current.toString().trim())
        return cells
    }

    private fun parseParagraphLines(
        paragraphLines: List<String>,
        context: ParseContext,
    ): List<List<MarkdownInline>> {
        if (paragraphLines.isEmpty()) return emptyList()
        if (paragraphLines.size == 1) return listOf(parseInlines(paragraphLines[0], context))
        val joined = paragraphLines.joinToString("\n")
        val parsed = parseInlines(joined, context)
        return splitInlinesByNewline(parsed)
    }

    private fun splitInlinesByNewline(inlines: List<MarkdownInline>): List<List<MarkdownInline>> {
        val lines = mutableListOf(mutableListOf<MarkdownInline>())
        for (inline in inlines) {
            val parts = splitSingleInlineByNewline(inline)
            for (pIdx in parts.indices) {
                if (pIdx > 0) {
                    lines.add(mutableListOf())
                }
                if (parts[pIdx].isNotEmpty()) {
                    appendCoalesced(lines.last(), parts[pIdx])
                }
            }
        }
        return lines
    }

    private fun splitSingleInlineByNewline(inline: MarkdownInline): List<List<MarkdownInline>> = when (inline) {
        is MarkdownInline.Text -> {
            if ('\n' !in inline.text) {
                listOf(listOf(inline))
            } else {
                inline.text.split('\n').map { seg ->
                    if (seg.isEmpty()) emptyList() else listOf(MarkdownInline.Text(seg))
                }
            }
        }
        is MarkdownInline.Code -> {
            if ('\n' !in inline.code) {
                listOf(listOf(inline))
            } else {
                inline.code.split('\n').map { seg ->
                    if (seg.isEmpty()) emptyList() else listOf(MarkdownInline.Code(seg))
                }
            }
        }
        is MarkdownInline.Bold -> splitWrappedInline(inline, inline.children) { MarkdownInline.Bold(it) }
        is MarkdownInline.BoldUnderline -> splitWrappedInline(inline, inline.children) { MarkdownInline.BoldUnderline(it) }
        is MarkdownInline.Italic -> splitWrappedInline(inline, inline.children) { MarkdownInline.Italic(it) }
        is MarkdownInline.BoldItalic -> splitWrappedInline(inline, inline.children) { MarkdownInline.BoldItalic(it) }
        is MarkdownInline.Strikethrough -> splitWrappedInline(inline, inline.children) { MarkdownInline.Strikethrough(it) }
        is MarkdownInline.Underline -> splitWrappedInline(inline, inline.children) { MarkdownInline.Underline(it) }
        is MarkdownInline.Highlight -> splitWrappedInline(inline, inline.children) { MarkdownInline.Highlight(it) }
        is MarkdownInline.Spoiler -> splitWrappedInline(inline, inline.children) { MarkdownInline.Spoiler(it) }
        is MarkdownInline.Subscript -> splitWrappedInline(inline, inline.children) { MarkdownInline.Subscript(it) }
        is MarkdownInline.Superscript -> splitWrappedInline(inline, inline.children) { MarkdownInline.Superscript(it) }
        is MarkdownInline.Link -> splitWrappedInline(inline, inline.label) { MarkdownInline.Link(it, inline.url) }
        else -> listOf(listOf(inline))
    }

    private inline fun splitWrappedInline(
        original: MarkdownInline,
        children: List<MarkdownInline>,
        wrap: (List<MarkdownInline>) -> MarkdownInline,
    ): List<List<MarkdownInline>> {
        val childLines = splitInlinesByNewline(children)
        if (childLines.size == 1) return listOf(listOf(original))
        return childLines.map { lineChildren ->
            if (lineChildren.isEmpty()) emptyList() else listOf(wrap(lineChildren))
        }
    }

    private fun hasInlineTrigger(source: String): Boolean {
        for (i in 0 until source.length) {
            when (source[i]) {
                '$', '\\', '`', '!', '[', '<', '*', '_', '~', '=', '|', '+' -> return true
                ':' -> {
                    if (i >= 4 && source.regionMatches(i - 4, "http://", 0, 7, ignoreCase = true)) return true
                    if (i >= 5 && source.regionMatches(i - 5, "https://", 0, 8, ignoreCase = true)) return true
                }
            }
        }
        return false
    }

    fun parseInlines(source: String): List<MarkdownInline> = parseInlines(source, ParseContext())

    private fun parseInlines(source: String, context: ParseContext): List<MarkdownInline> {
        if (source.isEmpty()) return emptyList()
        if (!hasInlineTrigger(source)) return listOf(MarkdownInline.Text(source))
        val result = ArrayList<MarkdownInline>(4)
        val textBuf = StringBuilder(minOf(source.length, 128))
        var index = 0
        val len = source.length

        fun flushText() {
            if (textBuf.isNotEmpty()) {
                val str = textBuf.toString()
                textBuf.setLength(0)
                val last = result.lastOrNull()
                if (last is MarkdownInline.Text) {
                    result[result.lastIndex] = MarkdownInline.Text(last.text + str)
                } else {
                    result.add(MarkdownInline.Text(str))
                }
            }
        }

        while (index < len) {
            val ch = source[index]
            when (ch) {
                '$' -> {
                    val inlineMath = readInlineLatexMath(source, index)
                    if (inlineMath != null) {
                        flushText()
                        result.add(
                            MarkdownInline.InlineMath(
                                nodes = parseTexNodes(inlineMath.expression, displayMode = false),
                                rawExpression = inlineMath.expression,
                            ),
                        )
                        index = inlineMath.end
                        continue
                    }
                    // Unmatched `$$` must remain literal instead of letting the second `$` start inline math.
                    if (index + 1 < len && source[index + 1] == '$') {
                        textBuf.append("$$")
                        index += 2
                        continue
                    }
                }
                '\\' -> {
                    if (index + 1 < len) {
                        val nextCh = source[index + 1]
                        if (nextCh == '(') {
                            val inlineMath = readParenthesizedLatexMath(source, index)
                            if (inlineMath != null) {
                                flushText()
                                result.add(
                                    MarkdownInline.InlineMath(
                                        nodes = parseTexNodes(inlineMath.expression, displayMode = false),
                                        rawExpression = inlineMath.expression,
                                    ),
                                )
                                index = inlineMath.end
                                continue
                            }
                        }
                        if (isAsciiPunctuation(nextCh)) {
                            textBuf.append(nextCh)
                            index += 2
                            continue
                        }
                    }
                }
                '`' -> {
                    val codeMatch = readInlineCode(source, index)
                    if (codeMatch != null) {
                        flushText()
                        result.add(MarkdownInline.Code(codeMatch.first))
                        index = codeMatch.second
                        continue
                    }
                }
                '!' -> {
                    if (index + 1 < len && source[index + 1] == '[') {
                        val imageLink = readMarkdownLink(source, index, isImage = true)
                        if (imageLink != null) {
                            flushText()
                            val dimMatch = if ('#' in imageLink.label) IMAGE_DIMENSIONS_REGEX.find(imageLink.label) else null
                            val alt = if (dimMatch != null) {
                                imageLink.label.substring(0, dimMatch.range.first).trim()
                            } else {
                                imageLink.label
                            }
                            val widthPx = dimMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
                            val heightPx = dimMatch?.groupValues?.getOrNull(2)?.toIntOrNull()
                            val safeUrl = sanitizeUrl(imageLink.destination, imageOnly = true)
                            if (safeUrl != null) {
                                result.add(
                                    MarkdownInline.Image(
                                        alt = alt,
                                        url = safeUrl,
                                        widthPx = widthPx,
                                        heightPx = heightPx,
                                    ),
                                )
                            } else if (alt.isNotEmpty()) {
                                textBuf.append(alt)
                            }
                            index = imageLink.end
                            continue
                        }
                    }
                }
                '[' -> {
                    val face = readFace(source, index)
                    if (face != null) {
                        flushText()
                        result.add(face.first)
                        index = face.second
                        continue
                    }
                    if (context.footnoteDefs.isNotEmpty() && index + 1 < len && source[index + 1] == '^') {
                        val fnRef = FOOTNOTE_REF_REGEX.matchAt(source, index)
                        if (fnRef != null) {
                            val label = fnRef.groupValues[1]
                            val displayIndex = context.registerFootnoteRef(label)
                            if (displayIndex != null) {
                                flushText()
                                result.add(MarkdownInline.FootnoteRef(label = label, displayIndex = displayIndex))
                                index = fnRef.range.last + 1
                                continue
                            }
                        }
                    }
                    val link = readMarkdownLink(source, index, isImage = false)
                    if (link != null) {
                        flushText()
                        val labelInlines = parseInlines(link.label, context)
                        val safeUrl = sanitizeUrl(link.destination, imageOnly = false)
                        if (safeUrl != null) {
                            result.add(MarkdownInline.Link(label = labelInlines, url = safeUrl))
                        } else {
                            appendCoalesced(result, labelInlines)
                        }
                        index = link.end
                        continue
                    }
                    if (context.refLinks.isNotEmpty()) {
                        val refLink = readReferenceLink(source, index, context.refLinks)
                        if (refLink != null) {
                            flushText()
                            result.add(
                                MarkdownInline.Link(
                                    label = parseInlines(refLink.label, context),
                                    url = refLink.url,
                                ),
                            )
                            index = refLink.end
                            continue
                        }
                    }
                }
                '<' -> {
                    val mention = readMention(source, index)
                    if (mention != null) {
                        flushText()
                        result.add(mention.first)
                        index = mention.second
                        continue
                    }
                    val brMatch = BR_TAG_REGEX.matchAt(source, index)
                    if (brMatch != null) {
                        flushText()
                        result.add(MarkdownInline.LineBreak)
                        index = brMatch.range.last + 1
                        continue
                    }
                    val htmlInline = readInlineHtmlTag(source, index)
                    if (htmlInline != null) {
                        flushText()
                        when (htmlInline.tag) {
                            "kbd" -> if (htmlInline.inner.isNotBlank()) {
                                result.add(MarkdownInline.KeyboardKey(htmlInline.inner.trim()))
                            }
                            "code" -> result.add(MarkdownInline.Code(htmlInline.inner))
                            "mark" -> result.add(MarkdownInline.Highlight(parseInlines(htmlInline.inner, context)))
                            "sub" -> result.add(MarkdownInline.Subscript(parseInlines(htmlInline.inner, context)))
                            "sup" -> result.add(MarkdownInline.Superscript(parseInlines(htmlInline.inner, context)))
                            "u", "ins" -> result.add(MarkdownInline.Underline(parseInlines(htmlInline.inner, context)))
                            "del", "s" -> result.add(MarkdownInline.Strikethrough(parseInlines(htmlInline.inner, context)))
                            "b", "strong" -> result.add(MarkdownInline.Bold(parseInlines(htmlInline.inner, context)))
                            "i", "em" -> result.add(MarkdownInline.Italic(parseInlines(htmlInline.inner, context)))
                        }
                        index = htmlInline.end
                        continue
                    }
                    val end = source.indexOf('>', index + 1)
                    if (end > index + 1) {
                        val dest = source.substring(index + 1, end)
                        val safeDest = sanitizeUrl(dest, imageOnly = false)
                        if (safeDest != null) {
                            flushText()
                            result.add(
                                MarkdownInline.Link(
                                    label = listOf(MarkdownInline.Text(dest)),
                                    url = safeDest,
                                ),
                            )
                            index = end + 1
                            continue
                        }
                        if (EMAIL_AUTOLINK_REGEX.matches(dest)) {
                            flushText()
                            result.add(
                                MarkdownInline.Link(
                                    label = listOf(MarkdownInline.Text(dest)),
                                    url = "mailto:$dest",
                                ),
                            )
                            index = end + 1
                            continue
                        }
                    }
                }
                'h', 'H' -> {
                    val bareUrl = readBareUrl(source, index)
                    if (bareUrl != null) {
                        flushText()
                        result.add(
                            MarkdownInline.Link(
                                label = listOf(MarkdownInline.Text(bareUrl)),
                                url = bareUrl,
                            ),
                        )
                        index += bareUrl.length
                        continue
                    }
                }
                '*', '_', '~', '=', '|', '+' -> {
                    val formatted = matchFormatting(source, index, context)
                    if (formatted != null) {
                        flushText()
                        result.add(formatted.first)
                        index = formatted.second
                        continue
                    }
                }
            }

            textBuf.append(ch)
            index++
        }

        flushText()
        return result
    }

    private fun readInlineHtmlTag(source: String, start: Int): InlineHtmlMatch? {
        val openMatch = INLINE_HTML_OPEN_REGEX.matchAt(source, start) ?: return null
        val tag = openMatch.groupValues[1].lowercase()
        val contentStart = openMatch.range.last + 1
        val closeToken = "</$tag>"
        // Support nested same-tag pairs (e.g. <sup>a<sup>b</sup></sup>) while scanning case-insensitively.
        var depth = 1
        var cursor = contentStart
        while (cursor < source.length) {
            if (source[cursor] == '<') {
                if (source.regionMatches(cursor, closeToken, 0, closeToken.length, ignoreCase = true)) {
                    depth--
                    if (depth == 0) {
                        return InlineHtmlMatch(
                            tag = tag,
                            inner = source.substring(contentStart, cursor),
                            end = cursor + closeToken.length,
                        )
                    }
                    cursor += closeToken.length
                    continue
                }
                val nestedOpen = INLINE_HTML_OPEN_REGEX.matchAt(source, cursor)
                if (nestedOpen != null && nestedOpen.groupValues[1].equals(tag, ignoreCase = true)) {
                    depth++
                    cursor = nestedOpen.range.last + 1
                    continue
                }
            }
            cursor++
        }
        return null
    }

    private fun readReferenceLink(
        source: String,
        start: Int,
        refLinks: Map<String, String>,
    ): ReferenceLinkMatch? {
        if (start >= source.length || source[start] != '[') return null
        var bracketDepth = 1
        var labelEnd = -1
        var scan = start + 1
        while (scan < source.length) {
            val ch = source[scan]
            if (ch == '\\') {
                scan += 2
                continue
            }
            if (ch == '[') {
                bracketDepth++
            } else if (ch == ']') {
                bracketDepth--
                if (bracketDepth == 0) {
                    labelEnd = scan
                    break
                }
            }
            scan++
        }
        if (labelEnd <= start + 1) return null
        val label = source.substring(start + 1, labelEnd)
        if (labelEnd + 1 < source.length && source[labelEnd + 1] == '[') {
            val refClose = source.indexOf(']', labelEnd + 2)
            if (refClose > labelEnd + 1) {
                val rawRef = source.substring(labelEnd + 2, refClose).trim()
                val key = (if (rawRef.isEmpty()) label else rawRef).trim().lowercase()
                val url = refLinks[key] ?: return null
                return ReferenceLinkMatch(label = label, url = url, end = refClose + 1)
            }
        }
        return null
    }

    private fun appendCoalesced(target: MutableList<MarkdownInline>, items: List<MarkdownInline>) {
        items.forEach { item ->
            val last = target.lastOrNull()
            if (item is MarkdownInline.Text && last is MarkdownInline.Text) {
                target[target.lastIndex] = MarkdownInline.Text(last.text + item.text)
            } else {
                target.add(item)
            }
        }
    }

    private data class RawFormatMatch(
        val format: FormatDelimiter,
        val delimiter: String,
        val inner: String,
        val end: Int,
    )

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

    private fun matchFormatting(
        source: String,
        index: Int,
        context: ParseContext = ParseContext(),
    ): Pair<MarkdownInline, Int>? {
        val raw = matchFormattingRaw(source, index) ?: return null
        return raw.format.wrap(parseInlines(raw.inner, context)) to raw.end
    }

    private fun matchFormattingRaw(source: String, index: Int): RawFormatMatch? {
        val ch = source[index]
        if (ch == '*') {
            return matchStarFormattingRaw(source, index)
        }
        for (format in INLINE_FORMATS) {
            val delim = format.delimiter
            if (delim[0] != ch || !source.startsWith(delim, index)) continue
            val delimChar = delim[0]
            val contentStart = index + delim.length
            if (contentStart >= source.length) continue
            // CommonMark flanking rule: opening delimiter cannot be immediately followed by whitespace.
            if (source[contentStart].isWhitespace()) continue

            if (delimChar == '_') {
                if (index > 0 && (isNonCjkWordChar(source[index - 1]) || source[index - 1] == '_' || source[index - 1] in EMOTICON_ADJACENT_CHARS)) {
                    continue
                }
                if (source[contentStart] == '_') continue
            } else if (delimChar == '~') {
                // Only exact `~~...~~` matches strikethrough; 3+ tildes (`~~~`) remain literal waves.
                if ((index > 0 && source[index - 1] == '~') || source[contentStart] == '~') continue
            } else if (delimChar == '+') {
                // Only exact `++...++` matches underline; protect `+++`, `c++`, `i++`, `a++ + b++`.
                if ((index > 0 && (source[index - 1] == '+' || isAsciiAlphaNum(source[index - 1]) || source[index - 1] == '_')) ||
                    source[contentStart] == '+'
                ) {
                    continue
                }
            } else if (delimChar == '=') {
                // Only exact `==...==` matches highlight; protect `===`, `x==1 && y==2`, `!=`.
                if ((index > 0 && (source[index - 1] == '=' || isAsciiAlphaNum(source[index - 1]) || source[index - 1] in "_!<>")) ||
                    source[contentStart] == '='
                ) {
                    continue
                }
            } else if (delimChar == '|') {
                // Only exact `||...||` matches spoiler; protect `|||` and `a||b||c`.
                if ((index > 0 && (source[index - 1] == '|' || isAsciiAlphaNum(source[index - 1]))) ||
                    source[contentStart] == '|'
                ) {
                    continue
                }
            }

            val contentEnd = findClosingSimpleDelimiter(source, contentStart, delim)
            if (contentEnd > contentStart) {
                val inner = source.substring(contentStart, contentEnd)
                return RawFormatMatch(format = format, delimiter = delim, inner = inner, end = contentEnd + delim.length)
            }
        }
        return null
    }

    private fun matchStarFormattingRaw(source: String, index: Int): RawFormatMatch? {
        val len = source.length
        var runLen = 0
        while (index + runLen < len && source[index + runLen] == '*') runLen++
        if (runLen == 0 || runLen >= 4) return null

        val prevIsStar = index > 0 && source[index - 1] == '*'
        if (prevIsStar && (runLen >= 2 || (index >= 2 && source[index - 2] == '*'))) {
            return null
        }

        if (runLen == 3) {
            val cStart = index + 3
            if (cStart >= len || source[cStart].isWhitespace()) return null
            // 1. Standard ***bold italic***
            val end3 = findClosingTripleStar(source, cStart)
            if (end3 > cStart) {
                val inner = source.substring(cStart, end3)
                if (!inner.all { it == '*' }) {
                    return RawFormatMatch(BOLD_ITALIC_FORMAT, "***", inner, end3 + 3)
                }
            }
            // 2. Asymmetric ***bold** and italic* -> outer * with inner **
            val endOuter1 = findClosingSingleStar(source, index, scanStart = cStart, initialDoubleDepth = 1)
            if (endOuter1 > index + 1) {
                val inner = source.substring(index + 1, endOuter1)
                if (!inner.all { it == '*' }) {
                    return RawFormatMatch(ITALIC_STAR_FORMAT, "*", inner, endOuter1 + 1)
                }
            }
            // 3. Asymmetric ***italic* and bold** -> outer ** with inner *
            val endOuter2 = findClosingDoubleStar(source, scanStart = cStart, initialSingleDepth = 1)
            if (endOuter2 > index + 2) {
                val inner = source.substring(index + 2, endOuter2)
                if (!inner.all { it == '*' }) {
                    return RawFormatMatch(BOLD_FORMAT, "**", inner, endOuter2 + 2)
                }
            }
            return null
        }

        if (runLen == 2) {
            val cStart = index + 2
            if (cStart >= len || source[cStart].isWhitespace()) return null
            val end2 = findClosingDoubleStar(source, scanStart = cStart, initialSingleDepth = 0)
            if (end2 > cStart) {
                val inner = source.substring(cStart, end2)
                if (!inner.all { it == '*' }) {
                    return RawFormatMatch(BOLD_FORMAT, "**", inner, end2 + 2)
                }
            }
            return null
        }

        // runLen == 1
        val cStart = index + 1
        if (cStart >= len || source[cStart].isWhitespace() || source[cStart] == '*') return null
        if (index > 0 && source[index - 1].isDigit() && source[cStart].isDigit()) return null
        val end1 = findClosingSingleStar(source, index, scanStart = cStart, initialDoubleDepth = 0)
        if (end1 > cStart) {
            val inner = source.substring(cStart, end1)
            if (inner != "_" && !inner.all { it == '*' }) {
                return RawFormatMatch(ITALIC_STAR_FORMAT, "*", inner, end1 + 1)
            }
        }
        return null
    }

    private fun findClosingTripleStar(source: String, contentStart: Int): Int {
        val len = source.length
        var p = contentStart
        while (p <= len - 3) {
            val c = source[p]
            if (c == '\\' && p + 1 < len && isAsciiPunctuation(source[p + 1])) {
                p += 2
                continue
            }
            if (c == '`') {
                val code = readInlineCode(source, p)
                if (code != null) {
                    p = code.second
                    continue
                }
            }
            if (c == '*') {
                var rLen = 0
                while (p + rLen < len && source[p + rLen] == '*') rLen++
                if (rLen == 3 && !source[p - 1].isWhitespace()) {
                    return p
                }
                p += rLen
                continue
            }
            p++
        }
        return -1
    }

    private fun findClosingDoubleStar(
        source: String,
        scanStart: Int,
        initialSingleDepth: Int,
    ): Int {
        val len = source.length
        var p = scanStart
        var singleDepth = initialSingleDepth
        while (p <= len - 2) {
            val c = source[p]
            if (c == '\\' && p + 1 < len && isAsciiPunctuation(source[p + 1])) {
                p += 2
                continue
            }
            if (c == '`') {
                val code = readInlineCode(source, p)
                if (code != null) {
                    p = code.second
                    continue
                }
            }
            if (c == '*') {
                var rLen = 0
                while (p + rLen < len && source[p + rLen] == '*') rLen++
                val prevNotWs = p > 0 && !source[p - 1].isWhitespace()
                val nextNotWs = p + rLen < len && !source[p + rLen].isWhitespace()
                when (rLen) {
                    1 -> {
                        if (singleDepth > 0 && prevNotWs) {
                            singleDepth--
                        } else if (nextNotWs) {
                            singleDepth++
                        }
                    }
                    2 -> {
                        if (prevNotWs) {
                            return p
                        }
                    }
                    3 -> {
                        if (prevNotWs) {
                            if (singleDepth > 0) {
                                return p + 1
                            }
                            return p
                        }
                    }
                }
                p += rLen
                continue
            }
            p++
        }
        return -1
    }

    private fun findClosingSingleStar(
        source: String,
        openIndex: Int,
        scanStart: Int,
        initialDoubleDepth: Int,
    ): Int {
        val len = source.length
        val contentStart = openIndex + 1
        var p = scanStart
        var doubleDepth = initialDoubleDepth
        var fallbackClose = -1
        while (p < len) {
            val c = source[p]
            if (c == '\\' && p + 1 < len && isAsciiPunctuation(source[p + 1])) {
                p += 2
                continue
            }
            if (c == '`') {
                val code = readInlineCode(source, p)
                if (code != null) {
                    p = code.second
                    continue
                }
            }
            if (c == '*') {
                var rLen = 0
                while (p + rLen < len && source[p + rLen] == '*') rLen++
                val prevNotWs = p > 0 && !source[p - 1].isWhitespace()
                val nextNotWs = p + rLen < len && !source[p + rLen].isWhitespace()
                when (rLen) {
                    1 -> {
                        if (prevNotWs) {
                            val afterEnd = p + 1
                            val prevIsAsciiAlnum = openIndex > 0 && isAsciiAlphaNum(source[openIndex - 1])
                            val nextIsAsciiAlnum = afterEnd < len && isAsciiAlphaNum(source[afterEnd])
                            val inner = source.substring(contentStart, p)
                            val looksLikeMul = prevIsAsciiAlnum &&
                                (nextIsAsciiAlnum || source[contentStart].isDigit()) &&
                                isAsciiMathLike(inner)
                            if (looksLikeMul) {
                                return -1
                            }
                            if (inner != "_") {
                                if (doubleDepth == 0) {
                                    return p
                                } else if (fallbackClose < 0 && initialDoubleDepth == 0) {
                                    fallbackClose = p
                                }
                            }
                        }
                    }
                    2 -> {
                        if (doubleDepth > 0 && prevNotWs) {
                            doubleDepth--
                        } else if (nextNotWs) {
                            doubleDepth++
                        }
                    }
                    3 -> {
                        if (doubleDepth > 0 && prevNotWs) {
                            return p + 2
                        }
                    }
                }
                p += rLen
                continue
            }
            p++
        }
        return fallbackClose
    }

    private fun findClosingSimpleDelimiter(
        source: String,
        contentStart: Int,
        delim: String,
    ): Int {
        val len = source.length
        val delimChar = delim[0]
        val dLen = delim.length
        var p = contentStart
        while (p <= len - dLen) {
            val c = source[p]
            if (c == '\\' && p + 1 < len && isAsciiPunctuation(source[p + 1])) {
                p += 2
                continue
            }
            if (c == '`') {
                val code = readInlineCode(source, p)
                if (code != null) {
                    p = code.second
                    continue
                }
            }
            if (c == delimChar && source.startsWith(delim, p)) {
                val afterEnd = p + dLen
                if (!source[p - 1].isWhitespace()) {
                    val boundaryOk = when (delimChar) {
                        '_' -> source[p - 1] != '_' &&
                            (afterEnd >= len || (!isNonCjkWordChar(source[afterEnd]) && source[afterEnd] != '_' && source[afterEnd] !in EMOTICON_ADJACENT_CHARS))
                        '~' -> source[p - 1] != '~' && (afterEnd >= len || source[afterEnd] != '~')
                        '+' -> source[p - 1] != '+' &&
                            (afterEnd >= len || (source[afterEnd] != '+' && !isAsciiAlphaNum(source[afterEnd]) && source[afterEnd] != '_'))
                        '=' -> source[p - 1] != '=' &&
                            (afterEnd >= len || (source[afterEnd] != '=' && !isAsciiAlphaNum(source[afterEnd]) && source[afterEnd] != '_'))
                        '|' -> source[p - 1] != '|' &&
                            (afterEnd >= len || (source[afterEnd] != '|' && !isAsciiAlphaNum(source[afterEnd])))
                        else -> true
                    }
                    if (boundaryOk) {
                        val inner = source.substring(contentStart, p)
                        if (!inner.all { it == delimChar }) {
                            return p
                        }
                    }
                }
                p = afterEnd
                continue
            }
            p++
        }
        return -1
    }

    private fun readMention(source: String, start: Int): Pair<MarkdownInline.Mention, Int>? {
        if (source.regionMatches(start, "<IcaAt", 0, 6, ignoreCase = true)) {
            val match = ICA_AT_REGEX.matchAt(source, start) ?: return null
            val rawQq = match.groupValues[1]
            val qq = if (MessageFormatter.isAllMentionToken(rawQq)) 0L else (rawQq.toLongOrNull() ?: 0L)
            val display = MessageFormatter.normalizeAtDisplay(MessageFormatter.decodeXmlEntities(match.groupValues[2]))
            return MarkdownInline.Mention(qq = qq, display = display) to (match.range.last + 1)
        }
        if (source.regionMatches(start, "<IcalinguaAt", 0, 12, ignoreCase = true)) {
            val match = LEGACY_AT_REGEX.matchAt(source, start) ?: return null
            val rawQq = match.groupValues[1]
            val qq = if (MessageFormatter.isAllMentionToken(rawQq)) 0L else (rawQq.toLongOrNull() ?: 0L)
            val decoded = runCatching { URLDecoder.decode(match.groupValues[2], "UTF-8") }
                .getOrDefault(match.groupValues[2])
            val display = MessageFormatter.normalizeAtDisplay(decoded)
            return MarkdownInline.Mention(qq = qq, display = display) to (match.range.last + 1)
        }
        return null
    }

    private fun readFace(source: String, start: Int): Pair<MarkdownInline.Face, Int>? {
        if (source.regionMatches(start, "[Face:", 0, 6)) {
            val match = FACE_REGEX.matchAt(source, start) ?: return null
            val faceId = match.groupValues[1].toIntOrNull() ?: return null
            return MarkdownInline.Face(id = faceId, label = QqFaceCatalog.displayName(faceId)) to (match.range.last + 1)
        }
        if (source.regionMatches(start, "[QLottie:", 0, 9)) {
            val match = QLOTTIE_REGEX.matchAt(source, start) ?: return null
            val faceId = match.groupValues[1].toIntOrNull() ?: return null
            return MarkdownInline.Face(id = faceId, label = QqFaceCatalog.displayName(faceId)) to (match.range.last + 1)
        }
        return null
    }

    private fun readBareUrl(source: String, start: Int): String? {
        if (start > 0) {
            val prev = source[start - 1]
            if (prev.isLetterOrDigit() || prev == '_') return null
        }
        if (!source.regionMatches(start, "https://", 0, 8, ignoreCase = true) &&
            !source.regionMatches(start, "http://", 0, 7, ignoreCase = true)
        ) {
            return null
        }
        val match = BARE_URL_REGEX.matchAt(source, start) ?: return null
        var clean = match.value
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
        if (clean.length <= 8) return null
        return sanitizeUrl(clean, imageOnly = false)
    }

    private fun readInlineCode(source: String, start: Int): Pair<String, Int>? {
        var tickCount = 0
        while (start + tickCount < source.length && source[start + tickCount] == '`') {
            tickCount++
        }
        val contentStart = start + tickCount
        var cursor = contentStart
        while (cursor < source.length) {
            if (source[cursor] == '`') {
                var closeCount = 0
                while (cursor + closeCount < source.length && source[cursor + closeCount] == '`') {
                    closeCount++
                }
                if (closeCount == tickCount) {
                    val raw = source.substring(contentStart, cursor)
                    val trimmed = if (raw.length >= 2 && raw.startsWith(' ') && raw.endsWith(' ') && raw.any { it != ' ' }) {
                        raw.substring(1, raw.length - 1)
                    } else {
                        raw
                    }
                    return trimmed to (cursor + closeCount)
                }
                cursor += closeCount
                continue
            }
            cursor++
        }
        return null
    }

    private fun readMarkdownLink(source: String, start: Int, isImage: Boolean): MarkdownLinkMatch? {
        val labelStart = start + (if (isImage) 2 else 1)
        var bracketDepth = 1
        var labelEnd = -1
        var scan = labelStart
        while (scan < source.length) {
            val ch = source[scan]
            if (ch == '\\') {
                scan += 2
                continue
            }
            if (ch == '[') {
                bracketDepth++
            } else if (ch == ']') {
                bracketDepth--
                if (bracketDepth == 0) {
                    if (scan + 1 < source.length && source[scan + 1] == '(') {
                        labelEnd = scan
                    }
                    break
                }
            }
            scan++
        }
        if (labelEnd < 0) return null

        val destStart = labelEnd + 2
        var depth = 0
        var index = destStart
        while (index < source.length) {
            val ch = source[index]
            if (ch == '\\') {
                index += 2
                continue
            }
            if (ch == '(') {
                depth++
                index++
                continue
            }
            if (ch == ')') {
                if (depth > 0) {
                    depth--
                    index++
                    continue
                }
                return MarkdownLinkMatch(
                    label = source.substring(labelStart, labelEnd),
                    destination = source.substring(destStart, index).trim(),
                    end = index + 1,
                )
            }
            index++
        }
        return null
    }

    private fun readDisplayMathBlock(lines: List<String>, start: Int): Pair<String, Int>? {
        val firstLine = lines[start].trim()
        val (open, close) = when {
            firstLine.startsWith("$$") -> "$$" to "$$"
            firstLine.startsWith("\\[") -> "\\[" to "\\]"
            else -> return null
        }

        val firstContent = firstLine.substring(open.length)
        val sameLineEnd = findLatexDelimiter(firstContent, 0, close)
        if (sameLineEnd >= 0 && firstContent.substring(sameLineEnd + close.length).isBlank()) {
            return firstContent.substring(0, sameLineEnd) to (start + 1)
        }

        val exprLines = mutableListOf(firstContent)
        for (i in (start + 1) until lines.size) {
            val end = findLatexDelimiter(lines[i], 0, close)
            if (end >= 0 && lines[i].substring(end + close.length).isBlank()) {
                exprLines.add(lines[i].substring(0, end))
                return exprLines.joinToString("\n") to (i + 1)
            }
            exprLines.add(lines[i])
        }
        return null
    }

    private fun readInlineLatexMath(source: String, start: Int): InlineLatexMatch? {
        val isDouble = source.startsWith("$$", start)
        val delimiter = if (isDouble) "$$" else "$"
        val contentStart = start + delimiter.length
        if (contentStart >= source.length) return null
        if (!isDouble && source[contentStart].isWhitespace()) return null
        val end = findLatexDelimiter(source, contentStart, delimiter, stopAtNewline = !isDouble)
        if (end <= contentStart) return null
        if (!isDouble) {
            if (source[end - 1].isWhitespace()) return null
            if (end + 1 < source.length && source[end + 1].isDigit()) return null
        }
        return InlineLatexMatch(
            expression = source.substring(contentStart, end),
            end = end + delimiter.length,
        )
    }

    private fun readParenthesizedLatexMath(source: String, start: Int): InlineLatexMatch? {
        val contentStart = start + 2
        val end = findLatexDelimiter(source, contentStart, "\\)")
        if (end <= contentStart) return null
        return InlineLatexMatch(
            expression = source.substring(contentStart, end),
            end = end + 2,
        )
    }

    private fun findLatexDelimiter(
        source: String,
        start: Int,
        delimiter: String,
        stopAtNewline: Boolean = false,
    ): Int {
        var escaped = false
        var index = start
        val limit = source.length - delimiter.length
        while (index <= limit) {
            if (stopAtNewline && source[index] == '\n') return -1
            if (escaped) {
                escaped = false
                index++
                continue
            }
            if (source.startsWith(delimiter, index)) return index
            if (source[index] == '\\') {
                escaped = true
            }
            index++
        }
        return -1
    }

    private fun parseTexSlice(
        source: String,
        displayMode: Boolean = false,
        depth: Int = 0,
    ): List<MarkdownTexNode> {
        if (source.isEmpty()) return emptyList()
        if (depth >= MAX_TEX_RECURSION_DEPTH) return listOf(MarkdownTexNode.Text(source))

        // Top-level explicit line breaks `\\` outside environments become a multi-row display stack.
        if (displayMode) {
            val topLevelRows = splitTexTopLevelRows(source)
            if (topLevelRows.size > 1) {
                val parsedRows = topLevelRows
                    .filter { it.isNotBlank() }
                    .map { row ->
                        val cells = splitTexTopLevelCells(row)
                        cells.map { cell -> parseTexSlice(cell.trim(), displayMode = true, depth = depth + 1) }
                    }
                if (parsedRows.size > 1) {
                    val hasAlignmentCols = parsedRows.any { it.size > 1 }
                    return listOf(
                        MarkdownTexNode.Matrix(
                            rows = parsedRows,
                            alignment = if (hasAlignmentCols) MarkdownTexMatrixAlignment.ALIGNED else MarkdownTexMatrixAlignment.CENTER,
                        ),
                    )
                }
            }
        }

        val nodes = mutableListOf<MarkdownTexNode>()
        val textBuf = StringBuilder()
        var index = 0
        var pendingLimitsOverride: Boolean? = null

        fun flushText() {
            if (textBuf.isNotEmpty()) {
                val str = textBuf.toString()
                textBuf.clear()
                val last = nodes.lastOrNull()
                if (last is MarkdownTexNode.Text) {
                    nodes[nodes.lastIndex] = MarkdownTexNode.Text(last.text + str)
                } else {
                    nodes.add(MarkdownTexNode.Text(str))
                }
            }
        }

        fun popPreviousAtomForScript(): List<MarkdownTexNode> {
            // Trim trailing spaces immediately before ^ / _ while keeping earlier text intact
            while (textBuf.isNotEmpty() && textBuf[textBuf.length - 1] == ' ') {
                textBuf.setLength(textBuf.length - 1)
            }
            if (textBuf.isNotEmpty()) {
                val lastChar = textBuf[textBuf.length - 1]
                val atomStart = if (Character.isLowSurrogate(lastChar) && textBuf.length >= 2) {
                    textBuf.length - 2
                } else {
                    textBuf.length - 1
                }
                val atom = textBuf.substring(atomStart)
                textBuf.setLength(atomStart)
                flushText()
                return listOf(MarkdownTexNode.Text(atom))
            }
            if (nodes.isNotEmpty()) {
                val prev = nodes.removeAt(nodes.lastIndex)
                return listOf(prev)
            }
            return emptyList()
        }

        fun isLimitOperatorBase(base: List<MarkdownTexNode>): Boolean {
            val single = base.singleOrNull() ?: return false
            val symbolText = when (single) {
                is MarkdownTexNode.Text -> single.text.trim()
                is MarkdownTexNode.Styled -> texNodesToPlainText(single.children).trim()
                else -> return false
            }
            return symbolText in TEX_LIMIT_OPERATOR_SYMBOLS
        }

        fun isIntegralOperatorBase(base: List<MarkdownTexNode>): Boolean {
            val single = base.singleOrNull() as? MarkdownTexNode.Text ?: return false
            return single.text.trim() in TEX_BIG_INTEGRAL_SYMBOLS
        }

        while (index < source.length) {
            val ch = source[index]

            if (ch == '\n' || ch == '\r') {
                // Newlines inside math act as soft whitespace
                if (textBuf.isNotEmpty() && textBuf[textBuf.length - 1] != ' ') {
                    textBuf.append(' ')
                }
                index++
                continue
            }

            if (ch == '{') {
                val group = readLatexGroup(source, index)
                if (group != null) {
                    flushText()
                    val inner = parseTexSlice(group.content, displayMode = displayMode, depth = depth + 1)
                    if (inner.size == 1) {
                        nodes.add(inner[0])
                    } else if (inner.isNotEmpty()) {
                        // Keep multi-node braced group together if immediately followed by ^ or _
                        val afterGroup = skipSpaces(source, group.end)
                        val followedByScript = afterGroup < source.length && (source[afterGroup] == '^' || source[afterGroup] == '_')
                        if (followedByScript) {
                            nodes.add(MarkdownTexNode.Styled(children = inner))
                        } else {
                            nodes.addAll(inner)
                        }
                    }
                    index = group.end
                    continue
                }
            }

            if (ch == '\\') {
                // Environment: \begin{env} ... \end{env}
                val beginEnv = TEX_BEGIN_ENV_REGEX.matchAt(source, index)
                if (beginEnv != null) {
                    val envName = beginEnv.groupValues[1].trim()
                    val envResult = readTexEnvironment(source, index, envName, beginEnv.value.length)
                    if (envResult != null) {
                        flushText()
                        val envNode = parseTexEnvironment(envName, envResult.first, displayMode, depth + 1)
                        nodes.addAll(envNode)
                        index = envResult.second
                        continue
                    }
                    index += beginEnv.value.length
                    continue
                }

                val strayEnd = TEX_END_ENV_REGEX.matchAt(source, index)
                if (strayEnd != null) {
                    index += strayEnd.value.length
                    continue
                }

                val colorCmd = TEX_COLOR_CMD_REGEX.matchAt(source, index)
                if (colorCmd != null) {
                    val afterCmd = index + colorCmd.value.length
                    val colorGroup = readLatexGroup(source, afterCmd)
                    val contentGroup = colorGroup?.let { readLatexGroup(source, skipSpaces(source, it.end)) }
                    if (colorGroup != null && contentGroup != null) {
                        flushText()
                        val color = colorGroup.content.trim()
                        val children = parseTexSlice(contentGroup.content, displayMode = displayMode, depth = depth + 1)
                        if (isSafeTexColor(color)) {
                            val isBg = colorCmd.groupValues[1] == "colorbox"
                            nodes.add(
                                MarkdownTexNode.Styled(
                                    textColor = if (isBg) null else color,
                                    backgroundColor = if (isBg) color else null,
                                    children = children,
                                ),
                            )
                        } else {
                            nodes.addAll(children)
                        }
                        index = contentGroup.end
                        continue
                    }
                }

                val cmdMatch = TEX_COMMAND_REGEX.matchAt(source, index)
                if (cmdMatch != null) {
                    val cmdName = cmdMatch.groupValues[1]
                    val afterCmd = index + cmdMatch.value.length

                    if (cmdName == "left") {
                        val delimMatch = readPairedLeftRight(source, afterCmd)
                        if (delimMatch != null) {
                            flushText()
                            nodes.add(
                                MarkdownTexNode.Delimited(
                                    open = delimMatch.open,
                                    close = delimMatch.close,
                                    children = parseTexSlice(delimMatch.inner.trim(), displayMode = displayMode, depth = depth + 1),
                                ),
                            )
                            index = delimMatch.end
                            continue
                        }
                    }

                    if (cmdName == "right") {
                        val delim = readTexDelimiterToken(source, skipSpaces(source, afterCmd))
                        if (delim != null) {
                            if (delim.first.isNotEmpty()) textBuf.append(delim.first)
                            index = delim.second
                            continue
                        }
                        index = afterCmd
                        continue
                    }

                    if (cmdName in TEX_DELIM_SIZE_MODIFIERS) {
                        val delim = readTexDelimiterToken(source, skipSpaces(source, afterCmd))
                        if (delim != null) {
                            if (delim.first.isNotEmpty()) textBuf.append(delim.first)
                            index = delim.second
                            continue
                        }
                        index = afterCmd
                        continue
                    }

                    if (cmdName == "limits") {
                        pendingLimitsOverride = true
                        index = afterCmd
                        continue
                    }
                    if (cmdName == "nolimits") {
                        pendingLimitsOverride = false
                        index = afterCmd
                        continue
                    }
                    if (cmdName in TEX_IGNORED_COMMANDS) {
                        index = afterCmd
                        continue
                    }

                    when (cmdName) {
                        "textbf", "mathbf", "boldsymbol", "bm", "symbf" -> {
                            val arg = readTexAtomArg(source, afterCmd)
                            if (arg != null) {
                                flushText()
                                nodes.add(
                                    MarkdownTexNode.Styled(
                                        bold = true,
                                        children = parseTexSlice(arg.content, displayMode = displayMode, depth = depth + 1),
                                    ),
                                )
                                index = arg.end
                                continue
                            }
                        }
                        "textit", "emph", "mathit" -> {
                            val arg = readTexAtomArg(source, afterCmd)
                            if (arg != null) {
                                flushText()
                                nodes.add(
                                    MarkdownTexNode.Styled(
                                        italic = true,
                                        children = parseTexSlice(arg.content, displayMode = displayMode, depth = depth + 1),
                                    ),
                                )
                                index = arg.end
                                continue
                            }
                        }
                        "underline" -> {
                            val arg = readTexAtomArg(source, afterCmd)
                            if (arg != null) {
                                flushText()
                                nodes.add(
                                    MarkdownTexNode.Styled(
                                        underline = true,
                                        children = parseTexSlice(arg.content, displayMode = displayMode, depth = depth + 1),
                                    ),
                                )
                                index = arg.end
                                continue
                            }
                        }
                        "text", "textrm", "mathrm", "operatorname" -> {
                            val arg = readTexAtomArg(source, afterCmd)
                            if (arg != null) {
                                flushText()
                                nodes.add(
                                    MarkdownTexNode.Styled(
                                        fontStyle = MarkdownTexFontStyle.UPRIGHT,
                                        children = parseTexSlice(arg.content, displayMode = false, depth = depth + 1),
                                    ),
                                )
                                index = arg.end
                                continue
                            }
                        }
                        "mathsf", "textsf" -> {
                            val arg = readTexAtomArg(source, afterCmd)
                            if (arg != null) {
                                flushText()
                                nodes.add(
                                    MarkdownTexNode.Styled(
                                        fontStyle = MarkdownTexFontStyle.SANS,
                                        children = parseTexSlice(arg.content, displayMode = false, depth = depth + 1),
                                    ),
                                )
                                index = arg.end
                                continue
                            }
                        }
                        "mathtt", "texttt" -> {
                            val arg = readTexAtomArg(source, afterCmd)
                            if (arg != null) {
                                flushText()
                                nodes.add(
                                    MarkdownTexNode.Styled(
                                        fontStyle = MarkdownTexFontStyle.MONOSPACE,
                                        children = parseTexSlice(arg.content, displayMode = false, depth = depth + 1),
                                    ),
                                )
                                index = arg.end
                                continue
                            }
                        }
                        "mathbb", "Bbb" -> {
                            val arg = readTexAtomArg(source, afterCmd)
                            if (arg != null) {
                                textBuf.append(mapMathBlackboardBold(arg.content))
                                index = arg.end
                                continue
                            }
                        }
                        "mathcal", "mathscr" -> {
                            val arg = readTexAtomArg(source, afterCmd)
                            if (arg != null) {
                                textBuf.append(mapMathCalligraphic(arg.content))
                                index = arg.end
                                continue
                            }
                        }
                        "mathfrak" -> {
                            val arg = readTexAtomArg(source, afterCmd)
                            if (arg != null) {
                                textBuf.append(mapMathFraktur(arg.content))
                                index = arg.end
                                continue
                            }
                        }
                        "pmod" -> {
                            val arg = readTexAtomArg(source, afterCmd)
                            if (arg != null) {
                                flushText()
                                nodes.add(MarkdownTexNode.Text(" ("))
                                nodes.add(
                                    MarkdownTexNode.Styled(
                                        fontStyle = MarkdownTexFontStyle.UPRIGHT,
                                        children = listOf(MarkdownTexNode.Text("mod ")),
                                    ),
                                )
                                nodes.addAll(parseTexSlice(arg.content, displayMode = false, depth = depth + 1))
                                nodes.add(MarkdownTexNode.Text(")"))
                                index = arg.end
                                continue
                            }
                        }
                        "tiny", "scriptsize", "footnotesize", "small", "normalsize", "large", "Large", "LARGE", "huge", "Huge" -> {
                            val scale = when (cmdName) {
                                "tiny", "scriptsize" -> 0.72f
                                "footnotesize", "small" -> 0.85f
                                "large" -> 1.12f
                                "Large", "LARGE" -> 1.22f
                                "huge", "Huge" -> 1.35f
                                else -> 1.0f
                            }
                            val spaced = skipSpaces(source, afterCmd)
                            val group = readLatexGroup(source, spaced)
                            if (group != null) {
                                flushText()
                                nodes.add(
                                    MarkdownTexNode.Styled(
                                        sizeScale = scale,
                                        children = parseTexSlice(group.content, displayMode = displayMode, depth = depth + 1),
                                    ),
                                )
                                index = group.end
                                continue
                            }
                            flushText()
                            val remainder = source.substring(spaced)
                            nodes.add(
                                MarkdownTexNode.Styled(
                                    sizeScale = scale,
                                    children = parseTexSlice(remainder, displayMode = displayMode, depth = depth + 1),
                                ),
                            )
                            return nodes
                        }
                        "href" -> {
                            val urlGroup = readLatexGroup(source, skipSpaces(source, afterCmd))
                            val labelGroup = urlGroup?.let { readLatexGroup(source, skipSpaces(source, it.end)) }
                            if (labelGroup != null) {
                                flushText()
                                nodes.addAll(parseTexSlice(labelGroup.content, displayMode = displayMode, depth = depth + 1))
                                index = labelGroup.end
                                continue
                            }
                        }
                        "tag" -> {
                            val tagArg = readLatexGroup(source, skipSpaces(source, afterCmd))
                            if (tagArg != null) {
                                flushText()
                                nodes.add(MarkdownTexNode.Text("  (${tagArg.content.trim()})"))
                                index = tagArg.end
                                continue
                            }
                        }
                        "phantom", "hphantom", "vphantom" -> {
                            val arg = readLatexGroup(source, skipSpaces(source, afterCmd))
                            if (arg != null) {
                                textBuf.append(' ')
                                index = arg.end
                                continue
                            }
                        }
                        "frac", "dfrac", "tfrac", "cfrac" -> {
                            val numArg = readTexAtomArg(source, afterCmd)
                            val denArg = numArg?.let { readTexAtomArg(source, it.end) }
                            if (numArg != null && denArg != null) {
                                flushText()
                                val childDisplay = cmdName == "dfrac" || cmdName == "cfrac"
                                nodes.add(
                                    MarkdownTexNode.Fraction(
                                        numerator = parseTexSlice(numArg.content, displayMode = childDisplay, depth = depth + 1),
                                        denominator = parseTexSlice(denArg.content, displayMode = childDisplay, depth = depth + 1),
                                        showBar = true,
                                    ),
                                )
                                index = denArg.end
                                continue
                            }
                        }
                        "binom", "dbinom", "tbinom" -> {
                            val numArg = readTexAtomArg(source, afterCmd)
                            val denArg = numArg?.let { readTexAtomArg(source, it.end) }
                            if (numArg != null && denArg != null) {
                                flushText()
                                nodes.add(
                                    MarkdownTexNode.Fraction(
                                        numerator = parseTexSlice(numArg.content, displayMode = false, depth = depth + 1),
                                        denominator = parseTexSlice(denArg.content, displayMode = false, depth = depth + 1),
                                        showBar = false,
                                        openDelimiter = "(",
                                        closeDelimiter = ")",
                                    ),
                                )
                                index = denArg.end
                                continue
                            }
                        }
                        "sqrt" -> {
                            var cursor = skipSpaces(source, afterCmd)
                            var rootIndexNodes: List<MarkdownTexNode>? = null
                            if (cursor < source.length && source[cursor] == '[') {
                                val endBracket = source.indexOf(']', cursor + 1)
                                if (endBracket > cursor) {
                                    val idxRaw = source.substring(cursor + 1, endBracket).trim()
                                    if (idxRaw.isNotEmpty()) {
                                        rootIndexNodes = parseTexSlice(idxRaw, displayMode = false, depth = depth + 1)
                                    }
                                    cursor = skipSpaces(source, endBracket + 1)
                                }
                            }
                            val radicand = readTexAtomArg(source, cursor)
                            if (radicand != null) {
                                flushText()
                                nodes.add(
                                    MarkdownTexNode.Radical(
                                        index = rootIndexNodes,
                                        radicand = parseTexSlice(radicand.content, displayMode = false, depth = depth + 1),
                                    ),
                                )
                                index = radicand.end
                                continue
                            }
                        }
                        "hat", "widehat", "bar", "overline", "vec", "overrightarrow", "overleftarrow",
                        "tilde", "widetilde", "dot", "ddot", "cancel",
                        -> {
                            val arg = readTexAtomArg(source, afterCmd)
                            if (arg != null) {
                                flushText()
                                val accentKind = when (cmdName) {
                                    "hat" -> MarkdownTexAccent.HAT
                                    "widehat" -> MarkdownTexAccent.WIDEHAT
                                    "bar" -> MarkdownTexAccent.BAR
                                    "overline" -> MarkdownTexAccent.OVERLINE
                                    "vec" -> MarkdownTexAccent.VEC
                                    "overrightarrow" -> MarkdownTexAccent.OVER_RIGHT_ARROW
                                    "overleftarrow" -> MarkdownTexAccent.OVER_LEFT_ARROW
                                    "tilde" -> MarkdownTexAccent.TILDE
                                    "widetilde" -> MarkdownTexAccent.WIDETILDE
                                    "dot" -> MarkdownTexAccent.DOT
                                    "ddot" -> MarkdownTexAccent.DDOT
                                    else -> MarkdownTexAccent.CANCEL
                                }
                                nodes.add(
                                    MarkdownTexNode.Accent(
                                        accent = accentKind,
                                        body = parseTexSlice(arg.content, displayMode = false, depth = depth + 1),
                                    ),
                                )
                                index = arg.end
                                continue
                            }
                        }
                        "overbrace", "underbrace" -> {
                            val bodyArg = readTexAtomArg(source, afterCmd)
                            if (bodyArg != null) {
                                flushText()
                                val isOver = cmdName == "overbrace"
                                var nextCursor = bodyArg.end
                                var annotationNodes: List<MarkdownTexNode>? = null
                                val peekPos = skipSpaces(source, nextCursor)
                                val expectedScriptChar = if (isOver) '^' else '_'
                                if (peekPos < source.length && source[peekPos] == expectedScriptChar) {
                                    val noteArg = readTexAtomArg(source, peekPos + 1)
                                    if (noteArg != null) {
                                        annotationNodes = parseTexSlice(noteArg.content, displayMode = false, depth = depth + 1)
                                        nextCursor = noteArg.end
                                    }
                                }
                                nodes.add(
                                    MarkdownTexNode.Accent(
                                        accent = if (isOver) MarkdownTexAccent.OVERBRACE else MarkdownTexAccent.UNDERBRACE,
                                        body = parseTexSlice(bodyArg.content, displayMode = false, depth = depth + 1),
                                        annotation = annotationNodes,
                                    ),
                                )
                                index = nextCursor
                                continue
                            }
                        }
                        "overset", "underset", "stackrel" -> {
                            val noteArg = readTexAtomArg(source, afterCmd)
                            val bodyArg = noteArg?.let { readTexAtomArg(source, it.end) }
                            if (noteArg != null && bodyArg != null) {
                                flushText()
                                nodes.add(
                                    MarkdownTexNode.Accent(
                                        accent = if (cmdName == "underset") MarkdownTexAccent.UNDERSET else MarkdownTexAccent.OVERSET,
                                        body = parseTexSlice(bodyArg.content, displayMode = false, depth = depth + 1),
                                        annotation = parseTexSlice(noteArg.content, displayMode = false, depth = depth + 1),
                                    ),
                                )
                                index = bodyArg.end
                                continue
                            }
                        }
                        "xrightarrow", "xleftarrow" -> {
                            var cursor = skipSpaces(source, afterCmd)
                            if (cursor < source.length && source[cursor] == '[') {
                                val closeBr = source.indexOf(']', cursor + 1)
                                if (closeBr > cursor) cursor = skipSpaces(source, closeBr + 1)
                            }
                            val labelArg = readTexAtomArg(source, cursor)
                            if (labelArg != null) {
                                flushText()
                                val arrowSym = if (cmdName == "xrightarrow") "⟶" else "⟵"
                                nodes.add(
                                    MarkdownTexNode.Accent(
                                        accent = MarkdownTexAccent.OVERSET,
                                        body = listOf(MarkdownTexNode.Text(arrowSym)),
                                        annotation = parseTexSlice(labelArg.content, displayMode = false, depth = depth + 1),
                                    ),
                                )
                                index = labelArg.end
                                continue
                            }
                        }
                        else -> {
                            if (cmdName in TEX_UPRIGHT_OPERATORS) {
                                flushText()
                                nodes.add(
                                    MarkdownTexNode.Styled(
                                        fontStyle = MarkdownTexFontStyle.UPRIGHT,
                                        children = listOf(MarkdownTexNode.Text(cmdName)),
                                    ),
                                )
                                index = if (afterCmd < source.length && source[afterCmd] == ' ') afterCmd + 1 else afterCmd
                                continue
                            }
                            val symbol = TEX_SYMBOLS[cmdName]
                            if (symbol != null) {
                                if (symbol in TEX_LIMIT_OPERATOR_SYMBOLS || symbol in TEX_BIG_INTEGRAL_SYMBOLS) {
                                    flushText()
                                    nodes.add(MarkdownTexNode.Text(symbol))
                                } else {
                                    textBuf.append(symbol)
                                }
                                index = if (cmdName[0].isLetter() && afterCmd < source.length && source[afterCmd] == ' ') {
                                    afterCmd + 1
                                } else {
                                    afterCmd
                                }
                                continue
                            }
                        }
                    }
                    // Unknown command: skip cleanly
                    index = afterCmd
                    continue
                }
            }

            if ((ch == '^' || ch == '_') && index + 1 < source.length) {
                val isSuper = ch == '^'
                val arg = readTexAtomArg(source, index + 1)
                if (arg != null) {
                    val scriptNodes = parseTexSlice(arg.content, displayMode = false, depth = depth + 1)
                    // Merge adjacent _ and ^ onto the same Script node (e.g., x_i^2 or \sum_{i=1}^{n})
                    val lastExisting = if (textBuf.isEmpty()) nodes.lastOrNull() as? MarkdownTexNode.Script else null
                    if (lastExisting != null && ((isSuper && lastExisting.superscript == null) || (!isSuper && lastExisting.subscript == null))) {
                        nodes[nodes.lastIndex] = if (isSuper) {
                            lastExisting.copy(superscript = scriptNodes)
                        } else {
                            lastExisting.copy(subscript = scriptNodes)
                        }
                    } else {
                        val baseNodes = popPreviousAtomForScript()
                        val override = pendingLimitsOverride
                        pendingLimitsOverride = null
                        val effectiveLimits = override ?: (displayMode && isLimitOperatorBase(baseNodes))
                        nodes.add(
                            MarkdownTexNode.Script(
                                base = baseNodes,
                                superscript = if (isSuper) scriptNodes else null,
                                subscript = if (!isSuper) scriptNodes else null,
                                limitsStyle = effectiveLimits,
                            ),
                        )
                    }
                    index = arg.end
                    continue
                }
            }

            if (ch == '&') {
                textBuf.append(' ')
                index++
                continue
            }

            pendingLimitsOverride = null
            textBuf.append(ch)
            index++
        }

        flushText()
        return nodes
    }

    private data class PairedDelimiterMatch(
        val open: String,
        val close: String,
        val inner: String,
        val end: Int,
    )

    private fun readTexDelimiterToken(source: String, start: Int): Pair<String, Int>? {
        if (start >= source.length) return null
        val ch = source[start]
        if (ch == '.') return "" to (start + 1)
        if (ch == '(' || ch == ')' || ch == '[' || ch == ']' || ch == '|' || ch == '/' || ch == '<' || ch == '>') {
            return ch.toString() to (start + 1)
        }
        if (ch == '\\' && start + 1 < source.length) {
            val cmdMatch = TEX_COMMAND_REGEX.matchAt(source, start) ?: return null
            val name = cmdMatch.groupValues[1]
            val end = start + cmdMatch.value.length
            val mapped = when (name) {
                "{" -> "{"
                "}" -> "}"
                "|", "Vert", "lVert", "rVert" -> "‖"
                "vert", "lvert", "rvert" -> "|"
                "langle" -> "⟨"
                "rangle" -> "⟩"
                "lfloor" -> "⌊"
                "rfloor" -> "⌋"
                "lceil" -> "⌈"
                "rceil" -> "⌉"
                "backslash" -> "\\"
                else -> return null
            }
            return mapped to end
        }
        return null
    }

    private fun readPairedLeftRight(source: String, afterLeft: Int): PairedDelimiterMatch? {
        val openStart = skipSpaces(source, afterLeft)
        val openToken = readTexDelimiterToken(source, openStart) ?: return null
        val innerStart = openToken.second
        var depth = 1
        var cursor = innerStart
        while (cursor < source.length) {
            if (source[cursor] == '\\') {
                val cmd = TEX_COMMAND_REGEX.matchAt(source, cursor)
                if (cmd != null) {
                    val name = cmd.groupValues[1]
                    val nextPos = cursor + cmd.value.length
                    if (name == "left") {
                        depth++
                        cursor = nextPos
                        continue
                    } else if (name == "right") {
                        depth--
                        if (depth == 0) {
                            val closeStart = skipSpaces(source, nextPos)
                            val closeToken = readTexDelimiterToken(source, closeStart) ?: return null
                            return PairedDelimiterMatch(
                                open = openToken.first,
                                close = closeToken.first,
                                inner = source.substring(innerStart, cursor),
                                end = closeToken.second,
                            )
                        }
                        cursor = nextPos
                        continue
                    }
                    cursor = nextPos
                    continue
                }
            }
            cursor++
        }
        return null
    }

    private fun readTexEnvironment(
        source: String,
        start: Int,
        envName: String,
        beginLen: Int,
    ): Pair<String, Int>? {
        val bodyStart = start + beginLen
        var depth = 1
        var cursor = bodyStart
        while (cursor < source.length) {
            if (source[cursor] == '\\') {
                val nestedBegin = TEX_BEGIN_ENV_REGEX.matchAt(source, cursor)
                if (nestedBegin != null) {
                    if (nestedBegin.groupValues[1].trim() == envName) depth++
                    cursor += nestedBegin.value.length
                    continue
                }
                val endMatch = TEX_END_ENV_REGEX.matchAt(source, cursor)
                if (endMatch != null) {
                    if (endMatch.groupValues[1].trim() == envName) {
                        depth--
                        if (depth == 0) {
                            return source.substring(bodyStart, cursor) to (cursor + endMatch.value.length)
                        }
                    }
                    cursor += endMatch.value.length
                    continue
                }
                cursor += 2
                continue
            }
            cursor++
        }
        return null
    }

    private fun parseTexEnvironment(
        envName: String,
        rawBody: String,
        displayMode: Boolean,
        depth: Int,
    ): List<MarkdownTexNode> {
        var body = rawBody.trim()
        if (envName == "equation" || envName == "equation*") {
            return parseTexSlice(body, displayMode = true, depth = depth)
        }
        if (envName == "array") {
            val colSpec = readLatexGroup(body, 0)
            if (colSpec != null) {
                body = body.substring(colSpec.end).trim()
            }
        }
        val rawRows = splitTexTopLevelRows(body)
        val nonEmptyRows = if (rawRows.size > 1 && rawRows.last().isBlank()) rawRows.dropLast(1) else rawRows
        val parsedRows = nonEmptyRows.map { rowStr ->
            splitTexTopLevelCells(rowStr).map { cell ->
                parseTexSlice(cell.trim(), displayMode = envName == "dcases" || envName == "aligned" || envName == "align" || envName == "align*", depth = depth)
            }
        }
        if (parsedRows.isEmpty()) return emptyList()
        val (openDelim, closeDelim, alignment) = when (envName) {
            "pmatrix" -> Triple("(", ")", MarkdownTexMatrixAlignment.CENTER)
            "bmatrix" -> Triple("[", "]", MarkdownTexMatrixAlignment.CENTER)
            "Bmatrix" -> Triple("{", "}", MarkdownTexMatrixAlignment.CENTER)
            "vmatrix" -> Triple("|", "|", MarkdownTexMatrixAlignment.CENTER)
            "Vmatrix" -> Triple("‖", "‖", MarkdownTexMatrixAlignment.CENTER)
            "cases", "dcases" -> Triple("{", "", MarkdownTexMatrixAlignment.LEFT)
            "rcases" -> Triple("", "}", MarkdownTexMatrixAlignment.LEFT)
            "aligned", "align", "align*", "split", "eqnarray", "eqnarray*" ->
                Triple("", "", MarkdownTexMatrixAlignment.ALIGNED)
            "gathered", "gather", "gather*", "multline", "multline*" ->
                Triple("", "", MarkdownTexMatrixAlignment.CENTER)
            else -> Triple("", "", MarkdownTexMatrixAlignment.CENTER)
        }
        val matrix = MarkdownTexNode.Matrix(
            rows = parsedRows,
            openDelimiter = openDelim,
            closeDelimiter = closeDelim,
            alignment = alignment,
        )
        return if (envName == "smallmatrix") {
            listOf(MarkdownTexNode.Styled(sizeScale = 0.78f, children = listOf(matrix)))
        } else {
            listOf(matrix)
        }
    }

    private fun splitTexTopLevelRows(source: String): List<String> {
        val rows = mutableListOf<String>()
        var braceDepth = 0
        var envDepth = 0
        var start = 0
        var i = 0
        while (i < source.length) {
            val ch = source[i]
            if (ch == '{') {
                braceDepth++
                i++
                continue
            }
            if (ch == '}') {
                if (braceDepth > 0) braceDepth--
                i++
                continue
            }
            if (ch == '\\') {
                val beginM = TEX_BEGIN_ENV_REGEX.matchAt(source, i)
                if (beginM != null) {
                    envDepth++
                    i += beginM.value.length
                    continue
                }
                val endM = TEX_END_ENV_REGEX.matchAt(source, i)
                if (endM != null) {
                    if (envDepth > 0) envDepth--
                    i += endM.value.length
                    continue
                }
                if (braceDepth == 0 && envDepth == 0 && i + 1 < source.length && source[i + 1] == '\\') {
                    rows.add(source.substring(start, i))
                    var next = i + 2
                    if (next < source.length && source[next] == '*') next++
                    val spacing = TEX_ROW_SPACING_REGEX.matchAt(source, next)
                    if (spacing != null) next += spacing.value.length
                    start = next
                    i = next
                    continue
                }
                i += 2
                continue
            }
            i++
        }
        rows.add(source.substring(start))
        return rows
    }

    private fun splitTexTopLevelCells(row: String): List<String> {
        val cells = mutableListOf<String>()
        var braceDepth = 0
        var envDepth = 0
        var start = 0
        var i = 0
        while (i < row.length) {
            val ch = row[i]
            if (ch == '{') {
                braceDepth++
                i++
                continue
            }
            if (ch == '}') {
                if (braceDepth > 0) braceDepth--
                i++
                continue
            }
            if (ch == '\\') {
                val beginM = TEX_BEGIN_ENV_REGEX.matchAt(row, i)
                if (beginM != null) {
                    envDepth++
                    i += beginM.value.length
                    continue
                }
                val endM = TEX_END_ENV_REGEX.matchAt(row, i)
                if (endM != null) {
                    if (envDepth > 0) envDepth--
                    i += endM.value.length
                    continue
                }
                i += 2
                continue
            }
            if (ch == '&' && braceDepth == 0 && envDepth == 0) {
                cells.add(row.substring(start, i))
                start = i + 1
            }
            i++
        }
        cells.add(row.substring(start))
        return cells
    }

    private fun readTexAtomArg(source: String, start: Int): TexGroup? {
        val pos = skipSpaces(source, start)
        if (pos >= source.length) return null
        if (source[pos] == '{') {
            return readLatexGroup(source, pos)
        }
        if (source[pos] == '\\') {
            val cmd = TEX_COMMAND_REGEX.matchAt(source, pos)
            if (cmd != null) {
                val cmdEnd = pos + cmd.value.length
                return TexGroup(content = source.substring(pos, cmdEnd), end = cmdEnd)
            }
        }
        return TexGroup(content = source[pos].toString(), end = pos + 1)
    }

    private fun mapMathBlackboardBold(input: String): String = buildString(input.length * 2) {
        for (ch in input) {
            val mapped = when (ch) {
                'C' -> "ℂ"
                'H' -> "ℍ"
                'N' -> "ℕ"
                'P' -> "ℙ"
                'Q' -> "ℚ"
                'R' -> "ℝ"
                'Z' -> "ℤ"
                in 'A'..'Z' -> String(Character.toChars(0x1D538 + (ch - 'A')))
                in 'a'..'z' -> String(Character.toChars(0x1D552 + (ch - 'a')))
                in '0'..'9' -> String(Character.toChars(0x1D7D8 + (ch - '0')))
                else -> ch.toString()
            }
            append(mapped)
        }
    }

    private fun mapMathCalligraphic(input: String): String = buildString(input.length * 2) {
        for (ch in input) {
            val mapped = when (ch) {
                'B' -> "ℬ"
                'E' -> "ℰ"
                'F' -> "ℱ"
                'H' -> "ℋ"
                'I' -> "ℐ"
                'L' -> "ℒ"
                'M' -> "ℳ"
                'R' -> "ℛ"
                in 'A'..'Z' -> String(Character.toChars(0x1D49C + (ch - 'A')))
                else -> ch.toString()
            }
            append(mapped)
        }
    }

    private fun mapMathFraktur(input: String): String = buildString(input.length * 2) {
        for (ch in input) {
            val mapped = when (ch) {
                'C' -> "ℭ"
                'H' -> "ℌ"
                'I' -> "ℑ"
                'R' -> "ℜ"
                'Z' -> "ℨ"
                in 'A'..'Z' -> String(Character.toChars(0x1D504 + (ch - 'A')))
                in 'a'..'z' -> String(Character.toChars(0x1D51E + (ch - 'a')))
                else -> ch.toString()
            }
            append(mapped)
        }
    }

    private fun mapSuperscripts(input: String): String? {
        if (input.isEmpty()) return null
        val chars = CharArray(input.length)
        for (i in 0 until input.length) {
            val mapped = mapSuperscriptChar(input[i])
            if (mapped == '\u0000') return null
            chars[i] = mapped
        }
        return String(chars)
    }

    private fun mapSubscripts(input: String): String? {
        if (input.isEmpty()) return null
        val chars = CharArray(input.length)
        for (i in 0 until input.length) {
            val mapped = mapSubscriptChar(input[i])
            if (mapped == '\u0000') return null
            chars[i] = mapped
        }
        return String(chars)
    }

    private fun skipSpaces(source: String, start: Int): Int {
        var i = start
        while (i < source.length && source[i] == ' ') i++
        return i
    }

    private fun readLatexGroup(source: String, start: Int): TexGroup? {
        if (start >= source.length || source[start] != '{') return null
        var depth = 0
        var index = start
        while (index < source.length) {
            val ch = source[index]
            if (ch == '\\') {
                index += 2
                continue
            }
            if (ch == '{') {
                depth++
                index++
                continue
            }
            if (ch == '}') {
                depth--
                if (depth == 0) {
                    return TexGroup(
                        content = source.substring(start + 1, index),
                        end = index + 1,
                    )
                }
            }
            index++
        }
        return null
    }

    private fun firstNonWhitespaceIndex(line: String): Int {
        for (i in 0 until line.length) {
            if (!line[i].isWhitespace()) return i
        }
        return -1
    }

    private fun isBlockQuoteLine(line: String): Boolean {
        val idx = firstNonWhitespaceIndex(line)
        return idx >= 0 && line[idx] == '>'
    }

    private fun stripBlockQuotePrefix(line: String): String {
        val idx = firstNonWhitespaceIndex(line)
        if (idx < 0 || line[idx] != '>') return line
        var next = idx + 1
        if (next < line.length && line[next].isWhitespace()) next++
        return line.substring(next)
    }

    private fun matchListLine(line: String): ListMatch? {
        val firstNonWs = firstNonWhitespaceIndex(line)
        if (firstNonWs < 0) return null
        val ch = line[firstNonWs]
        if (ch != '-' && ch != '+' && ch != '*' && ch !in '0'..'9') return null
        val match = LIST_LINE_REGEX.matchEntire(line) ?: return null
        val marker = match.groupValues[2]
        val ordered = marker.endsWith('.')
        return ListMatch(
            content = match.groupValues[3],
            indent = indentationWidth(match.groupValues[1]),
            ordered = ordered,
            startNumber = if (ordered) marker.dropLast(1).toIntOrNull() ?: 1 else 1,
        )
    }

    private fun isBlockStart(lines: List<String>, index: Int): Boolean {
        val line = lines[index]
        val firstNonWs = firstNonWhitespaceIndex(line)
        if (firstNonWs < 0) return false
        val firstChar = line[firstNonWs]
        when (firstChar) {
            '>' -> return true
            '<' -> if (firstNonWs <= 3 && DETAILS_OPEN_REGEX.matches(line)) return true
            '#' -> if (firstNonWs <= 3 && HEADING_REGEX.matches(line)) return true
            '$' -> if (firstNonWs + 1 < line.length && line[firstNonWs + 1] == '$') return true
            '\\' -> if (firstNonWs + 1 < line.length && line[firstNonWs + 1] == '[') return true
            '`', '~' -> if (firstNonWs <= 3 && matchCodeFence(line) != null) return true
            '-', '+', '*' -> {
                if (matchListLine(line) != null) return true
                if (firstNonWs <= 3 && HORIZONTAL_RULE_REGEX.matches(line)) return true
            }
            '_' -> if (firstNonWs <= 3 && HORIZONTAL_RULE_REGEX.matches(line)) return true
            in '0'..'9' -> if (matchListLine(line) != null) return true
        }
        return index + 1 < lines.size && '|' in line && TABLE_DELIMITER_REGEX.matches(lines[index + 1])
    }

    private fun matchCodeFence(line: String): CodeFence? {
        val len = line.length
        var i = 0
        while (i < len && i < 3 && line[i].isWhitespace()) i++
        if (i >= len) return null
        val fenceChar = line[i]
        if (fenceChar != '`' && fenceChar != '~') return null
        val start = i
        while (i < len && line[i] == fenceChar) i++
        val fenceLen = i - start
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
        return CodeFence(
            character = fenceChar,
            length = fenceLen,
            language = if (langEnd > langStart) line.substring(langStart, langEnd) else "",
        )
    }

    private fun isClosingCodeFence(line: String, fence: CodeFence): Boolean {
        val len = line.length
        var i = 0
        while (i < len && i < 3 && line[i].isWhitespace()) i++
        if (i >= len || line[i] != fence.character) return false
        val start = i
        while (i < len && line[i] == fence.character) i++
        if (i - start < fence.length) return false
        while (i < len) {
            if (!line[i].isWhitespace()) return false
            i++
        }
        return true
    }

    private fun isMetadataLine(trimmedLine: String): Boolean {
        if (!trimmedLine.startsWith("[](")) return false
        val link = readMarkdownLink(trimmedLine, 0, isImage = false) ?: return false
        if (link.label.isNotEmpty() || link.end != trimmedLine.length) return false
        return runCatching {
            val decoded = URLDecoder.decode(link.destination.replace("+", "%2B"), "UTF-8")
            val json = JSONObject(decoded)
            val version = json.opt("version")
            version is Number && version.toDouble().isFinite()
        }.getOrDefault(false)
    }

    private fun leadingIndent(line: String): Int {
        var width = 0
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (ch == ' ') {
                width += 1
            } else if (ch == '\t') {
                width += 4
            } else {
                break
            }
            i++
        }
        return width
    }

    private fun indentationWidth(indentation: String): Int {
        var width = 0
        for (ch in indentation) {
            width += if (ch == '\t') 4 else 1
        }
        return width
    }
}
