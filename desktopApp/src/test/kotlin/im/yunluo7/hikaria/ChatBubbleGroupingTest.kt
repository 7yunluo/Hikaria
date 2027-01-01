// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.ui.chat.computeInlineTimestampLayout
import im.yunluo7.hikaria.ui.chat.shouldRenderAsRecalledBubble
import im.yunluo7.hikaria.ui.components.MessageBubbleGrouping
import im.yunluo7.hikaria.ui.components.computeMessageGrouping
import im.yunluo7.hikaria.ui.components.chatSenderColorIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatBubbleGroupingTest {

    private fun msg(
        id: String,
        senderId: Long,
        isSelf: Boolean = false,
        system: Boolean = false,
    ): Message = Message(
        id = id,
        roomId = -1000L,
        senderId = senderId,
        username = "User$senderId",
        content = "hi",
        timestamp = "12:00",
        time = 1_700_000_000_000L,
        isSelf = isSelf,
        system = system,
    )

    @Test
    fun singleMessageHasNoNeighborsAndShowsTail() {
        val m = msg("1", 1001L)
        val g = computeMessageGrouping(
            prev = null,
            current = m,
            next = null,
            isBubble = { !it.system },
            showDateHeader = true,
            nextShowsDateHeader = false,
        )
        assertEquals(MessageBubbleGrouping(sameSenderAsPrev = false, sameSenderAsNext = false), g)
        assertTrue(g.showTail)
    }

    @Test
    fun consecutiveMessagesFromSameSenderGroupProperly() {
        val m1 = msg("1", 1001L)
        val m2 = msg("2", 1001L)
        val m3 = msg("3", 1001L)

        val g1 = computeMessageGrouping(null, m1, m2, { !it.system }, showDateHeader = true, nextShowsDateHeader = false)
        val g2 = computeMessageGrouping(m1, m2, m3, { !it.system }, showDateHeader = false, nextShowsDateHeader = false)
        val g3 = computeMessageGrouping(m2, m3, null, { !it.system }, showDateHeader = false, nextShowsDateHeader = false)

        assertEquals(MessageBubbleGrouping(sameSenderAsPrev = false, sameSenderAsNext = true), g1)
        assertEquals(MessageBubbleGrouping(sameSenderAsPrev = true, sameSenderAsNext = true), g2)
        assertEquals(MessageBubbleGrouping(sameSenderAsPrev = true, sameSenderAsNext = false), g3)
        assertTrue(!g1.showTail && !g2.showTail && g3.showTail)
    }

    @Test
    fun outgoingMessagesGroupRegardlessOfSenderIdMatchAndBreakOnDateOrSystem() {
        val s1 = msg("1", 0L, isSelf = true)
        val s2 = msg("2", 999L, isSelf = true)
        val sys = msg("sys", 0L, system = true)
        val s3 = msg("3", 999L, isSelf = true)

        val g1 = computeMessageGrouping(null, s1, s2, { !it.system }, showDateHeader = true, nextShowsDateHeader = false)
        val g2 = computeMessageGrouping(s1, s2, sys, { !it.system }, showDateHeader = false, nextShowsDateHeader = false)
        val g3 = computeMessageGrouping(sys, s3, null, { !it.system }, showDateHeader = false, nextShowsDateHeader = false)

        assertEquals(MessageBubbleGrouping(sameSenderAsPrev = false, sameSenderAsNext = true), g1)
        assertEquals(MessageBubbleGrouping(sameSenderAsPrev = true, sameSenderAsNext = false), g2)
        assertEquals(MessageBubbleGrouping(sameSenderAsPrev = false, sameSenderAsNext = false), g3)

        val brokenByDate = computeMessageGrouping(s1, s2, s3, { !it.system }, showDateHeader = true, nextShowsDateHeader = true)
        assertEquals(MessageBubbleGrouping(sameSenderAsPrev = false, sameSenderAsNext = false), brokenByDate)
    }

    @Test
    fun differentGroupSendersNeverGroup() {
        val a = msg("1", 1001L)
        val b = msg("2", 1002L)
        val ga = computeMessageGrouping(null, a, b, { !it.system }, showDateHeader = true, nextShowsDateHeader = false)
        val gb = computeMessageGrouping(a, b, null, { !it.system }, showDateHeader = false, nextShowsDateHeader = false)

        assertEquals(MessageBubbleGrouping(sameSenderAsPrev = false, sameSenderAsNext = false), ga)
        assertEquals(MessageBubbleGrouping(sameSenderAsPrev = false, sameSenderAsNext = false), gb)
    }

    @Test
    fun maskedForwardSendersGroupByAvatarAndNickname() {
        val maskedId = 1094950020L
        val a1 = msg("f1", maskedId).copy(username = "甲", senderAvatarUrl = "https://q.example/a.png")
        val a2 = msg("f2", maskedId).copy(username = "甲", senderAvatarUrl = "https://q.example/a.png")
        val sameNameDiffAvatar = msg("f3", maskedId).copy(username = "甲", senderAvatarUrl = "https://q.example/b.png")
        val b = msg("f4", 0L).copy(username = "乙", senderAvatarUrl = "https://q.example/c.png")
        val empty1 = msg("f5", maskedId).copy(username = "", senderAvatarUrl = null)
        val empty2 = msg("f6", 0L).copy(username = "", senderAvatarUrl = null)

        val gA1 = computeMessageGrouping(null, a1, a2, { !it.system }, showDateHeader = false, nextShowsDateHeader = false)
        val gA2 = computeMessageGrouping(a1, a2, sameNameDiffAvatar, { !it.system }, showDateHeader = false, nextShowsDateHeader = false)
        val gSameName = computeMessageGrouping(a2, sameNameDiffAvatar, b, { !it.system }, showDateHeader = false, nextShowsDateHeader = false)
        val gEmpty = computeMessageGrouping(empty1, empty2, null, { !it.system }, showDateHeader = false, nextShowsDateHeader = false)

        assertEquals(MessageBubbleGrouping(sameSenderAsPrev = false, sameSenderAsNext = true), gA1)
        assertEquals(MessageBubbleGrouping(sameSenderAsPrev = true, sameSenderAsNext = false), gA2)
        assertEquals(MessageBubbleGrouping(sameSenderAsPrev = false, sameSenderAsNext = false), gSameName)
        assertEquals(MessageBubbleGrouping(sameSenderAsPrev = false, sameSenderAsNext = false), gEmpty)
    }

    @Test
    fun senderColorIndexIsDeterministicAndInBounds() {
        val ids = listOf(0L, 1L, -1L, 123456789L, -987654321L, Long.MIN_VALUE, Long.MAX_VALUE)
        ids.forEach { id ->
            val idx = chatSenderColorIndex(id)
            assertTrue("Expected index in 0..6 for $id, got $idx", idx in 0..6)
            assertEquals(idx, chatSenderColorIndex(id))
        }
    }

    @Test
    fun shortSingleLineMessagePlacesTimestampInline() {
        val spec = computeInlineTimestampLayout(
            textWidth = 40,
            textHeight = 44,
            lineCount = 1,
            lastLineWidth = 40,
            lastLineTop = 0,
            lastLineBottom = 44,
            timeWidth = 90,
            timeHeight = 26,
            maxWidth = 600,
            inlineGapPx = 16,
            wrapGapPx = 4,
            baselineOffsetPx = 2,
        )

        assertTrue(spec.isInline)
        assertEquals(40 + 16 + 90, spec.width)
        assertEquals(44 + 2, spec.height)
        assertEquals(44 - 26 + 2, spec.timeY)
    }

    @Test
    fun multiLineMessageFittingLastLinePlusTimestampKeepsTextWidthAndStaysInline() {
        val spec = computeInlineTimestampLayout(
            textWidth = 500,
            textHeight = 132,
            lineCount = 3,
            lastLineWidth = 180,
            lastLineTop = 88,
            lastLineBottom = 132,
            timeWidth = 90,
            timeHeight = 26,
            maxWidth = 600,
            inlineGapPx = 16,
            wrapGapPx = 4,
            baselineOffsetPx = 2,
        )

        assertTrue(spec.isInline)
        assertEquals(500, spec.width)
        assertEquals(132 + 2, spec.height)
        assertEquals(132 - 26 + 2, spec.timeY)
    }

    @Test
    fun multiLineMessageExpandingWithinMaxWidthWidensBubbleForInlineTimestamp() {
        val spec = computeInlineTimestampLayout(
            textWidth = 500,
            textHeight = 88,
            lineCount = 2,
            lastLineWidth = 460,
            lastLineTop = 44,
            lastLineBottom = 88,
            timeWidth = 90,
            timeHeight = 26,
            maxWidth = 600,
            inlineGapPx = 16,
            wrapGapPx = 4,
            baselineOffsetPx = 2,
        )

        assertTrue(spec.isInline)
        assertEquals(460 + 16 + 90, spec.width)
        assertEquals(88 + 2, spec.height)
        assertEquals(88 - 26 + 2, spec.timeY)
    }

    @Test
    fun messageExceedingMaxWidthWithInlineTimestampWrapsTimestampBelow() {
        val spec = computeInlineTimestampLayout(
            textWidth = 560,
            textHeight = 88,
            lineCount = 2,
            lastLineWidth = 530,
            lastLineTop = 44,
            lastLineBottom = 88,
            timeWidth = 90,
            timeHeight = 26,
            maxWidth = 600,
            inlineGapPx = 16,
            wrapGapPx = 4,
            baselineOffsetPx = 2,
        )

        assertFalse(spec.isInline)
        assertEquals(560, spec.width)
        assertEquals(88 + 4, spec.timeY)
        assertEquals(88 + 4 + 26, spec.height)
    }

    @Test
    fun framelessMediaGroupsWithTextAndBreaksOnUnpreservedRecall() {
        val text1 = msg("1", 1001L)
        val photo = msg("2", 1001L).copy(
            content = "",
            files = listOf(MessageFile(type = "image/jpeg", url = "https://example.com/p.jpg", width = 1280, height = 960)),
        )
        val recalledPreserved = msg("3", 1001L).copy(deleted = true, recallInfo = "User1001 撤回了一条消息")
        val recalledUnpreserved = msg("4", 1001L).copy(content = "User1001 撤回了一条消息", deleted = true, recallInfo = "User1001 撤回了一条消息")
        val text2 = msg("5", 1001L)

        val isBubbleAntiRecall: (Message) -> Boolean = { m ->
            !m.system && (!m.deleted || shouldRenderAsRecalledBubble(m, antiRecallEnabled = true))
        }

        val gPhoto = computeMessageGrouping(text1, photo, recalledPreserved, isBubbleAntiRecall, showDateHeader = false, nextShowsDateHeader = false)
        assertEquals(MessageBubbleGrouping(sameSenderAsPrev = true, sameSenderAsNext = true), gPhoto)

        val gPreserved = computeMessageGrouping(photo, recalledPreserved, recalledUnpreserved, isBubbleAntiRecall, showDateHeader = false, nextShowsDateHeader = false)
        assertEquals(MessageBubbleGrouping(sameSenderAsPrev = true, sameSenderAsNext = false), gPreserved)

        val gAfterUnpreserved = computeMessageGrouping(recalledUnpreserved, text2, null, isBubbleAntiRecall, showDateHeader = false, nextShowsDateHeader = false)
        assertEquals(MessageBubbleGrouping(sameSenderAsPrev = false, sameSenderAsNext = false), gAfterUnpreserved)
    }
}
