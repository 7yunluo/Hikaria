// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ui.components.ComposerMarkdownBannerMode
import im.yunluo7.hikaria.ui.components.ComposerMarkdownBannerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposerMarkdownModeBannerTest {

    @Test
    fun plainPasteWithMarkdownShowsExpandedToastAndTogglesCleanly() {
        val initial = ComposerMarkdownBannerState()
        assertEquals(ComposerMarkdownBannerMode.HIDDEN, initial.mode)
        assertTrue(initial.effectiveMarkdownEnabled(settingEnabled = true))

        // Ctrl+Shift+V plain paste of Markdown text
        val pasted = initial.onPaste(
            pastedText = "**Important** notice",
            fullDraft = "**Important** notice",
            settingEnabled = true,
            forcePlainText = true,
        )
        assertEquals(ComposerMarkdownBannerMode.EXPANDED_PASTE_TOAST, pasted.mode)
        assertEquals(false, pasted.draftMarkdownOverride)
        assertFalse(pasted.effectiveMarkdownEnabled(settingEnabled = true))
        assertTrue(pasted.hasMarkdownInDraft)
        assertEquals(1, pasted.toastToken)

        // Same-frame onDraftChanged with identical pasted draft must NOT prematurely collapse the toast
        val afterSameFrameSync = pasted.onDraftChanged(
            draft = "**Important** notice",
            settingEnabled = true,
        )
        assertEquals(ComposerMarkdownBannerMode.EXPANDED_PASTE_TOAST, afterSameFrameSync.mode)
        assertFalse(afterSameFrameSync.effectiveMarkdownEnabled(settingEnabled = true))

        // User clicks "应用" -> flips live to Markdown rendered & resets toast timer token
        val applied = afterSameFrameSync.onToggleMode(settingEnabled = true)
        assertEquals(ComposerMarkdownBannerMode.EXPANDED_PASTE_TOAST, applied.mode)
        assertEquals(true, applied.draftMarkdownOverride)
        assertTrue(applied.effectiveMarkdownEnabled(settingEnabled = true))
        assertEquals(2, applied.toastToken)

        // User clicks "纯文本" -> flips immediately back to plain text & resets token again
        val reverted = applied.onToggleMode(settingEnabled = true)
        assertEquals(ComposerMarkdownBannerMode.EXPANDED_PASTE_TOAST, reverted.mode)
        assertEquals(false, reverted.draftMarkdownOverride)
        assertFalse(reverted.effectiveMarkdownEnabled(settingEnabled = true))
        assertEquals(3, reverted.toastToken)

        // After 9s timeout -> morphs smoothly into compact floating switcher chip
        val collapsed = reverted.onToastTimeout()
        assertEquals(ComposerMarkdownBannerMode.COMPACT_CHIP, collapsed.mode)
        assertEquals(false, collapsed.draftMarkdownOverride)
        assertFalse(collapsed.effectiveMarkdownEnabled(settingEnabled = true))

        // Toggling in compact chip mode keeps compact chip visible
        val chipToggled = collapsed.onToggleMode(settingEnabled = true)
        assertEquals(ComposerMarkdownBannerMode.COMPACT_CHIP, chipToggled.mode)
        assertTrue(chipToggled.effectiveMarkdownEnabled(settingEnabled = true))
    }

    @Test
    fun subsequentEditCollapsesPasteToastToCompactChipAndClearingResetsOverride() {
        val pasted = ComposerMarkdownBannerState().onPaste(
            pastedText = "> [!CAUTION]\n> Dangerous action",
            fullDraft = "> [!CAUTION]\n> Dangerous action",
            settingEnabled = true,
            forcePlainText = false,
        )
        assertEquals(ComposerMarkdownBannerMode.EXPANDED_PASTE_TOAST, pasted.mode)
        assertTrue(pasted.effectiveMarkdownEnabled(settingEnabled = true))

        // User toggles to plain text, then types more characters
        val plain = pasted.onToggleMode(settingEnabled = true)
        val afterTyping = plain.onDraftChanged(
            draft = "> [!CAUTION]\n> Dangerous action!",
            settingEnabled = true,
        )
        assertEquals(ComposerMarkdownBannerMode.COMPACT_CHIP, afterTyping.mode)
        assertEquals(false, afterTyping.draftMarkdownOverride)

        // Clearing the draft (e.g. after sending) resets override and hides banner completely
        val cleared = afterTyping.onDraftChanged(draft = "", settingEnabled = true)
        assertEquals(ComposerMarkdownBannerMode.HIDDEN, cleared.mode)
        assertNull(cleared.draftMarkdownOverride)
        assertFalse(cleared.hasMarkdownInDraft)
        assertTrue(cleared.effectiveMarkdownEnabled(settingEnabled = true))
    }

    @Test
    fun manualTypingMarkdownShowsCompactChipAndPlainTextStaysHidden() {
        val plainTyped = ComposerMarkdownBannerState().onDraftChanged(
            draft = "Hello world plain message",
            settingEnabled = true,
        )
        assertEquals(ComposerMarkdownBannerMode.HIDDEN, plainTyped.mode)
        assertFalse(plainTyped.hasMarkdownInDraft)

        val plainPasted = ComposerMarkdownBannerState().onPaste(
            pastedText = "Just plain text",
            fullDraft = "Just plain text",
            settingEnabled = true,
            forcePlainText = true,
        )
        assertEquals(ComposerMarkdownBannerMode.HIDDEN, plainPasted.mode)
        assertFalse(plainPasted.hasMarkdownInDraft)

        val manualAlert = plainTyped.onDraftChanged(
            draft = "> [!NOTE]\n> Typed alert",
            settingEnabled = true,
        )
        assertEquals(ComposerMarkdownBannerMode.COMPACT_CHIP, manualAlert.mode)
        assertTrue(manualAlert.hasMarkdownInDraft)

        // Removing Markdown syntax hides the chip cleanly
        val revertedToPlain = manualAlert.onDraftChanged(
            draft = "No markdown left",
            settingEnabled = true,
        )
        assertEquals(ComposerMarkdownBannerMode.HIDDEN, revertedToPlain.mode)
        assertFalse(revertedToPlain.hasMarkdownInDraft)

        // Pasting plain text into an existing Markdown draft stays compact (no noisy paste toast)
        val plainPasteIntoMd = manualAlert.onPaste(
            pastedText = "plain suffix",
            fullDraft = "> [!NOTE]\n> Typed alert plain suffix",
            settingEnabled = true,
            forcePlainText = false,
        )
        assertEquals(ComposerMarkdownBannerMode.COMPACT_CHIP, plainPasteIntoMd.mode)
        assertTrue(plainPasteIntoMd.hasMarkdownInDraft)
    }

    @Test
    fun pendingPasteCallbackAbsorbsFollowingDraftSyncAndSettingChangeResetsOverride() {
        // Simulates InputTransformation.onMarkdownPasteDetected firing before onDraftChanged runs
        val detected = ComposerMarkdownBannerState().onPasteDetected(
            pastedText = "```kotlin\nprintln(1)\n```",
            settingEnabled = false,
            fullDraft = null,
        )
        assertEquals(ComposerMarkdownBannerMode.EXPANDED_PASTE_TOAST, detected.mode)
        assertTrue(detected.pendingPasteToast)

        // Following frame delivers the updated draft -> keeps EXPANDED_PASTE_TOAST alive
        val synced = detected.onDraftChanged(
            draft = "Check:\n```kotlin\nprintln(1)\n```",
            settingEnabled = false,
        )
        assertEquals(ComposerMarkdownBannerMode.EXPANDED_PASTE_TOAST, synced.mode)
        assertFalse(synced.pendingPasteToast)
        assertFalse(synced.effectiveMarkdownEnabled(settingEnabled = false))

        // Toggling override on, then changing global Settings -> Chat clears per-draft override
        val overridden = synced.onToggleMode(settingEnabled = false)
        assertEquals(true, overridden.draftMarkdownOverride)
        val afterSettingChange = overridden.onSettingChanged(
            newSettingEnabled = false,
            currentDraft = "Check:\n```kotlin\nprintln(1)\n```",
        )
        assertNull(afterSettingChange.draftMarkdownOverride)
        assertFalse(afterSettingChange.effectiveMarkdownEnabled(settingEnabled = false))
        assertEquals(ComposerMarkdownBannerMode.COMPACT_CHIP, afterSettingChange.mode)
    }
}
