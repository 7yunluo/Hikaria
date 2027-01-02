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

    private class CompiledBlockedWords(
        val sourceList: List<String>,
        val singleWord: String?,
        val regex: Regex?,
    )

    @Volatile
    private var lastCompiledBlockedWords: CompiledBlockedWords? = null
    private val blockedWordsCache = BoundedLruCache<List<String>, CompiledBlockedWords>(64)

    internal fun trimCaches(aggressive: Boolean) {
        blockedWordsCache.trim(aggressive)
        if (aggressive) {
            lastCompiledBlockedWords = null
        }
    }

    private fun compileBlockedWords(blockedWords: List<String>): CompiledBlockedWords {
        val last = lastCompiledBlockedWords
        if (last != null && (last.sourceList === blockedWords || last.sourceList == blockedWords)) {
            return last
        }
        val cached = blockedWordsCache.get(blockedWords)
        if (cached != null) {
            lastCompiledBlockedWords = cached
            return cached
        }
        val sorted = blockedWords
            .asSequence()
            .map { it.replace("\r", "").replace("\n", "").trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .sortedByDescending { it.length }
            .toList()
        val compiled = when {
            sorted.isEmpty() -> CompiledBlockedWords(blockedWords, singleWord = null, regex = null)
            sorted.size == 1 -> CompiledBlockedWords(
                sourceList = blockedWords,
                singleWord = sorted[0],
                regex = Regex(Regex.escape(sorted[0]), RegexOption.IGNORE_CASE),
            )
            else -> CompiledBlockedWords(
                sourceList = blockedWords,
                singleWord = null,
                regex = Regex(sorted.joinToString("|") { Regex.escape(it) }, RegexOption.IGNORE_CASE),
            )
        }
        blockedWordsCache.put(blockedWords, compiled)
        lastCompiledBlockedWords = compiled
        return compiled
    }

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
        val compiled = compileBlockedWords(blockedWords)
        val regex = compiled.regex ?: return text
        val single = compiled.singleWord
        if (single != null) {
            val firstIdx = text.indexOf(single, ignoreCase = true)
            if (firstIdx < 0) return text
            val sb = StringBuilder(text.length - single.length)
            var cursor = 0
            var idx = firstIdx
            while (idx >= 0) {
                if (idx > cursor) sb.append(text, cursor, idx)
                cursor = idx + single.length
                idx = text.indexOf(single, startIndex = cursor, ignoreCase = true)
            }
            if (cursor < text.length) sb.append(text, cursor, text.length)
            return sb.toString()
        }
        if (!regex.containsMatchIn(text)) return text
        return regex.replace(text, "")
    }

    fun processPlainText(text: String, options: ChatTextDisplayOptions): String {
        if (text.isEmpty() || !options.isActive) return text
        val stripped = if (options.blockedWords.isEmpty()) text else removeBlockedWords(text, options.blockedWords)
        if (stripped.isEmpty()) return ""
        return if (options.panguEnabled) PanguFormatter.spacing(stripped) else stripped
    }

    fun processPlainPreviewText(text: String, options: ChatTextDisplayOptions): String {
        if (text.isEmpty() || !options.isActive) return text
        if (text.indexOf("http") < 0 || (!text.contains("http://") && !text.contains("https://"))) {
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
        var out: ArrayList<FormattedSegment>? = null
        for (i in segments.indices) {
            val segment = segments[i]
            val next = if (segment is FormattedSegment.Plain) {
                val processed = processPlainText(segment.text, options)
                if (processed === segment.text) segment else FormattedSegment.Plain(processed)
            } else {
                segment
            }
            if (out != null) {
                out.add(next)
            } else if (next !== segment) {
                out = ArrayList<FormattedSegment>(segments.size).apply {
                    for (j in 0 until i) add(segments[j])
                    add(next)
                }
            }
        }
        return out ?: segments
    }

    fun processMarkdownBlocks(
        blocks: List<MarkdownBlock>,
        options: ChatTextDisplayOptions,
    ): List<MarkdownBlock> {
        if (!options.isActive || blocks.isEmpty()) return blocks
        return mapCopyOnWrite(blocks) { block -> processMarkdownBlock(block, options) }
    }

    private fun processMarkdownBlock(
        block: MarkdownBlock,
        options: ChatTextDisplayOptions,
    ): MarkdownBlock = when (block) {
        is MarkdownBlock.Heading -> {
            val next = processMarkdownInlines(block.inlines, options)
            if (next === block.inlines) block else block.copy(inlines = next)
        }
        is MarkdownBlock.Paragraph -> {
            val next = mapCopyOnWrite(block.lines) { line -> processMarkdownInlines(line, options) }
            if (next === block.lines) block else block.copy(lines = next)
        }
        is MarkdownBlock.BlockQuote -> {
            val next = processMarkdownBlocks(block.blocks, options)
            if (next === block.blocks) block else block.copy(blocks = next)
        }
        is MarkdownBlock.Alert -> {
            val next = processMarkdownBlocks(block.blocks, options)
            if (next === block.blocks) block else block.copy(blocks = next)
        }
        is MarkdownBlock.Details -> {
            val nextSummary = processMarkdownInlines(block.summary, options)
            val nextBlocks = processMarkdownBlocks(block.blocks, options)
            if (nextSummary === block.summary && nextBlocks === block.blocks) {
                block
            } else {
                block.copy(summary = nextSummary, blocks = nextBlocks)
            }
        }
        is MarkdownBlock.FootnoteSection -> {
            val nextItems = mapCopyOnWrite(block.items) { item ->
                val nextBlocks = processMarkdownBlocks(item.blocks, options)
                if (nextBlocks === item.blocks) item else item.copy(blocks = nextBlocks)
            }
            if (nextItems === block.items) block else block.copy(items = nextItems)
        }
        is MarkdownBlock.BulletList -> {
            val next = mapCopyOnWrite(block.items) { item -> processMarkdownListItem(item, options) }
            if (next === block.items) block else block.copy(items = next)
        }
        is MarkdownBlock.Table -> {
            val nextHeaders = mapCopyOnWrite(block.headers) { cell -> processMarkdownInlines(cell, options) }
            val nextRows = mapCopyOnWrite(block.rows) { row ->
                mapCopyOnWrite(row) { cell -> processMarkdownInlines(cell, options) }
            }
            if (nextHeaders === block.headers && nextRows === block.rows) {
                block
            } else {
                block.copy(headers = nextHeaders, rows = nextRows)
            }
        }
        is MarkdownBlock.CodeBlock,
        is MarkdownBlock.MermaidDiagram,
        is MarkdownBlock.DisplayMath,
        MarkdownBlock.HorizontalRule,
        MarkdownBlock.Spacer,
        -> block
    }

    private fun processMarkdownListItem(
        item: MarkdownListItem,
        options: ChatTextDisplayOptions,
    ): MarkdownListItem {
        val nextLines = mapCopyOnWrite(item.lines) { line -> processMarkdownInlines(line, options) }
        val nextNested = mapCopyOnWrite(item.nestedLists) { nested ->
            processMarkdownBlock(nested, options) as MarkdownBlock.BulletList
        }
        return if (nextLines === item.lines && nextNested === item.nestedLists) {
            item
        } else {
            item.copy(lines = nextLines, nestedLists = nextNested)
        }
    }

    private fun processMarkdownInlines(
        inlines: List<MarkdownInline>,
        options: ChatTextDisplayOptions,
    ): List<MarkdownInline> = mapCopyOnWrite(inlines) { inline ->
        when (inline) {
            is MarkdownInline.Text -> {
                val nextText = processPlainPreviewText(inline.text, options)
                if (nextText === inline.text) inline else inline.copy(text = nextText)
            }
            is MarkdownInline.Bold -> {
                val next = processMarkdownInlines(inline.children, options)
                if (next === inline.children) inline else inline.copy(children = next)
            }
            is MarkdownInline.BoldUnderline -> {
                val next = processMarkdownInlines(inline.children, options)
                if (next === inline.children) inline else inline.copy(children = next)
            }
            is MarkdownInline.Italic -> {
                val next = processMarkdownInlines(inline.children, options)
                if (next === inline.children) inline else inline.copy(children = next)
            }
            is MarkdownInline.BoldItalic -> {
                val next = processMarkdownInlines(inline.children, options)
                if (next === inline.children) inline else inline.copy(children = next)
            }
            is MarkdownInline.Strikethrough -> {
                val next = processMarkdownInlines(inline.children, options)
                if (next === inline.children) inline else inline.copy(children = next)
            }
            is MarkdownInline.Underline -> {
                val next = processMarkdownInlines(inline.children, options)
                if (next === inline.children) inline else inline.copy(children = next)
            }
            is MarkdownInline.Highlight -> {
                val next = processMarkdownInlines(inline.children, options)
                if (next === inline.children) inline else inline.copy(children = next)
            }
            is MarkdownInline.Spoiler -> {
                val next = processMarkdownInlines(inline.children, options)
                if (next === inline.children) inline else inline.copy(children = next)
            }
            is MarkdownInline.Subscript -> {
                val next = processMarkdownInlines(inline.children, options)
                if (next === inline.children) inline else inline.copy(children = next)
            }
            is MarkdownInline.Superscript -> {
                val next = processMarkdownInlines(inline.children, options)
                if (next === inline.children) inline else inline.copy(children = next)
            }
            is MarkdownInline.Link -> {
                val next = processMarkdownInlines(inline.label, options)
                if (next === inline.label) inline else inline.copy(label = next)
            }
            is MarkdownInline.Code,
            is MarkdownInline.KeyboardKey,
            is MarkdownInline.FootnoteRef,
            MarkdownInline.LineBreak,
            is MarkdownInline.Image,
            is MarkdownInline.InlineMath,
            is MarkdownInline.Mention,
            is MarkdownInline.Face,
            -> inline
        }
    }

    private inline fun <T> mapCopyOnWrite(items: List<T>, transform: (T) -> T): List<T> {
        if (items.isEmpty()) return items
        var out: ArrayList<T>? = null
        for (i in items.indices) {
            val oldItem = items[i]
            val newItem = transform(oldItem)
            if (out != null) {
                out.add(newItem)
            } else if (newItem !== oldItem) {
                out = ArrayList<T>(items.size).apply {
                    for (j in 0 until i) add(items[j])
                    add(newItem)
                }
            }
        }
        return out ?: items
    }
}
