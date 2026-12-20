// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.ui.unit.Constraints
import im.yunluo7.hikaria.ui.animation.ComposerDropletSpec
import im.yunluo7.hikaria.ui.animation.ComposerDropletStyle
import im.yunluo7.hikaria.ui.animation.MessageEnterTransitionController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ComposerDropletTransitionTest {

    @Test
    fun dropletStylesUseAnisotropicLiquidSpringParameters() {
        for (style in ComposerDropletStyle.entries) {
            assertTrue(style.enterInitialScaleX in 0.7f..0.95f)
            assertTrue(style.enterInitialScaleY in 0.5f..0.85f)
            assertTrue(
                style.enterInitialScaleY < style.enterInitialScaleX,
                "Vertical meniscus should swell from a more compact initial scale than horizontal spread",
            )
            assertTrue(
                style.enterScaleYDamping < style.enterScaleXDamping,
                "Vertical spring should be slightly livelier than horizontal spring for droplet surface tension",
            )
            assertTrue(
                style.enterScaleYStiffness > style.enterScaleXStiffness,
                "Vertical swell should lead horizontal spread slightly",
            )
            assertTrue(style.exitTargetScaleX in 0.75f..0.95f)
            assertTrue(style.exitTargetScaleY in 0.6f..0.9f)
        }
        assertTrue(ComposerDropletStyle.CAPSULE.enterInitialScaleY < ComposerDropletStyle.PANEL.enterInitialScaleY)
    }

    @Test
    fun paddedTransformOriginMapsVisualPivotIntoBleedLayerCoordinates() {
        // Visual panel 200x100 with 20px shadow bleed on all sides -> layer is 240x140.
        // Bottom-center visual pivot (0.5, 1.0) maps to (120 / 240 = 0.5, 120 / 140 = 0.8571...).
        val bottomCenter = ComposerDropletSpec.computePaddedTransformOrigin(
            layerWidthPx = 240f,
            layerHeightPx = 140f,
            bleedPx = 20f,
            pivotX = 0.5f,
            pivotY = 1f,
        )
        assertEquals(0.5f, bottomCenter.pivotFractionX, 0.0001f)
        assertEquals(120f / 140f, bottomCenter.pivotFractionY, 0.0001f)

        // Bottom-right visual pivot (1.0, 1.0) maps to (220 / 240, 120 / 140).
        val bottomRight = ComposerDropletSpec.computePaddedTransformOrigin(
            layerWidthPx = 240f,
            layerHeightPx = 140f,
            bleedPx = 20f,
            pivotX = 1f,
            pivotY = 1f,
        )
        assertEquals(220f / 240f, bottomRight.pivotFractionX, 0.0001f)
        assertEquals(120f / 140f, bottomRight.pivotFractionY, 0.0001f)

        // Zero bleed preserves exact visual pivot.
        val unpadded = ComposerDropletSpec.computePaddedTransformOrigin(
            layerWidthPx = 200f,
            layerHeightPx = 100f,
            bleedPx = 0f,
            pivotX = 0.84f,
            pivotY = 1f,
        )
        assertEquals(0.84f, unpadded.pivotFractionX, 0.0001f)
        assertEquals(1f, unpadded.pivotFractionY, 0.0001f)
    }

    @Test
    fun expandConstraintsForShadowBleedPreservesBoundedAndUnboundedSemantics() {
        val fixedWidth = Constraints(minWidth = 320, maxWidth = 320, minHeight = 0, maxHeight = 600)
        val expanded = ComposerDropletSpec.expandConstraintsForShadowBleed(fixedWidth, bleedPx = 20)
        assertEquals(360, expanded.minWidth)
        assertEquals(360, expanded.maxWidth)
        assertEquals(0, expanded.minHeight)
        assertEquals(640, expanded.maxHeight)

        val wrapContent = Constraints(minWidth = 0, maxWidth = 500, minHeight = 0, maxHeight = Constraints.Infinity)
        val expandedWrap = ComposerDropletSpec.expandConstraintsForShadowBleed(wrapContent, bleedPx = 16)
        assertEquals(0, expandedWrap.minWidth)
        assertEquals(532, expandedWrap.maxWidth)
        assertEquals(0, expandedWrap.minHeight)
        assertEquals(Constraints.Infinity, expandedWrap.maxHeight)

        assertEquals(fixedWidth, ComposerDropletSpec.expandConstraintsForShadowBleed(fixedWidth, bleedPx = 0))
    }

    @Test
    fun messageEnterTransitionControllerReportsNoActiveReplyTransitionWhenIdle() {
        val controller = MessageEnterTransitionController()
        assertFalse(controller.hasActiveReplyTransition)
    }
}
