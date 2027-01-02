// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.protocol.MermaidDiagram
import im.yunluo7.hikaria.protocol.MermaidDiagramParser
import im.yunluo7.hikaria.protocol.MermaidEdgeArrowHead
import im.yunluo7.hikaria.protocol.MermaidEdgeLineStyle
import im.yunluo7.hikaria.protocol.MermaidFlowDirection
import im.yunluo7.hikaria.protocol.MermaidFlowShape
import im.yunluo7.hikaria.protocol.MermaidParticipantKind
import im.yunluo7.hikaria.protocol.MermaidSeqArrowKind
import im.yunluo7.hikaria.protocol.MermaidSeqBlockKind
import im.yunluo7.hikaria.protocol.MermaidSeqNotePosition
import im.yunluo7.hikaria.protocol.MermaidSequenceEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MermaidDiagramParserTest {

    @Test
    fun parsesFlowchartDirectionsFrontmatterCommentsAndDirectives() {
        val source = """
            ---
            title: 登录流程
            ---
            %%{init: {'theme': 'neutral'}}%%
            %% 顶部注释
            flowchart LR
                A[用户输入] --> B[校验凭证] %% 行尾注释
                B --> C["保留 %% 百分号"]
        """.trimIndent()

        val diagram = MermaidDiagramParser.parse(source) as MermaidDiagram.Flowchart
        assertEquals(MermaidFlowDirection.LR, diagram.direction)
        assertEquals("登录流程", diagram.title)
        assertFalse(diagram.isStateDiagram)
        assertEquals(3, diagram.nodes.size)
        assertEquals("用户输入", diagram.nodes[0].label)
        assertEquals("保留 %% 百分号", diagram.nodes[2].label)
        assertEquals(2, diagram.edges.size)

        // Default direction + TB alias + BT/RL + inline semicolons
        val defaultDir = MermaidDiagramParser.parse("graph\nA-->B") as MermaidDiagram.Flowchart
        assertEquals(MermaidFlowDirection.TD, defaultDir.direction)

        val tbDir = MermaidDiagramParser.parse("graph TB; A-->B; B-->C") as MermaidDiagram.Flowchart
        assertEquals(MermaidFlowDirection.TD, tbDir.direction)
        assertEquals(3, tbDir.nodes.size)
        assertEquals(2, tbDir.edges.size)

        val btDir = MermaidDiagramParser.parse("flowchart BT\nA --> B") as MermaidDiagram.Flowchart
        assertEquals(MermaidFlowDirection.BT, btDir.direction)

        val rlDir = MermaidDiagramParser.parse("flowchart RL\nA --> B") as MermaidDiagram.Flowchart
        assertEquals(MermaidFlowDirection.RL, rlDir.direction)
    }

    @Test
    fun parsesAllFlowchartNodeShapesQuotedLabelsAndMultilineBreaks() {
        val source = """
            flowchart TD
                n1[Rectangle]
                n2(Rounded)
                n3([Stadium])
                n4[[Subroutine]]
                n5[(Database)]
                n6((Circle))
                n7(((Double Circle)))
                n8{Decision?}
                n9{{Hexagon}}
                n10[/Parallelogram/]
                n11[\Parallelogram Alt\]
                n12[/Trapezoid\]
                n13[\Trapezoid Alt/]
                n14>Asymmetric Flag]
                n15["Quoted (a) [b] {c}<br/>第二行<br>第三行"]
                n16[/api/v1/users]
        """.trimIndent()

        val diagram = MermaidDiagramParser.parse(source) as MermaidDiagram.Flowchart
        val byId = diagram.nodes.associateBy { it.id }
        assertEquals(16, byId.size)

        assertEquals(MermaidFlowShape.RECTANGLE, byId["n1"]!!.shape)
        assertEquals(MermaidFlowShape.ROUNDED, byId["n2"]!!.shape)
        assertEquals(MermaidFlowShape.STADIUM, byId["n3"]!!.shape)
        assertEquals(MermaidFlowShape.SUBROUTINE, byId["n4"]!!.shape)
        assertEquals(MermaidFlowShape.CYLINDER, byId["n5"]!!.shape)
        assertEquals(MermaidFlowShape.CIRCLE, byId["n6"]!!.shape)
        assertEquals(MermaidFlowShape.DOUBLE_CIRCLE, byId["n7"]!!.shape)
        assertEquals(MermaidFlowShape.DIAMOND, byId["n8"]!!.shape)
        assertEquals(MermaidFlowShape.HEXAGON, byId["n9"]!!.shape)
        assertEquals(MermaidFlowShape.PARALLELOGRAM, byId["n10"]!!.shape)
        assertEquals(MermaidFlowShape.PARALLELOGRAM_ALT, byId["n11"]!!.shape)
        assertEquals(MermaidFlowShape.TRAPEZOID, byId["n12"]!!.shape)
        assertEquals(MermaidFlowShape.TRAPEZOID_ALT, byId["n13"]!!.shape)
        assertEquals(MermaidFlowShape.ASYMMETRIC, byId["n14"]!!.shape)

        assertEquals("Quoted (a) [b] {c}\n第二行\n第三行", byId["n15"]!!.label)
        assertEquals(MermaidFlowShape.RECTANGLE, byId["n16"]!!.shape)
        assertEquals("/api/v1/users", byId["n16"]!!.label)
    }

    @Test
    fun parsesAllEdgeTypesLabelsChainsAndMultiNodeLinks() {
        val source = """
            flowchart TD
                A[开始] -->|通过| B{判断}
                B -- 失败 --> C[重试]
                B -. 异步 .-> D[队列]
                C == 强依赖 ==> E[核心服务]
                A --- F[无箭头实线]
                A -.- G[无箭头虚线]
                A === H[无箭头粗线]
                F <--> G
                G o--o H
                H x--x E
                E --o F
                E --x G
                A ----> D
                X & Y --> Z & W
                P --> Q --> R
                C1-->C2-.->C3==>C4
        """.trimIndent()

        val diagram = MermaidDiagramParser.parse(source) as MermaidDiagram.Flowchart
        val edges = diagram.edges

        // A -->|通过| B
        assertEquals("通过", edges[0].label)
        assertEquals(MermaidEdgeLineStyle.SOLID, edges[0].lineStyle)
        assertEquals(MermaidEdgeArrowHead.ARROW, edges[0].endHead)

        // B -- 失败 --> C
        assertEquals("失败", edges[1].label)
        assertEquals(MermaidEdgeLineStyle.SOLID, edges[1].lineStyle)
        assertEquals(MermaidEdgeArrowHead.ARROW, edges[1].endHead)

        // B -. 异步 .-> D
        assertEquals("异步", edges[2].label)
        assertEquals(MermaidEdgeLineStyle.DOTTED, edges[2].lineStyle)
        assertEquals(MermaidEdgeArrowHead.ARROW, edges[2].endHead)

        // C == 强依赖 ==> E
        assertEquals("强依赖", edges[3].label)
        assertEquals(MermaidEdgeLineStyle.THICK, edges[3].lineStyle)
        assertEquals(MermaidEdgeArrowHead.ARROW, edges[3].endHead)

        // Lines without arrowheads
        assertEquals(MermaidEdgeArrowHead.NONE, edges[4].endHead)
        assertEquals(MermaidEdgeLineStyle.DOTTED, edges[5].lineStyle)
        assertEquals(MermaidEdgeArrowHead.NONE, edges[5].endHead)
        assertEquals(MermaidEdgeLineStyle.THICK, edges[6].lineStyle)
        assertEquals(MermaidEdgeArrowHead.NONE, edges[6].endHead)

        // Bidirectional & circle/cross heads
        assertEquals(MermaidEdgeArrowHead.ARROW, edges[7].startHead)
        assertEquals(MermaidEdgeArrowHead.ARROW, edges[7].endHead)
        assertEquals(MermaidEdgeArrowHead.CIRCLE, edges[8].startHead)
        assertEquals(MermaidEdgeArrowHead.CIRCLE, edges[8].endHead)
        assertEquals(MermaidEdgeArrowHead.CROSS, edges[9].startHead)
        assertEquals(MermaidEdgeArrowHead.CROSS, edges[9].endHead)
        assertEquals(MermaidEdgeArrowHead.CIRCLE, edges[10].endHead)
        assertEquals(MermaidEdgeArrowHead.CROSS, edges[11].endHead)

        // Long arrow A ----> D
        assertEquals("A", edges[12].fromId)
        assertEquals("D", edges[12].toId)

        // X & Y --> Z & W expands to 4 edges
        val multiEdges = edges.filter { it.fromId in setOf("X", "Y") && it.toId in setOf("Z", "W") }
        assertEquals(4, multiEdges.size)

        // Chained P --> Q --> R
        assertTrue(edges.any { it.fromId == "P" && it.toId == "Q" })
        assertTrue(edges.any { it.fromId == "Q" && it.toId == "R" })

        // Compact no-space chain C1-->C2-.->C3==>C4
        assertTrue(edges.any { it.fromId == "C1" && it.toId == "C2" && it.lineStyle == MermaidEdgeLineStyle.SOLID })
        assertTrue(edges.any { it.fromId == "C2" && it.toId == "C3" && it.lineStyle == MermaidEdgeLineStyle.DOTTED })
        assertTrue(edges.any { it.fromId == "C3" && it.toId == "C4" && it.lineStyle == MermaidEdgeLineStyle.THICK })
    }

    @Test
    fun parsesNestedSubgraphsDirectionAndNodeStyles() {
        val source = """
            flowchart TD
                client[客户端] --> backend
                subgraph backend [服务端集群]
                    direction LR
                    api[API 网关]:::highlight --> svc[业务服务]
                    subgraph storage [存储层]
                        db[(PostgreSQL)]
                        cache[(Redis)]
                    end
                    svc --> db
                    svc --> cache
                end
                classDef highlight fill:#3b82f6,stroke:#1d4ed8,color:#ffffff,stroke-width:2px
                classDef dbStyle fill:#ecfdf5,stroke:#10b981
                class db,cache dbStyle
                style svc fill:#fef3c7,stroke:#d97706,color:#92400e
        """.trimIndent()

        val diagram = MermaidDiagramParser.parse(source) as MermaidDiagram.Flowchart
        assertEquals(2, diagram.subgraphs.size)

        val backendSg = diagram.subgraphs.first { it.id == "backend" }
        val storageSg = diagram.subgraphs.first { it.id == "storage" }
        assertEquals("服务端集群", backendSg.title)
        assertEquals(MermaidFlowDirection.LR, backendSg.direction)
        assertEquals("backend", storageSg.parentId)
        assertTrue("storage" in backendSg.childSubgraphIds)
        assertTrue("db" in storageSg.nodeIds)
        assertTrue("cache" in storageSg.nodeIds)

        // Subgraph ID referenced as edge target should NOT create a phantom node
        val byId = diagram.nodes.associateBy { it.id }
        assertNull(byId["backend"])
        assertEquals(5, byId.size)

        // Styles merged properly
        assertEquals("#3b82f6", byId["api"]!!.style?.fill)
        assertEquals("#ffffff", byId["api"]!!.style?.textColor)
        assertEquals(2f, byId["api"]!!.style?.strokeWidthDp)
        assertEquals("#ecfdf5", byId["db"]!!.style?.fill)
        assertEquals("#ecfdf5", byId["cache"]!!.style?.fill)
        assertEquals("#fef3c7", byId["svc"]!!.style?.fill)
        assertEquals("#92400e", byId["svc"]!!.style?.textColor)
    }

    @Test
    fun preservesExplicitDefinitionWhenBareNodeAppearsLaterOrEarlier() {
        val source = """
            flowchart TD
                A --> B
                A[明确标题] --> C((终点))
                C --> A
        """.trimIndent()

        val diagram = MermaidDiagramParser.parse(source) as MermaidDiagram.Flowchart
        val byId = diagram.nodes.associateBy { it.id }
        assertEquals("明确标题", byId["A"]!!.label)
        assertEquals(MermaidFlowShape.RECTANGLE, byId["A"]!!.shape)
        assertEquals("终点", byId["C"]!!.label)
        assertEquals(MermaidFlowShape.CIRCLE, byId["C"]!!.shape)
    }

    @Test
    fun parsesComprehensiveSequenceDiagramFeatures() {
        val source = """
            sequenceDiagram
                autonumber
                actor U as 用户
                participant App as 客户端
                participant API as 后端服务
                U->>+App: 点击登录
                App->>+API: POST /login
                API->>API: 校验签名与频率
                Note right of API: 支持<br/>多行注释
                alt 凭证有效
                    API-->>-App: 200 OK (Token)
                    Note over U,App: 保存登录态
                else 凭证错误
                    API--xApp: 401 Unauthorized
                end
                opt 开启同步
                    par 拉取好友
                        App-)API: GET /friends
                    and 拉取群组
                        App--)API: GET /groups
                    end
                end
                loop 心跳保活
                    App<<-->>API: Ping / Pong
                end
                rect rgb(191, 223, 255)
                    activate App
                    App->API: 审计上报
                    deactivate App
                end
                App-->>-U: 展示主界面
        """.trimIndent()

        val diagram = MermaidDiagramParser.parse(source) as MermaidDiagram.Sequence
        assertTrue(diagram.autoNumber)
        assertEquals(3, diagram.participants.size)
        assertEquals(MermaidParticipantKind.ACTOR, diagram.participants[0].kind)
        assertEquals("用户", diagram.participants[0].alias)
        assertEquals("客户端", diagram.participants[1].alias)
        assertEquals("后端服务", diagram.participants[2].alias)

        val messages = diagram.events.filterIsInstance<MermaidSequenceEvent.Message>()
        assertEquals(10, messages.size)
        assertEquals(1, messages[0].sequenceNumber)
        assertTrue(messages[0].activateTarget)
        assertEquals(MermaidSeqArrowKind.SOLID_ARROW, messages[0].arrow)

        // Self message
        assertEquals("API", messages[2].fromId)
        assertEquals("API", messages[2].toId)
        assertEquals("校验签名与频率", messages[2].text)

        // Dotted arrow with deactivation
        assertEquals(MermaidSeqArrowKind.DOTTED_ARROW, messages[3].arrow)
        assertTrue(messages[3].deactivateSource)

        // Cross, async, bidir, solid line arrows
        assertEquals(MermaidSeqArrowKind.DOTTED_CROSS, messages[4].arrow)
        assertEquals(MermaidSeqArrowKind.SOLID_ASYNC, messages[5].arrow)
        assertEquals(MermaidSeqArrowKind.DOTTED_ASYNC, messages[6].arrow)
        assertEquals(MermaidSeqArrowKind.BIDIR_DOTTED, messages[7].arrow)
        assertEquals(MermaidSeqArrowKind.SOLID_LINE, messages[8].arrow)

        // Notes
        val notes = diagram.events.filterIsInstance<MermaidSequenceEvent.Note>()
        assertEquals(2, notes.size)
        assertEquals(MermaidSeqNotePosition.RIGHT_OF, notes[0].position)
        assertEquals("支持\n多行注释", notes[0].text)
        assertEquals(MermaidSeqNotePosition.OVER, notes[1].position)
        assertEquals(listOf("U", "App"), notes[1].participantIds)

        // Control blocks + dividers + explicit activations
        val blockStarts = diagram.events.filterIsInstance<MermaidSequenceEvent.BlockStart>()
        assertEquals(
            listOf(
                MermaidSeqBlockKind.ALT,
                MermaidSeqBlockKind.OPT,
                MermaidSeqBlockKind.PAR,
                MermaidSeqBlockKind.LOOP,
                MermaidSeqBlockKind.RECT,
            ),
            blockStarts.map { it.kind },
        )
        assertEquals("rgb(191, 223, 255)", blockStarts.last().rectColor)

        val dividers = diagram.events.filterIsInstance<MermaidSequenceEvent.BlockDivider>()
        assertEquals(2, dividers.size)
        assertEquals("else", dividers[0].keyword)
        assertEquals("and", dividers[1].keyword)

        val activations = diagram.events.filterIsInstance<MermaidSequenceEvent.Activation>()
        assertEquals(2, activations.size)
        assertTrue(activations[0].activate)
        assertFalse(activations[1].activate)
    }

    @Test
    fun parsesSequenceImplicitParticipantsAndAutoClosesUnclosedBlocks() {
        val source = """
            sequenceDiagram
                Alice->>Bob: 你好: a->b
                foo-xbar->>baz: hyphenated id
                API-xClient: compact solid cross
                API--xClient: compact dotted cross
                loop 重试
                    Bob-->>Alice: 收到
        """.trimIndent()

        val diagram = MermaidDiagramParser.parse(source) as MermaidDiagram.Sequence
        assertEquals(listOf("Alice", "Bob", "foo-xbar", "baz", "API", "Client"), diagram.participants.map { it.id })
        val msgs = diagram.events.filterIsInstance<MermaidSequenceEvent.Message>()
        assertEquals(5, msgs.size)
        assertEquals("你好: a->b", msgs[0].text)
        assertEquals("foo-xbar", msgs[1].fromId)
        assertEquals("baz", msgs[1].toId)
        assertEquals(MermaidSeqArrowKind.SOLID_ARROW, msgs[1].arrow)
        assertEquals(MermaidSeqArrowKind.SOLID_CROSS, msgs[2].arrow)
        assertEquals(MermaidSeqArrowKind.DOTTED_CROSS, msgs[3].arrow)
        assertTrue(diagram.events.last() is MermaidSequenceEvent.BlockEnd)
    }

    @Test
    fun parsesStateDiagramWithCompositeStatesAndPseudoNodes() {
        val source = """
            stateDiagram-v2
                direction LR
                [*] --> Idle
                state "运行中" as Running {
                    [*] --> Fetching
                    Fetching --> Rendering : 数据就绪
                }
                Idle --> Running : 启动
                Running --> [*] : 结束
                Idle : 等待用户输入
        """.trimIndent()

        val diagram = MermaidDiagramParser.parse(source) as MermaidDiagram.Flowchart
        assertTrue(diagram.isStateDiagram)
        assertEquals(MermaidFlowDirection.LR, diagram.direction)
        assertEquals(1, diagram.subgraphs.size)
        assertEquals("运行中", diagram.subgraphs[0].title)
        assertTrue(diagram.nodes.any { it.shape == MermaidFlowShape.START_STATE })
        assertTrue(diagram.nodes.any { it.shape == MermaidFlowShape.END_STATE })
        val idle = diagram.nodes.first { it.id == "Idle" }
        assertTrue(idle.label.contains("等待用户输入"))
        assertTrue(diagram.edges.any { it.label == "数据就绪" })
    }

    @Test
    fun parsesPieChartWithShowDataAndTitle() {
        val source = """
            pie showData title 消息类型分布
                "文本消息" : 62.5
                "图片" : 25
                "语音" : 12.5
        """.trimIndent()

        val diagram = MermaidDiagramParser.parse(source) as MermaidDiagram.Pie
        assertTrue(diagram.showData)
        assertEquals("消息类型分布", diagram.title)
        assertEquals(3, diagram.slices.size)
        assertEquals("文本消息", diagram.slices[0].label)
        assertEquals(62.5, diagram.slices[0].value, 0.001)
    }

    @Test
    fun handlesUnsupportedAndMalformedInputsGracefullyWithoutCrashing() {
        val gantt = MermaidDiagramParser.parse("gantt\n  title 计划\n  section A\n  Task1 :a1, 2026-01-01, 3d")
        assertTrue(gantt is MermaidDiagram.Unsupported)
        assertEquals("gantt", (gantt as MermaidDiagram.Unsupported).diagramType)

        val er = MermaidDiagramParser.parse("erDiagram\n  USER ||--o{ ORDER : places")
        assertTrue(er is MermaidDiagram.Unsupported)

        val blank = MermaidDiagramParser.parse("   \n  %% only comment \n ")
        assertTrue(blank is MermaidDiagram.ParseError)

        val emptyFlow = MermaidDiagramParser.parse("flowchart TD\n  %% nothing here")
        assertTrue(emptyFlow is MermaidDiagram.ParseError)
        assertNotNull((emptyFlow as MermaidDiagram.ParseError).message)
    }
}
