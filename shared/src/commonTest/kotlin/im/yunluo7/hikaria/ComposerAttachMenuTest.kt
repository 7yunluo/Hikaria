// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ui.components.ComposerAttachActionKind
import im.yunluo7.hikaria.ui.components.ComposerAttachIcons
import im.yunluo7.hikaria.ui.components.resolveAndroidAttachPanelWidthDp
import im.yunluo7.hikaria.ui.components.resolveAttachBadgeGradient
import im.yunluo7.hikaria.ui.components.resolveAttachGridColumns
import im.yunluo7.hikaria.ui.components.resolveAttachPopoverEndPaddingDp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ComposerAttachMenuTest {

    @Test
    fun attachGridColumnsAdaptToSmallItemCounts() {
        assertEquals(1, resolveAttachGridColumns(0, preferredColumns = 3))
        assertEquals(2, resolveAttachGridColumns(2, preferredColumns = 3))
        assertEquals(3, resolveAttachGridColumns(5, preferredColumns = 3))
        assertEquals(3, resolveAttachGridColumns(6, preferredColumns = 3))
    }

    @Test
    fun desktopPopoverEndPaddingAnchorsAbovePlusAndClampsOnNarrowWindows() {
        assertEquals(
            54f,
            resolveAttachPopoverEndPaddingDp(
                availableWidthDp = 720f,
                popoverWidthDp = 248f,
                preferredEndPaddingDp = 54f,
            ),
        )
        assertEquals(
            32f,
            resolveAttachPopoverEndPaddingDp(
                availableWidthDp = 280f,
                popoverWidthDp = 248f,
                preferredEndPaddingDp = 54f,
            ),
        )
        assertEquals(
            0f,
            resolveAttachPopoverEndPaddingDp(
                availableWidthDp = 220f,
                popoverWidthDp = 248f,
                preferredEndPaddingDp = 54f,
            ),
        )
    }

    @Test
    fun androidPanelUsesFullWidthOnPhonesAndCompactPopoverOnWideScreens() {
        assertEquals(360f, resolveAndroidAttachPanelWidthDp(360f))
        assertEquals(420f, resolveAndroidAttachPanelWidthDp(420f))
        assertEquals(300f, resolveAndroidAttachPanelWidthDp(640f))
    }

    @Test
    fun everyActionKindProvidesDistinctGradientAndValidIconVector() {
        val kinds = ComposerAttachActionKind.entries
        val gradients = kinds.map { resolveAttachBadgeGradient(it) }
        assertEquals(kinds.size, gradients.toSet().size)
        kinds.forEach { kind ->
            val gradient = resolveAttachBadgeGradient(kind)
            assertNotEquals(gradient.start, gradient.end)
            val icon = ComposerAttachIcons.forKind(kind)
            assertTrue(icon.viewportWidth > 0f && icon.viewportHeight > 0f)
        }
    }
}
