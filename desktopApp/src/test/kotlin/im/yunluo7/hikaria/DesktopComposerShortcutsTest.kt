// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.ReplyPreview
import im.yunluo7.hikaria.protocol.ComposerFormatAction
import im.yunluo7.hikaria.protocol.VoiceRecordingMode
import im.yunluo7.hikaria.ui.chat.PendingAttachmentItem
import im.yunluo7.hikaria.ui.chat.ReplySelectionResult
import im.yunluo7.hikaria.ui.chat.applyComposerBackspace
import im.yunluo7.hikaria.ui.chat.applyComposerNewline
import im.yunluo7.hikaria.ui.chat.applyFormatActionToTextFieldState
import im.yunluo7.hikaria.ui.chat.buildPendingImageViewerTarget
import im.yunluo7.hikaria.ui.chat.canDoubleClickReplyMessage
import im.yunluo7.hikaria.ui.chat.cutSelectionFromTextFieldState
import im.yunluo7.hikaria.ui.chat.deleteSelectionFromTextFieldState
import im.yunluo7.hikaria.ui.chat.findLastEditableOwnMessage
import im.yunluo7.hikaria.ui.chat.pastePlainTextIntoTextFieldState
import im.yunluo7.hikaria.ui.chat.removeLastPendingAttachment
import im.yunluo7.hikaria.ui.chat.resolveDesktopComposerFormatShortcut
import im.yunluo7.hikaria.ui.chat.resolveReplySelectionTarget
import im.yunluo7.hikaria.ui.chat.resolveReplyTargetMessage
import im.yunluo7.hikaria.ui.chat.resolveEffectiveWindowFocused
import im.yunluo7.hikaria.ui.chat.shouldAutoFocusComposer
import im.yunluo7.hikaria.ui.chat.shouldAutoRefocusComposerAfterVoiceExit
import im.yunluo7.hikaria.ui.chat.shouldAutoRefocusComposerOnAllowedReturn
import im.yunluo7.hikaria.ui.chat.shouldInterceptComposerKeyDuringIme
import im.yunluo7.hikaria.ui.chat.shouldRemoveLastPendingAttachmentOnBackspace
import im.yunluo7.hikaria.ui.chat.tryHandleCollapsedBackspaceAtVisualStart
import im.yunluo7.hikaria.ui.components.resolveDesktopOutputTransformation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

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

    @Test
    fun shouldRemoveLastPendingAttachmentOnBackspaceOnlyWhenEmptyUncomposedAtZero() {
        assertTrue(
            shouldRemoveLastPendingAttachmentOnBackspace(
                text = "",
                selectionStart = 0,
                selectionEnd = 0,
                hasComposition = false,
                hasPendingAttachments = true,
            ),
        )
        assertFalse(
            shouldRemoveLastPendingAttachmentOnBackspace(
                text = "",
                selectionStart = 0,
                selectionEnd = 0,
                hasComposition = false,
                hasPendingAttachments = false,
            ),
        )
        assertFalse(
            shouldRemoveLastPendingAttachmentOnBackspace(
                text = "abc",
                selectionStart = 3,
                selectionEnd = 3,
                hasComposition = false,
                hasPendingAttachments = true,
            ),
        )
        assertFalse(
            shouldRemoveLastPendingAttachmentOnBackspace(
                text = "abc",
                selectionStart = 0,
                selectionEnd = 0,
                hasComposition = false,
                hasPendingAttachments = true,
            ),
        )
        assertFalse(
            shouldRemoveLastPendingAttachmentOnBackspace(
                text = "",
                selectionStart = 0,
                selectionEnd = 0,
                hasComposition = true,
                hasPendingAttachments = true,
            ),
        )
        assertFalse(
            shouldRemoveLastPendingAttachmentOnBackspace(
                text = "a",
                selectionStart = 0,
                selectionEnd = 1,
                hasComposition = false,
                hasPendingAttachments = true,
            ),
        )
    }

    @Test
    fun removeLastPendingAttachmentRemovesLifoAndOnlyDeletesCleanupTempFile() {
        val tempDir = createTempDirectory("hikaria-composer-test").toFile()
        try {
            val regularFile = File(tempDir, "keep.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val pastedTempFile = File(tempDir, "paste.png").apply { writeBytes(byteArrayOf(4, 5, 6)) }
            val first = PendingAttachmentItem(
                id = "first",
                file = regularFile,
                mimeType = "image/png",
                isImage = true,
                isVideo = false,
                cleanupTempFile = null,
            )
            val second = PendingAttachmentItem(
                id = "second",
                file = pastedTempFile,
                mimeType = "image/png",
                isImage = true,
                isVideo = false,
                cleanupTempFile = pastedTempFile,
            )
            val attachments = mutableListOf(first, second)

            val removedSecond = removeLastPendingAttachment(attachments)
            assertEquals(second, removedSecond)
            assertFalse(pastedTempFile.exists())
            assertEquals(listOf(first), attachments)

            val removedFirst = removeLastPendingAttachment(attachments)
            assertEquals(first, removedFirst)
            assertTrue(regularFile.exists())
            assertTrue(attachments.isEmpty())

            assertNull(removeLastPendingAttachment(attachments))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun buildPendingImageViewerTargetFiltersImagesAndComputesClickedIndex() {
        val img1 = File("/tmp/one.png")
        val vid = File("/tmp/clip.mp4")
        val img2 = File("/tmp/two with space.jpg")
        val doc = File("/tmp/readme.pdf")
        val mixed = listOf(
            PendingAttachmentItem(id = "i1", file = img1, mimeType = "image/png", isImage = true, isVideo = false),
            PendingAttachmentItem(id = "v1", file = vid, mimeType = "video/mp4", isImage = false, isVideo = true),
            PendingAttachmentItem(id = "i2", file = img2, mimeType = "image/jpeg", isImage = true, isVideo = false),
            PendingAttachmentItem(id = "f1", file = doc, mimeType = "application/pdf", isImage = false, isVideo = false),
        )

        val target = buildPendingImageViewerTarget(mixed, clickedItemId = "i2")
        assertEquals(
            listOf("file://${img1.absolutePath}", "file://${img2.absolutePath}") to 1,
            target,
        )

        val fallbackIndexTarget = buildPendingImageViewerTarget(mixed, clickedItemId = "missing")
        assertEquals(
            listOf("file://${img1.absolutePath}", "file://${img2.absolutePath}") to 0,
            fallbackIndexTarget,
        )

        val nonImagesOnly = mixed.filter { !it.isImage }
        assertNull(buildPendingImageViewerTarget(nonImagesOnly, clickedItemId = "v1"))
    }

    @Test
    fun composerImeCompositionGuardsBypassImeSensitiveShortcuts() {
        assertFalse(shouldInterceptComposerKeyDuringIme(hasComposition = true, isImeSensitiveKey = true))
        assertTrue(shouldInterceptComposerKeyDuringIme(hasComposition = false, isImeSensitiveKey = true))
        assertTrue(shouldInterceptComposerKeyDuringIme(hasComposition = true, isImeSensitiveKey = false))
        assertTrue(shouldInterceptComposerKeyDuringIme(hasComposition = false, isImeSensitiveKey = false))
    }

    @Test
    fun composerAutoRefocusTriggersOnOverlayDismissAndVoiceModeExit() {
        assertTrue(shouldAutoRefocusComposerOnAllowedReturn(previousCanAutoFocus = false, currentCanAutoFocus = true))
        assertFalse(shouldAutoRefocusComposerOnAllowedReturn(previousCanAutoFocus = true, currentCanAutoFocus = true))
        assertFalse(shouldAutoRefocusComposerOnAllowedReturn(previousCanAutoFocus = true, currentCanAutoFocus = false))
        assertFalse(shouldAutoRefocusComposerOnAllowedReturn(previousCanAutoFocus = false, currentCanAutoFocus = false))

        assertTrue(
            shouldAutoRefocusComposerAfterVoiceExit(
                previousMode = VoiceRecordingMode.READY,
                currentMode = VoiceRecordingMode.IDLE,
            ),
        )
        assertTrue(
            shouldAutoRefocusComposerAfterVoiceExit(
                previousMode = VoiceRecordingMode.LOCKED,
                currentMode = VoiceRecordingMode.IDLE,
            ),
        )
        assertTrue(
            shouldAutoRefocusComposerAfterVoiceExit(
                previousMode = VoiceRecordingMode.PAUSED_PREVIEW,
                currentMode = VoiceRecordingMode.IDLE,
            ),
        )
        assertFalse(
            shouldAutoRefocusComposerAfterVoiceExit(
                previousMode = VoiceRecordingMode.IDLE,
                currentMode = VoiceRecordingMode.IDLE,
            ),
        )
        assertFalse(
            shouldAutoRefocusComposerAfterVoiceExit(
                previousMode = VoiceRecordingMode.IDLE,
                currentMode = VoiceRecordingMode.READY,
            ),
        )
    }

    @Test
    fun textFieldStatePreservesAutoPairCommitBeforeImmediateLeftArrow() {
        val state = TextFieldState(initialText = "，", initialSelection = TextRange(1))
        // 模拟输入法在同一帧内先提交成对括号 "（）"，紧接着发出 VK_LEFT 将光标移入括号中间
        state.edit {
            replace(selection.min, selection.max, "（）")
            selection = TextRange(3)
        }
        state.edit {
            selection = TextRange((selection.start - 1).coerceAtLeast(0))
        }
        assertEquals("，（）", state.text.toString())
        assertEquals(TextRange(2), state.selection)
    }

    @Test
    fun resolveDesktopOutputTransformationMapsPasswordAndNone() {
        assertNull(resolveDesktopOutputTransformation(VisualTransformation.None))
        val masked = resolveDesktopOutputTransformation(PasswordVisualTransformation(mask = '*'))
        assertNotNull(masked)
        val state = TextFieldState(initialText = "secret")
        state.edit {
            with(masked!!) { transformOutput() }
        }
        assertEquals("******", state.text.toString())
    }

    @Test
    fun resolveDesktopComposerFormatShortcutMapsStandardFormattingKeysWithoutConflicts() {
        assertEquals(
            ComposerFormatAction.BOLD,
            resolveDesktopComposerFormatShortcut(Key.B, isPrimaryModifierPressed = true, isShiftPressed = false, isAltPressed = false),
        )
        assertEquals(
            ComposerFormatAction.ITALIC,
            resolveDesktopComposerFormatShortcut(Key.I, isPrimaryModifierPressed = true, isShiftPressed = false, isAltPressed = false),
        )
        assertEquals(
            ComposerFormatAction.UNDERLINE,
            resolveDesktopComposerFormatShortcut(Key.U, isPrimaryModifierPressed = true, isShiftPressed = false, isAltPressed = false),
        )
        assertEquals(
            ComposerFormatAction.LINK,
            resolveDesktopComposerFormatShortcut(Key.K, isPrimaryModifierPressed = true, isShiftPressed = false, isAltPressed = false),
        )
        assertEquals(
            ComposerFormatAction.STRIKETHROUGH,
            resolveDesktopComposerFormatShortcut(Key.X, isPrimaryModifierPressed = true, isShiftPressed = true, isAltPressed = false),
        )
        assertEquals(
            ComposerFormatAction.MONOSPACE,
            resolveDesktopComposerFormatShortcut(Key.M, isPrimaryModifierPressed = true, isShiftPressed = true, isAltPressed = false),
        )
        assertEquals(
            ComposerFormatAction.MONOSPACE,
            resolveDesktopComposerFormatShortcut(Key.E, isPrimaryModifierPressed = true, isShiftPressed = true, isAltPressed = false),
        )
        assertEquals(
            ComposerFormatAction.SPOILER,
            resolveDesktopComposerFormatShortcut(Key.P, isPrimaryModifierPressed = true, isShiftPressed = true, isAltPressed = false),
        )
        assertEquals(
            ComposerFormatAction.QUOTE,
            resolveDesktopComposerFormatShortcut(Key.Period, isPrimaryModifierPressed = true, isShiftPressed = true, isAltPressed = false),
        )
        assertEquals(
            ComposerFormatAction.CLEAR_FORMATTING,
            resolveDesktopComposerFormatShortcut(Key.N, isPrimaryModifierPressed = true, isShiftPressed = true, isAltPressed = false),
        )

        // Must never hijack standard Cut (Ctrl+X) or unmodified keys or Alt combos
        assertNull(resolveDesktopComposerFormatShortcut(Key.X, isPrimaryModifierPressed = true, isShiftPressed = false, isAltPressed = false))
        assertNull(resolveDesktopComposerFormatShortcut(Key.B, isPrimaryModifierPressed = false, isShiftPressed = false, isAltPressed = false))
        assertNull(resolveDesktopComposerFormatShortcut(Key.B, isPrimaryModifierPressed = true, isShiftPressed = false, isAltPressed = true))
        assertNull(resolveDesktopComposerFormatShortcut(Key.B, isPrimaryModifierPressed = true, isShiftPressed = true, isAltPressed = false))
    }

    @Test
    fun applyFormatActionToTextFieldStateFormatsMultiLineAndMultiParagraphSelectionsCleanly() {
        val fourLines = listOf(
            "Is there a thing which is superior to love in this world?",
            "A man is living with loving someone and then being loved by others.",
            "We are standing here as true as we were born on this earth.",
            "The moment of yesterday when we lived is never waste.",
        ).joinToString("\n")
        val state = TextFieldState(
            initialText = fourLines,
            initialSelection = TextRange(fourLines.length, 0), // reversed selection
        )

        assertTrue(applyFormatActionToTextFieldState(state, ComposerFormatAction.ITALIC))
        val italicized = state.text.toString()
        assertTrue("Expected italic markers around multi-line paragraph, got: $italicized", italicized.startsWith("*") && italicized.endsWith("*"))
        assertTrue(state.selection.min in 0..italicized.length)
        assertTrue(state.selection.max in state.selection.min..italicized.length)

        // Toggling italic again unwraps back to original text
        assertTrue(applyFormatActionToTextFieldState(state, ComposerFormatAction.ITALIC))
        assertEquals(fourLines, state.text.toString())

        // Multi-paragraph formatting keeps both paragraphs formatted and bounds valid
        val multiPara = "First paragraph line.\n\nSecond paragraph line."
        val multiState = TextFieldState(
            initialText = multiPara,
            initialSelection = TextRange(0), // collapsed, using overrideRange fallback from context menu
        )
        assertFalse(applyFormatActionToTextFieldState(multiState, ComposerFormatAction.ITALIC))
        assertTrue(
            applyFormatActionToTextFieldState(
                textState = multiState,
                action = ComposerFormatAction.ITALIC,
                overrideRange = 0 to multiPara.length,
            ),
        )
        val formattedMulti = multiState.text.toString()
        assertTrue("Expected first paragraph italic in: $formattedMulti", formattedMulti.contains("*First paragraph line.*"))
        assertTrue("Expected second paragraph italic in: $formattedMulti", formattedMulti.contains("*Second paragraph line.*"))
        assertTrue(multiState.selection.min in 0..formattedMulti.length)
        assertTrue(multiState.selection.max in multiState.selection.min..formattedMulti.length)
    }

    @Test
    fun applyComposerBackspaceAndContextMenuDeleteRespectAtomicMarkdownMode() {
        // Live mode ON: backspacing at end of ==Markdown== removes the whole highlight format cleanly
        assertEquals(
            "Markdown" to 8,
            applyComposerBackspace("==Markdown==", 12, 12, markdownLiveEnabled = true),
        )
        // Nested formats peel one outer layer at a time, then delete content normally
        val step1 = applyComposerBackspace("**==Markdown==**", 16, 16, markdownLiveEnabled = true)
        assertEquals("==Markdown==" to 12, step1)
        val step2 = applyComposerBackspace(step1.first, step1.second, step1.second, markdownLiveEnabled = true)
        assertEquals("Markdown" to 8, step2)
        val step3 = applyComposerBackspace(step2.first, step2.second, step2.second, markdownLiveEnabled = true)
        assertEquals("Markdow" to 7, step3)

        // Normal in-content backspace keeps formatting intact
        assertEquals(
            "==Mar|down==".replace("|", "") to 5,
            applyComposerBackspace("==Markdown==", 6, 6, markdownLiveEnabled = true),
        )

        // Raw mode OFF: deletes only a single raw character
        assertEquals(
            "==Markdown=" to 11,
            applyComposerBackspace("==Markdown==", 12, 12, markdownLiveEnabled = false),
        )

        // Context-menu cut on partial selection overlapping closing delimiter preserves closing == and copies clean slice
        val partialState = TextFieldState(initialText = "==Markdown==", initialSelection = TextRange(7, 12))
        val copiedPartial = cutSelectionFromTextFieldState(partialState, 7, 12, composerMarkdownEnabled = true)
        assertEquals("own", copiedPartial)
        assertEquals("==Markd==", partialState.text.toString())

        // Context-menu delete on full visible content removes surrounding == cleanly
        val fullState = TextFieldState(initialText = "==Markdown==", initialSelection = TextRange(2, 10))
        assertTrue(deleteSelectionFromTextFieldState(fullState, 2, 10, composerMarkdownEnabled = true))
        assertEquals("", fullState.text.toString())

        // Context-menu cut with live mode OFF performs raw cut
        val rawState = TextFieldState(initialText = "==Markdown==", initialSelection = TextRange(7, 12))
        val copiedRaw = cutSelectionFromTextFieldState(rawState, 7, 12, composerMarkdownEnabled = false)
        assertEquals("own==", copiedRaw)
        assertEquals("==Markd", rawState.text.toString())

        // Visual-offset-0 Backspace helper removes hidden heading prefix / opening wrapper atomically
        val headingState = TextFieldState(initialText = "# Title", initialSelection = TextRange(2))
        assertFalse(tryHandleCollapsedBackspaceAtVisualStart(headingState, composerMarkdownEnabled = false, hasComposition = false))
        assertFalse(tryHandleCollapsedBackspaceAtVisualStart(headingState, composerMarkdownEnabled = true, hasComposition = true))
        assertTrue(tryHandleCollapsedBackspaceAtVisualStart(headingState, composerMarkdownEnabled = true, hasComposition = false))
        assertEquals("Title", headingState.text.toString())
        assertEquals(TextRange(0), headingState.selection)

        val wrappedStartState = TextFieldState(initialText = "==Markdown==", initialSelection = TextRange(2))
        assertTrue(tryHandleCollapsedBackspaceAtVisualStart(wrappedStartState, composerMarkdownEnabled = true, hasComposition = false))
        assertEquals("Markdown", wrappedStartState.text.toString())
        assertEquals(TextRange(0), wrappedStartState.selection)
    }

    @Test
    fun pastePlainTextAndSmartNewlineWorkWithLiveMarkdownState() {
        val pasteState = TextFieldState(initialText = "prefix ", initialSelection = TextRange(7))
        val pasted = pastePlainTextIntoTextFieldState(pasteState, "> [!CAUTION]\r\n> Careful line")
        assertEquals("> [!CAUTION]\n> Careful line", pasted)
        assertEquals("prefix > [!CAUTION]\n> Careful line", pasteState.text.toString())
        assertEquals(TextRange(pasteState.text.length), pasteState.selection)

        assertNull(pastePlainTextIntoTextFieldState(pasteState, ""))

        // Smart newline continues quote prefix on non-empty quote line and exits cleanly on empty quote line
        val quoteState = TextFieldState(initialText = "> [!CAUTION]\n> Line 1", initialSelection = TextRange(21))
        assertFalse(applyComposerNewline(quoteState, composerMarkdownEnabled = false))
        assertTrue(applyComposerNewline(quoteState, composerMarkdownEnabled = true))
        assertEquals("> [!CAUTION]\n> Line 1\n> ", quoteState.text.toString())
        assertEquals(TextRange(quoteState.text.length), quoteState.selection)

        assertTrue(applyComposerNewline(quoteState, composerMarkdownEnabled = true))
        assertEquals("> [!CAUTION]\n> Line 1\n", quoteState.text.toString())
        assertEquals(TextRange(quoteState.text.length), quoteState.selection)
    }
}
