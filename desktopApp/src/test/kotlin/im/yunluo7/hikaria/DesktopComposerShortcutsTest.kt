// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.ReplyPreview
import im.yunluo7.hikaria.ui.chat.ReplySelectionResult
import im.yunluo7.hikaria.ui.chat.canDoubleClickReplyMessage
import im.yunluo7.hikaria.ui.chat.findLastEditableOwnMessage
import im.yunluo7.hikaria.ui.chat.resolveReplySelectionTarget
import im.yunluo7.hikaria.ui.chat.resolveReplyTargetMessage
import im.yunluo7.hikaria.ui.chat.resolveEffectiveWindowFocused
import im.yunluo7.hikaria.ui.chat.shouldAutoFocusComposer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopComposerShortcutsTest {

    private fun msg(
        id: String,
        isSelf: Boolean = false,
        content: String = "msg-$id",
        deleted: Boolean = false,
        system: Boolean = false,
        files: List<MessageFile> = emptyList(),
    ): Message = Message(
        id = id,
        roomId = -1001L,
        senderId = if (isSelf) 10000L else 20000L,
        username = if (isSelf) "我" else "对方",
        content = content,
        timestamp = "12:00",
        time = 1000L,
        isSelf = isSelf,
        files = files,
        deleted = deleted,
        system = system,
    )

    @Test
    fun findLastEditableOwnMessageSelectsTextAndImagesAndSkipsUnsupported() {
        val ownText = msg(id = "1", isSelf = true, content = "hello")
        val otherText = msg(id = "2", isSelf = false, content = "reply")
        val pendingOwn = msg(id = "pending-1", isSelf = true, content = "sending")
        assertEquals(ownText, findLastEditableOwnMessage(listOf(ownText, otherText, pendingOwn)))

        val ownImageWithCaption = msg(
            id = "3",
            isSelf = true,
            content = "pic caption",
            files = listOf(MessageFile(type = "image/png", url = "https://example.com/a.png")),
        )
        assertEquals(ownImageWithCaption, findLastEditableOwnMessage(listOf(ownText, ownImageWithCaption)))

        val ownImageOnly = msg(
            id = "4",
            isSelf = true,
            content = "",
            files = listOf(MessageFile(type = "image/png", url = "https://example.com/b.png")),
        )
        assertEquals(ownImageOnly, findLastEditableOwnMessage(listOf(ownText, ownImageOnly)))

        val ownNonImageFile = msg(
            id = "5",
            isSelf = true,
            content = "",
            files = listOf(MessageFile(type = "application/pdf", url = "https://example.com/doc.pdf", name = "doc.pdf")),
        )
        assertNull(findLastEditableOwnMessage(listOf(ownText, ownNonImageFile)))

        val ownEmptyPlaceholder = msg(
            id = "6",
            isSelf = true,
            content = "你撤回了一条消息",
            deleted = true,
            files = emptyList(),
        )
        assertNull(findLastEditableOwnMessage(listOf(ownText, ownEmptyPlaceholder)))

        val ownRecalledWithPreservedText = msg(
            id = "7",
            isSelf = true,
            content = "已撤回的原文本",
            deleted = true,
        )
        assertEquals(ownRecalledWithPreservedText, findLastEditableOwnMessage(listOf(ownText, ownRecalledWithPreservedText)))
    }

    @Test
    fun resolveReplySelectionTargetMatchesIcalinguaCtrlArrowBehavior() {
        val m1 = msg(id = "m1")
        val sys = msg(id = "sys", system = true)
        val del = msg(id = "del", deleted = true)
        val m2 = msg(id = "m2")
        val m3 = msg(id = "m3")
        val list = listOf(m1, sys, del, m2, m3)

        assertEquals(ReplySelectionResult.NoOp, resolveReplySelectionTarget(list, currentReplyId = null, direction = 1))
        assertEquals(ReplySelectionResult.Select(m3), resolveReplySelectionTarget(list, currentReplyId = null, direction = -1))
        assertEquals(ReplySelectionResult.Select(m2), resolveReplySelectionTarget(list, currentReplyId = "m3", direction = -1))
        assertEquals(ReplySelectionResult.Select(m1), resolveReplySelectionTarget(list, currentReplyId = "m2", direction = -1))
        assertEquals(ReplySelectionResult.NoOp, resolveReplySelectionTarget(list, currentReplyId = "m1", direction = -1))

        assertEquals(ReplySelectionResult.Select(m2), resolveReplySelectionTarget(list, currentReplyId = "m1", direction = 1))
        assertEquals(ReplySelectionResult.Clear, resolveReplySelectionTarget(list, currentReplyId = "m3", direction = 1))

        assertEquals(
            ReplySelectionResult.HighlightExisting("missing"),
            resolveReplySelectionTarget(list, currentReplyId = "missing", direction = -1),
        )
        assertEquals(
            ReplySelectionResult.NoOp,
            resolveReplySelectionTarget(list, currentReplyId = "missing", direction = 1),
        )
    }

    @Test
    fun resolveReplyTargetMessageUsesRoomMessageOrFallsBackToPreview() {
        val full = msg(id = "m1", content = "full content")
        val preview = ReplyPreview(messageId = "m1", username = "对方", content = "preview")
        assertEquals(full, resolveReplyTargetMessage(-1001L, preview, listOf(full)))

        val missingPreview = ReplyPreview(messageId = "m2", username = "Alice", content = "hi", senderId = 888L)
        val fallback = resolveReplyTargetMessage(-1001L, missingPreview, listOf(full))
        assertEquals("m2", fallback.id)
        assertEquals(-1001L, fallback.roomId)
        assertEquals(888L, fallback.senderId)
        assertEquals("Alice", fallback.username)
        assertEquals("hi", fallback.content)
    }

    @Test
    fun canDoubleClickReplyMessageAllowsNonDeletedNonSystemOutsideSelectionMode() {
        val normal = msg(id = "1")
        assertTrue(canDoubleClickReplyMessage(selectionMode = false, message = normal))
        assertFalse(canDoubleClickReplyMessage(selectionMode = true, message = normal))
        assertFalse(canDoubleClickReplyMessage(selectionMode = false, message = normal.copy(deleted = true)))
        assertFalse(canDoubleClickReplyMessage(selectionMode = false, message = normal.copy(system = true)))
    }

    @Test
    fun startReplyIncrementsReplyFocusSeqEvenWhenReReplyingSameMessage() {
        val store = AppStore()
        val m = msg(id = "r1")
        assertEquals(0L, store.replyFocusSeq)

        store.startReply(m)
        assertEquals(m, store.replyingTo)
        assertEquals(1L, store.replyFocusSeq)

        store.startReply(m)
        assertEquals(m, store.replyingTo)
        assertEquals(2L, store.replyFocusSeq)

        store.startReply(null)
        assertNull(store.replyingTo)
        assertEquals(2L, store.replyFocusSeq)
    }

    @Test
    fun shouldAutoFocusComposerOnlyWhenWindowFocusedAndNoBlockingOverlay() {
        assertTrue(
            shouldAutoFocusComposer(
                isWindowVisible = true,
                isWindowFocused = true,
                hasSelectedRoom = true,
                hasModalOpen = false,
                showSessionSearch = false,
            ),
        )
        assertFalse(
            shouldAutoFocusComposer(
                isWindowVisible = false,
                isWindowFocused = true,
                hasSelectedRoom = true,
                hasModalOpen = false,
                showSessionSearch = false,
            ),
        )
        assertFalse(
            shouldAutoFocusComposer(
                isWindowVisible = true,
                isWindowFocused = false,
                hasSelectedRoom = true,
                hasModalOpen = false,
                showSessionSearch = false,
            ),
        )
        assertFalse(
            shouldAutoFocusComposer(
                isWindowVisible = true,
                isWindowFocused = true,
                hasSelectedRoom = false,
                hasModalOpen = false,
                showSessionSearch = false,
            ),
        )
        assertFalse(
            shouldAutoFocusComposer(
                isWindowVisible = true,
                isWindowFocused = true,
                hasSelectedRoom = true,
                hasModalOpen = true,
                showSessionSearch = false,
            ),
        )
        assertFalse(
            shouldAutoFocusComposer(
                isWindowVisible = true,
                isWindowFocused = true,
                hasSelectedRoom = true,
                hasModalOpen = false,
                showSessionSearch = true,
            ),
        )
    }

    @Test
    fun resolveEffectiveWindowFocusedTreatsEitherPlatformOrAwtFocusAsFocused() {
        assertFalse(resolveEffectiveWindowFocused(platformWindowFocused = false, awtWindowFocused = false))
        assertTrue(resolveEffectiveWindowFocused(platformWindowFocused = true, awtWindowFocused = false))
        assertTrue(resolveEffectiveWindowFocused(platformWindowFocused = false, awtWindowFocused = true))
        assertTrue(resolveEffectiveWindowFocused(platformWindowFocused = true, awtWindowFocused = true))
    }
}
