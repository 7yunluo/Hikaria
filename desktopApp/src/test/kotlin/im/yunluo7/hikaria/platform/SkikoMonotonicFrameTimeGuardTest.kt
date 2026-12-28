// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.IntOffset
import org.jetbrains.skia.Canvas
import org.jetbrains.skiko.SkikoRenderDelegate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SkikoMonotonicFrameTimeGuardTest {

    @Test
    fun monotonicFrameTimeClockIgnoresMixedEpochBackwardJumpsAndAdvancesSmoothly() {
        var nowNanos = 75_868_062_634_000L
        val clock = MonotonicFrameTimeClock(nanoClock = { nowNanos })

        // Frame 0: frameDispatcher supplies System.nanoTime() (~21h uptime)
        val t0 = clock.nextFrameNanoTime(incomingNanoTime = 75_868_062_634_000L)
        assertEquals(75_868_062_634_000L, t0)

        // Frame 1: renderImmediately() supplies elapsed process time (~16ms), 16ms later
        nowNanos += 16_000_000L
        val t1 = clock.nextFrameNanoTime(incomingNanoTime = 16_000_000L)
        assertEquals(75_868_078_634_000L, t1)

        // Frame 2: frameDispatcher resumes with System.nanoTime(), another 16ms later
        nowNanos += 16_000_000L
        val t2 = clock.nextFrameNanoTime(incomingNanoTime = 75_868_094_634_000L)
        assertEquals(75_868_094_634_000L, t2)

        val animation = TargetBasedAnimation(
            animationSpec = spring(),
            typeConverter = IntOffset.VectorConverter,
            initialValue = IntOffset(0, 0),
            targetValue = IntOffset(0, -37),
        )
        listOf(t0, t1, t2).forEach { frameNanos ->
            val playTimeNanos = frameNanos - t0
            assertTrue("Expected non-negative playTimeNanos, got $playTimeNanos", playTimeNanos >= 0L)
            val value = animation.getValueFromNanos(playTimeNanos)
            assertEquals(0, value.x)
        }
    }

    @Test
    fun monotonicFrameTimeClockHandlesInitialImmediateFrameFollowedBySystemNanoTime() {
        var nowNanos = 75_868_000_000_000L
        val clock = MonotonicFrameTimeClock(nanoClock = { nowNanos })

        val t0 = clock.nextFrameNanoTime(incomingNanoTime = 5_000_000L)
        assertEquals(75_868_000_000_000L, t0)

        nowNanos += 16_000_000L
        val t1 = clock.nextFrameNanoTime(incomingNanoTime = 75_868_016_000_000L)
        assertEquals(16_000_000L, t1 - t0)
    }

    @Test
    fun monotonicFrameTimeClockHandlesNegativeNanoClockAndBackwardClockJitterAndOverflow() {
        // Negative System.nanoTime() stays non-negative and advances cleanly by +16ms
        var negativeNow = -500_000_000L
        val negClock = MonotonicFrameTimeClock(nanoClock = { negativeNow })
        val neg0 = negClock.nextFrameNanoTime(incomingNanoTime = 0L)
        assertEquals(0L, neg0)
        negativeNow = -484_000_000L
        val neg1 = negClock.nextFrameNanoTime(incomingNanoTime = -484_000_000L)
        assertEquals(16_000_000L, neg1)

        // Slight backward clock jitter stays clamped to lastFrameNanos
        var jitterNow = 1_000L
        val jitterClock = MonotonicFrameTimeClock(nanoClock = { jitterNow })
        assertEquals(1_000L, jitterClock.nextFrameNanoTime(1_000L))
        jitterNow = 1_016L
        assertEquals(1_016L, jitterClock.nextFrameNanoTime(1_016L))
        jitterNow = 900L
        assertEquals(1_016L, jitterClock.nextFrameNanoTime(900L))

        // Overflow near Long.MAX_VALUE saturates cleanly
        var overflowNow = 0L
        val overflowClock = MonotonicFrameTimeClock(nanoClock = { overflowNow })
        val start = overflowClock.nextFrameNanoTime(incomingNanoTime = Long.MAX_VALUE - 10L)
        assertEquals(Long.MAX_VALUE - 10L, start)
        overflowNow = 100L
        assertEquals(Long.MAX_VALUE, overflowClock.nextFrameNanoTime(incomingNanoTime = 100L))
    }

    @Test
    fun wrapRenderDelegateIsIdempotent() {
        val delegate = object : SkikoRenderDelegate {
            override fun onRender(canvas: Canvas, width: Int, height: Int, nanoTime: Long) = Unit
        }
        val wrapped = SkikoMonotonicFrameTimeGuard.wrapRenderDelegate(delegate)
        assertTrue(wrapped is MonotonicFrameTimeRenderDelegate)
        val wrappedAgain = SkikoMonotonicFrameTimeGuard.wrapRenderDelegate(wrapped)
        assertSame(wrapped, wrappedAgain)
    }
}
