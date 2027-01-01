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
        val children: List<MarkdownTexNode>,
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

    private val parseCache = BoundedLruCache<String, List<MarkdownBlock>>(512)
    private val plainTextCache = BoundedLruCache<String, String>(512)
    private val markdownDetectCache = BoundedLruCache<String, Boolean>(1024)

    private val ALLOWED_LINK_SCHEMES = hashSetOf("http", "https", "mqqapi", "qqapi", "icalingua", "hikaria")
    private val ALLOWED_IMAGE_SCHEMES = hashSetOf("http", "https")
    private val HEADING_REGEX = Regex("""^\s{0,3}(#{1,6})\s+(.+?)\s*$""")
    private val HORIZONTAL_RULE_REGEX = Regex("""^\s{0,3}(?:(?:\*\s*){3,}|(?:-\s*){3,}|(?:_\s*){3,})$""")
    private val LIST_LINE_REGEX = Regex("""^(\s*)([-+*]|\d+\.)\s+(.+)$""")
    private val TASK_LIST_PREFIX_REGEX = Regex("""^\[([ xX])]\s+(.+)$""")
    private val TABLE_DELIMITER_REGEX = Regex("""^\s*\|?(?:\s*:?-{1,}:?\s*\|)+\s*(?::?-{1,}:?\s*\|?)?\s*$""")
    private val TABLE_DELIMITER_CELL_REGEX = Regex("""^:?-{1,}:?$""")
    private val IMAGE_DIMENSIONS_REGEX = Regex("""\s*#(\d+)px(?:\s+#(\d+)px)?\s*$""", RegexOption.IGNORE_CASE)
    private val TEX_COLOR_CMD_REGEX = Regex("""\\(colorbox|textcolor)\b\s*""")
    private val TEX_COMMAND_REGEX = Regex("""\\([a-zA-Z]+|[^a-zA-Z\s])""")
    private val TEX_BEGIN_END_REGEX = Regex("""\\(begin|end)\s*\{([^}]*)\}""")
    private val ICA_AT_REGEX = Regex("""<IcaAt\s+qq=["']?(\d+|all)["']?>([^<]*)</IcaAt>""", RegexOption.IGNORE_CASE)
    private val LEGACY_AT_REGEX = Regex("""<IcalinguaAt\s+qq=["']?(\d+|all)["']?>([\s\S]*?)</IcalinguaAt>""", RegexOption.IGNORE_CASE)
    private val FACE_REGEX = Regex("""\[Face:\s*(\d+)]""")
    private val QLOTTIE_REGEX = Regex("""\[QLottie:\s*\d+\s*,\s*(\d+)(?:\s*,\s*\d+)?]""")
    private val BARE_URL_REGEX = Regex("""https?://[^\s<>"'\u4e00-\u9fff\u3000-\u303f\uff00-\uffef]+""", RegexOption.IGNORE_CASE)
    private val ASCII_DUNDER_IDENTIFIER_REGEX = Regex("""^[a-zA-Z][a-zA-Z0-9]*$""")
    private const val EMOTICON_ADJACENT_CHARS = "=^<>~"

    private val INLINE_FORMATS = listOf(
        FormatDelimiter("***") { children -> MarkdownInline.BoldItalic(children) },
        FormatDelimiter("**") { children -> MarkdownInline.Bold(children) },
        FormatDelimiter("__") { children -> MarkdownInline.BoldUnderline(children) },
        FormatDelimiter("~~") { children -> MarkdownInline.Strikethrough(children) },
        FormatDelimiter("*") { children -> MarkdownInline.Italic(children) },
        FormatDelimiter("_") { children -> MarkdownInline.Italic(children) },
    )

    private val TEX_SYMBOLS = mapOf(
        "pm" to "±",
        "mp" to "∓",
        "times" to "×",
        "cdot" to "·",
        "div" to "÷",
        "le" to "≤",
        "leq" to "≤",
        "ge" to "≥",
        "geq" to "≥",
        "ne" to "≠",
        "neq" to "≠",
        "approx" to "≈",
        "equiv" to "≡",
        "infty" to "∞",
        "to" to "→",
        "rightarrow" to "→",
        "leftarrow" to "←",
        "leftrightarrow" to "↔",
        "Rightarrow" to "⇒",
        "Leftarrow" to "⇐",
        "Leftrightarrow" to "⇔",
        "sum" to "∑",
        "prod" to "∏",
        "int" to "∫",
        "partial" to "∂",
        "nabla" to "∇",
        "forall" to "∀",
        "exists" to "∃",
        "in" to "∈",
        "notin" to "∉",
        "subset" to "⊂",
        "subseteq" to "⊆",
        "cup" to "∪",
        "cap" to "∩",
        "emptyset" to "∅",
        "deg" to "°",
        "angle" to "∠",
        "perp" to "⊥",
        "parallel" to "∥",
        "dots" to "…",
        "cdots" to "⋯",
        "ldots" to "…",
        "alpha" to "α",
        "beta" to "β",
        "gamma" to "γ",
        "delta" to "δ",
        "epsilon" to "ε",
        "varepsilon" to "ε",
        "zeta" to "ζ",
        "eta" to "η",
        "theta" to "θ",
        "iota" to "ι",
        "kappa" to "κ",
        "lambda" to "λ",
        "mu" to "μ",
        "nu" to "ν",
        "xi" to "ξ",
        "pi" to "π",
        "rho" to "ρ",
        "sigma" to "σ",
        "tau" to "τ",
        "upsilon" to "υ",
        "phi" to "φ",
        "varphi" to "φ",
        "chi" to "χ",
        "psi" to "ψ",
        "omega" to "ω",
        "Gamma" to "Γ",
        "Delta" to "Δ",
        "Theta" to "Θ",
        "Lambda" to "Λ",
        "Xi" to "Ξ",
        "Pi" to "Π",
        "Sigma" to "Σ",
        "Phi" to "Φ",
        "Psi" to "Ψ",
        "Omega" to "Ω",
        "," to " ",
        ";" to " ",
        ":" to " ",
        "!" to "",
        " " to " ",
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

    fun parse(source: String): List<MarkdownBlock> {
        if (source.isEmpty()) return emptyList()
        if (source.length <= MAX_CACHEABLE_SOURCE_LEN) {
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
        if (message.deleted && !(antiRecallEnabled && RecallInfoFormatter.hasPreservedContent(message))) {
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
        if (message.deleted && !(antiRecallEnabled && RecallInfoFormatter.hasPreservedContent(message))) {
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
        if (message.deleted && !(antiRecallEnabled && RecallInfoFormatter.hasPreservedContent(message))) {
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
                is MarkdownBlock.BulletList -> {
                    val itemsText = listToFallbackText(block)
                    if (itemsText.isNotEmpty()) parts.add(itemsText)
                }
                is MarkdownBlock.CodeBlock -> {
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
                '#', '`', '*', '_', '~', '[', '>', '|', '$', '\\', '-', '+', '.', '<' -> return true
            }
        }
        return false
    }

    private fun hasMarkdownSyntaxUncached(source: String): Boolean {
        val normalized = normalizeSource(source)
        val lines = normalized.split('\n')

        var sawContentBeforeHr = false
        var sawHrAfterContent = false
        var consecutiveListCount = 0
        var lastListOrdered: Boolean? = null
        var i = 0

        while (i < lines.size) {
            val line = lines[i]
            val firstNonWs = firstNonWhitespaceIndex(line)
            if (firstNonWs < 0) {
                i++
                continue
            }
            val firstChar = line[firstNonWs]
            val trimmed = if (firstNonWs == 0 && !line[line.lastIndex].isWhitespace()) line else line.trim()

            if (firstChar == '[' && isMetadataLine(trimmed)) {
                i++
                continue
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

            if ((firstChar == '`' || firstChar == '~') && firstNonWs <= 3) {
                val fence = matchCodeFence(line)
                if (fence != null) {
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
                        if (fence.character == '`' || hasNonBlankBody) {
                            return true
                        }
                        i = closingIdx + 1
                        continue
                    }
                }
            }

            if ((firstChar == '-' || firstChar == '_' || firstChar == '*') &&
                firstNonWs <= 3 &&
                HORIZONTAL_RULE_REGEX.matches(line)
            ) {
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
                val table = tryParseTable(lines, i)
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
                if (hasInlineMarkdownSyntax(listMatch.content)) {
                    return true
                }
                i++
                continue
            }

            consecutiveListCount = 0
            lastListOrdered = null

            if (hasInlineMarkdownSyntax(trimmed)) {
                return true
            }
            i++
        }

        return false
    }

    private fun isMeaningfulBlockQuoteBody(quoteBody: String): Boolean {
        if (quoteBody.isEmpty()) return false
        if (quoteBody.endsWith('<') && quoteBody.length <= 6) return false
        if (quoteBody.startsWith('>') || quoteBody.startsWith('#')) return true
        return quoteBody.any { it.isLetterOrDigit() }
    }

    private fun hasInlineMarkdownSyntax(line: String): Boolean {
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
                    val end = line.indexOf('>', index + 1)
                    if (end > index + 1) {
                        val dest = line.substring(index + 1, end)
                        if (sanitizeUrl(dest, imageOnly = false) != null) return true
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
                    val link = readMarkdownLink(line, index, isImage = false)
                    if (link != null) {
                        if (link.label.isNotBlank() && sanitizeUrl(link.destination, imageOnly = false) != null) {
                            return true
                        }
                        index = link.end
                        continue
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
                '*', '_', '~' -> {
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
            "*" -> trimmed.any { it.isLetterOrDigit() }
            "_" -> trimmed.any { it.isLetter() }
            else -> true
        }
    }

    private fun parseUncached(source: String): List<MarkdownBlock> {
        val normalized = normalizeSource(source)
        val rawBlocks = parseBlocks(normalized.split('\n'))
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

    fun parseTexNodes(expression: String): List<MarkdownTexNode> {
        if (expression.isEmpty()) return emptyList()
        return parseTexSlice(expression.trim())
    }

    fun texNodesToPlainText(nodes: List<MarkdownTexNode>): String = buildString {
        nodes.forEach { node ->
            when (node) {
                is MarkdownTexNode.Text -> append(node.text)
                is MarkdownTexNode.Styled -> append(texNodesToPlainText(node.children))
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
                is MarkdownBlock.BulletList -> {
                    val itemsText = listToPlainText(block)
                    if (itemsText.isNotEmpty()) parts.add(itemsText)
                }
                is MarkdownBlock.CodeBlock -> {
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

    private fun parseBlocks(lines: List<String>): List<MarkdownBlock> {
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

            if (firstChar == '$' || firstChar == '\\') {
                val displayMath = readDisplayMathBlock(lines, index)
                if (displayMath != null) {
                    result.add(
                        MarkdownBlock.DisplayMath(
                            nodes = parseTexNodes(displayMath.first),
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
                    result.add(MarkdownBlock.Heading(level = level, inlines = parseInlines(headingMatch.groupValues[2])))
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
                    result.add(MarkdownBlock.CodeBlock(language = fence.language, code = codeLines.joinToString("\n")))
                    continue
                }
            }

            if (firstChar == '>') {
                val quoteLines = mutableListOf<String>()
                while (index < lines.size && isBlockQuoteLine(lines[index])) {
                    quoteLines.add(stripBlockQuotePrefix(lines[index]))
                    index++
                }
                result.add(MarkdownBlock.BlockQuote(normalizeSpacers(parseBlocks(quoteLines))))
                continue
            }

            if ((firstChar == '-' || firstChar == '+' || firstChar == '*' || firstChar in '0'..'9') &&
                matchListLine(line) != null
            ) {
                val (listBlock, nextIndex) = parseList(lines, index)
                result.add(listBlock)
                index = nextIndex
                continue
            }

            if (index + 1 < lines.size && '|' in line) {
                val tableMatch = tryParseTable(lines, index)
                if (tableMatch != null) {
                    result.add(tableMatch.first)
                    index = tableMatch.second
                    continue
                }
            }

            val paragraphLines = mutableListOf<String>()
            while (index < lines.size && firstNonWhitespaceIndex(lines[index]) >= 0 && !isBlockStart(lines, index)) {
                val curTrimmed = lines[index].trim()
                if (curTrimmed[0] != '[' || !isMetadataLine(curTrimmed)) {
                    paragraphLines.add(curTrimmed)
                }
                index++
            }
            if (paragraphLines.isEmpty()) {
                paragraphLines.add(trimmed)
                index++
            }
            result.add(MarkdownBlock.Paragraph(lines = paragraphLines.map { parseInlines(it) }))
        }

        return result
    }

    private fun parseList(lines: List<String>, start: Int): Pair<MarkdownBlock.BulletList, Int> {
        val first = matchListLine(lines[start])!!
        val items = mutableListOf<MarkdownListItem>()
        var index = start

        while (index < lines.size) {
            val current = matchListLine(lines[index]) ?: break
            if (current.indent != first.indent || current.ordered != first.ordered) break

            val taskMatch = if (!first.ordered) TASK_LIST_PREFIX_REGEX.matchEntire(current.content) else null
            val checked = taskMatch?.groupValues?.get(1)?.let { it.equals("x", ignoreCase = true) }
            val firstLineContent = taskMatch?.groupValues?.get(2) ?: current.content
            val itemLines = mutableListOf(parseInlines(firstLineContent))
            val nestedLists = mutableListOf<MarkdownBlock.BulletList>()
            index++

            while (index < lines.size) {
                val nested = matchListLine(lines[index])
                if (nested != null && nested.indent > first.indent) {
                    val (nestedList, nextIdx) = parseList(lines, index)
                    nestedLists.add(nestedList)
                    index = nextIdx
                    continue
                }
                if (nested != null || lines[index].trim().isEmpty() || leadingIndent(lines[index]) <= first.indent) {
                    break
                }
                val contTrimmed = lines[index].trim()
                if (!isMetadataLine(contTrimmed)) {
                    itemLines.add(parseInlines(contTrimmed))
                }
                index++
            }

            items.add(MarkdownListItem(lines = itemLines, nestedLists = nestedLists, checked = checked))
        }

        return MarkdownBlock.BulletList(
            ordered = first.ordered,
            startNumber = first.startNumber,
            items = items,
        ) to index
    }

    private fun tryParseTable(lines: List<String>, start: Int): Pair<MarkdownBlock.Table, Int>? {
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
        val headers = headerCells.map { parseInlines(it) }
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
                parseInlines(raw)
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

    private fun hasInlineTrigger(source: String): Boolean {
        for (i in 0 until source.length) {
            when (source[i]) {
                '$', '\\', '`', '!', '[', '<', '*', '_', '~' -> return true
                ':' -> {
                    if (i >= 4 && source.regionMatches(i - 4, "http://", 0, 7, ignoreCase = true)) return true
                    if (i >= 5 && source.regionMatches(i - 5, "https://", 0, 8, ignoreCase = true)) return true
                }
            }
        }
        return false
    }

    fun parseInlines(source: String): List<MarkdownInline> {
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
                                nodes = parseTexNodes(inlineMath.expression),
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
                        if (source[index + 1] == '(') {
                            val inlineMath = readParenthesizedLatexMath(source, index)
                            if (inlineMath != null) {
                                flushText()
                                result.add(
                                    MarkdownInline.InlineMath(
                                        nodes = parseTexNodes(inlineMath.expression),
                                        rawExpression = inlineMath.expression,
                                    ),
                                )
                                index = inlineMath.end
                                continue
                            }
                        }
                        textBuf.append(source[index + 1])
                        index += 2
                        continue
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
                    val link = readMarkdownLink(source, index, isImage = false)
                    if (link != null) {
                        flushText()
                        val labelInlines = parseInlines(link.label)
                        val safeUrl = sanitizeUrl(link.destination, imageOnly = false)
                        if (safeUrl != null) {
                            result.add(MarkdownInline.Link(label = labelInlines, url = safeUrl))
                        } else {
                            appendCoalesced(result, labelInlines)
                        }
                        index = link.end
                        continue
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
                '*', '_', '~' -> {
                    val formatted = matchFormatting(source, index)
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

    private fun matchFormatting(source: String, index: Int): Pair<MarkdownInline, Int>? {
        val raw = matchFormattingRaw(source, index) ?: return null
        return raw.format.wrap(parseInlines(raw.inner)) to raw.end
    }

    private fun matchFormattingRaw(source: String, index: Int): RawFormatMatch? {
        for (format in INLINE_FORMATS) {
            val delim = format.delimiter
            if (!source.startsWith(delim, index)) continue
            val delimChar = delim[0]
            val contentStart = index + delim.length
            if (contentStart >= source.length) continue
            // CommonMark flanking rule: opening delimiter cannot be immediately followed by whitespace.
            if (source[contentStart].isWhitespace()) continue

            if (delimChar == '_') {
                if (index > 0 && (source[index - 1].isLetterOrDigit() || source[index - 1] == '_' || source[index - 1] in EMOTICON_ADJACENT_CHARS)) {
                    continue
                }
                if (source[contentStart] == '_') continue
            } else if (delimChar == '~') {
                // Only exact `~~...~~` matches strikethrough; 3+ tildes (`~~~`) remain literal waves.
                if ((index > 0 && source[index - 1] == '~') || source[contentStart] == '~') continue
            } else if (delim == "*") {
                if (source[contentStart] == '*') continue
            }

            var searchFrom = contentStart
            while (searchFrom < source.length) {
                val contentEnd = source.indexOf(delim, searchFrom)
                if (contentEnd <= contentStart) break
                val afterEnd = contentEnd + delim.length
                // Closing delimiter cannot be immediately preceded by whitespace.
                if (source[contentEnd - 1].isWhitespace()) {
                    searchFrom = afterEnd
                    continue
                }
                if (delimChar == '_') {
                    if (afterEnd < source.length && (source[afterEnd].isLetterOrDigit() || source[afterEnd] == '_' || source[afterEnd] in EMOTICON_ADJACENT_CHARS)) {
                        searchFrom = afterEnd
                        continue
                    }
                    if (source[contentEnd - 1] == '_') {
                        searchFrom = afterEnd
                        continue
                    }
                } else if (delimChar == '~') {
                    if (source[contentEnd - 1] == '~' || (afterEnd < source.length && source[afterEnd] == '~')) {
                        searchFrom = afterEnd
                        continue
                    }
                } else if (delim == "*") {
                    // Protect numeric/algebraic multiplication like `2*3*4`, `1920*1080*60`, `a*b*c`.
                    val prevIsAsciiAlnum = index > 0 && isAsciiAlphaNum(source[index - 1])
                    val nextIsAsciiAlnum = afterEnd < source.length && isAsciiAlphaNum(source[afterEnd])
                    if (prevIsAsciiAlnum && (nextIsAsciiAlnum || source[contentStart].isDigit())) {
                        searchFrom = afterEnd
                        continue
                    }
                }
                val inner = source.substring(contentStart, contentEnd)
                if (inner.all { it == delimChar }) {
                    searchFrom = afterEnd
                    continue
                }
                return RawFormatMatch(format = format, delimiter = delim, inner = inner, end = afterEnd)
            }
        }
        return null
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
        val end = findLatexDelimiter(source, contentStart, delimiter)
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

    private fun findLatexDelimiter(source: String, start: Int, delimiter: String): Int {
        var escaped = false
        var index = start
        val limit = source.length - delimiter.length
        while (index <= limit) {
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

    private fun parseTexSlice(source: String): List<MarkdownTexNode> {
        val nodes = mutableListOf<MarkdownTexNode>()
        val textBuf = StringBuilder()
        var index = 0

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

        while (index < source.length) {
            val ch = source[index]

            if (ch == '{') {
                val group = readLatexGroup(source, index)
                if (group != null) {
                    flushText()
                    nodes.addAll(parseTexSlice(group.content))
                    index = group.end
                    continue
                }
            }

            if (ch == '\\') {
                val beginEnd = TEX_BEGIN_END_REGEX.matchAt(source, index)
                if (beginEnd != null) {
                    index += beginEnd.value.length
                    // Strip trailing whitespace/newline immediately following \begin{...}
                    while (index < source.length && source[index] == '\n') index++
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
                        val children = parseTexSlice(contentGroup.content)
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
                    when (cmdName) {
                        "textbf", "mathbf", "boldsymbol" -> {
                            val group = readLatexGroup(source, skipSpaces(source, afterCmd))
                            if (group != null) {
                                flushText()
                                nodes.add(MarkdownTexNode.Styled(bold = true, children = parseTexSlice(group.content)))
                                index = group.end
                                continue
                            }
                        }
                        "textit", "emph", "mathit" -> {
                            val group = readLatexGroup(source, skipSpaces(source, afterCmd))
                            if (group != null) {
                                flushText()
                                nodes.add(MarkdownTexNode.Styled(italic = true, children = parseTexSlice(group.content)))
                                index = group.end
                                continue
                            }
                        }
                        "underline" -> {
                            val group = readLatexGroup(source, skipSpaces(source, afterCmd))
                            if (group != null) {
                                flushText()
                                nodes.add(MarkdownTexNode.Styled(underline = true, children = parseTexSlice(group.content)))
                                index = group.end
                                continue
                            }
                        }
                        "text", "mathrm", "operatorname" -> {
                            val group = readLatexGroup(source, skipSpaces(source, afterCmd))
                            if (group != null) {
                                flushText()
                                nodes.addAll(parseTexSlice(group.content))
                                index = group.end
                                continue
                            }
                        }
                        "tiny", "scriptsize", "footnotesize", "small", "normalsize", "large", "Large", "huge" -> {
                            val scale = when (cmdName) {
                                "tiny", "scriptsize" -> 0.72f
                                "footnotesize", "small" -> 0.85f
                                "large", "Large", "huge" -> 1.18f
                                else -> 1.0f
                            }
                            val spaced = skipSpaces(source, afterCmd)
                            val group = readLatexGroup(source, spaced)
                            if (group != null) {
                                flushText()
                                nodes.add(
                                    MarkdownTexNode.Styled(
                                        sizeScale = scale,
                                        children = parseTexSlice(group.content),
                                    ),
                                )
                                index = group.end
                                continue
                            }
                            // Declaration style: \tiny 后续小字 applies to remainder of current scope.
                            flushText()
                            val remainder = source.substring(spaced)
                            nodes.add(
                                MarkdownTexNode.Styled(
                                    sizeScale = scale,
                                    children = parseTexSlice(remainder),
                                ),
                            )
                            return nodes
                        }
                        "href" -> {
                            val urlGroup = readLatexGroup(source, skipSpaces(source, afterCmd))
                            val labelGroup = urlGroup?.let { readLatexGroup(source, skipSpaces(source, it.end)) }
                            if (labelGroup != null) {
                                flushText()
                                nodes.addAll(parseTexSlice(labelGroup.content))
                                index = labelGroup.end
                                continue
                            }
                        }
                        "frac", "dfrac", "tfrac" -> {
                            val numGroup = readLatexGroup(source, skipSpaces(source, afterCmd))
                            val denGroup = numGroup?.let { readLatexGroup(source, skipSpaces(source, it.end)) }
                            if (numGroup != null && denGroup != null) {
                                flushText()
                                val numText = texNodesToPlainText(parseTexSlice(numGroup.content)).trim()
                                val denText = texNodesToPlainText(parseTexSlice(denGroup.content)).trim()
                                textBuf.append(if (numText.contains(' ') || numText.contains('+') || numText.contains('-')) "($numText)" else numText)
                                textBuf.append('/')
                                textBuf.append(if (denText.contains(' ') || denText.contains('+') || denText.contains('-')) "($denText)" else denText)
                                index = denGroup.end
                                continue
                            }
                        }
                        "sqrt" -> {
                            var cursor = skipSpaces(source, afterCmd)
                            var rootIndexText = ""
                            if (cursor < source.length && source[cursor] == '[') {
                                val endBracket = source.indexOf(']', cursor + 1)
                                if (endBracket > cursor) {
                                    rootIndexText = source.substring(cursor + 1, endBracket).trim()
                                    cursor = skipSpaces(source, endBracket + 1)
                                }
                            }
                            val radicand = readLatexGroup(source, cursor)
                            if (radicand != null) {
                                flushText()
                                val inner = texNodesToPlainText(parseTexSlice(radicand.content)).trim()
                                val prefix = if (rootIndexText.isNotEmpty()) {
                                    "${mapSuperscripts(rootIndexText) ?: rootIndexText}√"
                                } else {
                                    "√"
                                }
                                textBuf.append("$prefix($inner)")
                                index = radicand.end
                                continue
                            }
                        }
                        else -> {
                            val symbol = TEX_SYMBOLS[cmdName]
                            if (symbol != null) {
                                textBuf.append(symbol)
                                // Skip single trailing space after alphabetic TeX command
                                index = if (cmdName[0].isLetter() && afterCmd < source.length && source[afterCmd] == ' ') {
                                    afterCmd + 1
                                } else {
                                    afterCmd
                                }
                                continue
                            }
                        }
                    }
                    // Unknown command: skip the backslash + command name gracefully or render cleanly
                    index = afterCmd
                    continue
                }
            }

            if ((ch == '^' || ch == '_') && index + 1 < source.length) {
                val isSuper = ch == '^'
                val nextPos = skipSpaces(source, index + 1)
                val group = if (nextPos < source.length && source[nextPos] == '{') {
                    readLatexGroup(source, nextPos)
                } else {
                    null
                }
                val rawArg: String
                val endPos: Int
                if (group != null) {
                    rawArg = texNodesToPlainText(parseTexSlice(group.content)).trim()
                    endPos = group.end
                } else if (nextPos < source.length) {
                    rawArg = source[nextPos].toString()
                    endPos = nextPos + 1
                } else {
                    rawArg = ""
                    endPos = index + 1
                }
                val mapped = if (isSuper) mapSuperscripts(rawArg) else mapSubscripts(rawArg)
                if (mapped != null) {
                    textBuf.append(mapped)
                } else {
                    textBuf.append(if (isSuper) "^($rawArg)" else "_$rawArg")
                }
                index = endPos
                continue
            }

            if (ch == '&') {
                // Alignment tab inside aligned/matrix blocks
                textBuf.append(' ')
                index++
                continue
            }

            textBuf.append(ch)
            index++
        }

        flushText()
        return nodes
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
            if (line[i] == '`') return null
            i++
        }
        val langEnd = i
        while (i < len) {
            if (!line[i].isWhitespace()) return null
            i++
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
