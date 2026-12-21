// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ui.menu.MessageFocusController
import im.yunluo7.hikaria.ui.menu.MessageFocusMenuRequest
import im.yunluo7.hikaria.ui.menu.MessageMenuHorizontalAnchorMode
import im.yunluo7.hikaria.ui.menu.MessageMenuPlacementRegion
import im.yunluo7.hikaria.ui.menu.buildClampedPointerAnchorRectInRoot
import im.yunluo7.hikaria.ui.menu.computeMessageFocusMenuPlacement
import im.yunluo7.hikaria.ui.menu.computeMessageMenuMaxHeightBudget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MessageFocusAvoidanceTest {

    private fun assertNoRectOverlap(
        ax1: Int,
        ay1: Int,
        ax2: Int,
        ay2: Int,
        bx1: Int,
        by1: Int,
        bx2: Int,
        by2: Int,
        label: String,
    ) {
        val overlapsX = ax1 < bx2 && ax2 > bx1
        val overlapsY = ay1 < by2 && ay2 > by1
        assertFalse(
            overlapsX && overlapsY,
            "$label overlapped: A=($ax1,$ay1,$ax2,$ay2) vs B=($bx1,$by1,$bx2,$by2)",
        )
    }

    @Test
    fun mobileImageLongPressAvoidsCoveringImageWithReactionAboveAndMenuBelow() {
        val placement = computeMessageFocusMenuPlacement(
            MessageFocusMenuRequest(
                overlayWidth = 400,
                overlayHeight = 840,
                bubbleLeft = 52,
                bubbleTop = 260,
                bubbleRight = 310,
                bubbleBottom = 560, // 300px tall image
                pointerX = 180,
                pointerY = 400,
                reactionW = 286,
                reactionH = 46,
                menuW = 216,
                menuH = 300,
                isSelf = false,
                sidePadPx = 12,
                marginPx = 8,
                gapPx = 10,
                pushBreathingPx = 12,
                minScrollableMenuHeightPx = 180,
                horizontalAnchorMode = MessageMenuHorizontalAnchorMode.CENTER_ON_POINTER,
                preferSideForTallOrBottom = false,
            ),
        )

        assertEquals(MessageMenuPlacementRegion.BELOW, placement.menuRegion)
        assertTrue(placement.reactionAbove)
        assertFalse(placement.menuAbove)
        // Reaction bar sits strictly above the shifted image
        assertTrue(placement.reactionY + 46 <= placement.effectiveBubbleTop - 10)
        // Action menu sits strictly below the shifted image — zero pixels covered!
        assertTrue(placement.menuY >= placement.effectiveBubbleBottom + 10)
        assertNoRectOverlap(
            52,
            placement.effectiveBubbleTop,
            310,
            placement.effectiveBubbleBottom,
            placement.menuX,
            placement.menuY,
            placement.menuX + 216,
            placement.menuY + placement.menuMaxHeight,
            "Mobile image vs menu",
        )
        // Both neighbors above and below are pushed out of the way
        assertTrue(placement.pushAbovePx > 0)
        assertTrue(placement.pushBelowPx > 0)
    }

    @Test
    fun mobileBottomMessageLiftsUpToKeepReactionAboveAndMenuBelow() {
        val placement = computeMessageFocusMenuPlacement(
            MessageFocusMenuRequest(
                overlayWidth = 400,
                overlayHeight = 820,
                bubbleLeft = 120,
                bubbleTop = 680,
                bubbleRight = 380,
                bubbleBottom = 735,
                pointerX = 260,
                pointerY = 708,
                reactionW = 286,
                reactionH = 46,
                menuW = 216,
                menuH = 300,
                isSelf = true,
                sidePadPx = 12,
                marginPx = 8,
                gapPx = 10,
                horizontalAnchorMode = MessageMenuHorizontalAnchorMode.CENTER_ON_POINTER,
                preferSideForTallOrBottom = false,
            ),
        )

        assertEquals(MessageMenuPlacementRegion.BELOW, placement.menuRegion)
        assertTrue(placement.focusShiftY < 0, "Expected bottom bubble to lift up, got ${placement.focusShiftY}")
        assertTrue(placement.reactionY >= 8)
        assertTrue(placement.reactionY + 46 <= placement.effectiveBubbleTop - 10)
        assertTrue(placement.menuY >= placement.effectiveBubbleBottom + 10)
        assertTrue(placement.menuY + placement.menuMaxHeight <= 820 - 8)
        // Neighbors above must push up at least past the lifted reaction bar
        assertTrue(680 - placement.pushAbovePx <= placement.reactionY)
    }

    @Test
    fun mobileTopMessageNudgesDownSoReactionBarStaysInsideSafeTop() {
        val placement = computeMessageFocusMenuPlacement(
            MessageFocusMenuRequest(
                overlayWidth = 400,
                overlayHeight = 820,
                bubbleLeft = 52,
                bubbleTop = 20,
                bubbleRight = 260,
                bubbleBottom = 80,
                pointerX = 140,
                pointerY = 50,
                reactionW = 286,
                reactionH = 46,
                menuW = 216,
                menuH = 260,
                isSelf = false,
                sidePadPx = 12,
                marginPx = 8,
                gapPx = 10,
                horizontalAnchorMode = MessageMenuHorizontalAnchorMode.CENTER_ON_POINTER,
                preferSideForTallOrBottom = false,
            ),
        )

        assertEquals(MessageMenuPlacementRegion.BELOW, placement.menuRegion)
        assertTrue(placement.focusShiftY > 0, "Expected top bubble to nudge down, got ${placement.focusShiftY}")
        assertTrue(placement.reactionY >= 8)
        assertEquals(placement.effectiveBubbleTop - 10 - 46, placement.reactionY)
        assertEquals(placement.effectiveBubbleBottom + 10, placement.menuY)
    }

    @Test
    fun mobileVeryTallPortraitImageReceivesScrollableNonOverlappingBudget() {
        val budget = computeMessageMenuMaxHeightBudget(
            overlayWidth = 400,
            overlayHeight = 820,
            bubbleLeft = 52,
            bubbleTop = 180,
            bubbleRight = 320,
            bubbleBottom = 620, // 440px tall portrait image
            reactionH = 46,
            estimatedMenuW = 216,
            sidePadPx = 12,
            marginPx = 8,
            gapPx = 10,
            minScrollableMenuHeightPx = 180,
            enableFocusShift = true,
        )
        // 804 available - 56 reactionSpace - 440 image - 10 gap = 298px clean space below image
        assertEquals(298, budget)

        val placement = computeMessageFocusMenuPlacement(
            MessageFocusMenuRequest(
                overlayWidth = 400,
                overlayHeight = 820,
                bubbleLeft = 52,
                bubbleTop = 180,
                bubbleRight = 320,
                bubbleBottom = 620,
                pointerX = 190,
                pointerY = 390,
                reactionW = 286,
                reactionH = 46,
                menuW = 216,
                menuH = budget,
                isSelf = false,
                sidePadPx = 12,
                marginPx = 8,
                gapPx = 10,
                minScrollableMenuHeightPx = 180,
                horizontalAnchorMode = MessageMenuHorizontalAnchorMode.CENTER_ON_POINTER,
                preferSideForTallOrBottom = false,
            ),
        )

        assertEquals(MessageMenuPlacementRegion.BELOW, placement.menuRegion)
        assertTrue(placement.menuY >= placement.effectiveBubbleBottom + 10)
        assertTrue(placement.menuY + placement.menuMaxHeight <= 820 - 8)
    }

    @Test
    fun desktopShortBubblePlacesReactionAboveAndMenuBelowFromCursorX() {
        val placement = computeMessageFocusMenuPlacement(
            MessageFocusMenuRequest(
                overlayWidth = 1000,
                overlayHeight = 800,
                bubbleLeft = 80,
                bubbleTop = 260,
                bubbleRight = 340,
                bubbleBottom = 316,
                pointerX = 210,
                pointerY = 290,
                reactionW = 280,
                reactionH = 44,
                menuW = 204,
                menuH = 260,
                isSelf = false,
                sidePadPx = 10,
                marginPx = 8,
                gapPx = 10,
                horizontalAnchorMode = MessageMenuHorizontalAnchorMode.START_AT_POINTER,
                preferSideForTallOrBottom = true,
            ),
        )

        assertEquals(MessageMenuPlacementRegion.BELOW, placement.menuRegion)
        assertEquals(0, placement.focusShiftY)
        assertEquals(80, placement.reactionX)
        assertEquals(260 - 10 - 44, placement.reactionY)
        assertEquals(210, placement.menuX)
        assertEquals(316 + 10, placement.menuY)
        assertTrue(placement.pushAbovePx > 0)
        assertTrue(placement.pushBelowPx > 0)
    }

    @Test
    fun desktopTallImagePlacesMenuBesideImageWithoutObscuringImageOrReaction() {
        val incoming = computeMessageFocusMenuPlacement(
            MessageFocusMenuRequest(
                overlayWidth = 1000,
                overlayHeight = 800,
                bubbleLeft = 80,
                bubbleTop = 180,
                bubbleRight = 380,
                bubbleBottom = 560, // 380px tall image
                pointerX = 240,
                pointerY = 360,
                reactionW = 280,
                reactionH = 44,
                menuW = 204,
                menuH = 300,
                isSelf = false,
                sidePadPx = 10,
                marginPx = 8,
                gapPx = 10,
                horizontalAnchorMode = MessageMenuHorizontalAnchorMode.START_AT_POINTER,
                preferSideForTallOrBottom = true,
            ),
        )

        assertEquals(MessageMenuPlacementRegion.RIGHT, incoming.menuRegion)
        assertEquals(0, incoming.focusShiftY)
        assertEquals(380 + 10, incoming.menuX)
        assertTrue(incoming.reactionAbove)
        assertEquals(180 - 10 - 44, incoming.reactionY)
        assertNoRectOverlap(
            80,
            incoming.effectiveBubbleTop,
            380,
            incoming.effectiveBubbleBottom,
            incoming.menuX,
            incoming.menuY,
            incoming.menuX + 204,
            incoming.menuY + incoming.menuMaxHeight,
            "Desktop incoming image vs side menu",
        )
        assertNoRectOverlap(
            incoming.reactionX,
            incoming.reactionY,
            incoming.reactionX + 280,
            incoming.reactionY + 44,
            incoming.menuX,
            incoming.menuY,
            incoming.menuX + 204,
            incoming.menuY + incoming.menuMaxHeight,
            "Desktop reaction vs side menu",
        )

        val selfImg = computeMessageFocusMenuPlacement(
            MessageFocusMenuRequest(
                overlayWidth = 1000,
                overlayHeight = 800,
                bubbleLeft = 620,
                bubbleTop = 180,
                bubbleRight = 920,
                bubbleBottom = 560,
                pointerX = 760,
                pointerY = 360,
                reactionW = 280,
                reactionH = 44,
                menuW = 204,
                menuH = 300,
                isSelf = true,
                sidePadPx = 10,
                marginPx = 8,
                gapPx = 10,
                horizontalAnchorMode = MessageMenuHorizontalAnchorMode.START_AT_POINTER,
                preferSideForTallOrBottom = true,
            ),
        )

        assertEquals(MessageMenuPlacementRegion.LEFT, selfImg.menuRegion)
        assertEquals(620 - 10 - 204, selfImg.menuX)
        assertTrue(selfImg.menuPivotX >= 0.90f, "Left-side menu should pivot from right edge toward cursor")
    }

    @Test
    fun selectedTextModeDisablesBubbleAvoidanceAndFocusPush() {
        val placement = computeMessageFocusMenuPlacement(
            MessageFocusMenuRequest(
                overlayWidth = 1000,
                overlayHeight = 800,
                bubbleLeft = 100,
                bubbleTop = 200,
                bubbleRight = 400,
                bubbleBottom = 340,
                pointerX = 240,
                pointerY = 250,
                reactionW = 0,
                reactionH = 0,
                menuW = 204,
                menuH = 84,
                isSelf = false,
                sidePadPx = 10,
                marginPx = 8,
                gapPx = 10,
                horizontalAnchorMode = MessageMenuHorizontalAnchorMode.START_AT_POINTER,
                avoidBubble = false,
                enableFocusShift = false,
            ),
        )

        assertEquals(240, placement.menuX)
        assertEquals(250, placement.menuY)
        assertEquals(0, placement.focusShiftY)
        assertEquals(0, placement.pushAbovePx)
        assertEquals(0, placement.pushBelowPx)
    }

    @Test
    fun clampedPointerAnchorStaysNearPanelEdgeFacingPointer() {
        val anchor = buildClampedPointerAnchorRectInRoot(
            originLeft = 10f,
            originTop = 20f,
            pointerX = 200,
            pointerY = 300,
            panelX = 390,
            panelY = 320,
            panelW = 204,
            panelH = 260,
            radiusPx = 14f,
            maxHorizontalOffsetPx = 30f,
            maxVerticalOffsetPx = 30f,
        )

        // X is clamped to panelX - 30 = 360 (+ originLeft 10 = 370)
        assertEquals(370f, anchor.center.x)
        // Y is clamped to panelY - 30 = 290 <= 300 <= 610 -> stays 300 (+ originTop 20 = 320)
        assertEquals(320f, anchor.center.y)
    }

    @Test
    fun focusControllerComputesDirectionalPushAndCrispFocusedAlpha() {
        val controller = MessageFocusController()
        controller.beginFocus(messageKey = "m5", chronoIndex = 5)
        controller.updateTargets(focusShiftYPx = -80f, pushAbovePx = 140f, pushBelowPx = 220f)
        // At rest (progress == 0), all items have zero offset and alpha 1
        assertEquals(0f, controller.translationYForItem(4))
        assertEquals(0f, controller.translationYForItem(5))
        assertEquals(0f, controller.translationYForItem(6))
        assertEquals(1f, controller.alphaForItem(4))
        assertTrue(controller.isFocusedItem(5))
        assertFalse(controller.isFocusedItem(4))
    }
}
