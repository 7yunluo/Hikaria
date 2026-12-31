// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.ui.menu.MessageMenuPlacementRegion
import im.yunluo7.hikaria.ui.screens.FocusedOverlayTouchAction
import im.yunluo7.hikaria.ui.screens.buildClampedFingerAnchorRectInRoot
import im.yunluo7.hikaria.ui.screens.canShowAndroidMessageReactions
import im.yunluo7.hikaria.ui.screens.computeAndroidMessageMenuPlacement
import im.yunluo7.hikaria.ui.screens.computeAndroidTextSelectionBarPlacement
import im.yunluo7.hikaria.ui.screens.extractAndroidSelectedText
import im.yunluo7.hikaria.ui.screens.isEntireAndroidSelectableTextSelected
import im.yunluo7.hikaria.ui.screens.resolveFocusedOverlayTouchAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidMessageContextMenuTest {

    @Test
    fun longPressedImageKeepsReactionAboveAndMenuCompletelyBelowImage() {
        val placement = computeAndroidMessageMenuPlacement(
            overlayWidth = 412,
            overlayHeight = 860,
            bubbleLeft = 56,
            bubbleTop = 240,
            bubbleRight = 320,
            bubbleBottom = 520,
            pressX = 190,
            pressY = 380,
            reactionW = 286,
            reactionH = 46,
            menuW = 216,
            menuH = 300,
            isSelf = false,
            sidePadPx = 12,
            marginPx = 8,
            gapPx = 10,
        )

        assertEquals(MessageMenuPlacementRegion.BELOW, placement.menuRegion)
        assertTrue(placement.reactionAbove)
        assertFalse(placement.menuAbove)
        val effTop = 240 + placement.focusShiftY
        val effBottom = 520 + placement.focusShiftY
        assertTrue(placement.reactionY + 46 <= effTop - 10)
        assertTrue(placement.menuY >= effBottom + 10)
        assertTrue(placement.pushAbovePx > 0)
        assertTrue(placement.pushBelowPx > 0)
    }

    @Test
    fun fingerAnchorRectClampsGracefullyNearPanelEdge() {
        val anchor = buildClampedFingerAnchorRectInRoot(
            originLeft = 0f,
            originTop = 24f,
            pressX = 180,
            pressY = 350,
            panelX = 72,
            panelY = 540,
            panelW = 216,
            panelH = 260,
            radiusPx = 16f,
            maxHorizontalOffsetPx = 28f,
            maxVerticalOffsetPx = 28f,
        )

        assertEquals(180f, anchor.center.x, 0.01f)
        // Clamped within 28px above panelY (540 - 28 = 512) plus originTop (24) = 536
        assertEquals(536f, anchor.center.y, 0.01f)
    }

    @Test
    fun focusedOverlayTouchActionRoutesMenuFocusedTextAndOutsideCorrectly() {
        val textBounds = Rect(60f, 300f, 300f, 400f)
        val bubbleBounds = Rect(48f, 200f, 312f, 420f)

        assertEquals(
            FocusedOverlayTouchAction.PASS_TO_MENU,
            resolveFocusedOverlayTouchAction(
                pointerInRoot = Offset(100f, 500f),
                isReactionExpanded = false,
                hitsMenuSurface = true,
                hasSelectableFocusedText = true,
                selectableTextBoundsInRoot = textBounds,
                focusedBubbleBoundsInRoot = bubbleBounds,
                textTolerancePx = 14f,
                bubbleFallbackTolerancePx = 8f,
            ),
        )

        assertEquals(
            FocusedOverlayTouchAction.PASS_TO_FOCUSED_TEXT,
            resolveFocusedOverlayTouchAction(
                pointerInRoot = Offset(180f, 350f),
                isReactionExpanded = false,
                hitsMenuSurface = false,
                hasSelectableFocusedText = true,
                selectableTextBoundsInRoot = textBounds,
                focusedBubbleBoundsInRoot = bubbleBounds,
                textTolerancePx = 14f,
                bubbleFallbackTolerancePx = 8f,
            ),
        )

        // Photo region above the caption in a media-with-caption bubble dismisses cleanly.
        assertEquals(
            FocusedOverlayTouchAction.CONSUME_AND_DISMISS,
            resolveFocusedOverlayTouchAction(
                pointerInRoot = Offset(180f, 230f),
                isReactionExpanded = false,
                hitsMenuSurface = false,
                hasSelectableFocusedText = true,
                selectableTextBoundsInRoot = textBounds,
                focusedBubbleBoundsInRoot = bubbleBounds,
                textTolerancePx = 14f,
                bubbleFallbackTolerancePx = 8f,
            ),
        )

        // Expanded reaction picker dismisses when tapping outside it, even over the bubble.
        assertEquals(
            FocusedOverlayTouchAction.CONSUME_AND_DISMISS,
            resolveFocusedOverlayTouchAction(
                pointerInRoot = Offset(180f, 350f),
                isReactionExpanded = true,
                hitsMenuSurface = false,
                hasSelectableFocusedText = true,
                selectableTextBoundsInRoot = textBounds,
                focusedBubbleBoundsInRoot = bubbleBounds,
                textTolerancePx = 14f,
                bubbleFallbackTolerancePx = 8f,
            ),
        )

        // Non-text focused messages (e.g. pure photo or sticker) dismiss on tap anywhere outside menu.
        assertEquals(
            FocusedOverlayTouchAction.CONSUME_AND_DISMISS,
            resolveFocusedOverlayTouchAction(
                pointerInRoot = Offset(180f, 350f),
                isReactionExpanded = false,
                hitsMenuSurface = false,
                hasSelectableFocusedText = false,
                selectableTextBoundsInRoot = null,
                focusedBubbleBoundsInRoot = bubbleBounds,
                textTolerancePx = 14f,
                bubbleFallbackTolerancePx = 8f,
            ),
        )
    }

    @Test
    fun textSelectionBarPrefersAboveFocusedBubbleAndClearsHandlesWhenBelow() {
        val above = computeAndroidTextSelectionBarPlacement(
            overlayWidth = 412,
            overlayHeight = 860,
            effectiveBubbleLeft = 60,
            effectiveBubbleTop = 260,
            effectiveBubbleRight = 320,
            effectiveBubbleBottom = 420,
            barW = 160,
            barH = 44,
            sidePadPx = 12,
            marginPx = 8,
            gapPx = 10,
            handleClearancePx = 42,
        )
        assertTrue(above.aboveBubble)
        assertEquals(260 - 10 - 44, above.y)
        assertEquals(190 - 80, above.x)

        val below = computeAndroidTextSelectionBarPlacement(
            overlayWidth = 412,
            overlayHeight = 860,
            effectiveBubbleLeft = 60,
            effectiveBubbleTop = 20,
            effectiveBubbleRight = 320,
            effectiveBubbleBottom = 300,
            barW = 160,
            barH = 44,
            sidePadPx = 12,
            marginPx = 8,
            gapPx = 10,
            handleClearancePx = 42,
        )
        assertFalse(below.aboveBubble)
        assertEquals(300 + 10 + 42, below.y)

        val clampedTop = computeAndroidTextSelectionBarPlacement(
            overlayWidth = 412,
            overlayHeight = 860,
            effectiveBubbleLeft = 60,
            effectiveBubbleTop = 12,
            effectiveBubbleRight = 320,
            effectiveBubbleBottom = 830,
            barW = 160,
            barH = 44,
            sidePadPx = 12,
            marginPx = 8,
            gapPx = 10,
            handleClearancePx = 42,
        )
        assertTrue(clampedTop.aboveBubble)
        assertEquals(8, clampedTop.y)
    }

    @Test
    fun selectedTextExtractionAndFullSelectionDetectionWorkAcrossBlocks() {
        assertNull(extractAndroidSelectedText(emptyList()))
        assertNull(extractAndroidSelectedText(listOf("")))
        assertEquals("hello\nworld", extractAndroidSelectedText(listOf("hello", "world")))
        assertTrue(isEntireAndroidSelectableTextSelected("hello\nworld", listOf("hello", "world")))
        assertFalse(isEntireAndroidSelectableTextSelected("hello", listOf("hello", "world")))
        assertFalse(isEntireAndroidSelectableTextSelected("", listOf("hello")))
    }

    @Test
    fun aiAssistantRoomSuppressesAndroidMessageReactions() {
        val aiMsg = Message(
            id = "ai_a_1",
            roomId = AiAssistantIds.PRIMARY_ROOM_ID,
            senderId = AiAssistantIds.PRIMARY_ROOM_ID,
            username = "Hikaria 助手",
            content = "你好",
            timestamp = "12:00",
            time = 1000L,
            isSelf = false,
            isMarkdown = true,
        )

        assertFalse(
            canShowAndroidMessageReactions(
                isGroup = true,
                message = aiMsg,
                canSetMessageReaction = true,
                isAiAssistantRoom = true,
            ),
        )
    }
}
