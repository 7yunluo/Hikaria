// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.unit.dp
import im.yunluo7.hikaria.ui.components.resolveLiuliScrollbarStyle
import im.yunluo7.hikaria.ui.components.shouldKeepDesktopScrollbarVisible
import im.yunluo7.hikaria.ui.components.shouldRevealScrollbarOnOffsetChange
import im.yunluo7.hikaria.ui.theme.LIULI_DEFAULT_SEED
import im.yunluo7.hikaria.ui.theme.LiuliColorRoles
import im.yunluo7.hikaria.ui.theme.LiuliGlassSettings
import im.yunluo7.hikaria.ui.theme.MaterialSchemes
import im.yunluo7.hikaria.ui.theme.resolveLiuliPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopScrollbarTest {

    private fun testPalette(isDark: Boolean) = resolveLiuliPalette(
        scheme = MaterialSchemes.tonalSpot(LIULI_DEFAULT_SEED, dark = isDark),
        oppositeScheme = MaterialSchemes.tonalSpot(LIULI_DEFAULT_SEED, dark = !isDark),
        roles = LiuliColorRoles(),
        glass = LiuliGlassSettings(),
        isDark = isDark,
        hasWallpaper = false,
    )

    @Test
    fun normalScrollbarStyleMatchesDarkAndLightTokens() {
        val darkStyle = resolveLiuliScrollbarStyle(testPalette(isDark = true), compact = false)
        assertEquals(6.dp, darkStyle.thickness)
        assertEquals(28.dp, darkStyle.minimalHeight)
        assertEquals(CircleShape, darkStyle.shape)
        assertEquals(240, darkStyle.hoverDurationMillis)
        assertTrue(darkStyle.hoverColor.alpha > darkStyle.unhoverColor.alpha)

        val lightStyle = resolveLiuliScrollbarStyle(testPalette(isDark = false), compact = false)
        assertEquals(6.dp, lightStyle.thickness)
        assertEquals(28.dp, lightStyle.minimalHeight)
        assertEquals(CircleShape, lightStyle.shape)
        assertEquals(240, lightStyle.hoverDurationMillis)
        assertTrue(lightStyle.hoverColor.alpha > lightStyle.unhoverColor.alpha)
    }

    @Test
    fun compactScrollbarStyleMatchesDarkAndLightTokens() {
        val darkCompact = resolveLiuliScrollbarStyle(testPalette(isDark = true), compact = true)
        assertEquals(4.dp, darkCompact.thickness)
        assertEquals(18.dp, darkCompact.minimalHeight)
        assertEquals(CircleShape, darkCompact.shape)
        assertEquals(240, darkCompact.hoverDurationMillis)
        assertTrue(darkCompact.hoverColor.alpha > darkCompact.unhoverColor.alpha)

        val lightCompact = resolveLiuliScrollbarStyle(testPalette(isDark = false), compact = true)
        assertEquals(4.dp, lightCompact.thickness)
        assertEquals(18.dp, lightCompact.minimalHeight)
        assertEquals(CircleShape, lightCompact.shape)
        assertEquals(240, lightCompact.hoverDurationMillis)
        assertTrue(lightCompact.hoverColor.alpha > lightCompact.unhoverColor.alpha)
    }

    @Test
    fun autoHideKeepVisiblePolicyRespectsScrollHoverDragAndOverflow() {
        assertFalse(
            shouldKeepDesktopScrollbarVisible(
                canScroll = false,
                isScrollInProgress = true,
                isHovered = true,
                isDragged = true,
            ),
        )
        assertFalse(
            shouldKeepDesktopScrollbarVisible(
                canScroll = true,
                isScrollInProgress = false,
                isHovered = false,
                isDragged = false,
            ),
        )
        assertTrue(
            shouldKeepDesktopScrollbarVisible(
                canScroll = true,
                isScrollInProgress = true,
                isHovered = false,
                isDragged = false,
            ),
        )
        assertTrue(
            shouldKeepDesktopScrollbarVisible(
                canScroll = true,
                isScrollInProgress = false,
                isHovered = true,
                isDragged = false,
            ),
        )
        assertTrue(
            shouldKeepDesktopScrollbarVisible(
                canScroll = true,
                isScrollInProgress = false,
                isHovered = false,
                isDragged = true,
            ),
        )
    }

    @Test
    fun offsetChangeRevealPolicyIgnoresSubPixelJitterAndUnscrollableContent() {
        assertFalse(
            shouldRevealScrollbarOnOffsetChange(
                canScroll = false,
                previousOffset = 0.0,
                currentOffset = 48.0,
            ),
        )
        assertFalse(
            shouldRevealScrollbarOnOffsetChange(
                canScroll = true,
                previousOffset = 100.0,
                currentOffset = 100.4,
            ),
        )
        assertTrue(
            shouldRevealScrollbarOnOffsetChange(
                canScroll = true,
                previousOffset = 100.0,
                currentOffset = 101.0,
            ),
        )
        assertTrue(
            shouldRevealScrollbarOnOffsetChange(
                canScroll = true,
                previousOffset = 100.0,
                currentOffset = 99.0,
            ),
        )
    }
}
