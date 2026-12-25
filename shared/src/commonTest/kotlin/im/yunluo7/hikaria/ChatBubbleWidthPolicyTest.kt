// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ui.components.ChatBubbleWidthPolicy
import im.yunluo7.hikaria.ui.components.ChatBubbleWidthProfile
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ChatBubbleWidthPolicyTest {

    private fun assertNear(expected: Float, actual: Float, eps: Float = 1e-3f) {
        assertTrue(abs(expected - actual) <= eps, "expected $expected but was $actual")
    }

    @Test
    fun mobilePhonePortraitPreservesFortyDpOppositeMarginAndInnerTextWidth() {
        val bubblePaddingDp = 28f // start 11dp + end 17dp (includes 6dp tail)
        val phoneWidths = listOf(360f, 393f, 412f, 430f, 448f, 460f)
        for (paneWidth in phoneWidths) {
            val noAvatar = ChatBubbleWidthPolicy.computeMaxBubbleWidthDp(
                paneWidthDp = paneWidth,
                profile = ChatBubbleWidthProfile.MOBILE,
                ownSideEdgePaddingDp = 12f,
                ownSideOccupiedDp = 0f,
            )
            assertNear(paneWidth - 52f, noAvatar)
            assertNear(paneWidth - 80f, noAvatar - bubblePaddingDp)

            val withAvatar = ChatBubbleWidthPolicy.computeMaxBubbleWidthDp(
                paneWidthDp = paneWidth,
                profile = ChatBubbleWidthProfile.MOBILE,
                ownSideEdgePaddingDp = 12f,
                ownSideOccupiedDp = 38f,
            )
            assertNear(paneWidth - 90f, withAvatar)
            assertNear(40f, paneWidth - 12f - 38f - withAvatar)
        }
    }

    @Test
    fun mobileWidePaneScalesSmoothlyUpToTabletCeiling() {
        val foldable = ChatBubbleWidthPolicy.computeMaxBubbleWidthDp(
            paneWidthDp = 520f,
            profile = ChatBubbleWidthProfile.MOBILE,
            ownSideEdgePaddingDp = 12f,
            ownSideOccupiedDp = 0f,
        )
        assertNear(438f, foldable)

        val tabletNoAvatar = ChatBubbleWidthPolicy.computeMaxBubbleWidthDp(
            paneWidthDp = 760f,
            profile = ChatBubbleWidthProfile.MOBILE,
            ownSideEdgePaddingDp = 12f,
            ownSideOccupiedDp = 0f,
        )
        assertNear(ChatBubbleWidthPolicy.MOBILE_BASE_MAX_BUBBLE_WIDTH_DP, tabletNoAvatar)

        val tabletLargeFont = ChatBubbleWidthPolicy.computeMaxBubbleWidthDp(
            paneWidthDp = 900f,
            profile = ChatBubbleWidthProfile.MOBILE,
            ownSideEdgePaddingDp = 12f,
            ownSideOccupiedDp = 0f,
            fontSizeSp = 22f,
        )
        assertNear(
            ChatBubbleWidthPolicy.MOBILE_BASE_MAX_BUBBLE_WIDTH_DP * ChatBubbleWidthPolicy.MOBILE_MAX_FONT_SCALE,
            tabletLargeFont,
        )
    }

    @Test
    fun desktopWidthsAdaptFromDialogsToWideWindows() {
        val screenshotDialog = ChatBubbleWidthPolicy.computeMaxBubbleWidthDp(
            paneWidthDp = 544f,
            profile = ChatBubbleWidthProfile.DESKTOP,
            ownSideEdgePaddingDp = 10f,
            ownSideOccupiedDp = 0f,
        )
        assertNear(438f, screenshotDialog)

        val forwardDialog = ChatBubbleWidthPolicy.computeMaxBubbleWidthDp(
            paneWidthDp = 644f,
            profile = ChatBubbleWidthProfile.DESKTOP,
            ownSideEdgePaddingDp = 10f,
            ownSideOccupiedDp = 38f,
        )
        assertNear(450f, forwardDialog)

        val standardDesktop = ChatBubbleWidthPolicy.computeMaxBubbleWidthDp(
            paneWidthDp = 1000f,
            profile = ChatBubbleWidthProfile.DESKTOP,
            ownSideEdgePaddingDp = 10f,
            ownSideOccupiedDp = 38f,
        )
        assertNear(ChatBubbleWidthPolicy.DESKTOP_BASE_MAX_BUBBLE_WIDTH_DP, standardDesktop)

        val ultrawideDesktop = ChatBubbleWidthPolicy.computeMaxBubbleWidthDp(
            paneWidthDp = 1600f,
            profile = ChatBubbleWidthProfile.DESKTOP,
            ownSideEdgePaddingDp = 10f,
            ownSideOccupiedDp = 0f,
        )
        assertNear(ChatBubbleWidthPolicy.DESKTOP_BASE_MAX_BUBBLE_WIDTH_DP, ultrawideDesktop)

        val smallerFontDoesNotShrinkCeiling = ChatBubbleWidthPolicy.computeMaxBubbleWidthDp(
            paneWidthDp = 1200f,
            profile = ChatBubbleWidthProfile.DESKTOP,
            ownSideEdgePaddingDp = 10f,
            ownSideOccupiedDp = 0f,
            fontSizeSp = 12f,
        )
        assertNear(ChatBubbleWidthPolicy.DESKTOP_BASE_MAX_BUBBLE_WIDTH_DP, smallerFontDoesNotShrinkCeiling)
    }

    @Test
    fun widthCurveIsStrictlyNonDecreasingAcrossAllPaneSizes() {
        for (profile in ChatBubbleWidthProfile.entries) {
            val edgePad = if (profile == ChatBubbleWidthProfile.MOBILE) 12f else 10f
            for (ownOccupied in listOf(0f, 38f, 68f)) {
                var prev = 0f
                for (w in 200..1600 step 4) {
                    val cur = ChatBubbleWidthPolicy.computeMaxBubbleWidthDp(
                        paneWidthDp = w.toFloat(),
                        profile = profile,
                        ownSideEdgePaddingDp = edgePad,
                        ownSideOccupiedDp = ownOccupied,
                    )
                    assertTrue(
                        cur >= prev - 1e-4f,
                        "Non-monotonic width for $profile (own=$ownOccupied) at $w dp: $cur < $prev",
                    )
                    val hardCap = (w.toFloat() - edgePad * 2f - ownOccupied).coerceAtLeast(0f)
                    assertTrue(cur <= hardCap + 1e-4f, "Exceeded row capacity at $w dp: $cur > $hardCap")
                    prev = cur
                }
            }
        }
    }

    @Test
    fun nonFiniteAndZeroPaneWidthsFallBackSafely() {
        for (profile in ChatBubbleWidthProfile.entries) {
            val expected = ChatBubbleWidthPolicy.fallbackMaxBubbleWidthDp(profile)
            assertNear(expected, ChatBubbleWidthPolicy.computeMaxBubbleWidthDp(0f, profile, 12f))
            assertNear(expected, ChatBubbleWidthPolicy.computeMaxBubbleWidthDp(-50f, profile, 12f))
            assertNear(expected, ChatBubbleWidthPolicy.computeMaxBubbleWidthDp(Float.NaN, profile, 12f))
            assertNear(expected, ChatBubbleWidthPolicy.computeMaxBubbleWidthDp(Float.POSITIVE_INFINITY, profile, 12f))
        }
    }

    @Test
    fun mediaCaptionMaxWidthPreventsDeadSpaceBesideFlushPhotosAndAllowsStickersToExpand() {
        // Landscape photo (520px = 260dp @ 2x) on wide desktop (1200px = 600dp @ 2x): flush at 520px
        assertEquals(
            520,
            ChatBubbleWidthPolicy.computeMediaCaptionMaxWidthPx(
                mediaWidthPx = 520,
                maxBubbleContentWidthPx = 1200,
                minCaptionWidthPx = 520,
                allowExpandBeyondMedia = false,
            ),
        )
        // Narrow portrait photo (280px = 140dp @ 2x) on wide desktop: allows caption up to 520px (260dp)
        assertEquals(
            520,
            ChatBubbleWidthPolicy.computeMediaCaptionMaxWidthPx(
                mediaWidthPx = 280,
                maxBubbleContentWidthPx = 1200,
                minCaptionWidthPx = 520,
                allowExpandBeyondMedia = false,
            ),
        )
        // Padded sticker + long text: allowed to use full bubble width
        assertEquals(
            1200,
            ChatBubbleWidthPolicy.computeMediaCaptionMaxWidthPx(
                mediaWidthPx = 272,
                maxBubbleContentWidthPx = 1200,
                minCaptionWidthPx = 520,
                allowExpandBeyondMedia = true,
            ),
        )
        // Narrow viewport smaller than floor clamps cleanly to available bubble width
        assertEquals(
            420,
            ChatBubbleWidthPolicy.computeMediaCaptionMaxWidthPx(
                mediaWidthPx = 280,
                maxBubbleContentWidthPx = 420,
                minCaptionWidthPx = 520,
                allowExpandBeyondMedia = false,
            ),
        )
    }
}
