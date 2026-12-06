// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.data.DEFAULT_COMPOSER_PLACEHOLDER
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatTextPreferencesTest {

    @Test
    fun preferencesDefaultsAndPlaceholderFallback() {
        val defaults = AppPreferencesState()
        assertEquals("", defaults.composerPlaceholder)
        assertEquals(DEFAULT_COMPOSER_PLACEHOLDER, defaults.effectiveComposerPlaceholder)
        assertFalse(defaults.panguEnabled)
        assertTrue(defaults.animatedEmojiEnabled)
        assertTrue(defaults.blockedWords.isEmpty())

        assertEquals(
            DEFAULT_COMPOSER_PLACEHOLDER,
            defaults.copy(composerPlaceholder = "   ").effectiveComposerPlaceholder,
        )
        assertEquals(
            "说点什么…",
            defaults.copy(composerPlaceholder = "说点什么…").effectiveComposerPlaceholder,
        )
        assertFalse(defaults.customMessageSummaryEnabled)
        assertEquals("", defaults.customMessageSummary)
        assertEquals(null, defaults.effectiveCustomMessageSummary)
        assertEquals(
            null,
            defaults.copy(customMessageSummaryEnabled = false, customMessageSummary = "[外显]").effectiveCustomMessageSummary,
        )
        assertEquals(
            null,
            defaults.copy(customMessageSummaryEnabled = true, customMessageSummary = "   ").effectiveCustomMessageSummary,
        )
        assertEquals(
            "[外显]",
            defaults.copy(customMessageSummaryEnabled = true, customMessageSummary = " [外显] ").effectiveCustomMessageSummary,
        )
    }
}
