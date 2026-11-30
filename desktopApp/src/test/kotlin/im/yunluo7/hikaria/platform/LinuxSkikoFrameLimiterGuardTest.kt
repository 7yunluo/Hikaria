// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.jetbrains.skiko.FrameLimiter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean

class LinuxSkikoFrameLimiterGuardTest {

    @Test
    fun safeFrameMillisProviderClampsInvalidAndExceptionValuesToLastValid() {
        var nextValue: () -> Long = { 6L }
        val provider = SafeFrameMillisProvider(
            delegate = { nextValue() },
            minMillis = 1L,
            maxMillis = 100L,
            defaultMillis = 16L,
        )

        // Valid 166Hz / 144Hz frame interval updates lastValidMillis
        assertEquals(6L, provider())

        // 0.0 Hz refresh rate produces Long.MAX_VALUE ms -> falls back to 6L
        nextValue = { Long.MAX_VALUE }
        assertEquals(6L, provider())

        // Zero, negative, or absurdly large intervals fall back to last valid (6L)
        nextValue = { 0L }
        assertEquals(6L, provider())
        nextValue = { -5L }
        assertEquals(6L, provider())
        nextValue = { 1000L }
        assertEquals(6L, provider())

        // Throwing delegate also falls back to last valid (6L)
        nextValue = { error("transient display error") }
        assertEquals(6L, provider())

        // Boundary values (1L..100L) and normal intervals (16L, 33L) recover and update lastValidMillis
        nextValue = { 16L }
        assertEquals(16L, provider())
        nextValue = { 33L }
        assertEquals(33L, provider())
        nextValue = { 1L }
        assertEquals(1L, provider())
        nextValue = { 100L }
        assertEquals(100L, provider())

        // After updating to 100L, an invalid reading falls back to 100L
        nextValue = { Long.MAX_VALUE }
        assertEquals(100L, provider())
    }

    @Test
    fun safeFrameMillisProviderUsesDefaultWhenNeverValid() {
        var raw = Long.MAX_VALUE
        val provider = SafeFrameMillisProvider(delegate = { raw })
        assertEquals(16L, provider())

        raw = 0L
        assertEquals(16L, provider())
    }

    @Test
    fun patchFrameLimiterPreventsHangWhenDelegateReturnsLongMaxValue() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val broken = AtomicBoolean(false)
            val limiter = FrameLimiter(
                coroutineScope = scope,
                frameMillis = { if (broken.get()) Long.MAX_VALUE else 6L },
            )

            assertTrue(LinuxSkikoFrameLimiterGuard.patchFrameLimiter(limiter))
            assertFalse(LinuxSkikoFrameLimiterGuard.patchFrameLimiter(limiter))

            broken.set(true)
            withTimeout(1000L) {
                repeat(3) {
                    limiter.awaitNextFrame()
                }
            }
        } finally {
            scope.cancel()
        }
    }
}
