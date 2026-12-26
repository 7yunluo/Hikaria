// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.ui.unit.Constraints
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.ui.media.DEFAULT_CHAT_MEDIA_PREVIEW_SCALE
import im.yunluo7.hikaria.ui.media.MAX_CHAT_MEDIA_PREVIEW_SCALE
import im.yunluo7.hikaria.ui.media.MIN_CHAT_MEDIA_PREVIEW_SCALE
import im.yunluo7.hikaria.ui.media.formatChatMediaPreviewScalePercent
import im.yunluo7.hikaria.ui.media.resolveConstrainedMediaSizePx
import im.yunluo7.hikaria.ui.media.sanitizeChatMediaPreviewScale
import im.yunluo7.hikaria.ui.media.snapChatMediaPreviewScale
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ChatMediaPreviewScaleTest {

    private fun assertNear(expected: Float, actual: Float, eps: Float = 1e-2f) {
        assertTrue(abs(expected - actual) <= eps, "expected $expected but was $actual")
    }

    @Test
    fun sanitizeAndSnapClampAndQuantizeToFivePercentSteps() {
        assertNear(DEFAULT_CHAT_MEDIA_PREVIEW_SCALE, sanitizeChatMediaPreviewScale(Float.NaN))
        assertNear(DEFAULT_CHAT_MEDIA_PREVIEW_SCALE, sanitizeChatMediaPreviewScale(Float.POSITIVE_INFINITY))
        assertNear(DEFAULT_CHAT_MEDIA_PREVIEW_SCALE, sanitizeChatMediaPreviewScale(Float.NEGATIVE_INFINITY))
        assertNear(MIN_CHAT_MEDIA_PREVIEW_SCALE, sanitizeChatMediaPreviewScale(0.10f))
        assertNear(MAX_CHAT_MEDIA_PREVIEW_SCALE, sanitizeChatMediaPreviewScale(2.50f))
        assertNear(0.85f, sanitizeChatMediaPreviewScale(0.85f))

        assertNear(DEFAULT_CHAT_MEDIA_PREVIEW_SCALE, snapChatMediaPreviewScale(Float.NaN))
        assertNear(0.50f, snapChatMediaPreviewScale(0.52f))
        assertNear(0.55f, snapChatMediaPreviewScale(0.53f))
        assertNear(1.00f, snapChatMediaPreviewScale(1.02f))
        assertNear(1.25f, snapChatMediaPreviewScale(1.24f))
        assertNear(1.50f, snapChatMediaPreviewScale(1.80f))
        assertNear(0.50f, snapChatMediaPreviewScale(0.10f))

        assertEquals(50, formatChatMediaPreviewScalePercent(0.20f))
        assertEquals(100, formatChatMediaPreviewScalePercent(1.0f))
        assertEquals(135, formatChatMediaPreviewScalePercent(1.35f))
        assertEquals(150, formatChatMediaPreviewScalePercent(2.20f))
    }

    @Test
    fun photoDisplaySizeScalesProportionallyAcrossAllScales() {
        val ratio = 16f / 9f
        val base = MessageVisualClassifier.computePhotoDisplaySize(ratio, previewScale = 1.0f)
        val half = MessageVisualClassifier.computePhotoDisplaySize(ratio, previewScale = 0.50f)
        val large = MessageVisualClassifier.computePhotoDisplaySize(ratio, previewScale = 1.50f)

        assertNear(base.widthDp * 0.5f, half.widthDp)
        assertNear(base.heightDp * 0.5f, half.heightDp)
        assertNear(base.widthDp * 1.5f, large.widthDp)
        assertNear(base.heightDp * 1.5f, large.heightDp)
        assertNear(ratio, half.widthDp / half.heightDp, eps = 0.02f)
        assertNear(ratio, large.widthDp / large.heightDp, eps = 0.02f)

        val portrait = 9f / 16f
        val portraitBase = MessageVisualClassifier.computePhotoDisplaySize(portrait, previewScale = 1.0f)
        val portraitHalf = MessageVisualClassifier.computePhotoDisplaySize(portrait, previewScale = 0.50f)
        val portraitLarge = MessageVisualClassifier.computePhotoDisplaySize(portrait, previewScale = 1.50f)
        assertNear(portraitBase.widthDp * 0.5f, portraitHalf.widthDp)
        assertNear(portraitBase.heightDp * 0.5f, portraitHalf.heightDp)
        assertNear(portraitBase.widthDp * 1.5f, portraitLarge.widthDp)
        assertNear(portraitBase.heightDp * 1.5f, portraitLarge.heightDp)

        val fallbackHalf = MessageVisualClassifier.computePhotoDisplaySize(null, previewScale = 0.50f)
        assertNear(110f, fallbackHalf.widthDp)
        assertNear(82.5f, fallbackHalf.heightDp)
        assertFalse(fallbackHalf.isLongImage)

        val longScaled = MessageVisualClassifier.computePhotoDisplaySize(400f / 2000f, previewScale = 1.50f)
        assertTrue(longScaled.isLongImage)
        assertNear(465f, longScaled.heightDp)
        assertNear(132f, longScaled.widthDp)
    }

    @Test
    fun stickerAndAlbumDisplaySizesScaleProportionally() {
        val stickerHalf = MessageVisualClassifier.computeStickerDisplaySize(1f, maxDimDp = 148f, previewScale = 0.50f)
        assertNear(74f, stickerHalf.widthDp)
        assertNear(74f, stickerHalf.heightDp)

        val stickerLarge = MessageVisualClassifier.computeStickerDisplaySize(2f, maxDimDp = 148f, previewScale = 1.50f)
        assertNear(222f, stickerLarge.widthDp)
        assertNear(111f, stickerLarge.heightDp)

        val multiStickerFallback = MessageVisualClassifier.computeStickerDisplaySize(null, maxDimDp = 112f, previewScale = 1.25f)
        assertNear(140f, multiStickerFallback.widthDp)
        assertNear(140f, multiStickerFallback.heightDp)

        val albumBase = MessageVisualClassifier.computeAlbumGridDisplayMetrics(1.0f)
        val albumHalf = MessageVisualClassifier.computeAlbumGridDisplayMetrics(0.50f)
        val albumLarge = MessageVisualClassifier.computeAlbumGridDisplayMetrics(1.50f)
        assertNear(260f, albumBase.gridWidthDp)
        assertNear(130f, albumHalf.gridWidthDp)
        assertNear(80f, albumHalf.twoPhotoRowHeightDp)
        assertNear(390f, albumLarge.gridWidthDp)
        assertNear(240f, albumLarge.twoPhotoRowHeightDp)
        assertNear(222f, albumLarge.topFullRowHeightDp)
        assertNear(193.5f, albumLarge.pairRowHeightDp)
    }

    @Test
    fun constrainedMediaSizePreservesAspectRatioWhenViewportIsTighter() {
        assertEquals(
            390 to 219,
            resolveConstrainedMediaSizePx(
                targetWidthPx = 390,
                targetHeightPx = 219,
                minWidthPx = 0,
                maxWidthPx = 600,
                minHeightPx = 0,
                maxHeightPx = Constraints.Infinity,
            ),
        )

        val (w, h) = resolveConstrainedMediaSizePx(
            targetWidthPx = 780,
            targetHeightPx = 439,
            minWidthPx = 0,
            maxWidthPx = 528,
            minHeightPx = 0,
            maxHeightPx = Constraints.Infinity,
        )
        assertEquals(528, w)
        assertEquals(297, h)
        assertNear(780f / 439f, w.toFloat() / h.toFloat(), eps = 0.02f)

        val (hw, hh) = resolveConstrainedMediaSizePx(
            targetWidthPx = 400,
            targetHeightPx = 600,
            minWidthPx = 0,
            maxWidthPx = 800,
            minHeightPx = 0,
            maxHeightPx = 300,
        )
        assertEquals(200, hw)
        assertEquals(300, hh)
    }
}
