// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.protocol.MermaidDiagram
import im.yunluo7.hikaria.protocol.MermaidFlowDirection
import im.yunluo7.hikaria.protocol.MermaidFlowEdge
import im.yunluo7.hikaria.protocol.MermaidFlowNode
import im.yunluo7.hikaria.protocol.MermaidFlowShape
import im.yunluo7.hikaria.protocol.MermaidParticipant
import im.yunluo7.hikaria.protocol.MermaidParticipantKind
import im.yunluo7.hikaria.protocol.MermaidSeqBlockKind
import im.yunluo7.hikaria.protocol.MermaidSeqNotePosition
import im.yunluo7.hikaria.protocol.MermaidSequenceEvent
import im.yunluo7.hikaria.protocol.MermaidSubgraph
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Immutable
data class MermaidPoint(
    val x: Float,
    val y: Float,
)

@Immutable
data class MermaidRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
    val centerX: Float get() = left + width * 0.5f
    val centerY: Float get() = top + height * 0.5f

    fun shifted(dx: Float, dy: Float): MermaidRect =
        MermaidRect(left + dx, top + dy, width, height)

    fun overlaps(other: MermaidRect, tolerance: Float = 0.01f): Boolean =
        left + tolerance < other.right &&
            right - tolerance > other.left &&
            top + tolerance < other.bottom &&
            bottom - tolerance > other.top

    fun contains(other: MermaidRect, tolerance: Float = 0.01f): Boolean =
        left - tolerance <= other.left &&
            top - tolerance <= other.top &&
            right + tolerance >= other.right &&
            bottom + tolerance >= other.bottom
}

@Immutable
data class MermaidFlowNodeLayout(
    val node: MermaidFlowNode,
    val rect: MermaidRect,
    val wrappedLabel: String,
    val rank: Int,
)

@Immutable
data class MermaidSubgraphLayout(
    val subgraph: MermaidSubgraph,
    val rect: MermaidRect,
    val headerHeight: Float,
    val depth: Int,
)

@Immutable
data class MermaidCubicSegment(
    val start: MermaidPoint,
    val control1: MermaidPoint,
    val control2: MermaidPoint,
    val end: MermaidPoint,
) {
    fun shifted(dx: Float, dy: Float): MermaidCubicSegment = MermaidCubicSegment(
        start = MermaidPoint(start.x + dx, start.y + dy),
        control1 = MermaidPoint(control1.x + dx, control1.y + dy),
        control2 = MermaidPoint(control2.x + dx, control2.y + dy),
        end = MermaidPoint(end.x + dx, end.y + dy),
    )

    fun pointAt(t: Float): MermaidPoint {
        val u = 1f - t
        val uu = u * u
        val tt = t * t
        val uuu = uu * u
        val ttt = tt * t
        val x = uuu * start.x + 3f * uu * t * control1.x + 3f * u * tt * control2.x + ttt * end.x
        val y = uuu * start.y + 3f * uu * t * control1.y + 3f * u * tt * control2.y + ttt * end.y
        return MermaidPoint(x, y)
    }
}

@Immutable
data class MermaidFlowEdgeLayout(
    val edge: MermaidFlowEdge,
    val segments: List<MermaidCubicSegment>,
    val startAngleRad: Float,
    val endAngleRad: Float,
    val labelCenter: MermaidPoint? = null,
    val labelSize: MermaidPoint? = null,
    val wrappedLabel: String? = null,
    val isBackEdge: Boolean = false,
    val isSelfLoop: Boolean = false,
)

@Immutable
data class MermaidFlowchartLayout(
    val direction: MermaidFlowDirection,
    val title: String?,
    val titleCenter: MermaidPoint?,
    val nodes: List<MermaidFlowNodeLayout>,
    val subgraphs: List<MermaidSubgraphLayout>,
    val edges: List<MermaidFlowEdgeLayout>,
    val widthDp: Float,
    val heightDp: Float,
    val isStateDiagram: Boolean = false,
)

@Immutable
data class MermaidSeqParticipantLayout(
    val participant: MermaidParticipant,
    val headerRect: MermaidRect,
    val footerRect: MermaidRect,
    val centerX: Float,
    val lifelineTopY: Float,
    val lifelineBottomY: Float,
)

@Immutable
data class MermaidSeqActivationLayout(
    val participantId: String,
    val rect: MermaidRect,
    val nestingLevel: Int,
)

@Immutable
data class MermaidSeqMessageLayout(
    val event: MermaidSequenceEvent.Message,
    val fromX: Float,
    val toX: Float,
    val y: Float,
    val loopBottomY: Float,
    val loopExtendX: Float,
    val isSelfMessage: Boolean,
    val displayText: String,
    val labelCenter: MermaidPoint,
    val labelSize: MermaidPoint,
)

@Immutable
data class MermaidSeqNoteLayout(
    val event: MermaidSequenceEvent.Note,
    val rect: MermaidRect,
    val wrappedText: String,
)

@Immutable
data class MermaidSeqBlockDividerLayout(
    val keyword: String,
    val label: String,
    val y: Float,
)

@Immutable
data class MermaidSeqBlockLayout(
    val kind: MermaidSeqBlockKind,
    val label: String,
    val rectColor: String?,
    val rect: MermaidRect,
    val tagWidth: Float,
    val tagHeight: Float,
    val dividers: List<MermaidSeqBlockDividerLayout>,
    val depth: Int,
)

@Immutable
data class MermaidSequenceLayout(
    val title: String?,
    val titleCenter: MermaidPoint?,
    val participants: List<MermaidSeqParticipantLayout>,
    val activations: List<MermaidSeqActivationLayout>,
    val messages: List<MermaidSeqMessageLayout>,
    val notes: List<MermaidSeqNoteLayout>,
    val blocks: List<MermaidSeqBlockLayout>,
    val widthDp: Float,
    val heightDp: Float,
)

@Immutable
data class MermaidPieSliceLayout(
    val label: String,
    val value: Double,
    val percentage: Float,
    val startAngleDeg: Float,
    val sweepAngleDeg: Float,
    val midAngleRad: Float,
    val colorIndex: Int,
    val legendDotCenter: MermaidPoint,
    val legendTextPos: MermaidPoint,
    val legendText: String,
)

@Immutable
data class MermaidPieLayout(
    val title: String?,
    val titleCenter: MermaidPoint?,
    val pieCenter: MermaidPoint,
    val pieRadius: Float,
    val slices: List<MermaidPieSliceLayout>,
    val widthDp: Float,
    val heightDp: Float,
)

/**
 * Deterministic, pure-Kotlin coordinate layout engine (in dp units) for Mermaid diagrams.
 */
object MermaidDiagramLayoutEngine {

    private const val OUTER_PADDING_DP = 16f
    private const val FLOW_LAYER_GAP_DP = 46f
    private const val FLOW_NODE_GAP_DP = 28f
    private const val SUBGRAPH_PAD_SIDE_DP = 14f
    private const val SUBGRAPH_PAD_BOTTOM_DP = 14f
    private const val SUBGRAPH_HEADER_HEIGHT_DP = 24f

    // -------------------------------------------------------------------------
    // Text Measurement & Wrapping Estimation (CJK-aware)
    // -------------------------------------------------------------------------

    fun estimateCharWidthFactor(ch: Char): Float {
        val code = ch.code
        return when {
            code in 0x2E80..0x9FFF ||
                code in 0xAC00..0xD7AF ||
                code in 0xF900..0xFAFF ||
                code in 0xFE30..0xFE6F ||
                code in 0xFF00..0xFFEF ||
                code in 0x3000..0x303F ||
                ch.isSurrogate() -> 1.04f

            ch in "WM@#%&" -> 0.80f
            ch in "ilI1.,:;!|' " -> 0.36f
            ch in 'A'..'Z' -> 0.68f
            ch in '0'..'9' -> 0.60f
            else -> 0.58f
        }
    }

    fun estimateLineWidthDp(line: String, fontSizeSp: Float, bold: Boolean = false): Float {
        if (line.isEmpty()) return 0f
        var units = 0f
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (ch.isHighSurrogate() && i + 1 < line.length && line[i + 1].isLowSurrogate()) {
                units += 1.15f
                i += 2
            } else {
                units += estimateCharWidthFactor(ch)
                i++
            }
        }
        val boldMul = if (bold) 1.06f else 1.0f
        return units * fontSizeSp * boldMul * 1.06f
    }

    fun estimateTextBoxDp(
        text: String,
        fontSizeSp: Float,
        lineHeightMultiplier: Float = 1.32f,
        bold: Boolean = false,
    ): MermaidPoint {
        if (text.isEmpty()) return MermaidPoint(0f, fontSizeSp * lineHeightMultiplier)
        val lines = text.split('\n')
        var maxW = 0f
        for (line in lines) {
            val w = estimateLineWidthDp(line, fontSizeSp, bold)
            if (w > maxW) maxW = w
        }
        val totalH = lines.size * fontSizeSp * lineHeightMultiplier
        return MermaidPoint(maxW, totalH)
    }

    fun wrapLabelText(
        text: String,
        fontSizeSp: Float,
        maxLineWidthDp: Float,
        bold: Boolean = false,
    ): String {
        if (text.isEmpty()) return ""
        val resultLines = mutableListOf<String>()
        for (rawLine in text.split('\n')) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                resultLines.add("")
                continue
            }
            if (estimateLineWidthDp(trimmed, fontSizeSp, bold) <= maxLineWidthDp) {
                resultLines.add(trimmed)
                continue
            }
            val current = StringBuilder()
            var currentW = 0f
            var lastBreakIdxInBuilder = -1
            var i = 0
            while (i < trimmed.length) {
                val ch = trimmed[i]
                val step = if (ch.isHighSurrogate() && i + 1 < trimmed.length && trimmed[i + 1].isLowSurrogate()) 2 else 1
                val token = trimmed.substring(i, i + step)
                val tokenW = estimateLineWidthDp(token, fontSizeSp, bold)
                if (current.isNotEmpty() && currentW + tokenW > maxLineWidthDp) {
                    if (lastBreakIdxInBuilder > 0 && lastBreakIdxInBuilder >= current.length / 3) {
                        val head = current.substring(0, lastBreakIdxInBuilder).trimEnd()
                        val tail = current.substring(lastBreakIdxInBuilder).trimStart()
                        if (head.isNotEmpty()) resultLines.add(head)
                        current.clear()
                        current.append(tail)
                        currentW = estimateLineWidthDp(tail, fontSizeSp, bold)
                        lastBreakIdxInBuilder = -1
                    } else {
                        resultLines.add(current.toString().trimEnd())
                        current.clear()
                        currentW = 0f
                        lastBreakIdxInBuilder = -1
                    }
                }
                if (current.isEmpty() && ch == ' ') {
                    i += step
                    continue
                }
                current.append(token)
                currentW += tokenW
                if (ch == ' ' || ch == '-' || ch == '/' || estimateCharWidthFactor(ch) >= 1.0f) {
                    lastBreakIdxInBuilder = current.length
                }
                i += step
            }
            if (current.isNotEmpty()) {
                resultLines.add(current.toString().trimEnd())
            }
        }
        return resultLines.joinToString("\n")
    }

    // -------------------------------------------------------------------------
    // Flowchart & State Diagram Layout
    // -------------------------------------------------------------------------

    fun layoutFlowchart(
        diagram: MermaidDiagram.Flowchart,
        baseFontSizeSp: Float = 13f,
    ): MermaidFlowchartLayout {
        val nodeFontSp = (baseFontSizeSp * 0.90f).coerceIn(11f, 15f)
        val edgeFontSp = (baseFontSizeSp * 0.80f).coerceIn(10f, 13.5f)
        val titleFontSp = (baseFontSizeSp * 1.02f).coerceIn(12f, 17f)

        if (diagram.nodes.isEmpty()) {
            return MermaidFlowchartLayout(
                direction = diagram.direction,
                title = diagram.title,
                titleCenter = null,
                nodes = emptyList(),
                subgraphs = emptyList(),
                edges = emptyList(),
                widthDp = 120f,
                heightDp = 64f,
                isStateDiagram = diagram.isStateDiagram,
            )
        }

        val nodeById = LinkedHashMap<String, MermaidFlowNode>(diagram.nodes.size)
        val declIndex = HashMap<String, Int>(diagram.nodes.size)
        diagram.nodes.forEachIndexed { idx, n ->
            nodeById[n.id] = n
            declIndex[n.id] = idx
        }
        val subgraphById = diagram.subgraphs.associateBy { it.id }

        // Compute every subgraph's transitive member nodes so subgraph-target edges can participate in layering
        val sgTransitiveNodes = HashMap<String, Set<String>>()
        fun collectSgNodes(sgId: String, visited: MutableSet<String> = HashSet()): Set<String> {
            sgTransitiveNodes[sgId]?.let { return it }
            if (!visited.add(sgId)) return emptySet()
            val sg = subgraphById[sgId] ?: return emptySet()
            val acc = LinkedHashSet<String>()
            sg.nodeIds.filterTo(acc) { it in nodeById }
            for (childId in sg.childSubgraphIds) {
                acc.addAll(collectSgNodes(childId, visited))
            }
            sgTransitiveNodes[sgId] = acc
            return acc
        }
        for (sg in diagram.subgraphs) collectSgNodes(sg.id)

        // Root subgraph ID for cohesion grouping
        fun rootSubgraphOf(nodeId: String): String? {
            var sgId = nodeById[nodeId]?.subgraphId ?: return null
            val seen = HashSet<String>()
            while (seen.add(sgId)) {
                val parent = subgraphById[sgId]?.parentId ?: return sgId
                sgId = parent
            }
            return sgId
        }

        // 1. Measure wrapped labels and shape dimensions
        val wrappedLabels = HashMap<String, String>(diagram.nodes.size)
        val nodeSizes = HashMap<String, MermaidPoint>(diagram.nodes.size)
        for (node in diagram.nodes) {
            val wrapped = when (node.shape) {
                MermaidFlowShape.START_STATE, MermaidFlowShape.END_STATE -> ""
                MermaidFlowShape.DIAMOND -> wrapLabelText(node.label, nodeFontSp, maxLineWidthDp = 124f)
                MermaidFlowShape.CIRCLE, MermaidFlowShape.DOUBLE_CIRCLE -> wrapLabelText(node.label, nodeFontSp, maxLineWidthDp = 108f)
                else -> wrapLabelText(node.label, nodeFontSp, maxLineWidthDp = 184f)
            }
            wrappedLabels[node.id] = wrapped
            nodeSizes[node.id] = computeNodeShapeSize(node.shape, wrapped, nodeFontSp)
        }

        // 2. Build node-level directed edges for cycle detection & layering
        val validEdges = diagram.edges.filter { e ->
            (e.fromId in nodeById || e.fromId in subgraphById) &&
                (e.toId in nodeById || e.toId in subgraphById)
        }

        data class LayerEdge(val u: String, val v: String, val edgeIndex: Int)

        val rawLayerEdges = mutableListOf<LayerEdge>()
        validEdges.forEachIndexed { idx, edge ->
            if (edge.fromId == edge.toId) return@forEachIndexed
            val fromNodes = when {
                edge.fromId in nodeById -> listOf(edge.fromId)
                else -> sgTransitiveNodes[edge.fromId]?.toList().orEmpty()
            }
            val toNodes = when {
                edge.toId in nodeById -> listOf(edge.toId)
                else -> sgTransitiveNodes[edge.toId]?.toList().orEmpty()
            }
            // Limit virtual expansion if subgraph is large: pick entry/exit representative or all when small
            val fPick = if (fromNodes.size <= 6) fromNodes else listOf(fromNodes.last())
            val tPick = if (toNodes.size <= 6) toNodes else listOf(toNodes.first())
            for (u in fPick) {
                for (v in tPick) {
                    if (u != v) rawLayerEdges.add(LayerEdge(u, v, idx))
                }
            }
        }

        // 3. DFS Cycle Detection -> identify back-edges
        val adjRaw = HashMap<String, MutableList<LayerEdge>>()
        for (le in rawLayerEdges) {
            adjRaw.getOrPut(le.u) { mutableListOf() }.add(le)
        }
        val color = HashMap<String, Int>(diagram.nodes.size) // 0=unvisited, 1=visiting, 2=visited
        val backEdgeSet = HashSet<Int>()

        fun dfs(u: String) {
            color[u] = 1
            for (le in adjRaw[u].orEmpty()) {
                when (color[le.v] ?: 0) {
                    0 -> dfs(le.v)
                    1 -> backEdgeSet.add(le.edgeIndex)
                }
            }
            color[u] = 2
        }
        for (node in diagram.nodes) {
            if ((color[node.id] ?: 0) == 0) dfs(node.id)
        }

        // Build acyclic DAG (reversing back-edges so graph stays connected for layering)
        val dagOut = HashMap<String, MutableSet<String>>()
        val dagIn = HashMap<String, MutableSet<String>>()
        for (node in diagram.nodes) {
            dagOut[node.id] = LinkedHashSet()
            dagIn[node.id] = LinkedHashSet()
        }
        for (le in rawLayerEdges) {
            val isBack = le.edgeIndex in backEdgeSet
            val from = if (isBack) le.v else le.u
            val to = if (isBack) le.u else le.v
            if (from != to && to !in dagIn[from].orEmpty()) {
                // Avoid creating a 2-cycle when both u->v and v->u exist
                if (from !in dagOut[to].orEmpty()) {
                    dagOut[from]!!.add(to)
                    dagIn[to]!!.add(from)
                }
            }
        }

        // 4. Topological Longest-Path Rank Assignment (Kahn's algorithm)
        val inDegree = HashMap<String, Int>(diagram.nodes.size)
        val rank = HashMap<String, Int>(diagram.nodes.size)
        val queue = ArrayDeque<String>()
        for (node in diagram.nodes) {
            val deg = dagIn[node.id]?.size ?: 0
            inDegree[node.id] = deg
            rank[node.id] = 0
            if (deg == 0) queue.addLast(node.id)
        }

        val topoOrder = mutableListOf<String>()
        while (queue.isNotEmpty()) {
            val u = queue.removeFirst()
            topoOrder.add(u)
            val uRank = rank[u] ?: 0
            for (v in dagOut[u].orEmpty()) {
                if (uRank + 1 > (rank[v] ?: 0)) {
                    rank[v] = uRank + 1
                }
                val rem = (inDegree[v] ?: 1) - 1
                inDegree[v] = rem
                if (rem == 0) queue.addLast(v)
            }
        }
        // Fallback safety for any unvisited nodes (e.g. mutual cycle edge case)
        for (node in diagram.nodes) {
            if (node.id !in topoOrder) {
                val maxPredRank = dagIn[node.id].orEmpty().maxOfOrNull { rank[it] ?: 0 } ?: -1
                rank[node.id] = maxPredRank + 1
                topoOrder.add(node.id)
            }
        }

        // Pull source-only nodes down close to their shallowest child to avoid long spanning edges
        for (node in diagram.nodes) {
            if (dagIn[node.id].isNullOrEmpty() && !dagOut[node.id].isNullOrEmpty()) {
                val minChildRank = dagOut[node.id]!!.minOf { rank[it] ?: 0 }
                if (minChildRank > 1) {
                    rank[node.id] = minChildRank - 1
                }
            }
        }

        // Normalize ranks to start at 0 with no empty intermediate gaps
        val usedRanks = rank.values.distinct().sorted()
        val rankRemap = usedRanks.withIndex().associate { (i, r) -> r to i }
        for (k in rank.keys.toList()) {
            rank[k] = rankRemap[rank[k]] ?: 0
        }

        val layerCount = (rank.values.maxOrNull() ?: 0) + 1
        val layers = Array(layerCount) { mutableListOf<String>() }
        for (node in diagram.nodes) {
            layers[rank[node.id] ?: 0].add(node.id)
        }

        // 5. Crossing Reduction (4 sweeps of barycenter + subgraph grouping cohesion)
        val posInLayer = HashMap<String, Float>(diagram.nodes.size)
        fun refreshPositions() {
            for (l in layers.indices) {
                layers[l].forEachIndexed { idx, id -> posInLayer[id] = idx.toFloat() }
            }
        }
        refreshPositions()

        for (pass in 0 until 4) {
            val forward = (pass % 2 == 0)
            val range = if (forward) (1 until layerCount) else (layerCount - 2 downTo 0)
            for (l in range) {
                val layer = layers[l]
                if (layer.size <= 1) continue

                // Precompute subgraph group center in current layer for cohesion
                val sgAvg = HashMap<String, Float>()
                val sgGroups = layer.groupBy { rootSubgraphOf(it) }
                for ((sg, members) in sgGroups) {
                    if (sg != null && members.size > 1) {
                        sgAvg[sg] = members.map { posInLayer[it] ?: 0f }.average().toFloat()
                    }
                }

                val scores = HashMap<String, Float>(layer.size)
                for (id in layer) {
                    val neighbors = if (forward) dagIn[id].orEmpty() else dagOut[id].orEmpty()
                    val bary = if (neighbors.isNotEmpty()) {
                        neighbors.mapNotNull { posInLayer[it] }.average().toFloat()
                    } else {
                        posInLayer[id] ?: 0f
                    }
                    val sg = rootSubgraphOf(id)
                    val sgBias = sg?.let { sgAvg[it] }
                    scores[id] = if (sgBias != null) bary * 0.72f + sgBias * 0.28f else bary
                }

                layer.sortWith(
                    compareBy<String>(
                        { scores[it] ?: 0f },
                        { rootSubgraphOf(it) ?: "" },
                        { declIndex[it] ?: 0 },
                    ),
                )
                refreshPositions()
            }
        }

        // Enforce contiguous subgraph membership within each layer so subgraph boxes stay tight
        for (l in layers.indices) {
            val layer = layers[l]
            if (layer.size <= 2) continue
            val seenSg = LinkedHashMap<String, MutableList<String>>()
            val ordered = mutableListOf<String>()
            val insertedSg = HashSet<String>()
            for (id in layer) {
                val sg = rootSubgraphOf(id)
                if (sg != null) {
                    seenSg.getOrPut(sg) { mutableListOf() }.add(id)
                }
            }
            for (id in layer) {
                val sg = rootSubgraphOf(id)
                if (sg == null) {
                    ordered.add(id)
                } else if (insertedSg.add(sg)) {
                    ordered.addAll(seenSg[sg].orEmpty())
                }
            }
            layer.clear()
            layer.addAll(ordered)
        }

        // 6. Coordinate Assignment (Canonical primary = layer axis, secondary = sibling axis)
        val horizontal = diagram.direction == MermaidFlowDirection.LR || diagram.direction == MermaidFlowDirection.RL
        val reversed = diagram.direction == MermaidFlowDirection.BT || diagram.direction == MermaidFlowDirection.RL

        fun primarySize(id: String): Float {
            val sz = nodeSizes[id]!!
            return if (horizontal) sz.x else sz.y
        }

        fun secondarySize(id: String): Float {
            val sz = nodeSizes[id]!!
            return if (horizontal) sz.y else sz.x
        }

        val hasSelfLoop = HashSet<String>()
        for (e in validEdges) {
            if (e.fromId == e.toId) hasSelfLoop.add(e.fromId)
        }

        // Extra primary gap between layers when edges carry labels or subgraphs open
        val extraGapBeforeLayer = FloatArray(layerCount)
        val edgeLabelMaxPrimary = FloatArray(layerCount)
        for (e in validEdges) {
            val lbl = e.label?.takeIf { it.isNotEmpty() } ?: continue
            val rFrom = rank[e.fromId] ?: continue
            val rTo = rank[e.toId] ?: continue
            if (abs(rTo - rFrom) == 1) {
                val targetLayer = max(rFrom, rTo)
                val wrapped = wrapLabelText(lbl, edgeFontSp, maxLineWidthDp = 126f)
                val box = estimateTextBoxDp(wrapped, edgeFontSp)
                val needed = if (horizontal) (box.x + 28f) else (box.y + 22f)
                if (needed > edgeLabelMaxPrimary[targetLayer]) {
                    edgeLabelMaxPrimary[targetLayer] = needed
                }
            }
        }
        val activeSubgraphsPrev = HashSet<String>()
        for (l in 0 until layerCount) {
            val activeNow = layers[l].mapNotNull { nodeById[it]?.subgraphId }.toSet()
            val newlyOpened = activeNow - activeSubgraphsPrev
            if (newlyOpened.isNotEmpty() && l > 0) {
                val maxDepth = newlyOpened.maxOf { sgDepth(it, subgraphById) + 1 }
                val gapNeeded = maxDepth * (SUBGRAPH_HEADER_HEIGHT_DP + 12f)
                extraGapBeforeLayer[l] = max(extraGapBeforeLayer[l], gapNeeded)
            }
            if (diagram.direction == MermaidFlowDirection.BT && activeNow.isNotEmpty() && l + 1 < layerCount) {
                val activeNext = layers[l + 1].mapNotNull { nodeById[it]?.subgraphId }.toSet()
                val closingAbove = activeNow - activeNext
                if (closingAbove.isNotEmpty()) {
                    val maxDepth = closingAbove.maxOf { sgDepth(it, subgraphById) + 1 }
                    val gapNeeded = maxDepth * (SUBGRAPH_HEADER_HEIGHT_DP + 12f)
                    extraGapBeforeLayer[l + 1] = max(extraGapBeforeLayer[l + 1], gapNeeded)
                }
            }
            activeSubgraphsPrev.clear()
            activeSubgraphsPrev.addAll(activeNow)
        }

        val layerPrimarySpan = FloatArray(layerCount) { l ->
            layers[l].maxOfOrNull { primarySize(it) } ?: 36f
        }
        val layerPrimaryStart = FloatArray(layerCount)
        var cursorPrimary = 0f
        for (l in 0 until layerCount) {
            if (l > 0) {
                val labelGap = max(FLOW_LAYER_GAP_DP, edgeLabelMaxPrimary[l])
                cursorPrimary += labelGap + extraGapBeforeLayer[l]
            }
            layerPrimaryStart[l] = cursorPrimary
            cursorPrimary += layerPrimarySpan[l]
        }
        val totalPrimarySpan = cursorPrimary

        // Compute secondary positions per layer
        val layerSecondarySpans = FloatArray(layerCount)
        val nodeSecStart = HashMap<String, Float>(diagram.nodes.size)
        val nodePrimStart = HashMap<String, Float>(diagram.nodes.size)

        for (l in 0 until layerCount) {
            val layer = layers[l]
            var sec = 0f
            layer.forEachIndexed { idx, id ->
                if (idx > 0) {
                    val prevId = layer[idx - 1]
                    val diffSg = rootSubgraphOf(prevId) != rootSubgraphOf(id)
                    val selfLoopPad = if (prevId in hasSelfLoop) 34f else 0f
                    val gap = FLOW_NODE_GAP_DP + (if (diffSg) 26f else 0f) + selfLoopPad
                    sec += gap
                }
                nodeSecStart[id] = sec
                val sz = secondarySize(id)
                sec += sz
            }
            layerSecondarySpans[l] = sec
        }

        val maxSecondarySpan = layerSecondarySpans.maxOrNull() ?: 80f
        // Center each layer initially
        for (l in 0 until layerCount) {
            val offset = (maxSecondarySpan - layerSecondarySpans[l]) * 0.5f
            for (id in layers[l]) {
                nodeSecStart[id] = (nodeSecStart[id] ?: 0f) + offset
                val primCenterOffset = (layerPrimarySpan[l] - primarySize(id)) * 0.5f
                nodePrimStart[id] = layerPrimaryStart[l] + primCenterOffset
            }
        }

        // Gentle parent/child alignment pass while strictly maintaining sibling spacing
        for (iter in 0 until 2) {
            val order = if (iter == 0) (1 until layerCount) else (layerCount - 2 downTo 0)
            for (l in order) {
                val layer = layers[l]
                val desiredCenters = FloatArray(layer.size)
                for (i in layer.indices) {
                    val id = layer[i]
                    val neighbors = if (iter == 0) dagIn[id].orEmpty() else dagOut[id].orEmpty()
                    val curCenter = (nodeSecStart[id] ?: 0f) + secondarySize(id) * 0.5f
                    desiredCenters[i] = if (neighbors.isNotEmpty()) {
                        neighbors.map { nId -> (nodeSecStart[nId] ?: 0f) + secondarySize(nId) * 0.5f }
                            .average()
                            .toFloat()
                    } else {
                        curCenter
                    }
                }
                // Apply desired centers and resolve overlaps left-to-right
                for (i in layer.indices) {
                    val id = layer[i]
                    val sz = secondarySize(id)
                    var start = desiredCenters[i] - sz * 0.5f
                    if (i > 0) {
                        val prevId = layer[i - 1]
                        val diffSg = rootSubgraphOf(prevId) != rootSubgraphOf(id)
                        val selfLoopPad = if (prevId in hasSelfLoop) 34f else 0f
                        val minGap = FLOW_NODE_GAP_DP + (if (diffSg) 26f else 0f) + selfLoopPad
                        val minAllowed = (nodeSecStart[prevId] ?: 0f) + secondarySize(prevId) + minGap
                        if (start < minAllowed) start = minAllowed
                    }
                    nodeSecStart[id] = start
                }
            }
        }

        // Convert canonical (primary, secondary) to (x, y) rectangles respecting TD/BT/LR/RL
        val nodeRects = LinkedHashMap<String, MermaidRect>(diagram.nodes.size)
        for (node in diagram.nodes) {
            val sz = nodeSizes[node.id]!!
            val prim = nodePrimStart[node.id] ?: 0f
            val sec = nodeSecStart[node.id] ?: 0f
            val finalPrim = if (reversed) {
                totalPrimarySpan - prim - (if (horizontal) sz.x else sz.y)
            } else {
                prim
            }
            val rect = if (horizontal) {
                MermaidRect(left = finalPrim, top = sec, width = sz.x, height = sz.y)
            } else {
                MermaidRect(left = sec, top = finalPrim, width = sz.x, height = sz.y)
            }
            nodeRects[node.id] = rect
        }

        // 7. Compute Subgraph Bounding Boxes (bottom-up: deepest nested subgraphs first)
        val subgraphRects = computeSubgraphLayouts(diagram.subgraphs, nodeRects, titleFontSp)

        // Separate any non-member nodes that accidentally intrude into a subgraph box
        if (subgraphRects.isNotEmpty()) {
            separateNodesFromSubgraphs(
                layers = layers,
                nodeRects = nodeRects,
                subgraphRects = subgraphRects,
                sgTransitiveNodes = sgTransitiveNodes,
                horizontal = horizontal,
            )
            // Recompute subgraph rects after node adjustment so bounds stay exact
            val recomputed = computeSubgraphLayouts(diagram.subgraphs, nodeRects, titleFontSp)
            subgraphRects.clear()
            subgraphRects.putAll(recomputed)
        }

        // 8. Route Edges (smooth cubic Beziers, back-edge flanking arcs, self-loops, parallel lanes)
        val routedEdges = routeFlowEdges(
            edges = validEdges,
            backEdgeSet = backEdgeSet,
            nodeById = nodeById,
            nodeRects = nodeRects,
            subgraphRects = subgraphRects,
            direction = diagram.direction,
            edgeFontSp = edgeFontSp,
        )

        // 9. Compute exact bounding box enclosing ALL nodes, subgraphs, edges, labels, and optional title
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY

        fun includePoint(x: Float, y: Float) {
            if (!x.isFinite() || !y.isFinite()) return
            if (x < minX) minX = x
            if (y < minY) minY = y
            if (x > maxX) maxX = x
            if (y > maxY) maxY = y
        }

        fun includeRect(r: MermaidRect) {
            includePoint(r.left, r.top)
            includePoint(r.right, r.bottom)
        }

        nodeRects.values.forEach(::includeRect)
        subgraphRects.values.forEach { includeRect(it.rect) }
        for (edge in routedEdges) {
            for (seg in edge.segments) {
                // Sample Bezier at 8 points so curved excursions are guaranteed inside canvas
                for (step in 0..8) {
                    val p = seg.pointAt(step / 8f)
                    includePoint(p.x - 6f, p.y - 6f)
                    includePoint(p.x + 6f, p.y + 6f)
                }
            }
            val lc = edge.labelCenter
            val ls = edge.labelSize
            if (lc != null && ls != null) {
                includePoint(lc.x - ls.x * 0.5f - 4f, lc.y - ls.y * 0.5f - 4f)
                includePoint(lc.x + ls.x * 0.5f + 4f, lc.y + ls.y * 0.5f + 4f)
            }
        }

        if (!minX.isFinite() || !minY.isFinite()) {
            minX = 0f
            minY = 0f
            maxX = 120f
            maxY = 64f
        }

        val titleText = diagram.title?.takeIf { it.isNotBlank() }
        val titleBox = titleText?.let { estimateTextBoxDp(it, titleFontSp, bold = true) }
        val titleHeaderOffset = if (titleBox != null) titleBox.y + 14f else 0f

        val contentW = max(maxX - minX, titleBox?.x ?: 0f)
        val dx = OUTER_PADDING_DP - minX + max(0f, (contentW - (maxX - minX)) * 0.5f)
        val dy = OUTER_PADDING_DP + titleHeaderOffset - minY

        val finalNodes = diagram.nodes.map { node ->
            MermaidFlowNodeLayout(
                node = node,
                rect = nodeRects[node.id]!!.shifted(dx, dy),
                wrappedLabel = wrappedLabels[node.id] ?: node.label,
                rank = rank[node.id] ?: 0,
            )
        }
        val finalSubgraphs = subgraphRects.values
            .sortedBy { it.depth }
            .map { sg -> sg.copy(rect = sg.rect.shifted(dx, dy)) }

        val finalEdges = routedEdges.map { e ->
            e.copy(
                segments = e.segments.map { it.shifted(dx, dy) },
                labelCenter = e.labelCenter?.let { MermaidPoint(it.x + dx, it.y + dy) },
            )
        }

        val totalWidthDp = (contentW + OUTER_PADDING_DP * 2f).coerceAtLeast(80f)
        val totalHeightDp = ((maxY - minY) + titleHeaderOffset + OUTER_PADDING_DP * 2f).coerceAtLeast(56f)
        val titleCenter = if (titleBox != null) {
            MermaidPoint(totalWidthDp * 0.5f, OUTER_PADDING_DP + titleBox.y * 0.5f)
        } else {
            null
        }

        return MermaidFlowchartLayout(
            direction = diagram.direction,
            title = titleText,
            titleCenter = titleCenter,
            nodes = finalNodes,
            subgraphs = finalSubgraphs,
            edges = finalEdges,
            widthDp = totalWidthDp,
            heightDp = totalHeightDp,
            isStateDiagram = diagram.isStateDiagram,
        )
    }

    private fun sgDepth(sgId: String, subgraphById: Map<String, MermaidSubgraph>): Int {
        var depth = 0
        var cur = subgraphById[sgId]?.parentId
        val seen = HashSet<String>()
        while (cur != null && seen.add(cur)) {
            depth++
            cur = subgraphById[cur]?.parentId
        }
        return depth
    }

    private fun computeNodeShapeSize(
        shape: MermaidFlowShape,
        wrappedLabel: String,
        fontSizeSp: Float,
    ): MermaidPoint {
        if (shape == MermaidFlowShape.START_STATE) return MermaidPoint(20f, 20f)
        if (shape == MermaidFlowShape.END_STATE) return MermaidPoint(24f, 24f)

        val textBox = estimateTextBoxDp(wrappedLabel, fontSizeSp)
        val tw = textBox.x.coerceAtLeast(16f)
        val th = textBox.y.coerceAtLeast(fontSizeSp * 1.32f)

        return when (shape) {
            MermaidFlowShape.DIAMOND -> {
                val rw = tw + 18f
                val rh = th + 12f
                var w = max(rw * 1.52f + 16f, rh * 1.65f).coerceAtLeast(78f)
                var h = max(rh * 1.98f + 16f, rw * 0.58f + 14f).coerceAtLeast(52f)
                val ratio = rw / w + rh / h
                if (ratio > 0.88f) {
                    val scale = ratio / 0.86f
                    w *= scale
                    h *= scale
                }
                MermaidPoint(w, h)
            }

            MermaidFlowShape.CIRCLE -> {
                val d = (hypot(tw + 14f, th + 10f) + 10f).coerceAtLeast(48f)
                MermaidPoint(d, d)
            }

            MermaidFlowShape.DOUBLE_CIRCLE -> {
                val d = (hypot(tw + 14f, th + 10f) + 22f).coerceAtLeast(58f)
                MermaidPoint(d, d)
            }

            MermaidFlowShape.CYLINDER -> {
                MermaidPoint(
                    x = (tw + 30f).coerceAtLeast(74f),
                    y = (th + 28f).coerceAtLeast(48f),
                )
            }

            MermaidFlowShape.SUBROUTINE -> {
                MermaidPoint(
                    x = (tw + 40f).coerceAtLeast(78f),
                    y = (th + 18f).coerceAtLeast(36f),
                )
            }

            MermaidFlowShape.STADIUM -> {
                MermaidPoint(
                    x = (tw + 34f).coerceAtLeast(72f),
                    y = (th + 18f).coerceAtLeast(36f),
                )
            }

            MermaidFlowShape.HEXAGON,
            MermaidFlowShape.PARALLELOGRAM,
            MermaidFlowShape.PARALLELOGRAM_ALT,
            MermaidFlowShape.TRAPEZOID,
            MermaidFlowShape.TRAPEZOID_ALT,
            MermaidFlowShape.ASYMMETRIC,
            -> {
                MermaidPoint(
                    x = (tw + 42f).coerceAtLeast(78f),
                    y = (th + 18f).coerceAtLeast(36f),
                )
            }

            MermaidFlowShape.RECTANGLE,
            MermaidFlowShape.ROUNDED,
            MermaidFlowShape.START_STATE,
            MermaidFlowShape.END_STATE,
            -> {
                MermaidPoint(
                    x = (tw + 28f).coerceAtLeast(64f),
                    y = (th + 18f).coerceAtLeast(36f),
                )
            }
        }
    }

    private fun computeSubgraphLayouts(
        subgraphs: List<MermaidSubgraph>,
        nodeRects: Map<String, MermaidRect>,
        titleFontSp: Float,
    ): LinkedHashMap<String, MermaidSubgraphLayout> {
        val subgraphById = subgraphs.associateBy { it.id }
        val result = LinkedHashMap<String, MermaidSubgraphLayout>()
        // Process deepest nested subgraphs first
        val sortedByDepthDesc = subgraphs.sortedByDescending { sgDepth(it.id, subgraphById) }

        for (sg in sortedByDepthDesc) {
            var left = Float.POSITIVE_INFINITY
            var top = Float.POSITIVE_INFINITY
            var right = Float.NEGATIVE_INFINITY
            var bottom = Float.NEGATIVE_INFINITY

            for (nodeId in sg.nodeIds) {
                val r = nodeRects[nodeId] ?: continue
                if (r.left < left) left = r.left
                if (r.top < top) top = r.top
                if (r.right > right) right = r.right
                if (r.bottom > bottom) bottom = r.bottom
            }
            for (childSgId in sg.childSubgraphIds) {
                val cr = result[childSgId]?.rect ?: continue
                if (cr.left < left) left = cr.left
                if (cr.top < top) top = cr.top
                if (cr.right > right) right = cr.right
                if (cr.bottom > bottom) bottom = cr.bottom
            }
            if (!left.isFinite()) continue

            val headerH = if (sg.title.isNotEmpty()) SUBGRAPH_HEADER_HEIGHT_DP else 8f
            val titleW = if (sg.title.isNotEmpty()) {
                estimateLineWidthDp(sg.title, titleFontSp * 0.88f, bold = true) + 28f
            } else {
                0f
            }
            val boxLeft = left - SUBGRAPH_PAD_SIDE_DP
            val boxTop = top - headerH - 10f
            val boxWidth = max(right - left + SUBGRAPH_PAD_SIDE_DP * 2f, titleW)
            val boxHeight = (bottom + SUBGRAPH_PAD_BOTTOM_DP) - boxTop
            result[sg.id] = MermaidSubgraphLayout(
                subgraph = sg,
                rect = MermaidRect(boxLeft, boxTop, boxWidth, boxHeight),
                headerHeight = headerH,
                depth = sgDepth(sg.id, subgraphById),
            )
        }
        return result
    }

    private fun separateNodesFromSubgraphs(
        layers: Array<MutableList<String>>,
        nodeRects: MutableMap<String, MermaidRect>,
        subgraphRects: Map<String, MermaidSubgraphLayout>,
        sgTransitiveNodes: Map<String, Set<String>>,
        horizontal: Boolean,
    ) {
        val margin = 16f
        for (layer in layers) {
            for (idx in layer.indices) {
                val id = layer[idx]
                var rect = nodeRects[id] ?: continue
                for ((sgId, sgLayout) in subgraphRects) {
                    if (id in sgTransitiveNodes[sgId].orEmpty()) continue
                    val expanded = MermaidRect(
                        left = sgLayout.rect.left - 8f,
                        top = sgLayout.rect.top - 8f,
                        width = sgLayout.rect.width + 16f,
                        height = sgLayout.rect.height + 16f,
                    )
                    if (rect.overlaps(expanded)) {
                        rect = if (horizontal) {
                            if (rect.centerY < sgLayout.rect.centerY) {
                                rect.copy(top = sgLayout.rect.top - margin - rect.height)
                            } else {
                                rect.copy(top = sgLayout.rect.bottom + margin)
                            }
                        } else {
                            if (rect.centerX < sgLayout.rect.centerX) {
                                rect.copy(left = sgLayout.rect.left - margin - rect.width)
                            } else {
                                rect.copy(left = sgLayout.rect.right + margin)
                            }
                        }
                        nodeRects[id] = rect
                    }
                }
            }
            // Sort by secondary coordinate and re-enforce strict non-overlap among siblings
            val sortedIds = layer.sortedBy { id ->
                val r = nodeRects[id]
                if (horizontal) (r?.top ?: 0f) else (r?.left ?: 0f)
            }
            for (idx in 1 until sortedIds.size) {
                val prev = nodeRects[sortedIds[idx - 1]] ?: continue
                val cur = nodeRects[sortedIds[idx]] ?: continue
                if (horizontal) {
                    val minTop = prev.bottom + FLOW_NODE_GAP_DP
                    if (cur.top < minTop) {
                        nodeRects[sortedIds[idx]] = cur.copy(top = minTop)
                    }
                } else {
                    val minLeft = prev.right + FLOW_NODE_GAP_DP
                    if (cur.left < minLeft) {
                        nodeRects[sortedIds[idx]] = cur.copy(left = minLeft)
                    }
                }
            }
        }
    }

    private fun routeFlowEdges(
        edges: List<MermaidFlowEdge>,
        backEdgeSet: Set<Int>,
        nodeById: Map<String, MermaidFlowNode>,
        nodeRects: Map<String, MermaidRect>,
        subgraphRects: Map<String, MermaidSubgraphLayout>,
        direction: MermaidFlowDirection,
        edgeFontSp: Float,
    ): List<MermaidFlowEdgeLayout> {
        val horizontal = direction == MermaidFlowDirection.LR || direction == MermaidFlowDirection.RL
        val reversed = direction == MermaidFlowDirection.BT || direction == MermaidFlowDirection.RL

        fun rectOf(id: String): MermaidRect? = nodeRects[id] ?: subgraphRects[id]?.rect
        fun shapeOf(id: String): MermaidFlowShape = nodeById[id]?.shape ?: MermaidFlowShape.RECTANGLE

        // Group parallel edges between same unordered endpoints so they fan neatly
        val pairBuckets = HashMap<Pair<String, String>, MutableList<Int>>()
        edges.forEachIndexed { idx, e ->
            if (e.fromId != e.toId) {
                val key = if (e.fromId <= e.toId) e.fromId to e.toId else e.toId to e.fromId
                pairBuckets.getOrPut(key) { mutableListOf() }.add(idx)
            }
        }

        val allDiagramMaxX = nodeRects.values.maxOfOrNull { it.right } ?: 0f
        val allDiagramMinX = nodeRects.values.minOfOrNull { it.left } ?: 0f
        val allDiagramMaxY = nodeRects.values.maxOfOrNull { it.bottom } ?: 0f
        val allDiagramMinY = nodeRects.values.minOfOrNull { it.top } ?: 0f

        var backEdgeLaneCounter = 0
        val placedLabelRects = mutableListOf<MermaidRect>()
        val result = mutableListOf<MermaidFlowEdgeLayout>()

        edges.forEachIndexed { idx, edge ->
            val fromRect = rectOf(edge.fromId) ?: return@forEachIndexed
            val toRect = rectOf(edge.toId) ?: return@forEachIndexed
            val fromShape = shapeOf(edge.fromId)
            val toShape = shapeOf(edge.toId)

            val wrappedLabel = edge.label?.takeIf { it.isNotBlank() }?.let {
                wrapLabelText(it, edgeFontSp, maxLineWidthDp = 128f)
            }
            val labelSize = wrappedLabel?.let {
                val raw = estimateTextBoxDp(it, edgeFontSp)
                MermaidPoint(raw.x + 12f, raw.y + 6f)
            }

            // Self-loop edge
            if (edge.fromId == edge.toId) {
                val loopSeg: MermaidCubicSegment
                val labelPos: MermaidPoint?
                if (!horizontal) {
                    val startY = fromRect.centerY - fromRect.height * 0.22f
                    val endY = fromRect.centerY + fromRect.height * 0.22f
                    val start = MermaidPoint(fromRect.right, startY)
                    val end = MermaidPoint(fromRect.right, endY)
                    val extX = fromRect.right + 36f
                    val c1 = MermaidPoint(extX, startY - fromRect.height * 0.34f)
                    val c2 = MermaidPoint(extX, endY + fromRect.height * 0.34f)
                    loopSeg = MermaidCubicSegment(start, c1, c2, end)
                    val apex = loopSeg.pointAt(0.5f)
                    labelPos = labelSize?.let { MermaidPoint(apex.x + it.x * 0.5f + 6f, apex.y) }
                } else {
                    val startX = fromRect.centerX - fromRect.width * 0.22f
                    val endX = fromRect.centerX + fromRect.width * 0.22f
                    val start = MermaidPoint(startX, fromRect.bottom)
                    val end = MermaidPoint(endX, fromRect.bottom)
                    val extY = fromRect.bottom + 36f
                    val c1 = MermaidPoint(startX - fromRect.width * 0.34f, extY)
                    val c2 = MermaidPoint(endX + fromRect.width * 0.34f, extY)
                    loopSeg = MermaidCubicSegment(start, c1, c2, end)
                    val apex = loopSeg.pointAt(0.5f)
                    labelPos = labelSize?.let { MermaidPoint(apex.x, apex.y + it.y * 0.5f + 6f) }
                }
                result.add(
                    MermaidFlowEdgeLayout(
                        edge = edge,
                        segments = listOf(loopSeg),
                        startAngleRad = safeAtan2(loopSeg.start.y - loopSeg.control1.y, loopSeg.start.x - loopSeg.control1.x),
                        endAngleRad = safeAtan2(loopSeg.end.y - loopSeg.control2.y, loopSeg.end.x - loopSeg.control2.x),
                        labelCenter = labelPos,
                        labelSize = labelSize,
                        wrappedLabel = wrappedLabel,
                        isBackEdge = false,
                        isSelfLoop = true,
                    ),
                )
                return@forEachIndexed
            }

            val pairKey = if (edge.fromId <= edge.toId) edge.fromId to edge.toId else edge.toId to edge.fromId
            val bucket = pairBuckets[pairKey].orEmpty()
            val slotIdx = bucket.indexOf(idx).coerceAtLeast(0)
            val parallelOffset = if (bucket.size > 1) {
                (slotIdx - (bucket.size - 1) * 0.5f) * 20f
            } else {
                0f
            }

            val goesBackward = when (direction) {
                MermaidFlowDirection.TD -> toRect.centerY < fromRect.centerY - 4f
                MermaidFlowDirection.BT -> toRect.centerY > fromRect.centerY + 4f
                MermaidFlowDirection.LR -> toRect.centerX < fromRect.centerX - 4f
                MermaidFlowDirection.RL -> toRect.centerX > fromRect.centerX + 4f
            }
            val isBackEdge = idx in backEdgeSet || goesBackward

            val segment: MermaidCubicSegment = if (isBackEdge) {
                val lane = backEdgeLaneCounter++
                val laneStep = 30f + lane * 20f
                if (!horizontal) {
                    val midX = (fromRect.centerX + toRect.centerX) * 0.5f
                    val goRight = abs(allDiagramMaxX - midX) <= abs(midX - allDiagramMinX)
                    val startPt = if (goRight) {
                        MermaidPoint(fromRect.right, fromRect.centerY)
                    } else {
                        MermaidPoint(fromRect.left, fromRect.centerY)
                    }
                    val endPt = if (goRight) {
                        MermaidPoint(toRect.right, toRect.centerY)
                    } else {
                        MermaidPoint(toRect.left, toRect.centerY)
                    }
                    val flankX = if (goRight) {
                        max(fromRect.right, toRect.right) + laneStep
                    } else {
                        min(fromRect.left, toRect.left) - laneStep
                    }
                    // Ensure flank clears any intermediate nodes vertically between from and to
                    val minYBand = min(fromRect.top, toRect.top)
                    val maxYBand = max(fromRect.bottom, toRect.bottom)
                    var adjustedFlankX = flankX
                    for ((nid, nr) in nodeRects) {
                        if (nid == edge.fromId || nid == edge.toId) continue
                        if (nr.bottom > minYBand && nr.top < maxYBand) {
                            if (goRight && nr.right + 22f > adjustedFlankX) {
                                adjustedFlankX = nr.right + 22f + lane * 12f
                            } else if (!goRight && nr.left - 22f < adjustedFlankX) {
                                adjustedFlankX = nr.left - 22f - lane * 12f
                            }
                        }
                    }
                    MermaidCubicSegment(
                        start = startPt,
                        control1 = MermaidPoint(adjustedFlankX, startPt.y),
                        control2 = MermaidPoint(adjustedFlankX, endPt.y),
                        end = endPt,
                    )
                } else {
                    val midY = (fromRect.centerY + toRect.centerY) * 0.5f
                    val goBottom = abs(allDiagramMaxY - midY) <= abs(midY - allDiagramMinY)
                    val startPt = if (goBottom) {
                        MermaidPoint(fromRect.centerX, fromRect.bottom)
                    } else {
                        MermaidPoint(fromRect.centerX, fromRect.top)
                    }
                    val endPt = if (goBottom) {
                        MermaidPoint(toRect.centerX, toRect.bottom)
                    } else {
                        MermaidPoint(toRect.centerX, toRect.top)
                    }
                    val flankY = if (goBottom) {
                        max(fromRect.bottom, toRect.bottom) + laneStep
                    } else {
                        min(fromRect.top, toRect.top) - laneStep
                    }
                    val minXBand = min(fromRect.left, toRect.left)
                    val maxXBand = max(fromRect.right, toRect.right)
                    var adjustedFlankY = flankY
                    for ((nid, nr) in nodeRects) {
                        if (nid == edge.fromId || nid == edge.toId) continue
                        if (nr.right > minXBand && nr.left < maxXBand) {
                            if (goBottom && nr.bottom + 22f > adjustedFlankY) {
                                adjustedFlankY = nr.bottom + 22f + lane * 12f
                            } else if (!goBottom && nr.top - 22f < adjustedFlankY) {
                                adjustedFlankY = nr.top - 22f - lane * 12f
                            }
                        }
                    }
                    MermaidCubicSegment(
                        start = startPt,
                        control1 = MermaidPoint(startPt.x, adjustedFlankY),
                        control2 = MermaidPoint(endPt.x, adjustedFlankY),
                        end = endPt,
                    )
                }
            } else {
                // Forward or same-rank edge
                val sameLayer = if (horizontal) {
                    abs(toRect.centerX - fromRect.centerX) < 10f
                } else {
                    abs(toRect.centerY - fromRect.centerY) < 10f
                }

                val dirSign = if (reversed) -1f else 1f
                val startDirX: Float
                val startDirY: Float
                val endDirX: Float
                val endDirY: Float

                if (sameLayer) {
                    val dx = toRect.centerX - fromRect.centerX
                    val dy = toRect.centerY - fromRect.centerY
                    startDirX = dx
                    startDirY = dy
                    endDirX = -dx
                    endDirY = -dy
                } else if (horizontal) {
                    startDirX = dirSign
                    startDirY = 0f
                    endDirX = -dirSign
                    endDirY = 0f
                } else {
                    startDirX = 0f
                    startDirY = dirSign
                    endDirX = 0f
                    endDirY = -dirSign
                }

                val startPt = anchorOnPerimeter(fromRect, fromShape, startDirX, startDirY)
                val endPt = anchorOnPerimeter(toRect, toShape, endDirX, endDirY)

                // Check for intermediate obstacle nodes intersecting the chord
                val obstacleOffset = computeObstacleAvoidanceOffset(
                    start = startPt,
                    end = endPt,
                    fromId = edge.fromId,
                    toId = edge.toId,
                    nodeRects = nodeRects,
                    horizontal = horizontal,
                )
                val lateralOffset = parallelOffset + obstacleOffset

                if (sameLayer) {
                    val bow = (if (lateralOffset != 0f) lateralOffset else 0f)
                    val midX = (startPt.x + endPt.x) * 0.5f + if (horizontal) bow else 0f
                    val midY = (startPt.y + endPt.y) * 0.5f + if (!horizontal) bow else 0f
                    MermaidCubicSegment(
                        start = startPt,
                        control1 = MermaidPoint(midX, midY),
                        control2 = MermaidPoint(midX, midY),
                        end = endPt,
                    )
                } else if (horizontal) {
                    val span = abs(endPt.x - startPt.x).coerceAtLeast(24f)
                    val ctrlOffset = span * 0.44f * dirSign
                    MermaidCubicSegment(
                        start = startPt,
                        control1 = MermaidPoint(startPt.x + ctrlOffset, startPt.y + lateralOffset),
                        control2 = MermaidPoint(endPt.x - ctrlOffset, endPt.y + lateralOffset),
                        end = endPt,
                    )
                } else {
                    val span = abs(endPt.y - startPt.y).coerceAtLeast(24f)
                    val ctrlOffset = span * 0.44f * dirSign
                    MermaidCubicSegment(
                        start = startPt,
                        control1 = MermaidPoint(startPt.x + lateralOffset, startPt.y + ctrlOffset),
                        control2 = MermaidPoint(endPt.x + lateralOffset, endPt.y - ctrlOffset),
                        end = endPt,
                    )
                }
            }

            var labelCenter = if (labelSize != null) segment.pointAt(0.5f) else null
            if (labelCenter != null && labelSize != null) {
                var candidateRect = MermaidRect(
                    left = labelCenter.x - labelSize.x * 0.5f,
                    top = labelCenter.y - labelSize.y * 0.5f,
                    width = labelSize.x,
                    height = labelSize.y,
                )
                // Gently nudge overlapping edge label pills along curve t so sibling branch labels stay distinct
                var attempt = 0
                val tryTs = floatArrayOf(0.5f, 0.38f, 0.62f, 0.30f, 0.70f)
                while (attempt < tryTs.size && placedLabelRects.any { it.overlaps(candidateRect, tolerance = 1f) }) {
                    val pt = segment.pointAt(tryTs[attempt])
                    labelCenter = pt
                    candidateRect = MermaidRect(
                        left = pt.x - labelSize.x * 0.5f,
                        top = pt.y - labelSize.y * 0.5f,
                        width = labelSize.x,
                        height = labelSize.y,
                    )
                    attempt++
                }
                placedLabelRects.add(candidateRect)
            }

            val endTangentX = segment.end.x - segment.control2.x
            val endTangentY = segment.end.y - segment.control2.y
            val endAngle = if (hypot(endTangentX, endTangentY) > 0.5f) {
                safeAtan2(endTangentY, endTangentX)
            } else {
                safeAtan2(segment.end.y - segment.start.y, segment.end.x - segment.start.x)
            }

            val startTangentX = segment.start.x - segment.control1.x
            val startTangentY = segment.start.y - segment.control1.y
            val startAngle = if (hypot(startTangentX, startTangentY) > 0.5f) {
                safeAtan2(startTangentY, startTangentX)
            } else {
                safeAtan2(segment.start.y - segment.end.y, segment.start.x - segment.end.x)
            }

            result.add(
                MermaidFlowEdgeLayout(
                    edge = edge,
                    segments = listOf(segment),
                    startAngleRad = startAngle,
                    endAngleRad = endAngle,
                    labelCenter = labelCenter,
                    labelSize = labelSize,
                    wrappedLabel = wrappedLabel,
                    isBackEdge = isBackEdge,
                    isSelfLoop = false,
                ),
            )
        }

        return result
    }

    private fun computeObstacleAvoidanceOffset(
        start: MermaidPoint,
        end: MermaidPoint,
        fromId: String,
        toId: String,
        nodeRects: Map<String, MermaidRect>,
        horizontal: Boolean,
    ): Float {
        var maxPushRight = 0f
        var maxPushLeft = 0f
        var hasObstacle = false
        for ((nid, nr) in nodeRects) {
            if (nid == fromId || nid == toId) continue
            // Sample 5 points along straight chord to see if any hit an intermediate node
            for (s in 1..4) {
                val t = s / 5f
                val px = start.x + (end.x - start.x) * t
                val py = start.y + (end.y - start.y) * t
                val pad = 8f
                if (px in (nr.left - pad)..(nr.right + pad) && py in (nr.top - pad)..(nr.bottom + pad)) {
                    hasObstacle = true
                    if (!horizontal) {
                        maxPushRight = max(maxPushRight, (nr.right + 22f) - px)
                        maxPushLeft = max(maxPushLeft, px - (nr.left - 22f))
                    } else {
                        maxPushRight = max(maxPushRight, (nr.bottom + 22f) - py)
                        maxPushLeft = max(maxPushLeft, py - (nr.top - 22f))
                    }
                }
            }
        }
        if (!hasObstacle) return 0f
        return if (maxPushRight <= maxPushLeft) maxPushRight else -maxPushLeft
    }

    internal fun anchorOnPerimeter(
        rect: MermaidRect,
        shape: MermaidFlowShape,
        dx: Float,
        dy: Float,
    ): MermaidPoint {
        val cx = rect.centerX
        val cy = rect.centerY
        val rx = (rect.width * 0.5f).coerceAtLeast(1f)
        val ry = (rect.height * 0.5f).coerceAtLeast(1f)
        if (abs(dx) < 1e-4f && abs(dy) < 1e-4f) {
            return MermaidPoint(cx, rect.bottom)
        }
        return when (shape) {
            MermaidFlowShape.CIRCLE,
            MermaidFlowShape.DOUBLE_CIRCLE,
            MermaidFlowShape.START_STATE,
            MermaidFlowShape.END_STATE,
            -> {
                val len = hypot(dx, dy).coerceAtLeast(1e-4f)
                MermaidPoint(cx + dx / len * rx, cy + dy / len * ry)
            }

            MermaidFlowShape.DIAMOND -> {
                val denom = abs(dx) / rx + abs(dy) / ry
                val t = if (denom > 1e-4f) 1f / denom else 1f
                MermaidPoint(cx + dx * t, cy + dy * t)
            }

            else -> {
                val tx = if (abs(dx) > 1e-4f) rx / abs(dx) else Float.POSITIVE_INFINITY
                val ty = if (abs(dy) > 1e-4f) ry / abs(dy) else Float.POSITIVE_INFINITY
                val t = min(tx, ty)
                MermaidPoint(cx + dx * t, cy + dy * t)
            }
        }
    }

    private fun safeAtan2(y: Float, x: Float): Float {
        if (!x.isFinite() || !y.isFinite() || (abs(x) < 1e-5f && abs(y) < 1e-5f)) return 0f
        return atan2(y.toDouble(), x.toDouble()).toFloat()
    }

    // -------------------------------------------------------------------------
    // Sequence Diagram Layout
    // -------------------------------------------------------------------------

    private data class ActiveActivation(
        val startY: Float,
        val nestingLevel: Int,
    )

    private class OpenControlBlock(
        val kind: MermaidSeqBlockKind,
        val label: String,
        val rectColor: String?,
        val topY: Float,
        val depth: Int,
        val dividers: MutableList<MermaidSeqBlockDividerLayout> = mutableListOf(),
        var minCol: Int = Int.MAX_VALUE,
        var maxCol: Int = Int.MIN_VALUE,
    )

    fun layoutSequence(
        diagram: MermaidDiagram.Sequence,
        baseFontSizeSp: Float = 13f,
    ): MermaidSequenceLayout {
        val headerFontSp = (baseFontSizeSp * 0.90f).coerceIn(11f, 15f)
        val msgFontSp = (baseFontSizeSp * 0.84f).coerceIn(10.5f, 14f)
        val noteFontSp = (baseFontSizeSp * 0.82f).coerceIn(10f, 13.5f)
        val titleFontSp = (baseFontSizeSp * 1.02f).coerceIn(12f, 17f)

        val participants = diagram.participants
        if (participants.isEmpty()) {
            return MermaidSequenceLayout(
                title = diagram.title,
                titleCenter = null,
                participants = emptyList(),
                activations = emptyList(),
                messages = emptyList(),
                notes = emptyList(),
                blocks = emptyList(),
                widthDp = 120f,
                heightDp = 64f,
            )
        }

        val colIndexById = participants.withIndex().associate { (i, p) -> p.id to i }
        val n = participants.size

        // 1. Measure participant headers
        val headerWidths = FloatArray(n)
        val headerHeights = FloatArray(n)
        for (i in 0 until n) {
            val p = participants[i]
            val wrappedAlias = wrapLabelText(p.alias, headerFontSp, maxLineWidthDp = 130f, bold = true)
            val textBox = estimateTextBoxDp(wrappedAlias, headerFontSp, bold = true)
            if (p.kind == MermaidParticipantKind.ACTOR) {
                headerWidths[i] = max(textBox.x + 18f, 64f)
                headerHeights[i] = 34f + textBox.y + 8f
            } else {
                headerWidths[i] = max(textBox.x + 26f, 76f)
                headerHeights[i] = max(textBox.y + 18f, 36f)
            }
        }
        val uniformHeaderH = headerHeights.maxOrNull() ?: 38f

        // 2. Compute dynamic column spacing so adjacent headers, messages, notes, and self-loops never collide
        val colGaps = FloatArray(max(0, n - 1)) { i ->
            max((headerWidths[i] + headerWidths[i + 1]) * 0.5f + 26f, 118f)
        }
        var extraLeftMargin = 0f
        var extraRightMargin = 0f

        for (event in diagram.events) {
            when (event) {
                is MermaidSequenceEvent.Message -> {
                    val iFrom = colIndexById[event.fromId] ?: continue
                    val iTo = colIndexById[event.toId] ?: continue
                    val fullText = formatSeqMessageText(event)
                    val wrapped = wrapLabelText(fullText, msgFontSp, maxLineWidthDp = 210f)
                    val textBox = estimateTextBoxDp(wrapped, msgFontSp)
                    if (iFrom == iTo) {
                        val neededRight = 40f + textBox.x + 16f
                        if (iFrom < n - 1) {
                            if (colGaps[iFrom] < neededRight) colGaps[iFrom] = neededRight
                        } else {
                            extraRightMargin = max(extraRightMargin, neededRight - headerWidths[iFrom] * 0.5f)
                        }
                    } else {
                        val lo = min(iFrom, iTo)
                        val hi = max(iFrom, iTo)
                        val requiredSpan = textBox.x + 36f
                        var currentSpan = 0f
                        for (g in lo until hi) currentSpan += colGaps[g]
                        if (currentSpan < requiredSpan) {
                            val deficit = (requiredSpan - currentSpan) / (hi - lo)
                            for (g in lo until hi) colGaps[g] += deficit
                        }
                    }
                }

                is MermaidSequenceEvent.Note -> {
                    val cols = event.participantIds.mapNotNull { colIndexById[it] }
                    if (cols.isEmpty()) continue
                    val wrapped = wrapLabelText(event.text, noteFontSp, maxLineWidthDp = 168f)
                    val noteW = estimateTextBoxDp(wrapped, noteFontSp).x + 22f
                    when (event.position) {
                        MermaidSeqNotePosition.RIGHT_OF -> {
                            val col = cols.first()
                            val needed = 16f + noteW + 14f
                            if (col < n - 1) {
                                if (colGaps[col] < needed + 24f) colGaps[col] = needed + 24f
                            } else {
                                extraRightMargin = max(extraRightMargin, needed - headerWidths[col] * 0.5f)
                            }
                        }
                        MermaidSeqNotePosition.LEFT_OF -> {
                            val col = cols.first()
                            val needed = 16f + noteW + 14f
                            if (col > 0) {
                                if (colGaps[col - 1] < needed + 24f) colGaps[col - 1] = needed + 24f
                            } else {
                                extraLeftMargin = max(extraLeftMargin, needed - headerWidths[col] * 0.5f)
                            }
                        }
                        MermaidSeqNotePosition.OVER -> {
                            val lo = cols.min()
                            val hi = cols.max()
                            if (lo == hi) {
                                val halfW = noteW * 0.5f
                                if (lo == 0) {
                                    extraLeftMargin = max(extraLeftMargin, halfW - headerWidths[0] * 0.5f)
                                }
                                if (lo == n - 1) {
                                    extraRightMargin = max(extraRightMargin, halfW - headerWidths[n - 1] * 0.5f)
                                }
                            }
                        }
                    }
                }

                else -> Unit
            }
        }

        // Compute participant center X coordinates
        val maxBlockDepth = computeMaxControlBlockDepth(diagram.events)
        val blockSidePad = maxBlockDepth * 12f + 12f
        val centerX = FloatArray(n)
        centerX[0] = OUTER_PADDING_DP + blockSidePad + max(headerWidths[0] * 0.5f, extraLeftMargin + headerWidths[0] * 0.5f)
        for (i in 1 until n) {
            centerX[i] = centerX[i - 1] + colGaps[i - 1]
        }

        val titleText = diagram.title?.takeIf { it.isNotBlank() }
        val titleBox = titleText?.let { estimateTextBoxDp(it, titleFontSp, bold = true) }
        val headerTopY = OUTER_PADDING_DP + (if (titleBox != null) titleBox.y + 14f else 0f)
        val lifelineTopY = headerTopY + uniformHeaderH

        // 3. Walk timeline monotonically downward
        var cursorY = lifelineTopY + 18f
        val activationStacks = HashMap<String, MutableList<ActiveActivation>>()
        val finishedActivations = mutableListOf<MermaidSeqActivationLayout>()
        val openBlocks = ArrayDeque<OpenControlBlock>()
        val finishedBlocks = mutableListOf<MermaidSeqBlockLayout>()
        val messageLayouts = mutableListOf<MermaidSeqMessageLayout>()
        val noteLayouts = mutableListOf<MermaidSeqNoteLayout>()

        val activationBarWidth = 10f
        val activationNestShift = 4f

        fun touchBlocks(col: Int) {
            for (b in openBlocks) {
                if (col < b.minCol) b.minCol = col
                if (col > b.maxCol) b.maxCol = col
            }
        }

        fun pushActivation(participantId: String, y: Float) {
            val stack = activationStacks.getOrPut(participantId) { mutableListOf() }
            stack.add(ActiveActivation(startY = y, nestingLevel = stack.size))
        }

        fun popActivation(participantId: String, y: Float) {
            val stack = activationStacks[participantId] ?: return
            if (stack.isEmpty()) return
            val top = stack.removeAt(stack.lastIndex)
            val col = colIndexById[participantId] ?: return
            val barLeft = centerX[col] - activationBarWidth * 0.5f + top.nestingLevel * activationNestShift
            val endY = max(y, top.startY + 12f)
            finishedActivations.add(
                MermaidSeqActivationLayout(
                    participantId = participantId,
                    rect = MermaidRect(barLeft, top.startY, activationBarWidth, endY - top.startY),
                    nestingLevel = top.nestingLevel,
                ),
            )
        }

        fun activeBarOffset(participantId: String, goingRight: Boolean): Float {
            val stack = activationStacks[participantId]
            if (stack.isNullOrEmpty()) return 0f
            val nest = stack.last().nestingLevel
            val half = activationBarWidth * 0.5f
            return if (goingRight) {
                half + nest * activationNestShift
            } else {
                -half + nest * activationNestShift
            }
        }

        for (event in diagram.events) {
            when (event) {
                is MermaidSequenceEvent.BlockStart -> {
                    cursorY += 8f
                    val depth = openBlocks.size
                    openBlocks.addLast(
                        OpenControlBlock(
                            kind = event.kind,
                            label = event.label,
                            rectColor = event.rectColor,
                            topY = cursorY,
                            depth = depth,
                        ),
                    )
                    cursorY += if (event.kind == MermaidSeqBlockKind.RECT) 12f else 30f
                }

                is MermaidSequenceEvent.BlockDivider -> {
                    cursorY += 6f
                    openBlocks.lastOrNull()?.dividers?.add(
                        MermaidSeqBlockDividerLayout(
                            keyword = event.keyword,
                            label = event.label,
                            y = cursorY,
                        ),
                    )
                    cursorY += 24f
                }

                is MermaidSequenceEvent.BlockEnd -> {
                    if (openBlocks.isNotEmpty()) {
                        cursorY += 8f
                        val block = openBlocks.removeLast()
                        val minCol = if (block.minCol <= block.maxCol) block.minCol else 0
                        val maxCol = if (block.minCol <= block.maxCol) block.maxCol else (n - 1)
                        val depthInset = (maxBlockDepth - 1 - block.depth).coerceAtLeast(0) * 8f
                        val leftX = centerX[minCol] - headerWidths[minCol] * 0.5f - 10f - depthInset
                        val rightX = centerX[maxCol] + headerWidths[maxCol] * 0.5f + 10f + depthInset
                        val tagLabel = block.kind.name.lowercase()
                        val tagW = (estimateLineWidthDp(tagLabel, noteFontSp, bold = true) + 20f).coerceAtLeast(44f)
                        finishedBlocks.add(
                            MermaidSeqBlockLayout(
                                kind = block.kind,
                                label = block.label,
                                rectColor = block.rectColor,
                                rect = MermaidRect(
                                    left = leftX,
                                    top = block.topY,
                                    width = max(rightX - leftX, tagW + 60f),
                                    height = max(cursorY - block.topY, 36f),
                                ),
                                tagWidth = tagW,
                                tagHeight = 20f,
                                dividers = block.dividers.toList(),
                                depth = block.depth,
                            ),
                        )
                        // Expand parent block columns to enclose child block
                        openBlocks.lastOrNull()?.let { parent ->
                            if (minCol < parent.minCol) parent.minCol = minCol
                            if (maxCol > parent.maxCol) parent.maxCol = maxCol
                        }
                        cursorY += 10f
                    }
                }

                is MermaidSequenceEvent.Activation -> {
                    val col = colIndexById[event.participantId]
                    if (col != null) touchBlocks(col)
                    if (event.activate) {
                        pushActivation(event.participantId, cursorY)
                    } else {
                        popActivation(event.participantId, cursorY)
                    }
                }

                is MermaidSequenceEvent.Message -> {
                    val iFrom = colIndexById[event.fromId] ?: continue
                    val iTo = colIndexById[event.toId] ?: continue
                    touchBlocks(iFrom)
                    touchBlocks(iTo)

                    val fullText = formatSeqMessageText(event)
                    val wrapped = wrapLabelText(fullText, msgFontSp, maxLineWidthDp = 210f)
                    val textBox = if (wrapped.isNotEmpty()) {
                        estimateTextBoxDp(wrapped, msgFontSp)
                    } else {
                        MermaidPoint(0f, msgFontSp * 1.2f)
                    }

                    if (iFrom == iTo) {
                        // Self-message right-side loopback
                        cursorY += 8f
                        val topY = cursorY
                        val loopH = max(26f, textBox.y + 10f)
                        val bottomY = topY + loopH
                        val startX = centerX[iFrom] + activeBarOffset(event.fromId, goingRight = true)
                        val extX = startX + 34f
                        val labelCenter = MermaidPoint(
                            x = extX + 8f + textBox.x * 0.5f,
                            y = (topY + bottomY) * 0.5f,
                        )
                        messageLayouts.add(
                            MermaidSeqMessageLayout(
                                event = event,
                                fromX = startX,
                                toX = startX,
                                y = topY,
                                loopBottomY = bottomY,
                                loopExtendX = extX,
                                isSelfMessage = true,
                                displayText = wrapped,
                                labelCenter = labelCenter,
                                labelSize = textBox,
                            ),
                        )
                        if (event.activateTarget) pushActivation(event.toId, topY)
                        if (event.deactivateSource) popActivation(event.fromId, bottomY)
                        cursorY = bottomY + 14f
                    } else {
                        val goingRight = iTo > iFrom
                        cursorY += textBox.y + 12f
                        val arrowY = cursorY
                        val fromX = centerX[iFrom] + activeBarOffset(event.fromId, goingRight = goingRight)
                        if (event.activateTarget) {
                            pushActivation(event.toId, arrowY)
                        }
                        val toX = centerX[iTo] + activeBarOffset(event.toId, goingRight = !goingRight)
                        val labelCenter = MermaidPoint(
                            x = (fromX + toX) * 0.5f,
                            y = arrowY - 6f - textBox.y * 0.5f,
                        )
                        messageLayouts.add(
                            MermaidSeqMessageLayout(
                                event = event,
                                fromX = fromX,
                                toX = toX,
                                y = arrowY,
                                loopBottomY = arrowY,
                                loopExtendX = max(fromX, toX),
                                isSelfMessage = false,
                                displayText = wrapped,
                                labelCenter = labelCenter,
                                labelSize = textBox,
                            ),
                        )
                        if (event.deactivateSource) {
                            popActivation(event.fromId, arrowY)
                        }
                        cursorY += 16f
                    }
                }

                is MermaidSequenceEvent.Note -> {
                    val cols = event.participantIds.mapNotNull { colIndexById[it] }
                    if (cols.isEmpty()) continue
                    cols.forEach(::touchBlocks)
                    val wrapped = wrapLabelText(event.text, noteFontSp, maxLineWidthDp = 168f)
                    val textBox = estimateTextBoxDp(wrapped, noteFontSp)
                    val noteW = max(textBox.x + 22f, 64f)
                    val noteH = max(textBox.y + 14f, 28f)
                    cursorY += 6f

                    val noteLeft = when (event.position) {
                        MermaidSeqNotePosition.RIGHT_OF -> centerX[cols.first()] + 14f
                        MermaidSeqNotePosition.LEFT_OF -> centerX[cols.first()] - 14f - noteW
                        MermaidSeqNotePosition.OVER -> {
                            val lo = cols.min()
                            val hi = cols.max()
                            if (lo == hi) {
                                centerX[lo] - noteW * 0.5f
                            } else {
                                val spanLeft = centerX[lo] - 32f
                                val spanRight = centerX[hi] + 32f
                                val actualW = max(spanRight - spanLeft, noteW)
                                (centerX[lo] + centerX[hi]) * 0.5f - actualW * 0.5f
                            }
                        }
                    }
                    val actualNoteW = if (event.position == MermaidSeqNotePosition.OVER && cols.size >= 2) {
                        val lo = cols.min()
                        val hi = cols.max()
                        max(centerX[hi] - centerX[lo] + 64f, noteW)
                    } else {
                        noteW
                    }
                    noteLayouts.add(
                        MermaidSeqNoteLayout(
                            event = event,
                            rect = MermaidRect(noteLeft, cursorY, actualNoteW, noteH),
                            wrappedText = wrapped,
                        ),
                    )
                    cursorY += noteH + 14f
                }
            }
        }

        // Close any still-active activations cleanly at lifeline bottom
        val lifelineBottomY = cursorY + 12f
        for ((pid, stack) in activationStacks) {
            while (stack.isNotEmpty()) {
                popActivation(pid, lifelineBottomY - 6f)
            }
        }

        val footerTopY = lifelineBottomY
        val participantLayouts = participants.mapIndexed { i, p ->
            val w = headerWidths[i]
            val left = centerX[i] - w * 0.5f
            MermaidSeqParticipantLayout(
                participant = p,
                headerRect = MermaidRect(left, headerTopY, w, uniformHeaderH),
                footerRect = MermaidRect(left, footerTopY, w, uniformHeaderH),
                centerX = centerX[i],
                lifelineTopY = lifelineTopY,
                lifelineBottomY = lifelineBottomY,
            )
        }

        // Compute exact horizontal bounds across headers, blocks, notes, and self-messages
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        fun includeX(x: Float) {
            if (!x.isFinite()) return
            if (x < minX) minX = x
            if (x > maxX) maxX = x
        }
        participantLayouts.forEach {
            includeX(it.headerRect.left)
            includeX(it.headerRect.right)
        }
        finishedBlocks.forEach {
            includeX(it.rect.left)
            includeX(it.rect.right)
        }
        noteLayouts.forEach {
            includeX(it.rect.left)
            includeX(it.rect.right)
        }
        messageLayouts.forEach { m ->
            includeX(m.fromX)
            includeX(m.toX)
            includeX(m.loopExtendX)
            includeX(m.labelCenter.x - m.labelSize.x * 0.5f - 6f)
            includeX(m.labelCenter.x + m.labelSize.x * 0.5f + 6f)
        }

        if (!minX.isFinite()) {
            minX = 0f
            maxX = 160f
        }
        val contentW = max(maxX - minX, titleBox?.x ?: 0f)
        val dx = OUTER_PADDING_DP - minX + max(0f, (contentW - (maxX - minX)) * 0.5f)

        val shiftedParticipants = participantLayouts.map {
            it.copy(
                headerRect = it.headerRect.shifted(dx, 0f),
                footerRect = it.footerRect.shifted(dx, 0f),
                centerX = it.centerX + dx,
            )
        }
        val shiftedActivations = finishedActivations.map {
            it.copy(rect = it.rect.shifted(dx, 0f))
        }
        val shiftedMessages = messageLayouts.map {
            it.copy(
                fromX = it.fromX + dx,
                toX = it.toX + dx,
                loopExtendX = it.loopExtendX + dx,
                labelCenter = MermaidPoint(it.labelCenter.x + dx, it.labelCenter.y),
            )
        }
        val shiftedNotes = noteLayouts.map {
            it.copy(rect = it.rect.shifted(dx, 0f))
        }
        val shiftedBlocks = finishedBlocks
            .sortedBy { it.depth }
            .map { it.copy(rect = it.rect.shifted(dx, 0f)) }

        val totalWidthDp = (contentW + OUTER_PADDING_DP * 2f).coerceAtLeast(120f)
        val totalHeightDp = (footerTopY + uniformHeaderH + OUTER_PADDING_DP).coerceAtLeast(96f)
        val titleCenter = if (titleBox != null) {
            MermaidPoint(totalWidthDp * 0.5f, OUTER_PADDING_DP + titleBox.y * 0.5f)
        } else {
            null
        }

        return MermaidSequenceLayout(
            title = titleText,
            titleCenter = titleCenter,
            participants = shiftedParticipants,
            activations = shiftedActivations,
            messages = shiftedMessages,
            notes = shiftedNotes,
            blocks = shiftedBlocks,
            widthDp = totalWidthDp,
            heightDp = totalHeightDp,
        )
    }

    private fun computeMaxControlBlockDepth(events: List<MermaidSequenceEvent>): Int {
        var cur = 0
        var best = 0
        for (e in events) {
            when (e) {
                is MermaidSequenceEvent.BlockStart -> {
                    cur++
                    if (cur > best) best = cur
                }
                is MermaidSequenceEvent.BlockEnd -> {
                    if (cur > 0) cur--
                }
                else -> Unit
            }
        }
        return best
    }

    private fun formatSeqMessageText(msg: MermaidSequenceEvent.Message): String {
        val num = msg.sequenceNumber
        return when {
            num != null && msg.text.isNotEmpty() -> "$num. ${msg.text}"
            num != null -> "$num."
            else -> msg.text
        }
    }

    // -------------------------------------------------------------------------
    // Pie Chart Layout
    // -------------------------------------------------------------------------

    fun layoutPie(
        diagram: MermaidDiagram.Pie,
        baseFontSizeSp: Float = 13f,
    ): MermaidPieLayout {
        val titleFontSp = (baseFontSizeSp * 1.0f).coerceIn(12f, 16f)
        val legendFontSp = (baseFontSizeSp * 0.85f).coerceIn(10.5f, 14f)

        val total = diagram.slices.sumOf { it.value }.coerceAtLeast(1e-9)
        val pieRadius = 68f
        val titleText = diagram.title?.takeIf { it.isNotBlank() }
        val titleBox = titleText?.let { estimateTextBoxDp(it, titleFontSp, bold = true) }
        val contentTopY = OUTER_PADDING_DP + (if (titleBox != null) titleBox.y + 14f else 0f)

        val legendRowH = (legendFontSp * 1.65f).coerceAtLeast(20f)
        val legendTexts = diagram.slices.map { slice ->
            val pct = (slice.value / total * 100.0)
            val pctLabel = "${pct.roundToInt()}%"
            if (diagram.showData) {
                val formattedVal = if (slice.value == slice.value.toLong().toDouble()) {
                    slice.value.toLong().toString()
                } else {
                    ((slice.value * 10.0).roundToInt() / 10.0).toString()
                }
                "${slice.label} ($formattedVal · $pctLabel)"
            } else {
                "${slice.label} ($pctLabel)"
            }
        }
        val maxLegendTextW = legendTexts.maxOfOrNull { estimateLineWidthDp(it, legendFontSp) } ?: 60f
        val legendBlockW = 16f + maxLegendTextW
        val legendBlockH = diagram.slices.size * legendRowH

        val pieCenterX = OUTER_PADDING_DP + pieRadius + 4f
        val contentH = max(pieRadius * 2f, legendBlockH)
        val pieCenterY = contentTopY + contentH * 0.5f

        val legendStartX = pieCenterX + pieRadius + 24f
        val legendStartY = contentTopY + max(0f, (contentH - legendBlockH) * 0.5f)

        var angleDeg = -90f
        val sliceLayouts = diagram.slices.mapIndexed { idx, slice ->
            val frac = (slice.value / total).toFloat().coerceIn(0f, 1f)
            val sweep = frac * 360f
            val midRad = ((angleDeg + sweep * 0.5f) * PI / 180.0).toFloat()
            val rowCenterY = legendStartY + idx * legendRowH + legendRowH * 0.5f
            val layout = MermaidPieSliceLayout(
                label = slice.label,
                value = slice.value,
                percentage = frac * 100f,
                startAngleDeg = angleDeg,
                sweepAngleDeg = sweep,
                midAngleRad = midRad,
                colorIndex = idx,
                legendDotCenter = MermaidPoint(legendStartX + 5f, rowCenterY),
                legendTextPos = MermaidPoint(legendStartX + 16f, rowCenterY),
                legendText = legendTexts[idx],
            )
            angleDeg += sweep
            layout
        }

        val totalWidthDp = max(
            legendStartX + legendBlockW + OUTER_PADDING_DP,
            (titleBox?.x ?: 0f) + OUTER_PADDING_DP * 2f,
        ).coerceAtLeast(180f)
        val totalHeightDp = (contentTopY + contentH + OUTER_PADDING_DP).coerceAtLeast(140f)
        val titleCenter = if (titleBox != null) {
            MermaidPoint(totalWidthDp * 0.5f, OUTER_PADDING_DP + titleBox.y * 0.5f)
        } else {
            null
        }

        return MermaidPieLayout(
            title = titleText,
            titleCenter = titleCenter,
            pieCenter = MermaidPoint(pieCenterX, pieCenterY),
            pieRadius = pieRadius,
            slices = sliceLayouts,
            widthDp = totalWidthDp,
            heightDp = totalHeightDp,
        )
    }
}
