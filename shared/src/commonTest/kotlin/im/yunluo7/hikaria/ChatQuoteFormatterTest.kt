// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.ReplyPreview
import im.yunluo7.hikaria.protocol.ChatQuoteFormatter
import im.yunluo7.hikaria.protocol.QuoteSliceSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChatQuoteFormatterTest {

    private fun msg(
        id: String,
        senderId: Long,
        username: String,
        content: String,
        isSelf: Boolean = false,
        system: Boolean = false,
        deleted: Boolean = false,
        recallInfo: String? = null,
        files: List<MessageFile> = emptyList(),
        replyTo: ReplyPreview? = null,
        code: String? = null,
    ) = Message(
        id = id,
        roomId = -1001L,
        senderId = senderId,
        username = username,
        content = content,
        timestamp = "12:00",
        time = 1_700_000_000_000L,
        isSelf = isSelf,
        system = system,
        deleted = deleted,
        recallInfo = recallInfo,
        files = files,
        replyTo = replyTo,
        code = code,
    )

    @Test
    fun canQuoteFiltersSystemAndDeletedWithoutPreservedContent() {
        val normal = msg("1", 101L, "Alice", "hello")
        val sys = msg("2", 0L, "", "Alice 加入了群聊", system = true)
        val recalledEmpty = msg("3", 101L, "Alice", "", deleted = true)
        val recalledPreserved = msg(
            id = "4",
            senderId = 101L,
            username = "Alice",
            content = "撤回前的内容",
            deleted = true,
            recallInfo = "Alice 撤回了一条消息",
        )

        assertTrue(ChatQuoteFormatter.canQuoteMessage(normal, antiRecallEnabled = false))
        assertFalse(ChatQuoteFormatter.canQuoteMessage(sys, antiRecallEnabled = true))
        assertFalse(ChatQuoteFormatter.canQuoteMessage(recalledEmpty, antiRecallEnabled = false))
        assertFalse(ChatQuoteFormatter.canQuoteMessage(recalledEmpty, antiRecallEnabled = true))
        assertFalse(ChatQuoteFormatter.canQuoteMessage(recalledPreserved, antiRecallEnabled = false))
        assertTrue(ChatQuoteFormatter.canQuoteMessage(recalledPreserved, antiRecallEnabled = true))
        assertTrue(ChatQuoteFormatter.canQuoteMessage(recalledPreserved.copy(reveal = true), antiRecallEnabled = false))
    }

    @Test
    fun prepareGroupsConsecutiveSameSenderAndSeparatesInterleavedSenders() {
        val m1 = msg("1", 101L, "Alice", "intel no")
        val m2 = msg("2", 101L, "Alice", "amd yes")
        val m3 = msg("3", 202L, "Bob", "agreed")
        val m4 = msg("4", 101L, "Alice", "still no")
        // Duplicate ID should be ignored
        val m2Dup = m2.copy(content = "dup")

        val model = ChatQuoteFormatter.prepare(
            messages = listOf(m1, m2, m2Dup, m3, m4),
            allMessagesById = mapOf(m1.id to m1, m2.id to m2, m3.id to m3, m4.id to m4),
        )

        assertEquals(4, model.messageCount)
        assertEquals(3, model.groups.size)
        assertEquals(listOf("intel no", "amd yes"), model.groups[0].items.map { it.displayText })
        assertEquals(listOf("agreed"), model.groups[1].items.map { it.displayText })
        assertEquals(listOf("still no"), model.groups[2].items.map { it.displayText })
        assertEquals(101L, model.groups[0].senderId)
        assertEquals(202L, model.groups[1].senderId)
        assertEquals(101L, model.groups[2].senderId)
    }

    @Test
    fun preparePrefersGroupCardAndSelfNickOverGenericLabels() {
        val members = mapOf(
            999L to GroupMember(userId = 999L, nickname = "RealSelf", card = "SelfCard"),
            101L to GroupMember(userId = 101L, nickname = "AliceNick", card = "AliceCard"),
        )
        val selfGeneric = msg("1", 0L, "我", "hi", isSelf = true)
        val selfNoMember = msg("2", 0L, "You", "yo", isSelf = true)
        val other = msg("3", 101L, "AliceNick", "hey")

        val modelWithMembers = ChatQuoteFormatter.prepare(
            messages = listOf(selfGeneric, other),
            allMessagesById = emptyMap(),
            groupMembersById = members,
            selfUin = 999L,
            selfNick = "FallbackSelf",
        )
        assertEquals("SelfCard", modelWithMembers.groups[0].displayName)
        assertEquals(999L, modelWithMembers.groups[0].senderId)
        assertEquals("AliceCard", modelWithMembers.groups[1].displayName)

        val modelFallbackNick = ChatQuoteFormatter.prepare(
            messages = listOf(selfNoMember),
            allMessagesById = emptyMap(),
            selfUin = 888L,
            selfNick = "FallbackSelf",
        )
        assertEquals("FallbackSelf", modelFallbackNick.groups[0].displayName)
    }

    @Test
    fun prepareEnrichesRepliesCapsImagesAndBuildsFallbackLabels() {
        val orig = msg("orig", 101L, "Alice", "原消息文本")
        val replyMsg = msg(
            id = "r1",
            senderId = 202L,
            username = "Bob",
            content = "我干的",
            replyTo = ReplyPreview(messageId = "orig", username = "", content = ""),
        )
        val manyImages = msg(
            id = "img1",
            senderId = 202L,
            username = "Bob",
            content = "",
            files = (1..6).map { MessageFile(type = "image/png", url = "https://example.com/$it.png") },
        )
        val audioOnly = msg(
            id = "aud1",
            senderId = 202L,
            username = "Bob",
            content = "",
            files = listOf(MessageFile(type = "audio/amr", url = "https://example.com/a.amr", durationSec = 5)),
        )
        val videoOnly = msg(
            id = "vid1",
            senderId = 202L,
            username = "Bob",
            content = "",
            files = listOf(MessageFile(type = "video/mp4", url = "https://example.com/v.mp4")),
        )
        val fileOnly = msg(
            id = "file1",
            senderId = 202L,
            username = "Bob",
            content = "",
            files = listOf(MessageFile(type = "application/pdf", name = "report.pdf")),
        )

        val model = ChatQuoteFormatter.prepare(
            messages = listOf(replyMsg, manyImages, audioOnly, videoOnly, fileOnly),
            allMessagesById = mapOf(orig.id to orig),
            groupMembersById = mapOf(101L to GroupMember(userId = 101L, nickname = "Alice", card = "七云洛")),
        )

        assertEquals(1, model.groups.size)
        val items = model.groups[0].items
        assertEquals(5, items.size)

        val reply = items[0].replyBlock
        assertNotNull(reply)
        assertEquals("七云洛", reply.username)
        assertEquals(101L, reply.senderId)
        assertEquals("原消息文本", reply.previewText)

        assertEquals(ChatQuoteFormatter.MAX_IMAGES_PER_BUBBLE, items[1].imageFiles.size)
        assertEquals("[语音 5\"]", items[2].displayText)
        assertTrue(items[2].isFallbackLabel)
        assertEquals("[视频]", items[3].displayText)
        assertEquals("[文件] report.pdf", items[4].displayText)
    }

    @Test
    fun computeTransparentStitchPlanLeftAlignsAndEnforcesWidthBounds() {
        assertNull(
            ChatQuoteFormatter.computeTransparentStitchPlan(
                slices = emptyList(),
                outerPaddingPx = 8,
                groupGapPx = 12,
            ),
        )

        val plan = ChatQuoteFormatter.computeTransparentStitchPlan(
            slices = listOf(QuoteSliceSize(300, 120), QuoteSliceSize(180, 90)),
            outerPaddingPx = 10,
            groupGapPx = 12,
        )
        assertNotNull(plan)
        assertTrue(plan.outputWidth in 512..1024)
        assertEquals(2, plan.sliceRects.size)
        assertEquals(plan.outerPaddingPx, plan.sliceRects[0].left)
        assertEquals(plan.outerPaddingPx, plan.sliceRects[1].left)
        assertTrue(plan.sliceRects[1].top >= plan.sliceRects[0].top + plan.sliceRects[0].height)

        val widePlan = ChatQuoteFormatter.computeTransparentStitchPlan(
            slices = listOf(QuoteSliceSize(1600, 400)),
            outerPaddingPx = 16,
            groupGapPx = 16,
        )
        assertNotNull(widePlan)
        assertTrue(widePlan.outputWidth <= 1024)
    }

    @Test
    fun buildQuoteFileNameSanitizesInvalidCharacters() {
        val model = ChatQuoteFormatter.prepare(
            messages = listOf(msg("1", 101L, "A/B:C*D?\"<>|", "hi")),
            allMessagesById = emptyMap(),
        )
        val fileName = ChatQuoteFormatter.buildQuoteFileName(model.groups, 123456L)
        assertEquals("hikaria_quote_A_B_C_D_123456.png", fileName)
        assertEquals("hikaria_quote_123456.png", ChatQuoteFormatter.buildQuoteFileName(emptyList(), 123456L))
    }

    @Test
    fun prepareResolvesHikariaMarkdownWideBlocksRawToggleAndMarkdownReplies() {
        val hikariaMd = msg(
            id = "m-md-1",
            senderId = 101L,
            username = "Alice",
            content = "标题\n正文",
        ).copy(hikariaMarkdown = "# 标题\n\n| A | B |\n| --- | --- |\n| 1 | 2 |")

        val inlineMd = msg(
            id = "m-md-2",
            senderId = 101L,
            username = "Alice",
            content = "这是 **重点** 与 `code`",
            replyTo = ReplyPreview(messageId = "m-md-1", username = "Alice", content = "**粗体回复**"),
        )

        val plainMsg = msg(
            id = "m-plain",
            senderId = 202L,
            username = "Bob",
            content = "普通消息",
        )

        val model = ChatQuoteFormatter.prepare(
            messages = listOf(hikariaMd, inlineMd, plainMsg),
            allMessagesById = mapOf(hikariaMd.id to hikariaMd, inlineMd.id to inlineMd),
        )

        val aliceItems = model.groups[0].items
        assertTrue(aliceItems[0].renderAsMarkdown)
        assertTrue(aliceItems[0].preferWideBubble)
        assertTrue(aliceItems[0].displayText.startsWith("# 标题"))

        assertTrue(aliceItems[1].renderAsMarkdown)
        assertFalse(aliceItems[1].preferWideBubble)
        assertEquals("粗体回复", aliceItems[1].replyBlock?.previewText)

        val bobItem = model.groups[1].items.single()
        assertFalse(bobItem.renderAsMarkdown)
        assertFalse(bobItem.preferWideBubble)

        // Respects explicit "显示原文" toggle per message
        val rawModel = ChatQuoteFormatter.prepare(
            messages = listOf(hikariaMd, inlineMd),
            allMessagesById = emptyMap(),
            rawMarkdownMessageIds = setOf(hikariaMd.id),
        )
        assertFalse(rawModel.groups[0].items[0].renderAsMarkdown)
        assertEquals("标题\n正文", rawModel.groups[0].items[0].displayText)
        assertTrue(rawModel.groups[0].items[1].renderAsMarkdown)
    }
}
