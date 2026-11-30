// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import androidx.compose.runtime.Immutable
import java.util.Locale

@Immutable
data class ChatTextDisplayOptions(
    val panguEnabled: Boolean = false,
    val blockedWords: List<String> = emptyList(),
) {
    val isActive: Boolean get() = panguEnabled || blockedWords.isNotEmpty()
}

object MessageTextPostProcessor {
    const val MAX_BLOCKED_WORDS = 200

    private val URL_PROTECT_REGEX = Regex("""https?://[^\s<>"'\u4e00-\u9fff\u3000-\u303f\uff00-\uffef]+""")

    fun normalizeBlockedWords(words: Iterable<String>): List<String> {
        val out = ArrayList<String>()
        val seen = HashSet<String>()
        for (raw in words) {
            val clean = raw.replace("\r", "").replace("\n", "").trim()
            if (clean.isEmpty()) continue
            val key = clean.lowercase(Locale.ROOT)
            if (seen.add(key)) {
                out.add(clean)
                if (out.size >= MAX_BLOCKED_WORDS) break
            }
        }
        return out
    }

    fun removeBlockedWords(text: String, blockedWords: List<String>): String {
        if (text.isEmpty() || blockedWords.isEmpty()) return text
        val sorted = blockedWords
            .asSequence()
            .map { it.replace("\r", "").replace("\n", "").trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .sortedByDescending { it.length }
            .toList()
        if (sorted.isEmpty()) return text
        val pattern = Regex(sorted.joinToString("|") { Regex.escape(it) }, RegexOption.IGNORE_CASE)
        return pattern.replace(text, "")
    }

    fun processPlainText(text: String, options: ChatTextDisplayOptions): String {
        if (text.isEmpty() || !options.isActive) return text
        val stripped = removeBlockedWords(text, options.blockedWords)
        if (stripped.isEmpty()) return ""
        return if (options.panguEnabled) PanguFormatter.spacing(stripped) else stripped
    }

    fun processPlainPreviewText(text: String, options: ChatTextDisplayOptions): String {
        if (text.isEmpty() || !options.isActive) return text
        if (!text.contains("http://") && !text.contains("https://")) {
            return processPlainText(text, options)
        }
        val sb = StringBuilder(text.length)
        var cursor = 0
        for (match in URL_PROTECT_REGEX.findAll(text)) {
            if (match.range.first > cursor) {
                sb.append(processPlainText(text.substring(cursor, match.range.first), options))
            }
            sb.append(match.value)
            cursor = match.range.last + 1
        }
        if (cursor < text.length) {
            sb.append(processPlainText(text.substring(cursor), options))
        }
        return sb.toString()
    }

    fun processRichSegments(
        segments: List<FormattedSegment>,
        options: ChatTextDisplayOptions,
    ): List<FormattedSegment> {
        if (!options.isActive || segments.isEmpty()) return segments
        return segments.map { segment ->
            when (segment) {
                is FormattedSegment.Plain -> FormattedSegment.Plain(processPlainText(segment.text, options))
                is FormattedSegment.Mention,
                is FormattedSegment.Face,
                is FormattedSegment.Link,
                is FormattedSegment.UnicodeEmoji,
                -> segment
            }
        }
    }

    fun processMarkdownBlocks(
        blocks: List<MarkdownBlock>,
        options: ChatTextDisplayOptions,
    ): List<MarkdownBlock> {
        if (!options.isActive || blocks.isEmpty()) return blocks
        return blocks.map { block -> processMarkdownBlock(block, options) }
    }

    private fun processMarkdownBlock(
        block: MarkdownBlock,
        options: ChatTextDisplayOptions,
    ): MarkdownBlock = when (block) {
        is MarkdownBlock.Heading -> block.copy(inlines = processMarkdownInlines(block.inlines, options))
        is MarkdownBlock.Paragraph -> block.copy(
            lines = block.lines.map { line -> processMarkdownInlines(line, options) },
        )
        is MarkdownBlock.BlockQuote -> block.copy(blocks = processMarkdownBlocks(block.blocks, options))
        is MarkdownBlock.BulletList -> block.copy(
            items = block.items.map { item -> processMarkdownListItem(item, options) },
        )
        is MarkdownBlock.Table -> block.copy(
            headers = block.headers.map { cell -> processMarkdownInlines(cell, options) },
            rows = block.rows.map { row -> row.map { cell -> processMarkdownInlines(cell, options) } },
        )
        is MarkdownBlock.CodeBlock,
        is MarkdownBlock.DisplayMath,
        MarkdownBlock.HorizontalRule,
        MarkdownBlock.Spacer,
        -> block
    }

    private fun processMarkdownListItem(
        item: MarkdownListItem,
        options: ChatTextDisplayOptions,
    ): MarkdownListItem = item.copy(
        lines = item.lines.map { line -> processMarkdownInlines(line, options) },
        nestedLists = item.nestedLists.map { nested ->
            processMarkdownBlock(nested, options) as MarkdownBlock.BulletList
        },
    )

    private fun processMarkdownInlines(
        inlines: List<MarkdownInline>,
        options: ChatTextDisplayOptions,
    ): List<MarkdownInline> = inlines.map { inline ->
        when (inline) {
            is MarkdownInline.Text -> inline.copy(text = processPlainPreviewText(inline.text, options))
            is MarkdownInline.Bold -> inline.copy(children = processMarkdownInlines(inline.children, options))
            is MarkdownInline.BoldUnderline -> inline.copy(children = processMarkdownInlines(inline.children, options))
            is MarkdownInline.Italic -> inline.copy(children = processMarkdownInlines(inline.children, options))
            is MarkdownInline.BoldItalic -> inline.copy(children = processMarkdownInlines(inline.children, options))
            is MarkdownInline.Strikethrough -> inline.copy(children = processMarkdownInlines(inline.children, options))
            is MarkdownInline.Link -> inline.copy(label = processMarkdownInlines(inline.label, options))
            is MarkdownInline.Code,
            is MarkdownInline.Image,
            is MarkdownInline.InlineMath,
            -> inline
        }
    }
}
