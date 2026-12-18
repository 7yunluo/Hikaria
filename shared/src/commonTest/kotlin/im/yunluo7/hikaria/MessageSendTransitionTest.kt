// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.ui.geometry.Rect
import im.yunluo7.hikaria.ui.animation.MessageSendTransitionSpec
import im.yunluo7.hikaria.ui.animation.isFreshOutgoingMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MessageSendTransitionTest {

    private fun assertNear(expected: Float, actual: Float, eps: Float = 1e-3f) {
        assertTrue(kotlin.math.abs(expected - actual) <= eps, "expected $expected but was $actual")
    }

    @Test
    fun textFrameBoundariesAndClamping() {
        val start = MessageSendTransitionSpec.computeTextFrame(0f)
        assertNear(0f, start.progressX)
        assertNear(0f, start.progressY)
        assertNear(0f, start.alphaProgress)
        assertNear(1f, start.sendButtonFadeAlpha)

        val end = MessageSendTransitionSpec.computeTextFrame(1f)
        assertNear(1f, end.progressX)
        assertNear(1f, end.progressY)
        assertNear(1f, end.alphaProgress)
        assertNear(0f, end.sendButtonFadeAlpha)
        assertNear(1f, end.composerFieldAlpha)

        assertEquals(start, MessageSendTransitionSpec.computeTextFrame(-3f))
        assertEquals(end, MessageSendTransitionSpec.computeTextFrame(7f))
    }

    @Test
    fun textFrameHorizontalLeadsVerticalAndAlphaSaturatesAt40Percent() {
        val mid = MessageSendTransitionSpec.computeTextFrame(0.25f)
        assertTrue(mid.progressX > mid.progressY, "X ${mid.progressX} should lead Y ${mid.progressY}")
        assertNear(0.625f, mid.alphaProgress)

        val saturated = MessageSendTransitionSpec.computeTextFrame(0.4f)
        assertNear(1f, saturated.alphaProgress)
        assertNear(0f, saturated.sendButtonFadeAlpha)
        assertNear(0f, MessageSendTransitionSpec.computeTextFrame(0.9f).sendButtonFadeAlpha)
    }

    @Test
    fun voiceFrameBoundaries() {
        val start = MessageSendTransitionSpec.computeVoiceFrame(0f)
        assertNear(0f, start.progressX)
        assertNear(0f, start.progressY)
        assertNear(0f, start.hideWavesProgress)

        val mid = MessageSendTransitionSpec.computeVoiceFrame(0.25f)
        assertTrue(mid.progressX > mid.progressY)

        assertNear(1f, MessageSendTransitionSpec.computeVoiceFrame(0.6f).hideWavesProgress)
        assertNear(1f, MessageSendTransitionSpec.computeVoiceFrame(1f).progressX)
        assertNear(1f, MessageSendTransitionSpec.computeVoiceFrame(1f).progressY)
        assertNear(1f, MessageSendTransitionSpec.computeVoiceFrame(9f).hideWavesProgress)
    }

    @Test
    fun bubbleRectStartMidEndInvariants() {
        val fromText = Rect(60f, 900f, 400f, 940f)
        val fromInput = Rect(20f, 880f, 700f, 960f)
        val toBubble = Rect(300f, 700f, 700f, 760f)
        val toText = Rect(311f, 707f, 683f, 753f)

        val end = MessageSendTransitionSpec.computeBubbleRect(
            fromText, fromInput, toBubble, toText,
            MessageSendTransitionSpec.computeTextFrame(1f), 2f,
        )
        assertNear(toBubble.left, end.left)
        assertNear(toBubble.right, end.right)
        assertNear(toBubble.top, end.top)
        assertNear(toBubble.bottom, end.bottom)

        val start = MessageSendTransitionSpec.computeBubbleRect(
            fromText, fromInput, toBubble, toText,
            MessageSendTransitionSpec.computeTextFrame(0f), 2f,
        )
        assertNear(toBubble.left + (fromText.left - toText.left), start.left)
        assertNear(toBubble.right + 8f, start.right)
        assertNear(fromInput.top, start.top)
        assertNear(fromInput.bottom, start.bottom)

        val mid = MessageSendTransitionSpec.computeBubbleRect(
            fromText, fromInput, toBubble, toText,
            MessageSendTransitionSpec.computeTextFrame(0.5f), 2f,
        )
        assertTrue(mid.right > mid.left && mid.bottom > mid.top)
    }

    @Test
    fun bubbleRectNeverInverts() {
        val rect = MessageSendTransitionSpec.computeBubbleRect(
            fromTextRect = Rect(900f, 10f, 950f, 20f),
            fromInputRect = Rect(0f, 10f, 5f, 12f),
            toBubbleRect = Rect(0f, 0f, 2f, 1f),
            toTextRect = Rect(0f, 0f, 1f, 1f),
            frame = MessageSendTransitionSpec.computeTextFrame(0f),
            density = 2f,
        )
        assertTrue(rect.right > rect.left)
        assertTrue(rect.bottom > rect.top)
    }

    @Test
    fun textFlyEligibility() {
        assertFalse(MessageSendTransitionSpec.shouldUseTextFlyTransition(""))
        assertFalse(MessageSendTransitionSpec.shouldUseTextFlyTransition("   "))
        assertTrue(MessageSendTransitionSpec.shouldUseTextFlyTransition("你好，Hikaria"))

        val tenLines = (1..10).joinToString("\n") { "line $it" }
        val elevenLines = (1..11).joinToString("\n") { "line $it" }
        assertTrue(MessageSendTransitionSpec.shouldUseTextFlyTransition(tenLines))
        assertFalse(MessageSendTransitionSpec.shouldUseTextFlyTransition(elevenLines))

        assertFalse(MessageSendTransitionSpec.shouldUseTextFlyTransition("a".repeat(501)))
        assertTrue(MessageSendTransitionSpec.shouldUseTextFlyTransition("a".repeat(500)))
    }

    @Test
    fun standaloneFaceIsRejectedButMixedTextAccepted() {
        assertFalse(MessageSendTransitionSpec.shouldUseTextFlyTransition("[Face: 14]"))
        assertTrue(MessageSendTransitionSpec.shouldUseTextFlyTransition("hi [Face: 14]"))
        assertFalse(MessageSendTransitionSpec.shouldUseTextFlyTransition("❤️", animatedEmojiEnabled = true))
        assertTrue(MessageSendTransitionSpec.shouldUseTextFlyTransition("❤️", animatedEmojiEnabled = false))
        assertTrue(MessageSendTransitionSpec.shouldUseTextFlyTransition("hi ❤️", animatedEmojiEnabled = true))
    }

    @Test
    fun freshOutgoingMessageDetection() {
        assertTrue(isFreshOutgoingMessage("pending-1", isSelf = true, messageTimeMs = 10_000L, nowMs = 10_500L))
        assertFalse(isFreshOutgoingMessage("pending-1", isSelf = true, messageTimeMs = 1_000L, nowMs = 10_500L))
        assertFalse(isFreshOutgoingMessage("12345", isSelf = true, messageTimeMs = 10_000L, nowMs = 10_100L))
        assertFalse(isFreshOutgoingMessage("pending-1", isSelf = false, messageTimeMs = 10_000L, nowMs = 10_100L))
    }

    @Test
    fun resolveTargetTextRectNeverReturnsNegativeDimensions() {
        val narrowBubble = Rect(0f, 0f, 10f, 8f)
        val fallback = MessageSendTransitionSpec.resolveTargetTextRect(
            toBubble = narrowBubble,
            reportedText = null,
            replyRect = null,
            density = 3f,
        )
        assertTrue(fallback.width >= 0f)
        assertTrue(fallback.height >= 0f)

        val zeroBubbleFallback = MessageSendTransitionSpec.resolveTargetTextRect(
            toBubble = Rect.Zero,
            reportedText = null,
            replyRect = null,
            density = 3f,
        )
        assertTrue(zeroBubbleFallback.width >= 0f)
        assertTrue(zeroBubbleFallback.height >= 0f)

        val overlapped = MessageSendTransitionSpec.resolveTargetTextRect(
            toBubble = Rect(0f, 0f, 200f, 60f),
            reportedText = Rect(10f, 20f, 120f, 40f),
            replyRect = Rect(10f, 10f, 120f, 50f),
            density = 2f,
        )
        assertTrue(overlapped.width >= 0f)
        assertTrue(overlapped.height >= 0f)
    }
}
