// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.ui.graphics.Color
import im.yunluo7.hikaria.protocol.MermaidDiagram
import im.yunluo7.hikaria.protocol.MermaidDiagramParser
import im.yunluo7.hikaria.ui.components.MermaidDiagramLayoutEngine
import im.yunluo7.hikaria.ui.components.MermaidFlowchartLayout
import im.yunluo7.hikaria.ui.components.MermaidSequenceLayout
import im.yunluo7.hikaria.ui.components.parseMermaidCssColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MermaidDiagramLayoutTest {

    private fun assertFlowchartGeometryValid(layout: MermaidFlowchartLayout) {
        assertTrue("widthDp must be positive finite: ${layout.widthDp}", layout.widthDp.isFinite() && layout.widthDp > 0f)
        assertTrue("heightDp must be positive finite: ${layout.heightDp}", layout.heightDp.isFinite() && layout.heightDp > 0f)

        for (n in layout.nodes) {
            val r = n.rect
            assertTrue("node ${n.node.id} finite", r.left.isFinite() && r.top.isFinite() && r.width.isFinite() && r.height.isFinite())
            assertTrue("node ${n.node.id} positive size", r.width > 0f && r.height > 0f)
            assertTrue("node ${n.node.id} inside left/top", r.left >= 0f && r.top >= 0f)
            assertTrue("node ${n.node.id} inside right/bottom", r.right <= layout.widthDp + 0.5f && r.bottom <= layout.heightDp + 0.5f)
        }

        // Pairwise non-overlapping nodes
        for (i in layout.nodes.indices) {
            for (j in (i + 1) until layout.nodes.size) {
                val a = layout.nodes[i]
                val b = layout.nodes[j]
                assertFalse(
                    "Nodes ${a.node.id} (${a.rect}) and ${b.node.id} (${b.rect}) must not overlap",
                    a.rect.overlaps(b.rect),
                )
            }
        }

        for (e in layout.edges) {
            assertTrue("edge startAngle finite", e.startAngleRad.isFinite())
            assertTrue("edge endAngle finite", e.endAngleRad.isFinite())
            for (seg in e.segments) {
                assertTrue(seg.start.x.isFinite() && seg.start.y.isFinite())
                assertTrue(seg.control1.x.isFinite() && seg.control1.y.isFinite())
                assertTrue(seg.control2.x.isFinite() && seg.control2.y.isFinite())
                assertTrue(seg.end.x.isFinite() && seg.end.y.isFinite())
            }
            e.labelCenter?.let { lc ->
                assertTrue(lc.x.isFinite() && lc.y.isFinite())
            }
        }
    }

    private fun assertSequenceGeometryValid(layout: MermaidSequenceLayout) {
        assertTrue(layout.widthDp.isFinite() && layout.widthDp > 0f)
        assertTrue(layout.heightDp.isFinite() && layout.heightDp > 0f)
        for (i in layout.participants.indices) {
            val p = layout.participants[i]
            assertTrue(p.centerX.isFinite() && p.lifelineBottomY > p.lifelineTopY)
            assertTrue(p.headerRect.left >= 0f && p.headerRect.right <= layout.widthDp + 0.5f)
            if (i > 0) {
                val prev = layout.participants[i - 1]
                assertTrue(
                    "Participant columns must strictly increase left-to-right",
                    prev.headerRect.right < p.headerRect.left,
                )
            }
        }
        for (m in layout.messages) {
            assertTrue(m.fromX.isFinite() && m.toX.isFinite() && m.y.isFinite())
            assertTrue(m.labelCenter.x.isFinite() && m.labelCenter.y.isFinite())
        }
    }

    @Test
    fun flowchartOrientationsOrderNodesAccurately() {
        val td = MermaidDiagramLayoutEngine.layoutFlowchart(
            MermaidDiagramParser.parse("flowchart TD\nA[开始] --> B[处理] --> C[结束]") as MermaidDiagram.Flowchart,
        )
        assertFlowchartGeometryValid(td)
        val tdMap = td.nodes.associateBy { it.node.id }
        assertTrue(tdMap["A"]!!.rect.centerY < tdMap["B"]!!.rect.centerY)
        assertTrue(tdMap["B"]!!.rect.centerY < tdMap["C"]!!.rect.centerY)

        val bt = MermaidDiagramLayoutEngine.layoutFlowchart(
            MermaidDiagramParser.parse("flowchart BT\nA[开始] --> B[处理] --> C[结束]") as MermaidDiagram.Flowchart,
        )
        assertFlowchartGeometryValid(bt)
        val btMap = bt.nodes.associateBy { it.node.id }
        assertTrue(btMap["A"]!!.rect.centerY > btMap["B"]!!.rect.centerY)
        assertTrue(btMap["B"]!!.rect.centerY > btMap["C"]!!.rect.centerY)

        val lr = MermaidDiagramLayoutEngine.layoutFlowchart(
            MermaidDiagramParser.parse("flowchart LR\nA[开始] --> B[处理] --> C[结束]") as MermaidDiagram.Flowchart,
        )
        assertFlowchartGeometryValid(lr)
        val lrMap = lr.nodes.associateBy { it.node.id }
        assertTrue(lrMap["A"]!!.rect.centerX < lrMap["B"]!!.rect.centerX)
        assertTrue(lrMap["B"]!!.rect.centerX < lrMap["C"]!!.rect.centerX)

        val rl = MermaidDiagramLayoutEngine.layoutFlowchart(
            MermaidDiagramParser.parse("flowchart RL\nA[开始] --> B[处理] --> C[结束]") as MermaidDiagram.Flowchart,
        )
        assertFlowchartGeometryValid(rl)
        val rlMap = rl.nodes.associateBy { it.node.id }
        assertTrue(rlMap["A"]!!.rect.centerX > rlMap["B"]!!.rect.centerX)
        assertTrue(rlMap["B"]!!.rect.centerX > rlMap["C"]!!.rect.centerX)
    }

    @Test
    fun flowchartHandlesCyclesAndSelfLoopsWithoutHangingOrOverlapping() {
        val source = """
            flowchart TD
                Start([开始]) --> Check{条件检查}
                Check -->|重试| Process[执行任务]
                Process -->|继续轮询| Check
                Process -->|自检| Process
                Check -->|成功| Done((完成))
                Done -->|重新触发| Start
        """.trimIndent()

        val diagram = MermaidDiagramParser.parse(source) as MermaidDiagram.Flowchart
        val layout = MermaidDiagramLayoutEngine.layoutFlowchart(diagram)
        assertFlowchartGeometryValid(layout)
        assertEquals(4, layout.nodes.size)
        assertTrue(layout.edges.any { it.isSelfLoop })
        assertTrue(layout.edges.any { it.isBackEdge })
    }

    @Test
    fun subgraphBoundsStrictlyEncloseMembersAndNestedSubgraphs() {
        val source = """
            flowchart TD
                entry[入口节点] --> api
                subgraph outer [外层服务]
                    api[网关] --> worker[工作节点]
                    subgraph inner [数据层]
                        db[(主库)]
                        cache[(缓存)]
                    end
                    worker --> db
                    worker --> cache
                end
                side[独立旁路节点] --> worker
        """.trimIndent()

        val diagram = MermaidDiagramParser.parse(source) as MermaidDiagram.Flowchart
        val layout = MermaidDiagramLayoutEngine.layoutFlowchart(diagram)
        assertFlowchartGeometryValid(layout)

        val nodeById = layout.nodes.associateBy { it.node.id }
        val sgById = layout.subgraphs.associateBy { it.subgraph.id }
        val outer = sgById["outer"]!!
        val inner = sgById["inner"]!!

        assertTrue("inner subgraph encloses db", inner.rect.contains(nodeById["db"]!!.rect))
        assertTrue("inner subgraph encloses cache", inner.rect.contains(nodeById["cache"]!!.rect))
        assertTrue("outer subgraph encloses inner", outer.rect.contains(inner.rect))
        assertTrue("outer subgraph encloses api", outer.rect.contains(nodeById["api"]!!.rect))
        assertTrue("outer subgraph encloses worker", outer.rect.contains(nodeById["worker"]!!.rect))
        assertFalse("side node must not overlap outer subgraph", outer.rect.overlaps(nodeById["side"]!!.rect))
    }

    @Test
    fun cjkAndLongLabelsEstimateGenerousWidthAndWrapCleanly() {
        val asciiW = MermaidDiagramLayoutEngine.estimateLineWidthDp("abcd", 13f)
        val cjkW = MermaidDiagramLayoutEngine.estimateLineWidthDp("中文测试", 13f)
        assertTrue("CJK characters should measure noticeably wider than ASCII", cjkW > asciiW * 1.4f)

        val longLabel = "这是一个非常长的中文流程图节点描述文字用于验证自动换行不会撑爆气泡宽度"
        val wrapped = MermaidDiagramLayoutEngine.wrapLabelText(longLabel, 13f, maxLineWidthDp = 160f)
        assertTrue("Long label should wrap across multiple lines", wrapped.contains('\n'))

        val diagram = MermaidDiagramParser.parse(
            """
            flowchart TD
                A{$longLabel} --> B((圆形节点测试))
            """.trimIndent(),
        ) as MermaidDiagram.Flowchart
        val layout = MermaidDiagramLayoutEngine.layoutFlowchart(diagram)
        assertFlowchartGeometryValid(layout)
        val diamond = layout.nodes[0]
        assertTrue("Diamond node height grows for multi-line wrapped label", diamond.rect.height > 70f)
    }

    @Test
    fun stateDiagramLayoutProducesValidNonOverlappingGeometry() {
        val source = """
            stateDiagram-v2
                [*] --> Idle
                Idle --> Connecting : 发起连接
                state Connecting {
                    [*] --> Handshake
                    Handshake --> Auth : 验证令牌
                }
                Connecting --> Connected : 成功
                Connected --> [*] : 断开
        """.trimIndent()

        val diagram = MermaidDiagramParser.parse(source) as MermaidDiagram.Flowchart
        val layout = MermaidDiagramLayoutEngine.layoutFlowchart(diagram)
        assertFlowchartGeometryValid(layout)
        assertTrue(layout.isStateDiagram)
        assertEquals(1, layout.subgraphs.size)
        val sg = layout.subgraphs[0]
        val handshake = layout.nodes.first { it.node.id == "Handshake" }
        val auth = layout.nodes.first { it.node.id == "Auth" }
        assertTrue(sg.rect.contains(handshake.rect))
        assertTrue(sg.rect.contains(auth.rect))
    }

    @Test
    fun sequenceDiagramTimelineProgressesMonotonicallyAndExpandsColumns() {
        val source = """
            sequenceDiagram
                autonumber
                actor U as 用户
                participant C as 客户端
                participant S as 服务端
                U->>+C: 发送一条比较长的中文消息请求以测试列宽自适应扩展
                C->>+S: POST /api/v2/messages/send
                S->>S: 写入消息索引并推送事件
                alt 推送成功
                    S-->>-C: 200 OK
                    Note over C,S: 消息状态已同步
                else 网络超时
                    S--xC: 504 Timeout
                    Note right of C: 展示重试按钮
                end
                C-->>-U: 更新气泡状态
        """.trimIndent()

        val diagram = MermaidDiagramParser.parse(source) as MermaidDiagram.Sequence
        val layout = MermaidDiagramLayoutEngine.layoutSequence(diagram)
        assertSequenceGeometryValid(layout)

        assertEquals(3, layout.participants.size)
        assertEquals(6, layout.messages.size)
        assertEquals(2, layout.notes.size)
        assertEquals(1, layout.blocks.size)
        assertTrue("Activation bars created", layout.activations.size >= 2)

        // Strict monotonic vertical progression of messages
        for (i in 1 until layout.messages.size) {
            assertTrue(
                "Message $i y=${layout.messages[i].y} must be below previous y=${layout.messages[i - 1].y}",
                layout.messages[i].y > layout.messages[i - 1].y,
            )
        }

        // Self-message extends cleanly right and downward
        val selfMsg = layout.messages.first { it.isSelfMessage }
        assertTrue(selfMsg.loopExtendX > selfMsg.fromX)
        assertTrue(selfMsg.loopBottomY > selfMsg.y)

        // Alt block encloses its else divider
        val altBlock = layout.blocks[0]
        assertEquals(1, altBlock.dividers.size)
        val dividerY = altBlock.dividers[0].y
        assertTrue(dividerY > altBlock.rect.top && dividerY < altBlock.rect.bottom)
    }

    @Test
    fun pieChartLayoutSumsToFullCircleAndValidBounds() {
        val diagram = MermaidDiagramParser.parse(
            """
            pie showData title 占比统计
                "Android" : 45
                "Desktop" : 35
                "其他" : 20
            """.trimIndent(),
        ) as MermaidDiagram.Pie

        val layout = MermaidDiagramLayoutEngine.layoutPie(diagram)
        assertTrue(layout.widthDp.isFinite() && layout.widthDp > 0f)
        assertTrue(layout.heightDp.isFinite() && layout.heightDp > 0f)
        assertEquals(3, layout.slices.size)

        val totalSweep = layout.slices.sumOf { it.sweepAngleDeg.toDouble() }
        val totalPct = layout.slices.sumOf { it.percentage.toDouble() }
        assertTrue("Total sweep should be 360°: $totalSweep", abs(totalSweep - 360.0) < 0.1)
        assertTrue("Total percentage should be 100%: $totalPct", abs(totalPct - 100.0) < 0.1)

        // Legend rows progress monotonically downward
        for (i in 1 until layout.slices.size) {
            assertTrue(layout.slices[i].legendDotCenter.y > layout.slices[i - 1].legendDotCenter.y)
        }
    }

    @Test
    fun cssColorParserHandlesHexRgbRgbaAndNamedColors() {
        assertEquals(Color(0xFF3B82F6), parseMermaidCssColor("#3b82f6"))
        assertEquals(Color(0xFFFF99FF), parseMermaidCssColor("#f9f"))
        assertEquals(Color(191, 223, 255), parseMermaidCssColor("rgb(191, 223, 255)"))
        val rgba = parseMermaidCssColor("rgba(10, 20, 30, 0.5)")
        assertNotNull(rgba)
        assertEquals(0.5f, rgba!!.alpha, 0.02f)
        assertNotNull(parseMermaidCssColor("lightblue"))
        assertNull(parseMermaidCssColor("not-a-color"))
        assertNull(parseMermaidCssColor(null))
    }
}
