// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import androidx.compose.runtime.Immutable

@Immutable
enum class MermaidFlowDirection {
    TD,
    BT,
    LR,
    RL,
}

@Immutable
enum class MermaidFlowShape {
    RECTANGLE,
    ROUNDED,
    STADIUM,
    SUBROUTINE,
    CYLINDER,
    CIRCLE,
    DOUBLE_CIRCLE,
    DIAMOND,
    HEXAGON,
    PARALLELOGRAM,
    PARALLELOGRAM_ALT,
    TRAPEZOID,
    TRAPEZOID_ALT,
    ASYMMETRIC,
    START_STATE,
    END_STATE,
}

@Immutable
enum class MermaidEdgeLineStyle {
    SOLID,
    DOTTED,
    THICK,
    INVISIBLE,
}

@Immutable
enum class MermaidEdgeArrowHead {
    NONE,
    ARROW,
    CIRCLE,
    CROSS,
}

@Immutable
data class MermaidNodeStyle(
    val fill: String? = null,
    val stroke: String? = null,
    val textColor: String? = null,
    val strokeWidthDp: Float? = null,
    val strokeDashed: Boolean = false,
) {
    fun mergeWith(override: MermaidNodeStyle): MermaidNodeStyle = MermaidNodeStyle(
        fill = override.fill ?: fill,
        stroke = override.stroke ?: stroke,
        textColor = override.textColor ?: textColor,
        strokeWidthDp = override.strokeWidthDp ?: strokeWidthDp,
        strokeDashed = override.strokeDashed || strokeDashed,
    )
}

@Immutable
data class MermaidFlowNode(
    val id: String,
    val label: String,
    val shape: MermaidFlowShape = MermaidFlowShape.RECTANGLE,
    val subgraphId: String? = null,
    val style: MermaidNodeStyle? = null,
    val cssClasses: List<String> = emptyList(),
)

@Immutable
data class MermaidFlowEdge(
    val fromId: String,
    val toId: String,
    val label: String? = null,
    val lineStyle: MermaidEdgeLineStyle = MermaidEdgeLineStyle.SOLID,
    val startHead: MermaidEdgeArrowHead = MermaidEdgeArrowHead.NONE,
    val endHead: MermaidEdgeArrowHead = MermaidEdgeArrowHead.ARROW,
)

@Immutable
data class MermaidSubgraph(
    val id: String,
    val title: String,
    val parentId: String? = null,
    val direction: MermaidFlowDirection? = null,
    val nodeIds: List<String> = emptyList(),
    val childSubgraphIds: List<String> = emptyList(),
    val style: MermaidNodeStyle? = null,
)

@Immutable
enum class MermaidParticipantKind {
    PARTICIPANT,
    ACTOR,
}

@Immutable
data class MermaidParticipant(
    val id: String,
    val alias: String,
    val kind: MermaidParticipantKind = MermaidParticipantKind.PARTICIPANT,
)

@Immutable
enum class MermaidSeqArrowKind {
    SOLID_ARROW,
    DOTTED_ARROW,
    SOLID_LINE,
    DOTTED_LINE,
    SOLID_CROSS,
    DOTTED_CROSS,
    SOLID_ASYNC,
    DOTTED_ASYNC,
    BIDIR_SOLID,
    BIDIR_DOTTED,
}

@Immutable
enum class MermaidSeqNotePosition {
    LEFT_OF,
    RIGHT_OF,
    OVER,
}

@Immutable
enum class MermaidSeqBlockKind {
    LOOP,
    ALT,
    OPT,
    PAR,
    CRITICAL,
    BREAK,
    RECT,
}

@Immutable
sealed interface MermaidSequenceEvent {
    @Immutable
    data class Message(
        val fromId: String,
        val toId: String,
        val arrow: MermaidSeqArrowKind,
        val text: String,
        val activateTarget: Boolean = false,
        val deactivateSource: Boolean = false,
        val sequenceNumber: Int? = null,
    ) : MermaidSequenceEvent

    @Immutable
    data class Activation(
        val participantId: String,
        val activate: Boolean,
    ) : MermaidSequenceEvent

    @Immutable
    data class Note(
        val position: MermaidSeqNotePosition,
        val participantIds: List<String>,
        val text: String,
    ) : MermaidSequenceEvent

    @Immutable
    data class BlockStart(
        val kind: MermaidSeqBlockKind,
        val label: String,
        val rectColor: String? = null,
    ) : MermaidSequenceEvent

    @Immutable
    data class BlockDivider(
        val keyword: String,
        val label: String,
    ) : MermaidSequenceEvent

    @Immutable
    data object BlockEnd : MermaidSequenceEvent
}

@Immutable
data class MermaidPieSlice(
    val label: String,
    val value: Double,
)

@Immutable
sealed interface MermaidDiagram {
    val rawSource: String

    @Immutable
    data class Flowchart(
        val direction: MermaidFlowDirection,
        val nodes: List<MermaidFlowNode>,
        val edges: List<MermaidFlowEdge>,
        val subgraphs: List<MermaidSubgraph>,
        val title: String? = null,
        val isStateDiagram: Boolean = false,
        override val rawSource: String,
    ) : MermaidDiagram

    @Immutable
    data class Sequence(
        val participants: List<MermaidParticipant>,
        val events: List<MermaidSequenceEvent>,
        val autoNumber: Boolean = false,
        val title: String? = null,
        override val rawSource: String,
    ) : MermaidDiagram

    @Immutable
    data class Pie(
        val title: String? = null,
        val showData: Boolean = false,
        val slices: List<MermaidPieSlice>,
        override val rawSource: String,
    ) : MermaidDiagram

    @Immutable
    data class Unsupported(
        val diagramType: String,
        override val rawSource: String,
    ) : MermaidDiagram

    @Immutable
    data class ParseError(
        val message: String,
        override val rawSource: String,
    ) : MermaidDiagram
}

/**
 * Pure-Kotlin Mermaid diagram parser supporting flowcharts/graphs, sequence diagrams,
 * state diagrams, and pie charts with graceful fallback for unsupported or malformed inputs.
 */
object MermaidDiagramParser {

    private val KNOWN_UNSUPPORTED_TYPES = setOf(
        "gantt",
        "classdiagram",
        "classdiagram-v2",
        "erdiagram",
        "journey",
        "gitgraph",
        "mindmap",
        "timeline",
        "quadrantchart",
        "requirementdiagram",
        "c4context",
        "c4container",
        "c4component",
        "c4dynamic",
        "c4deployment",
        "sankey-beta",
        "xychart-beta",
        "block-beta",
        "kanban",
        "architecture-beta",
        "packet-beta",
        "radar-beta",
        "zenuml",
    )

    private val BR_TAG_REGEX = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
    private val DIRECTIVE_REGEX = Regex("""%%\{[\s\S]*?\}%%""")
    private val FRONTMATTER_TITLE_REGEX = Regex("""^\s*title\s*:\s*(.+?)\s*$""", RegexOption.IGNORE_CASE)
    private val SEQ_PARTICIPANT_REGEX = Regex(
        """^(?:create\s+)?(participant|actor)\s+(.+?)(?:\s+as\s+(.+))?$""",
        RegexOption.IGNORE_CASE,
    )
    private val SEQ_NOTE_REGEX = Regex(
        """^note\s+(left\s+of|right\s+of|over)\s+([^:]+?)\s*:\s*(.*)$""",
        RegexOption.IGNORE_CASE,
    )
    private val STATE_ALIAS_REGEX = Regex(
        """^state\s+"([^"]+)"\s+as\s+([^\s{]+)\s*(\{)?$""",
        RegexOption.IGNORE_CASE,
    )
    private val STATE_COMPOSITE_REGEX = Regex(
        """^state\s+([^\s{]+)\s*\{$""",
        RegexOption.IGNORE_CASE,
    )
    private val PIE_ENTRY_REGEX = Regex("""^"((?:\\.|[^"\\])*)"\s*:\s*([+-]?(?:\d+\.?\d*|\.\d+))\s*$""")

    fun parse(source: String): MermaidDiagram {
        val normalized = source.replace("\r\n", "\n").replace('\r', '\n')
        if (normalized.isBlank()) {
            return MermaidDiagram.ParseError(
                message = "Mermaid 图表内容为空",
                rawSource = source,
            )
        }

        val preprocessed = preprocess(normalized)
        val lines = preprocessed.lines
        if (lines.isEmpty()) {
            return MermaidDiagram.ParseError(
                message = "未检测到有效的 Mermaid 图表语句",
                rawSource = source,
            )
        }

        val headerLine = lines.first().trim()
        val firstSemi = findTopLevelSemicolon(headerLine)
        val headerPart = if (firstSemi >= 0) headerLine.substring(0, firstSemi).trim() else headerLine
        val headerRest = if (firstSemi >= 0) headerLine.substring(firstSemi + 1).trim() else ""
        val bodyLines = buildList {
            if (headerRest.isNotEmpty()) add(headerRest)
            for (i in 1 until lines.size) {
                add(lines[i])
            }
        }

        val headerTokens = headerPart.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (headerTokens.isEmpty()) {
            return MermaidDiagram.ParseError(
                message = "未识别的图表声明",
                rawSource = source,
            )
        }

        val keyword = headerTokens[0]
        val keywordLower = keyword.lowercase()

        return when {
            keywordLower == "flowchart" || keywordLower == "graph" ||
                keywordLower == "flowchart-v2" || keywordLower == "flowchart-elk" -> {
                val direction = headerTokens.getOrNull(1)?.let(::parseDirection) ?: MermaidFlowDirection.TD
                parseFlowchart(
                    initialDirection = direction,
                    bodyLines = bodyLines,
                    title = preprocessed.title,
                    rawSource = source,
                )
            }

            keywordLower == "sequencediagram" -> {
                parseSequence(
                    bodyLines = bodyLines,
                    title = preprocessed.title,
                    rawSource = source,
                )
            }

            keywordLower == "statediagram" || keywordLower == "statediagram-v2" -> {
                parseStateDiagram(
                    bodyLines = bodyLines,
                    title = preprocessed.title,
                    rawSource = source,
                )
            }

            keywordLower == "pie" -> {
                parsePie(
                    headerPart = headerPart,
                    bodyLines = bodyLines,
                    frontmatterTitle = preprocessed.title,
                    rawSource = source,
                )
            }

            keywordLower in KNOWN_UNSUPPORTED_TYPES -> {
                MermaidDiagram.Unsupported(
                    diagramType = keyword,
                    rawSource = source,
                )
            }

            else -> {
                MermaidDiagram.Unsupported(
                    diagramType = keyword,
                    rawSource = source,
                )
            }
        }
    }

    private data class PreprocessedSource(
        val title: String?,
        val lines: List<String>,
    )

    private fun preprocess(source: String): PreprocessedSource {
        var text = source.trimStart('\uFEFF')
        var frontmatterTitle: String? = null

        val rawLines = text.split('\n')
        var startIdx = 0
        while (startIdx < rawLines.size && rawLines[startIdx].isBlank()) {
            startIdx++
        }
        if (startIdx < rawLines.size && rawLines[startIdx].trim() == "---") {
            var endIdx = -1
            for (i in (startIdx + 1) until rawLines.size) {
                if (rawLines[i].trim() == "---") {
                    endIdx = i
                    break
                }
            }
            if (endIdx > startIdx) {
                for (i in (startIdx + 1) until endIdx) {
                    val match = FRONTMATTER_TITLE_REGEX.matchEntire(rawLines[i])
                    if (match != null) {
                        frontmatterTitle = unquote(match.groupValues[1].trim())
                    }
                }
                text = rawLines.subList(endIdx + 1, rawLines.size).joinToString("\n")
            }
        }

        // Remove %%{init: ...}%% directives (can be multi-line)
        text = DIRECTIVE_REGEX.replace(text, "")

        val cleanedLines = mutableListOf<String>()
        var accTitle: String? = null
        for (line in text.split('\n')) {
            val stripped = stripLineComment(line).trim()
            if (stripped.isEmpty()) continue
            val lower = stripped.lowercase()
            if (lower.startsWith("acctitle:")) {
                accTitle = stripped.substringAfter(':').trim().takeIf { it.isNotEmpty() }
                continue
            }
            if (lower.startsWith("accdescr:") || lower.startsWith("accdescr{")) {
                continue
            }
            cleanedLines.add(stripped)
        }

        return PreprocessedSource(
            title = frontmatterTitle ?: accTitle,
            lines = cleanedLines,
        )
    }

    private fun stripLineComment(line: String): String {
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (ch == '"' && (i == 0 || line[i - 1] != '\\')) {
                inQuotes = !inQuotes
            } else if (!inQuotes && ch == '%' && i + 1 < line.length && line[i + 1] == '%') {
                return line.substring(0, i)
            }
            i++
        }
        return line
    }

    private fun parseDirection(token: String): MermaidFlowDirection? {
        return when (token.trim().uppercase()) {
            "TD", "TB" -> MermaidFlowDirection.TD
            "BT" -> MermaidFlowDirection.BT
            "LR" -> MermaidFlowDirection.LR
            "RL" -> MermaidFlowDirection.RL
            else -> null
        }
    }

    private fun unquote(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.length >= 2 && trimmed.startsWith('"') && trimmed.endsWith('"')) {
            return trimmed.substring(1, trimmed.length - 1).replace("\\\"", "\"")
        }
        if (trimmed.length >= 2 && trimmed.startsWith('\'') && trimmed.endsWith('\'')) {
            return trimmed.substring(1, trimmed.length - 1)
        }
        return trimmed
    }

    internal fun normalizeLabel(raw: String): String {
        var text = raw.trim()
        // Handle Mermaid markdown strings: "`text`"
        if (text.length >= 4 && text.startsWith("\"`") && text.endsWith("`\"")) {
            text = text.substring(2, text.length - 2)
        } else if (text.length >= 2 && text.startsWith('"') && text.endsWith('"')) {
            text = text.substring(1, text.length - 1).replace("\\\"", "\"")
        }
        text = BR_TAG_REGEX.replace(text, "\n")
        text = text.replace("\\n", "\n")
        text = text
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("#quot;", "\"")
            .replace("#35;", "#")
            .replace("&nbsp;", " ")
        return text
            .split('\n')
            .joinToString("\n") { it.trim() }
            .trim()
    }

    private fun findTopLevelSemicolon(text: String): Int {
        var inQuotes = false
        var parenDepth = 0
        var bracketDepth = 0
        var braceDepth = 0
        var inPipe = false
        for (i in text.indices) {
            val ch = text[i]
            if (ch == '"' && (i == 0 || text[i - 1] != '\\')) {
                inQuotes = !inQuotes
                continue
            }
            if (inQuotes) continue
            when (ch) {
                '|' -> inPipe = !inPipe
                '(' -> if (!inPipe) parenDepth++
                ')' -> if (!inPipe && parenDepth > 0) parenDepth--
                '[' -> if (!inPipe) bracketDepth++
                ']' -> if (!inPipe && bracketDepth > 0) bracketDepth--
                '{' -> if (!inPipe) braceDepth++
                '}' -> if (!inPipe && braceDepth > 0) braceDepth--
                ';' -> {
                    if (!inPipe && parenDepth == 0 && bracketDepth == 0 && braceDepth == 0) {
                        return i
                    }
                }
            }
        }
        return -1
    }

    private fun splitTopLevelStatements(lines: List<String>): List<String> {
        val result = mutableListOf<String>()
        for (line in lines) {
            var remaining = line.trim()
            while (remaining.isNotEmpty()) {
                val semi = findTopLevelSemicolon(remaining)
                if (semi < 0) {
                    result.add(remaining)
                    break
                }
                val part = remaining.substring(0, semi).trim()
                if (part.isNotEmpty()) result.add(part)
                remaining = remaining.substring(semi + 1).trim()
            }
        }
        return result
    }

    // -------------------------------------------------------------------------
    // Flowchart / Graph Parser
    // -------------------------------------------------------------------------

    private class MutableFlowNode(
        val id: String,
        var label: String,
        var shape: MermaidFlowShape,
        var hasExplicitDefinition: Boolean,
        var subgraphId: String?,
        val cssClasses: MutableList<String> = mutableListOf(),
    )

    private class MutableSubgraph(
        val id: String,
        var title: String,
        val parentId: String?,
        var direction: MermaidFlowDirection? = null,
        val nodeIds: LinkedHashSet<String> = LinkedHashSet(),
        val childSubgraphIds: LinkedHashSet<String> = LinkedHashSet(),
    )

    private fun parseFlowchart(
        initialDirection: MermaidFlowDirection,
        bodyLines: List<String>,
        title: String?,
        rawSource: String,
    ): MermaidDiagram {
        var rootDirection = initialDirection
        val statements = splitTopLevelStatements(bodyLines)

        val nodes = LinkedHashMap<String, MutableFlowNode>()
        val edges = mutableListOf<MermaidFlowEdge>()
        val subgraphs = LinkedHashMap<String, MutableSubgraph>()
        val subgraphStack = ArrayDeque<MutableSubgraph>()
        val classDefs = LinkedHashMap<String, MermaidNodeStyle>()
        val explicitStyles = LinkedHashMap<String, MermaidNodeStyle>()

        fun currentSubgraph(): MutableSubgraph? = subgraphStack.lastOrNull()

        fun registerNode(parsed: ParsedFlowNodeRef): String {
            val existing = nodes[parsed.id]
            val activeSg = currentSubgraph()
            if (existing == null) {
                val node = MutableFlowNode(
                    id = parsed.id,
                    label = parsed.label ?: parsed.id,
                    shape = parsed.shape ?: MermaidFlowShape.RECTANGLE,
                    hasExplicitDefinition = parsed.shape != null || parsed.label != null,
                    subgraphId = activeSg?.id,
                )
                parsed.inlineClass?.let { cls ->
                    if (cls !in node.cssClasses) node.cssClasses.add(cls)
                }
                nodes[parsed.id] = node
                activeSg?.nodeIds?.add(parsed.id)
            } else {
                if (parsed.shape != null || parsed.label != null) {
                    if (parsed.label != null) existing.label = parsed.label
                    if (parsed.shape != null) existing.shape = parsed.shape
                    existing.hasExplicitDefinition = true
                }
                if (activeSg != null && existing.subgraphId == null) {
                    existing.subgraphId = activeSg.id
                    activeSg.nodeIds.add(parsed.id)
                }
                parsed.inlineClass?.let { cls ->
                    if (cls !in existing.cssClasses) existing.cssClasses.add(cls)
                }
            }
            return parsed.id
        }

        var syntheticSubgraphCounter = 0

        for (stmt in statements) {
            val trimmed = stmt.trim()
            if (trimmed.isEmpty()) continue
            val lower = trimmed.lowercase()

            when {
                lower == "end" -> {
                    if (subgraphStack.isNotEmpty()) {
                        subgraphStack.removeLast()
                    }
                    continue
                }

                lower.startsWith("direction ") || lower.startsWith("direction\t") -> {
                    val dirToken = trimmed.substringAfter(' ').trim()
                    val parsedDir = parseDirection(dirToken)
                    if (parsedDir != null) {
                        val sg = currentSubgraph()
                        if (sg != null) {
                            sg.direction = parsedDir
                        } else {
                            rootDirection = parsedDir
                        }
                    }
                    continue
                }

                lower == "subgraph" || lower.startsWith("subgraph ") || lower.startsWith("subgraph\t") -> {
                    val rest = trimmed.substring(8).trim()
                    val parent = currentSubgraph()
                    val (sgId, sgTitle) = parseSubgraphHeader(rest, ++syntheticSubgraphCounter)
                    val sg = subgraphs.getOrPut(sgId) {
                        MutableSubgraph(
                            id = sgId,
                            title = sgTitle,
                            parentId = parent?.id,
                        )
                    }
                    if (sgTitle.isNotEmpty()) sg.title = sgTitle
                    parent?.childSubgraphIds?.add(sgId)
                    subgraphStack.addLast(sg)
                    continue
                }

                lower.startsWith("style ") || lower.startsWith("style\t") -> {
                    val rest = trimmed.substring(5).trim()
                    val splitIdx = rest.indexOfFirst { it.isWhitespace() }
                    if (splitIdx > 0) {
                        val targetId = rest.substring(0, splitIdx).trim()
                        val styleBody = rest.substring(splitIdx + 1).trim()
                        val parsedStyle = parseStyleDeclarations(styleBody)
                        val prev = explicitStyles[targetId]
                        explicitStyles[targetId] = prev?.mergeWith(parsedStyle) ?: parsedStyle
                    }
                    continue
                }

                lower.startsWith("classdef ") || lower.startsWith("classdef\t") -> {
                    val rest = trimmed.substring(8).trim()
                    val splitIdx = rest.indexOfFirst { it.isWhitespace() }
                    if (splitIdx > 0) {
                        val className = rest.substring(0, splitIdx).trim()
                        val styleBody = rest.substring(splitIdx + 1).trim()
                        val parsedStyle = parseStyleDeclarations(styleBody)
                        val prev = classDefs[className]
                        classDefs[className] = prev?.mergeWith(parsedStyle) ?: parsedStyle
                    }
                    continue
                }

                lower.startsWith("class ") || lower.startsWith("class\t") -> {
                    val rest = trimmed.substring(5).trim()
                    val lastSpace = rest.lastIndexOfAny(charArrayOf(' ', '\t'))
                    if (lastSpace > 0) {
                        val idsPart = rest.substring(0, lastSpace).trim()
                        val className = rest.substring(lastSpace + 1).trim()
                        if (className.isNotEmpty()) {
                            idsPart.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { nodeId ->
                                val node = nodes.getOrPut(nodeId) {
                                    MutableFlowNode(
                                        id = nodeId,
                                        label = nodeId,
                                        shape = MermaidFlowShape.RECTANGLE,
                                        hasExplicitDefinition = false,
                                        subgraphId = currentSubgraph()?.id,
                                    ).also { currentSubgraph()?.nodeIds?.add(nodeId) }
                                }
                                if (className !in node.cssClasses) {
                                    node.cssClasses.add(className)
                                }
                            }
                        }
                    }
                    continue
                }

                lower.startsWith("linkstyle ") || lower.startsWith("click ") -> {
                    continue
                }
            }

            // Parse node/edge chain statement
            parseFlowChainStatement(trimmed, ::registerNode, edges)
        }

        if (nodes.isEmpty() && subgraphs.isEmpty()) {
            return MermaidDiagram.ParseError(
                message = "流程图中未找到有效节点",
                rawSource = rawSource,
            )
        }

        val nonEmptySubgraphIds = subgraphs.values
            .filter { it.nodeIds.isNotEmpty() || it.childSubgraphIds.isNotEmpty() }
            .mapTo(HashSet()) { it.id }

        val finalNodes = nodes.values
            .filterNot { n -> !n.hasExplicitDefinition && n.id in nonEmptySubgraphIds }
            .map { n ->
                var mergedStyle: MermaidNodeStyle? = null
                for (cls in n.cssClasses) {
                    val def = classDefs[cls] ?: continue
                    mergedStyle = mergedStyle?.mergeWith(def) ?: def
                }
                explicitStyles[n.id]?.let { exp ->
                    mergedStyle = mergedStyle?.mergeWith(exp) ?: exp
                }
                MermaidFlowNode(
                    id = n.id,
                    label = n.label.ifEmpty { n.id },
                    shape = n.shape,
                    subgraphId = n.subgraphId,
                    style = mergedStyle,
                    cssClasses = n.cssClasses.toList(),
                )
            }

        val finalSubgraphs = subgraphs.values.map { sg ->
            MermaidSubgraph(
                id = sg.id,
                title = sg.title,
                parentId = sg.parentId,
                direction = sg.direction,
                nodeIds = sg.nodeIds.toList(),
                childSubgraphIds = sg.childSubgraphIds.toList(),
                style = explicitStyles[sg.id],
            )
        }

        return MermaidDiagram.Flowchart(
            direction = rootDirection,
            nodes = finalNodes,
            edges = edges,
            subgraphs = finalSubgraphs,
            title = title,
            isStateDiagram = false,
            rawSource = rawSource,
        )
    }

    private fun parseSubgraphHeader(rest: String, counter: Int): Pair<String, String> {
        if (rest.isEmpty()) {
            val id = "__sg_$counter"
            return id to ""
        }
        if (rest.startsWith('"') && rest.endsWith('"') && rest.length >= 2) {
            val title = normalizeLabel(rest)
            return "__sg_$counter" to title
        }
        // Pattern: id [Title] or id["Title"]
        val openBracket = findCharOutsideQuotes(rest, '[')
        if (openBracket > 0 && rest.endsWith(']')) {
            val id = rest.substring(0, openBracket).trim()
            val titleRaw = rest.substring(openBracket + 1, rest.length - 1)
            val title = normalizeLabel(titleRaw)
            return id.ifEmpty { "__sg_$counter" } to title
        }
        val hasSpace = rest.any { it.isWhitespace() }
        return if (hasSpace) {
            "__sg_$counter" to normalizeLabel(rest)
        } else {
            rest to normalizeLabel(rest)
        }
    }

    private fun findCharOutsideQuotes(text: String, target: Char): Int {
        var inQuotes = false
        for (i in text.indices) {
            val ch = text[i]
            if (ch == '"' && (i == 0 || text[i - 1] != '\\')) {
                inQuotes = !inQuotes
            } else if (!inQuotes && ch == target) {
                return i
            }
        }
        return -1
    }

    private fun parseStyleDeclarations(body: String): MermaidNodeStyle {
        var fill: String? = null
        var stroke: String? = null
        var textColor: String? = null
        var strokeWidthDp: Float? = null
        var strokeDashed = false

        val declarations = splitStyleProperties(body)
        for (decl in declarations) {
            val colon = decl.indexOf(':')
            if (colon <= 0) continue
            val key = decl.substring(0, colon).trim().lowercase()
            val value = decl.substring(colon + 1).trim()
            if (value.isEmpty()) continue
            when (key) {
                "fill", "background", "background-color" -> fill = value
                "stroke", "border-color" -> stroke = value
                "color" -> textColor = value
                "stroke-width" -> {
                    val num = value.removeSuffix("px").removeSuffix("dp").trim().toFloatOrNull()
                    if (num != null && num > 0f) strokeWidthDp = num.coerceIn(0.5f, 6f)
                }
                "stroke-dasharray" -> {
                    strokeDashed = value != "0" && value.lowercase() != "none"
                }
            }
        }
        return MermaidNodeStyle(
            fill = fill,
            stroke = stroke,
            textColor = textColor,
            strokeWidthDp = strokeWidthDp,
            strokeDashed = strokeDashed,
        )
    }

    private fun splitStyleProperties(body: String): List<String> {
        // Split on commas outside parentheses (so rgb(10, 20, 30) is preserved!)
        val parts = mutableListOf<String>()
        val current = StringBuilder()
        var parenDepth = 0
        for (ch in body) {
            when (ch) {
                '(' -> {
                    parenDepth++
                    current.append(ch)
                }
                ')' -> {
                    if (parenDepth > 0) parenDepth--
                    current.append(ch)
                }
                ',' -> {
                    if (parenDepth == 0) {
                        parts.add(current.toString().trim())
                        current.clear()
                    } else {
                        current.append(ch)
                    }
                }
                else -> current.append(ch)
            }
        }
        if (current.isNotEmpty()) parts.add(current.toString().trim())
        return parts.filter { it.isNotEmpty() }
    }

    private data class ParsedFlowNodeRef(
        val id: String,
        val label: String?,
        val shape: MermaidFlowShape?,
        val inlineClass: String?,
    )

    private data class ParsedFlowEdgeOp(
        val lineStyle: MermaidEdgeLineStyle,
        val startHead: MermaidEdgeArrowHead,
        val endHead: MermaidEdgeArrowHead,
        val label: String?,
    )

    private fun parseFlowChainStatement(
        stmt: String,
        registerNode: (ParsedFlowNodeRef) -> String,
        edges: MutableList<MermaidFlowEdge>,
    ) {
        val scanner = FlowStatementScanner(stmt)
        var leftGroup = scanner.readNodeGroup()
        if (leftGroup.isEmpty()) return

        var leftIds = leftGroup.map(registerNode)
        while (true) {
            scanner.skipWhitespace()
            if (scanner.isAtEnd()) break
            val edgeOp = scanner.tryReadEdgeOperator() ?: break
            val rightGroup = scanner.readNodeGroup()
            if (rightGroup.isEmpty()) break
            val rightIds = rightGroup.map(registerNode)
            for (from in leftIds) {
                for (to in rightIds) {
                    edges.add(
                        MermaidFlowEdge(
                            fromId = from,
                            toId = to,
                            label = edgeOp.label,
                            lineStyle = edgeOp.lineStyle,
                            startHead = edgeOp.startHead,
                            endHead = edgeOp.endHead,
                        ),
                    )
                }
            }
            leftIds = rightIds
        }
    }

    private class FlowStatementScanner(private val src: String) {
        var pos: Int = 0
            private set

        fun isAtEnd(): Boolean = pos >= src.length

        fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        fun readNodeGroup(): List<ParsedFlowNodeRef> {
            val result = mutableListOf<ParsedFlowNodeRef>()
            skipWhitespace()
            val first = readSingleNode() ?: return emptyList()
            result.add(first)
            while (true) {
                val saved = pos
                skipWhitespace()
                if (pos < src.length && src[pos] == '&') {
                    pos++
                    skipWhitespace()
                    val next = readSingleNode()
                    if (next != null) {
                        result.add(next)
                    } else {
                        pos = saved
                        break
                    }
                } else {
                    pos = saved
                    break
                }
            }
            return result
        }

        private fun readSingleNode(): ParsedFlowNodeRef? {
            skipWhitespace()
            if (isAtEnd()) return null
            val id = readNodeId()
            if (id.isEmpty()) return null

            var shape: MermaidFlowShape? = null
            var label: String? = null
            val shapeParsed = tryReadShape()
            if (shapeParsed != null) {
                shape = shapeParsed.first
                label = shapeParsed.second
            }

            var inlineClass: String? = null
            if (pos + 2 < src.length && src.startsWith(":::", pos)) {
                pos += 3
                val clsStart = pos
                while (pos < src.length && isClassNameChar(src[pos])) pos++
                inlineClass = src.substring(clsStart, pos).takeIf { it.isNotEmpty() }
            }

            return ParsedFlowNodeRef(
                id = id,
                label = label,
                shape = shape,
                inlineClass = inlineClass,
            )
        }

        private fun readNodeId(): String {
            val start = pos
            while (pos < src.length) {
                val ch = src[pos]
                if (ch.isWhitespace()) break
                if (ch in charArrayOf('[', '(', '{', '>', '&', ';', '|', '"')) break
                if (src.startsWith(":::", pos)) break
                // Stop before any edge operator sequence
                if (looksLikeEdgeStartAt(pos)) break
                pos++
            }
            return src.substring(start, pos)
        }

        private fun looksLikeEdgeStartAt(index: Int): Boolean {
            if (index >= src.length) return false
            val ch = src[index]
            return when (ch) {
                '-' -> {
                    (index + 1 < src.length && (src[index + 1] == '-' || src[index + 1] == '.'))
                }
                '=' -> index + 1 < src.length && src[index + 1] == '='
                '~' -> index + 2 < src.length && src[index + 1] == '~' && src[index + 2] == '~'
                '<' -> {
                    index + 2 < src.length && (
                        src.startsWith("<--", index) ||
                            src.startsWith("<-.", index) ||
                            src.startsWith("<==", index)
                        )
                }
                'o', 'x' -> {
                    // Only treat as start head if at token start (or preceded by whitespace)
                    val atTokenBoundary = index == 0 || src[index - 1].isWhitespace()
                    atTokenBoundary && (
                        src.startsWith("${ch}--", index) ||
                            src.startsWith("${ch}-.", index) ||
                            src.startsWith("${ch}==", index)
                        )
                }
                else -> false
            }
        }

        private fun isClassNameChar(ch: Char): Boolean =
            ch.isLetterOrDigit() || ch == '_' || ch == '-'

        private fun tryReadShape(): Pair<MermaidFlowShape, String>? {
            if (isAtEnd()) return null
            // Match longest shape delimiters first!
            return when {
                src.startsWith("(((", pos) -> readDelimitedShape("(((", ")))", MermaidFlowShape.DOUBLE_CIRCLE)
                    ?: readDelimitedShape("((", "))", MermaidFlowShape.CIRCLE)
                    ?: readSingleBracketShape('(', ')', MermaidFlowShape.ROUNDED)

                src.startsWith("((", pos) -> readDelimitedShape("((", "))", MermaidFlowShape.CIRCLE)
                    ?: readSingleBracketShape('(', ')', MermaidFlowShape.ROUNDED)

                src.startsWith("([", pos) -> readDelimitedShape("([", "])", MermaidFlowShape.STADIUM)
                    ?: readSingleBracketShape('(', ')', MermaidFlowShape.ROUNDED)

                src.startsWith("[[", pos) -> readDelimitedShape("[[", "]]", MermaidFlowShape.SUBROUTINE)
                    ?: readSingleBracketShape('[', ']', MermaidFlowShape.RECTANGLE)

                src.startsWith("[(", pos) -> readDelimitedShape("[(", ")]", MermaidFlowShape.CYLINDER)
                    ?: readSingleBracketShape('[', ']', MermaidFlowShape.RECTANGLE)

                src.startsWith("{{", pos) -> readDelimitedShape("{{", "}}", MermaidFlowShape.HEXAGON)
                    ?: readSingleBracketShape('{', '}', MermaidFlowShape.DIAMOND)

                src.startsWith("[/", pos) -> readSlashBracketShape(startsWithBackslash = false)
                    ?: readSingleBracketShape('[', ']', MermaidFlowShape.RECTANGLE)

                src.startsWith("[\\", pos) -> readSlashBracketShape(startsWithBackslash = true)
                    ?: readSingleBracketShape('[', ']', MermaidFlowShape.RECTANGLE)

                src[pos] == '[' -> readSingleBracketShape('[', ']', MermaidFlowShape.RECTANGLE)
                src[pos] == '(' -> readSingleBracketShape('(', ')', MermaidFlowShape.ROUNDED)
                src[pos] == '{' -> readSingleBracketShape('{', '}', MermaidFlowShape.DIAMOND)
                src[pos] == '>' -> readDelimitedShape(">", "]", MermaidFlowShape.ASYMMETRIC)
                else -> null
            }
        }

        private fun readDelimitedShape(
            open: String,
            close: String,
            shape: MermaidFlowShape,
        ): Pair<MermaidFlowShape, String>? {
            if (!src.startsWith(open, pos)) return null
            val contentStart = pos + open.length
            val closeIdx = findClosingDelimiter(contentStart, close) ?: return null
            val rawLabel = src.substring(contentStart, closeIdx)
            pos = closeIdx + close.length
            return shape to normalizeLabel(rawLabel)
        }

        private fun readSlashBracketShape(startsWithBackslash: Boolean): Pair<MermaidFlowShape, String>? {
            val contentStart = pos + 2
            var i = contentStart
            var inQuotes = false
            while (i < src.length) {
                val ch = src[i]
                if (ch == '"' && (i == contentStart || src[i - 1] != '\\')) {
                    inQuotes = !inQuotes
                    i++
                    continue
                }
                if (!inQuotes && i + 1 < src.length && src[i + 1] == ']') {
                    if (ch == '/' || ch == '\\') {
                        val shape = when {
                            !startsWithBackslash && ch == '/' -> MermaidFlowShape.PARALLELOGRAM
                            !startsWithBackslash && ch == '\\' -> MermaidFlowShape.TRAPEZOID
                            startsWithBackslash && ch == '\\' -> MermaidFlowShape.PARALLELOGRAM_ALT
                            else -> MermaidFlowShape.TRAPEZOID_ALT
                        }
                        val rawLabel = src.substring(contentStart, i)
                        pos = i + 2
                        return shape to normalizeLabel(rawLabel)
                    }
                }
                if (!inQuotes && ch == ']') {
                    // Plain closing `]` without slash -> let fallback parse as rectangle (e.g. A[/api/v1])
                    return null
                }
                i++
            }
            return null
        }

        private fun readSingleBracketShape(
            openChar: Char,
            closeChar: Char,
            shape: MermaidFlowShape,
        ): Pair<MermaidFlowShape, String>? {
            if (pos >= src.length || src[pos] != openChar) return null
            val contentStart = pos + 1
            var i = contentStart
            var inQuotes = false
            var depth = 1
            while (i < src.length) {
                val ch = src[i]
                if (ch == '"' && (i == contentStart || src[i - 1] != '\\')) {
                    inQuotes = !inQuotes
                    i++
                    continue
                }
                if (!inQuotes) {
                    if (ch == openChar) {
                        depth++
                    } else if (ch == closeChar) {
                        depth--
                        if (depth == 0) {
                            val rawLabel = src.substring(contentStart, i)
                            pos = i + 1
                            return shape to normalizeLabel(rawLabel)
                        }
                    }
                }
                i++
            }
            return null
        }

        private fun findClosingDelimiter(start: Int, close: String): Int? {
            var i = start
            var inQuotes = false
            while (i <= src.length - close.length) {
                val ch = src[i]
                if (ch == '"' && (i == start || src[i - 1] != '\\')) {
                    inQuotes = !inQuotes
                    i++
                    continue
                }
                if (!inQuotes && src.startsWith(close, i)) {
                    return i
                }
                i++
            }
            return null
        }

        fun tryReadEdgeOperator(): ParsedFlowEdgeOp? {
            skipWhitespace()
            if (isAtEnd()) return null
            val saved = pos

            // Invisible edge: ~~~ (3+ ~)
            if (src.startsWith("~~~", pos)) {
                while (pos < src.length && src[pos] == '~') pos++
                val pipeLabel = tryReadPipeLabel()
                return ParsedFlowEdgeOp(
                    lineStyle = MermaidEdgeLineStyle.INVISIBLE,
                    startHead = MermaidEdgeArrowHead.NONE,
                    endHead = MermaidEdgeArrowHead.NONE,
                    label = pipeLabel,
                )
            }

            // Optional start head: <, o, x (must be followed by --, -., or ==)
            var startHead = MermaidEdgeArrowHead.NONE
            if (src[pos] == '<' || src[pos] == 'o' || src[pos] == 'x') {
                val nextTwo = src.substring(pos + 1, (pos + 3).coerceAtMost(src.length))
                if (nextTwo == "--" || nextTwo == "-." || nextTwo == "==") {
                    startHead = when (src[pos]) {
                        '<' -> MermaidEdgeArrowHead.ARROW
                        'o' -> MermaidEdgeArrowHead.CIRCLE
                        else -> MermaidEdgeArrowHead.CROSS
                    }
                    pos++
                }
            }

            // Try dotted edge first (-.- / -.-> / -. label .->)
            if (src.startsWith("-.", pos)) {
                val dotted = tryReadDottedShaft(startHead)
                if (dotted != null) return dotted
                pos = saved
                return null
            }

            // Try thick edge (=== / ==> / == label ==>)
            if (src.startsWith("==", pos)) {
                val thick = tryReadThickShaft(startHead)
                if (thick != null) return thick
                pos = saved
                return null
            }

            // Try solid edge (--- / --> / --o / --x / -- label -->)
            if (src.startsWith("--", pos)) {
                val solid = tryReadSolidShaft(startHead)
                if (solid != null) return solid
                pos = saved
                return null
            }

            pos = saved
            return null
        }

        private fun tryReadDottedShaft(startHead: MermaidEdgeArrowHead): ParsedFlowEdgeOp? {
            val shaftStart = pos
            // Case 1: pure dotted shaft (-.-, -.->, -..->, -.-o, -.-x)
            var scan = pos
            var hasDot = false
            while (scan < src.length && (src[scan] == '-' || src[scan] == '.')) {
                if (src[scan] == '.') hasDot = true
                scan++
            }
            if (hasDot && scan - shaftStart >= 3) {
                val (endHead, afterHead) = readEndHeadAt(scan)
                if (endHead != MermaidEdgeArrowHead.NONE || src[scan - 1] == '-') {
                    pos = afterHead
                    val pipeLabel = tryReadPipeLabel()
                    return ParsedFlowEdgeOp(
                        lineStyle = MermaidEdgeLineStyle.DOTTED,
                        startHead = startHead,
                        endHead = endHead,
                        label = pipeLabel,
                    )
                }
            }

            // Case 2: inline dotted label `-. text .->` or `-. text .-`
            val inlineStart = shaftStart + 2
            val closeMatch = findInlineEdgeClosing(inlineStart, listOf(".->", ".-o", ".-x", ".-"))
            if (closeMatch != null) {
                val (closePos, token) = closeMatch
                val rawLabel = src.substring(inlineStart, closePos)
                val endHead = when {
                    token.endsWith('>') -> MermaidEdgeArrowHead.ARROW
                    token.endsWith('o') -> MermaidEdgeArrowHead.CIRCLE
                    token.endsWith('x') -> MermaidEdgeArrowHead.CROSS
                    else -> MermaidEdgeArrowHead.NONE
                }
                pos = closePos + token.length
                return ParsedFlowEdgeOp(
                    lineStyle = MermaidEdgeLineStyle.DOTTED,
                    startHead = startHead,
                    endHead = endHead,
                    label = normalizeLabel(rawLabel).takeIf { it.isNotEmpty() },
                )
            }
            return null
        }

        private fun tryReadThickShaft(startHead: MermaidEdgeArrowHead): ParsedFlowEdgeOp? {
            val shaftStart = pos
            var scan = pos
            while (scan < src.length && src[scan] == '=') scan++
            val eqCount = scan - shaftStart
            val (endHead, afterHead) = readEndHeadAt(scan)

            // Pure thick arrow/line: `==>`, `===>`, `===`, `==o`, `==x`, `<===>`, `A==>B`, `A===B`
            val isPureThick = endHead != MermaidEdgeArrowHead.NONE ||
                eqCount >= 3 ||
                (startHead != MermaidEdgeArrowHead.NONE && eqCount >= 2)
            if (isPureThick) {
                pos = afterHead
                val pipeLabel = tryReadPipeLabel()
                return ParsedFlowEdgeOp(
                    lineStyle = MermaidEdgeLineStyle.THICK,
                    startHead = startHead,
                    endHead = endHead,
                    label = pipeLabel,
                )
            }

            // Inline label: `== text ==>`, `== text ===`, `== text ==o`, `== text ==x`
            if (eqCount == 2) {
                val inlineStart = shaftStart + 2
                val closeMatch = findInlineEdgeClosing(inlineStart, listOf("==>", "==o", "==x", "==="))
                if (closeMatch != null) {
                    val (closePos, token) = closeMatch
                    val rawLabel = src.substring(inlineStart, closePos)
                    val inlineEndHead = when {
                        token.endsWith('>') -> MermaidEdgeArrowHead.ARROW
                        token.endsWith('o') -> MermaidEdgeArrowHead.CIRCLE
                        token.endsWith('x') -> MermaidEdgeArrowHead.CROSS
                        else -> MermaidEdgeArrowHead.NONE
                    }
                    pos = closePos + token.length
                    return ParsedFlowEdgeOp(
                        lineStyle = MermaidEdgeLineStyle.THICK,
                        startHead = startHead,
                        endHead = inlineEndHead,
                        label = normalizeLabel(rawLabel).takeIf { it.isNotEmpty() },
                    )
                }
            }
            return null
        }

        private fun tryReadSolidShaft(startHead: MermaidEdgeArrowHead): ParsedFlowEdgeOp? {
            val shaftStart = pos
            var scan = pos
            while (scan < src.length && src[scan] == '-') scan++
            val dashCount = scan - shaftStart
            val (endHead, afterHead) = readEndHeadAt(scan)

            // Pure solid arrow/line: `-->`, `---->`, `---`, `--o`, `--x`, `<-->`, `o--o`, `x--x`, `A-->B`, `A---B`
            val isPureSolid = endHead != MermaidEdgeArrowHead.NONE ||
                dashCount >= 3 ||
                (startHead != MermaidEdgeArrowHead.NONE && dashCount >= 2)
            if (isPureSolid) {
                pos = afterHead
                val pipeLabel = tryReadPipeLabel()
                return ParsedFlowEdgeOp(
                    lineStyle = MermaidEdgeLineStyle.SOLID,
                    startHead = startHead,
                    endHead = endHead,
                    label = pipeLabel,
                )
            }

            // Inline label: `-- text -->`, `-- text ---`, `-- text --o`, `-- text --x`
            if (dashCount == 2) {
                val inlineStart = shaftStart + 2
                val closeMatch = findInlineEdgeClosing(inlineStart, listOf("-->", "--o", "--x", "---"))
                if (closeMatch != null) {
                    val (closePos, token) = closeMatch
                    val rawLabel = src.substring(inlineStart, closePos)
                    val inlineEndHead = when {
                        token.endsWith('>') -> MermaidEdgeArrowHead.ARROW
                        token.endsWith('o') -> MermaidEdgeArrowHead.CIRCLE
                        token.endsWith('x') -> MermaidEdgeArrowHead.CROSS
                        else -> MermaidEdgeArrowHead.NONE
                    }
                    pos = closePos + token.length
                    return ParsedFlowEdgeOp(
                        lineStyle = MermaidEdgeLineStyle.SOLID,
                        startHead = startHead,
                        endHead = inlineEndHead,
                        label = normalizeLabel(rawLabel).takeIf { it.isNotEmpty() },
                    )
                }
            }
            return null
        }

        private fun readEndHeadAt(index: Int): Pair<MermaidEdgeArrowHead, Int> {
            if (index >= src.length) return MermaidEdgeArrowHead.NONE to index
            return when (src[index]) {
                '>' -> MermaidEdgeArrowHead.ARROW to (index + 1)
                'o' -> {
                    val next = src.getOrNull(index + 1)
                    if (next == null || next.isWhitespace() || next == '|') {
                        MermaidEdgeArrowHead.CIRCLE to (index + 1)
                    } else {
                        MermaidEdgeArrowHead.NONE to index
                    }
                }
                'x' -> {
                    val next = src.getOrNull(index + 1)
                    if (next == null || next.isWhitespace() || next == '|') {
                        MermaidEdgeArrowHead.CROSS to (index + 1)
                    } else {
                        MermaidEdgeArrowHead.NONE to index
                    }
                }
                else -> MermaidEdgeArrowHead.NONE to index
            }
        }

        private fun findInlineEdgeClosing(start: Int, closers: List<String>): Pair<Int, String>? {
            var i = start
            var inQuotes = false
            while (i < src.length) {
                val ch = src[i]
                if (ch == '"' && (i == start || src[i - 1] != '\\')) {
                    inQuotes = !inQuotes
                    i++
                    continue
                }
                if (!inQuotes) {
                    for (token in closers) {
                        if (src.startsWith(token, i)) {
                            val afterIdx = i + token.length
                            val afterCh = src.getOrNull(afterIdx)
                            val validBoundary = when {
                                token.endsWith('>') -> true
                                afterCh == null || afterCh.isWhitespace() -> true
                                else -> false
                            }
                            if (validBoundary) {
                                return i to token
                            }
                        }
                    }
                }
                i++
            }
            return null
        }

        private fun tryReadPipeLabel(): String? {
            val saved = pos
            skipWhitespace()
            if (pos >= src.length || src[pos] != '|') {
                pos = saved
                return null
            }
            val start = pos + 1
            var i = start
            var inQuotes = false
            while (i < src.length) {
                val ch = src[i]
                if (ch == '"' && (i == start || src[i - 1] != '\\')) {
                    inQuotes = !inQuotes
                    i++
                    continue
                }
                if (!inQuotes && ch == '|') {
                    val raw = src.substring(start, i)
                    pos = i + 1
                    return normalizeLabel(raw).takeIf { it.isNotEmpty() }
                }
                i++
            }
            pos = saved
            return null
        }
    }

    // -------------------------------------------------------------------------
    // Sequence Diagram Parser
    // -------------------------------------------------------------------------

    private data class SeqArrowSpec(
        val token: String,
        val kind: MermaidSeqArrowKind,
    )

    private val SEQ_ARROWS_LONGEST_FIRST = listOf(
        SeqArrowSpec("<<-->>", MermaidSeqArrowKind.BIDIR_DOTTED),
        SeqArrowSpec("<<->>", MermaidSeqArrowKind.BIDIR_SOLID),
        SeqArrowSpec("-->>", MermaidSeqArrowKind.DOTTED_ARROW),
        SeqArrowSpec("->>", MermaidSeqArrowKind.SOLID_ARROW),
        SeqArrowSpec("--x", MermaidSeqArrowKind.DOTTED_CROSS),
        SeqArrowSpec("-x", MermaidSeqArrowKind.SOLID_CROSS),
        SeqArrowSpec("--)", MermaidSeqArrowKind.DOTTED_ASYNC),
        SeqArrowSpec("-)", MermaidSeqArrowKind.SOLID_ASYNC),
        SeqArrowSpec("-->", MermaidSeqArrowKind.DOTTED_LINE),
        SeqArrowSpec("->", MermaidSeqArrowKind.SOLID_LINE),
    )

    private fun parseSequence(
        bodyLines: List<String>,
        title: String?,
        rawSource: String,
    ): MermaidDiagram {
        val participants = LinkedHashMap<String, MermaidParticipant>()
        val events = mutableListOf<MermaidSequenceEvent>()
        var autoNumber = false
        var messageCounter = 0
        var resolvedTitle = title

        // Track block frames to distinguish `box ... end` from control blocks (`alt`, `loop`, ...)
        val openFrames = ArrayDeque<Boolean>() // true = control block, false = non-control (e.g. box)

        fun ensureParticipant(id: String): String {
            val cleanId = id.trim()
            if (cleanId.isNotEmpty() && !participants.containsKey(cleanId)) {
                participants[cleanId] = MermaidParticipant(
                    id = cleanId,
                    alias = normalizeLabel(cleanId),
                    kind = MermaidParticipantKind.PARTICIPANT,
                )
            }
            return cleanId
        }

        val statements = splitTopLevelStatements(bodyLines)
        for (rawStmt in statements) {
            val stmt = rawStmt.trim()
            if (stmt.isEmpty()) continue
            val lower = stmt.lowercase()

            when {
                lower == "autonumber" || lower.startsWith("autonumber ") -> {
                    autoNumber = true
                    continue
                }

                lower.startsWith("title:") -> {
                    resolvedTitle = normalizeLabel(stmt.substringAfter(':'))
                    continue
                }

                lower.startsWith("title ") -> {
                    resolvedTitle = normalizeLabel(stmt.substring(6))
                    continue
                }

                lower.startsWith("box ") || lower == "box" -> {
                    openFrames.addLast(false)
                    continue
                }

                lower.startsWith("destroy ") || lower.startsWith("link ") || lower.startsWith("links ") -> {
                    continue
                }

                lower == "end" -> {
                    if (openFrames.isNotEmpty()) {
                        val isControl = openFrames.removeLast()
                        if (isControl) {
                            events.add(MermaidSequenceEvent.BlockEnd)
                        }
                    }
                    continue
                }

                lower.startsWith("activate ") -> {
                    val target = ensureParticipant(stmt.substring(9))
                    if (target.isNotEmpty()) {
                        events.add(MermaidSequenceEvent.Activation(target, activate = true))
                    }
                    continue
                }

                lower.startsWith("deactivate ") -> {
                    val target = ensureParticipant(stmt.substring(11))
                    if (target.isNotEmpty()) {
                        events.add(MermaidSequenceEvent.Activation(target, activate = false))
                    }
                    continue
                }
            }

            // Participant / Actor declarations
            val participantMatch = SEQ_PARTICIPANT_REGEX.matchEntire(stmt)
            if (participantMatch != null) {
                val kind = if (participantMatch.groupValues[1].equals("actor", ignoreCase = true)) {
                    MermaidParticipantKind.ACTOR
                } else {
                    MermaidParticipantKind.PARTICIPANT
                }
                val id = participantMatch.groupValues[2].trim()
                val aliasRaw = participantMatch.groupValues[3].trim()
                val alias = if (aliasRaw.isNotEmpty()) normalizeLabel(aliasRaw) else normalizeLabel(id)
                if (id.isNotEmpty()) {
                    participants[id] = MermaidParticipant(id = id, alias = alias, kind = kind)
                }
                continue
            }

            // Notes
            val noteMatch = SEQ_NOTE_REGEX.matchEntire(stmt)
            if (noteMatch != null) {
                val posStr = noteMatch.groupValues[1].lowercase().replace(Regex("\\s+"), " ")
                val position = when (posStr) {
                    "left of" -> MermaidSeqNotePosition.LEFT_OF
                    "right of" -> MermaidSeqNotePosition.RIGHT_OF
                    else -> MermaidSeqNotePosition.OVER
                }
                val targetIds = noteMatch.groupValues[2]
                    .split(',')
                    .map { ensureParticipant(it) }
                    .filter { it.isNotEmpty() }
                val noteText = normalizeLabel(noteMatch.groupValues[3])
                if (targetIds.isNotEmpty()) {
                    events.add(
                        MermaidSequenceEvent.Note(
                            position = position,
                            participantIds = targetIds,
                            text = noteText,
                        ),
                    )
                }
                continue
            }

            // Control block starts & dividers
            val blockStart = matchSeqBlockStart(stmt)
            if (blockStart != null) {
                openFrames.addLast(true)
                events.add(blockStart)
                continue
            }
            val blockDivider = matchSeqBlockDivider(stmt)
            if (blockDivider != null) {
                events.add(blockDivider)
                continue
            }

            // Message arrows
            val parsedMsg = parseSequenceMessage(stmt)
            if (parsedMsg != null) {
                val fromId = ensureParticipant(parsedMsg.fromId)
                val toId = ensureParticipant(parsedMsg.toId)
                if (fromId.isNotEmpty() && toId.isNotEmpty()) {
                    val seqNum = if (autoNumber) ++messageCounter else null
                    events.add(
                        MermaidSequenceEvent.Message(
                            fromId = fromId,
                            toId = toId,
                            arrow = parsedMsg.arrow,
                            text = parsedMsg.text,
                            activateTarget = parsedMsg.activateTarget,
                            deactivateSource = parsedMsg.deactivateSource,
                            sequenceNumber = seqNum,
                        ),
                    )
                }
            }
        }

        // Auto-close any unclosed control blocks so partial/streaming diagrams remain layout-safe
        while (openFrames.isNotEmpty()) {
            if (openFrames.removeLast()) {
                events.add(MermaidSequenceEvent.BlockEnd)
            }
        }

        if (participants.isEmpty() && events.isEmpty()) {
            return MermaidDiagram.ParseError(
                message = "时序图中未找到参与者或消息",
                rawSource = rawSource,
            )
        }

        return MermaidDiagram.Sequence(
            participants = participants.values.toList(),
            events = events,
            autoNumber = autoNumber,
            title = resolvedTitle,
            rawSource = rawSource,
        )
    }

    private fun matchSeqBlockStart(stmt: String): MermaidSequenceEvent.BlockStart? {
        val lower = stmt.lowercase()
        fun extract(prefix: String): String? {
            if (lower == prefix) return ""
            if (lower.startsWith("$prefix ") || lower.startsWith("$prefix\t")) {
                return stmt.substring(prefix.length).trim()
            }
            return null
        }

        extract("loop")?.let {
            return MermaidSequenceEvent.BlockStart(MermaidSeqBlockKind.LOOP, normalizeLabel(it))
        }
        extract("alt")?.let {
            return MermaidSequenceEvent.BlockStart(MermaidSeqBlockKind.ALT, normalizeLabel(it))
        }
        extract("opt")?.let {
            return MermaidSequenceEvent.BlockStart(MermaidSeqBlockKind.OPT, normalizeLabel(it))
        }
        extract("par")?.let {
            return MermaidSequenceEvent.BlockStart(MermaidSeqBlockKind.PAR, normalizeLabel(it))
        }
        extract("critical")?.let {
            return MermaidSequenceEvent.BlockStart(MermaidSeqBlockKind.CRITICAL, normalizeLabel(it))
        }
        extract("break")?.let {
            return MermaidSequenceEvent.BlockStart(MermaidSeqBlockKind.BREAK, normalizeLabel(it))
        }
        extract("rect")?.let {
            return MermaidSequenceEvent.BlockStart(
                kind = MermaidSeqBlockKind.RECT,
                label = "",
                rectColor = it.takeIf { c -> c.isNotEmpty() },
            )
        }
        return null
    }

    private fun matchSeqBlockDivider(stmt: String): MermaidSequenceEvent.BlockDivider? {
        val lower = stmt.lowercase()
        for (kw in listOf("else", "and", "option")) {
            if (lower == kw) {
                return MermaidSequenceEvent.BlockDivider(kw, "")
            }
            if (lower.startsWith("$kw ") || lower.startsWith("$kw\t")) {
                return MermaidSequenceEvent.BlockDivider(kw, normalizeLabel(stmt.substring(kw.length)))
            }
        }
        return null
    }

    private data class ParsedSeqMessage(
        val fromId: String,
        val toId: String,
        val arrow: MermaidSeqArrowKind,
        val text: String,
        val activateTarget: Boolean,
        val deactivateSource: Boolean,
    )

    private fun parseSequenceMessage(stmt: String): ParsedSeqMessage? {
        val colonIdx = stmt.indexOf(':')
        val headerPart = if (colonIdx >= 0) stmt.substring(0, colonIdx) else stmt
        val messageText = if (colonIdx >= 0) normalizeLabel(stmt.substring(colonIdx + 1)) else ""

        // Search left-to-right for the earliest arrow match, breaking ties by longest operator first.
        // For `-x`, skip if it is embedded inside a hyphenated identifier (e.g. `foo-xbar->>baz`)
        // where another valid sequence arrow appears later in `headerPart`.
        var bestIdx = Int.MAX_VALUE
        var bestSpec: SeqArrowSpec? = null
        for (i in headerPart.indices) {
            for (spec in SEQ_ARROWS_LONGEST_FIRST) {
                if (headerPart.startsWith(spec.token, i)) {
                    if (spec.token == "-x") {
                        val after = headerPart.getOrNull(i + spec.token.length)
                        if (after != null && after.isLetterOrDigit() && hasSeqArrowAfter(headerPart, i + spec.token.length)) {
                            continue
                        }
                    }
                    bestIdx = i
                    bestSpec = spec
                    break
                }
            }
            if (bestSpec != null) break
        }

        val spec = bestSpec ?: return null
        val fromId = headerPart.substring(0, bestIdx).trim()
        var rhs = headerPart.substring(bestIdx + spec.token.length)
        var activateTarget = false
        var deactivateSource = false
        if (rhs.startsWith('+')) {
            activateTarget = true
            rhs = rhs.substring(1)
        } else if (rhs.startsWith('-')) {
            deactivateSource = true
            rhs = rhs.substring(1)
        }
        val toId = rhs.trim()
        if (fromId.isEmpty() || toId.isEmpty()) return null

        return ParsedSeqMessage(
            fromId = fromId,
            toId = toId,
            arrow = spec.kind,
            text = messageText,
            activateTarget = activateTarget,
            deactivateSource = deactivateSource,
        )
    }

    private fun hasSeqArrowAfter(headerPart: String, startIndex: Int): Boolean {
        for (j in startIndex until headerPart.length) {
            for (spec in SEQ_ARROWS_LONGEST_FIRST) {
                if (headerPart.startsWith(spec.token, j)) return true
            }
        }
        return false
    }

    // -------------------------------------------------------------------------
    // State Diagram Parser (compiles onto Flowchart AST with isStateDiagram = true)
    // -------------------------------------------------------------------------

    private fun parseStateDiagram(
        bodyLines: List<String>,
        title: String?,
        rawSource: String,
    ): MermaidDiagram {
        var rootDirection = MermaidFlowDirection.TD
        val nodes = LinkedHashMap<String, MutableFlowNode>()
        val edges = mutableListOf<MermaidFlowEdge>()
        val subgraphs = LinkedHashMap<String, MutableSubgraph>()
        val subgraphStack = ArrayDeque<MutableSubgraph>()
        var inMultiLineNote = false

        fun currentSg(): MutableSubgraph? = subgraphStack.lastOrNull()
        fun currentScopeKey(): String = currentSg()?.id ?: "root"

        fun ensureStateNode(rawId: String, isStartPseudo: Boolean = false, isEndPseudo: Boolean = false): String {
            if (rawId == "[*]") {
                val pseudoId = if (isStartPseudo) {
                    "__state_start_${currentScopeKey()}"
                } else {
                    "__state_end_${currentScopeKey()}"
                }
                if (!nodes.containsKey(pseudoId)) {
                    nodes[pseudoId] = MutableFlowNode(
                        id = pseudoId,
                        label = "",
                        shape = if (isStartPseudo) MermaidFlowShape.START_STATE else MermaidFlowShape.END_STATE,
                        hasExplicitDefinition = true,
                        subgraphId = currentSg()?.id,
                    )
                    currentSg()?.nodeIds?.add(pseudoId)
                }
                return pseudoId
            }

            val id = rawId.trim()
            val existing = nodes[id]
            if (existing == null) {
                nodes[id] = MutableFlowNode(
                    id = id,
                    label = id,
                    shape = MermaidFlowShape.ROUNDED,
                    hasExplicitDefinition = false,
                    subgraphId = currentSg()?.id,
                )
                currentSg()?.nodeIds?.add(id)
            } else if (currentSg() != null && existing.subgraphId == null) {
                existing.subgraphId = currentSg()?.id
                currentSg()?.nodeIds?.add(id)
            }
            return id
        }

        for (rawLine in bodyLines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val lower = line.lowercase()

            if (inMultiLineNote) {
                if (lower == "end note") inMultiLineNote = false
                continue
            }
            if (lower.startsWith("note ")) {
                if (!line.contains(':')) {
                    inMultiLineNote = true
                }
                continue
            }
            if (line == "--") {
                // Concurrency separator inside composite state
                continue
            }
            if (line == "}") {
                if (subgraphStack.isNotEmpty()) subgraphStack.removeLast()
                continue
            }
            if (lower.startsWith("direction ")) {
                parseDirection(line.substring(10))?.let { dir ->
                    val sg = currentSg()
                    if (sg != null) sg.direction = dir else rootDirection = dir
                }
                continue
            }

            // `state "Description" as S1` or `state "Description" as S1 {`
            val aliasMatch = STATE_ALIAS_REGEX.matchEntire(line)
            if (aliasMatch != null) {
                val desc = normalizeLabel(aliasMatch.groupValues[1])
                val id = aliasMatch.groupValues[2].trim()
                val opensComposite = aliasMatch.groupValues[3] == "{"
                if (opensComposite) {
                    val parent = currentSg()
                    val sg = subgraphs.getOrPut(id) {
                        MutableSubgraph(id = id, title = desc, parentId = parent?.id)
                    }
                    sg.title = desc
                    parent?.childSubgraphIds?.add(id)
                    subgraphStack.addLast(sg)
                } else {
                    val nodeId = ensureStateNode(id)
                    nodes[nodeId]?.label = desc
                    nodes[nodeId]?.hasExplicitDefinition = true
                }
                continue
            }

            // Composite `state S1 {`
            val compositeMatch = STATE_COMPOSITE_REGEX.matchEntire(line)
            if (compositeMatch != null) {
                val id = compositeMatch.groupValues[1].trim()
                val parent = currentSg()
                val sg = subgraphs.getOrPut(id) {
                    MutableSubgraph(id = id, title = id, parentId = parent?.id)
                }
                parent?.childSubgraphIds?.add(id)
                subgraphStack.addLast(sg)
                continue
            }

            // Transition: `A --> B` or `A --> B : label` (also support `->`)
            val arrowIdx = line.indexOf("-->").takeIf { it >= 0 } ?: line.indexOf("->")
            if (arrowIdx > 0) {
                val arrowLen = if (line.startsWith("-->", arrowIdx)) 3 else 2
                val fromRaw = line.substring(0, arrowIdx).trim()
                val rhs = line.substring(arrowIdx + arrowLen).trim()
                val colonIdx = rhs.indexOf(':')
                val toRaw = if (colonIdx >= 0) rhs.substring(0, colonIdx).trim() else rhs
                val edgeLabel = if (colonIdx >= 0) normalizeLabel(rhs.substring(colonIdx + 1)).takeIf { it.isNotEmpty() } else null
                if (fromRaw.isNotEmpty() && toRaw.isNotEmpty()) {
                    val fromId = ensureStateNode(fromRaw, isStartPseudo = fromRaw == "[*]")
                    val toId = ensureStateNode(toRaw, isEndPseudo = toRaw == "[*]")
                    edges.add(
                        MermaidFlowEdge(
                            fromId = fromId,
                            toId = toId,
                            label = edgeLabel,
                            lineStyle = MermaidEdgeLineStyle.SOLID,
                            startHead = MermaidEdgeArrowHead.NONE,
                            endHead = MermaidEdgeArrowHead.ARROW,
                        ),
                    )
                }
                continue
            }

            // State description: `S1 : Some detail`
            val colonIdx = line.indexOf(':')
            if (colonIdx > 0) {
                val id = line.substring(0, colonIdx).trim()
                val desc = normalizeLabel(line.substring(colonIdx + 1))
                if (id.isNotEmpty() && !id.contains(' ') && desc.isNotEmpty()) {
                    val nodeId = ensureStateNode(id)
                    val node = nodes[nodeId]
                    if (node != null) {
                        node.label = if (!node.hasExplicitDefinition || node.label == node.id) {
                            "${node.id}\n$desc"
                        } else {
                            "${node.label}\n$desc"
                        }
                        node.hasExplicitDefinition = true
                    }
                }
            }
        }

        if (nodes.isEmpty() && subgraphs.isEmpty()) {
            return MermaidDiagram.ParseError(
                message = "状态图中未找到有效状态",
                rawSource = rawSource,
            )
        }

        val nonEmptySubgraphIds = subgraphs.values
            .filter { it.nodeIds.isNotEmpty() || it.childSubgraphIds.isNotEmpty() }
            .mapTo(HashSet()) { it.id }

        val finalNodes = nodes.values
            .filterNot { n -> !n.hasExplicitDefinition && n.id in nonEmptySubgraphIds }
            .map { n ->
                MermaidFlowNode(
                    id = n.id,
                    label = n.label,
                    shape = n.shape,
                    subgraphId = n.subgraphId,
                )
            }
        val finalSubgraphs = subgraphs.values.map { sg ->
            MermaidSubgraph(
                id = sg.id,
                title = sg.title,
                parentId = sg.parentId,
                direction = sg.direction,
                nodeIds = sg.nodeIds.toList(),
                childSubgraphIds = sg.childSubgraphIds.toList(),
            )
        }

        return MermaidDiagram.Flowchart(
            direction = rootDirection,
            nodes = finalNodes,
            edges = edges,
            subgraphs = finalSubgraphs,
            title = title,
            isStateDiagram = true,
            rawSource = rawSource,
        )
    }

    // -------------------------------------------------------------------------
    // Pie Chart Parser
    // -------------------------------------------------------------------------

    private fun parsePie(
        headerPart: String,
        bodyLines: List<String>,
        frontmatterTitle: String?,
        rawSource: String,
    ): MermaidDiagram {
        var rest = headerPart.substring(3).trim()
        var showData = false
        var title = frontmatterTitle

        if (rest.lowercase().startsWith("showdata")) {
            showData = true
            rest = rest.substring(8).trim()
        }
        if (rest.lowercase().startsWith("title")) {
            val afterTitle = rest.substring(5).trim()
            if (afterTitle.isNotEmpty()) {
                title = normalizeLabel(afterTitle)
            }
        }

        val slices = mutableListOf<MermaidPieSlice>()
        for (rawLine in bodyLines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val lower = line.lowercase()
            if (lower == "showdata") {
                showData = true
                continue
            }
            if (lower.startsWith("title ")) {
                title = normalizeLabel(line.substring(6))
                continue
            }
            val match = PIE_ENTRY_REGEX.matchEntire(line)
            if (match != null) {
                val label = normalizeLabel(match.groupValues[1])
                val value = match.groupValues[2].toDoubleOrNull()
                if (value != null && value > 0.0 && value.isFinite()) {
                    slices.add(MermaidPieSlice(label = label, value = value))
                }
            }
        }

        if (slices.isEmpty()) {
            return MermaidDiagram.ParseError(
                message = "饼图中未找到有效数据项",
                rawSource = rawSource,
            )
        }

        return MermaidDiagram.Pie(
            title = title,
            showData = showData,
            slices = slices,
            rawSource = rawSource,
        )
    }
}
