// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.SendStatus
import im.yunluo7.hikaria.ui.screens.canSwipeToReply
import im.yunluo7.hikaria.ui.screens.computeReplyIndicatorMetrics
import im.yunluo7.hikaria.ui.screens.computeSwipeOffsetPx
import im.yunluo7.hikaria.ui.screens.formatReplyPreviewSummary
import im.yunluo7.hikaria.ui.screens.shouldAbortBeforeLock
import im.yunluo7.hikaria.ui.screens.shouldLockHorizontalSwipe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramSwipeToReplyTest {

    private fun fakeMsg(
        id: String = "msg-1",
        content: String = "hello",
        isSelf: Boolean = false,
        system: Boolean = false,
        deleted: Boolean = false,
        sendStatus: SendStatus = SendStatus.SENT,
        files: List<MessageFile> = emptyList(),
    ) = Message(
        id = id,
        roomId = -100L,
        senderId = 10001L,
        username = "Alice",
        content = content,
        timestamp = "12:00",
        time = 1000L,
        isSelf = isSelf,
        files = files,
        deleted = deleted,
        system = system,
        sendStatus = sendStatus,
    )

    @Test
    fun canSwipeToReplyFiltersInvalidStates() {
        assertTrue(canSwipeToReply(fakeMsg(isSelf = false), multiSelectMode = false, isMenuOpen = false))
        assertTrue(canSwipeToReply(fakeMsg(isSelf = true), multiSelectMode = false, isMenuOpen = false))

        assertFalse(canSwipeToReply(fakeMsg(system = true), multiSelectMode = false, isMenuOpen = false))
        assertFalse(canSwipeToReply(fakeMsg(deleted = true), multiSelectMode = false, isMenuOpen = false))
        assertFalse(canSwipeToReply(fakeMsg(id = ""), multiSelectMode = false, isMenuOpen = false))
        assertFalse(canSwipeToReply(fakeMsg(id = "pending-1"), multiSelectMode = false, isMenuOpen = false))
        assertFalse(canSwipeToReply(fakeMsg(sendStatus = SendStatus.SENDING), multiSelectMode = false, isMenuOpen = false))
        assertFalse(canSwipeToReply(fakeMsg(sendStatus = SendStatus.FAILED), multiSelectMode = false, isMenuOpen = false))
        assertFalse(canSwipeToReply(fakeMsg(), multiSelectMode = true, isMenuOpen = false))
        assertFalse(canSwipeToReply(fakeMsg(), multiSelectMode = false, isMenuOpen = true))
    }

    @Test
    fun horizontalLockAndAbortRespectBiasAndScroll() {
        val lockSlop = 24f
        val touchSlop = 16f

        // Strong leftward drag locks
        assertTrue(shouldLockHorizontalSwipe(totalDx = -30f, totalDy = 5f, lockSlopPx = lockSlop, isListScrolling = false))
        // Rightward drag never locks and aborts
        assertFalse(shouldLockHorizontalSwipe(totalDx = 30f, totalDy = 0f, lockSlopPx = lockSlop, isListScrolling = false))
        assertTrue(shouldAbortBeforeLock(totalDx = 20f, totalDy = 0f, touchSlopPx = touchSlop))

        // Vertical scroll drag aborts and does not lock
        assertFalse(shouldLockHorizontalSwipe(totalDx = -30f, totalDy = 25f, lockSlopPx = lockSlop, isListScrolling = false))
        assertTrue(shouldAbortBeforeLock(totalDx = -5f, totalDy = 20f, touchSlopPx = touchSlop))

        // Steep diagonal fails 1.8x horizontal bias
        assertFalse(shouldLockHorizontalSwipe(totalDx = -36f, totalDy = 20f, lockSlopPx = lockSlop, isListScrolling = false))

        // Active LazyColumn scroll blocks lock
        assertFalse(shouldLockHorizontalSwipe(totalDx = -40f, totalDy = 2f, lockSlopPx = lockSlop, isListScrolling = true))
    }

    @Test
    fun swipeOffsetClampsBetweenNegativeMaxAndZero() {
        assertEquals(0f, computeSwipeOffsetPx(25f, 80f), 0.001f)
        assertEquals(-35f, computeSwipeOffsetPx(-35f, 80f), 0.001f)
        assertEquals(-80f, computeSwipeOffsetPx(-140f, 80f), 0.001f)
    }

    @Test
    fun indicatorMetricsFollowAppearAndTriggerThresholds() {
        val m0 = computeReplyIndicatorMetrics(offsetPx = 0f, appearThresholdPx = 20f, triggerThresholdPx = 50f)
        assertFalse(m0.isVisible)
        assertEquals(0f, m0.arcProgress, 0.001f)
        assertFalse(m0.isTriggered)

        val mBeforeAppear = computeReplyIndicatorMetrics(offsetPx = -19.9f, appearThresholdPx = 20f, triggerThresholdPx = 50f)
        assertFalse(mBeforeAppear.isVisible)

        val mAppear = computeReplyIndicatorMetrics(offsetPx = -20f, appearThresholdPx = 20f, triggerThresholdPx = 50f)
        assertTrue(mAppear.isVisible)
        assertEquals(0f, mAppear.arcProgress, 0.001f)
        assertFalse(mAppear.isTriggered)

        val mMid = computeReplyIndicatorMetrics(offsetPx = -35f, appearThresholdPx = 20f, triggerThresholdPx = 50f)
        assertTrue(mMid.isVisible)
        assertEquals(0.5f, mMid.arcProgress, 0.001f)
        assertFalse(mMid.isTriggered)

        val mTrigger = computeReplyIndicatorMetrics(offsetPx = -50f, appearThresholdPx = 20f, triggerThresholdPx = 50f)
        assertTrue(mTrigger.isVisible)
        assertEquals(1f, mTrigger.arcProgress, 0.001f)
        assertTrue(mTrigger.isTriggered)

        val mOver = computeReplyIndicatorMetrics(offsetPx = -80f, appearThresholdPx = 20f, triggerThresholdPx = 50f)
        assertTrue(mOver.isVisible)
        assertEquals(1f, mOver.arcProgress, 0.001f)
        assertTrue(mOver.isTriggered)
    }

    @Test
    fun formatReplyPreviewSummaryHandlesTextDeletedAndMedia() {
        assertEquals("hello world", formatReplyPreviewSummary(fakeMsg(content = "  hello world  ")))
        assertEquals("原消息已撤回", formatReplyPreviewSummary(fakeMsg(content = "secret", deleted = true)))

        assertEquals(
            "[表情]",
            formatReplyPreviewSummary(
                fakeMsg(
                    content = "",
                    files = listOf(MessageFile(type = "image/gif", url = "https://example.com/a.gif", isFace = true)),
                ),
            ),
        )
        assertEquals(
            "[图片]",
            formatReplyPreviewSummary(
                fakeMsg(
                    content = "",
                    files = listOf(MessageFile(type = "image/jpeg", url = "https://example.com/a.jpg")),
                ),
            ),
        )
        assertEquals(
            "[图片] x2",
            formatReplyPreviewSummary(
                fakeMsg(
                    content = "",
                    files = listOf(
                        MessageFile(type = "image/jpeg", url = "https://example.com/1.jpg"),
                        MessageFile(type = "image/png", url = "https://example.com/2.png"),
                    ),
                ),
            ),
        )
        assertEquals(
            "[视频]",
            formatReplyPreviewSummary(
                fakeMsg(
                    content = "",
                    files = listOf(MessageFile(type = "video/mp4", url = "https://example.com/v.mp4")),
                ),
            ),
        )
        assertEquals(
            "[语音]",
            formatReplyPreviewSummary(
                fakeMsg(
                    content = "",
                    files = listOf(MessageFile(type = "audio/mp4", url = "https://example.com/a.m4a")),
                ),
            ),
        )
        assertEquals(
            "[文件] report.pdf",
            formatReplyPreviewSummary(
                fakeMsg(
                    content = "",
                    files = listOf(MessageFile(type = "application/pdf", name = "report.pdf")),
                ),
            ),
        )
        assertEquals("[消息]", formatReplyPreviewSummary(fakeMsg(content = "")))
    }
}
