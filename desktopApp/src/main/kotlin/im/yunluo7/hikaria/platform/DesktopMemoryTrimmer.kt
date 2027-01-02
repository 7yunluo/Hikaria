// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.snapshots.Snapshot
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.SharedMemoryCaches
import im.yunluo7.hikaria.ui.media.DesktopImageLoaderHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Tier-1 hibernation signal: true immediately while the main desktop window is hidden to the
 * system tray or minimized (iconified). Observers stop/release animations, streams, off-screen
 * items, and transient panels while keeping visible static viewport bitmaps & wallpaper warm
 * for Frame-1 instant zero-flash restore.
 */
val LocalWindowHibernating = compositionLocalOf { false }

/**
 * Tier-2 deep hibernation signal: true only after the main desktop window has remained
 * continuously hidden to tray or minimized for an extended idle window (3 minutes). Observers
 * may additionally drop heavy off-screen/wallpaper/photo bitmaps while keeping tiny avatars
 * and QQ faces warm.
 */
val LocalWindowDeepHibernating = compositionLocalOf { false }

/**
 * Monotonic hibernation/aggressive-trim signal observed by long-lived media composables
 * (e.g. off-screen list items kept alive by lazy cache windows) to drop cached decoded frames.
 */
object DesktopHibernationSignal {
    private val atomicEpoch = AtomicLong(0L)
    val epoch: MutableLongState = mutableLongStateOf(0L)

    fun notifyHibernate() {
        val next = atomicEpoch.incrementAndGet()
        writeEpochSafely(next)
    }

    internal fun resetForTest() {
        atomicEpoch.set(0L)
        writeEpochSafely(0L)
    }

    private fun writeEpochSafely(value: Long) {
        runCatching {
            Snapshot.withMutableSnapshot {
                epoch.longValue = value
            }
        }.onFailure {
            epoch.longValue = value
        }
    }
}

/**
 * Coordinates two-tier lossless desktop memory trimming across Skia/media caches, `:shared`
 * static caches, UI parser caches, AppStore inactive-room retention, SQLite page caches,
 * off-EDT HTTP pool eviction, and cancellable deep-hibernation GC hints.
 */
object DesktopMemoryTrimmer {
    private const val AGGRESSIVE_GC_COOLDOWN_MS = 30_000L
    private const val DEEP_HIBERNATION_GC_SETTLE_DELAY_MS = 5_000L

    private val trimScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lastGcHintMs = AtomicLong(0L)
    private val pendingGcHintJob = AtomicReference<Job?>(null)

    internal var gcHintRunnerForTest: (() -> Unit)? = null
    internal var clockMsForTest: () -> Long = System::currentTimeMillis

    fun trim(
        store: AppStore? = null,
        aggressive: Boolean = false,
        deepHibernation: Boolean = false,
        scheduleGcHintOnAggressive: Boolean = true,
    ) {
        val effectiveAggressive = aggressive || deepHibernation
        if (effectiveAggressive) {
            DesktopHibernationSignal.notifyHibernate()
        }
        if (deepHibernation) {
            TrayIconRenderer.clearCache()
        }
        DesktopImageLoaderHolder.trimMemory(
            aggressive = effectiveAggressive,
            deepHibernation = deepHibernation,
        )
        SharedMemoryCaches.trim(aggressive = deepHibernation)
        store?.trimInMemoryCaches(
            aggressive = effectiveAggressive,
            deepHibernation = deepHibernation,
        )
        // Always evict idle HTTP connections strictly off the Swing EDT.
        trimScope.launch {
            runCatching { SharedMemoryCaches.evictIdleHttpConnections() }
            if (effectiveAggressive) {
                runCatching { DesktopLoginVerifyBrowser.evictIdleConnections() }
            }
        }
        if (deepHibernation && scheduleGcHintOnAggressive) {
            scheduleThrottledGcHint()
        }
    }

    /**
     * Cancels any delayed deep-hibernation GC hint when the user restores or focuses the window.
     */
    fun cancelPendingGcHint() {
        pendingGcHintJob.getAndSet(null)?.cancel()
    }

    internal fun shouldRunGcHint(nowMs: Long = clockMsForTest()): Boolean {
        while (true) {
            val prev = lastGcHintMs.get()
            if (prev != 0L && nowMs - prev < AGGRESSIVE_GC_COOLDOWN_MS) {
                return false
            }
            if (lastGcHintMs.compareAndSet(prev, nowMs)) {
                return true
            }
        }
    }

    internal fun resetForTest() {
        cancelPendingGcHint()
        lastGcHintMs.set(0L)
        gcHintRunnerForTest = null
        clockMsForTest = System::currentTimeMillis
    }

    private fun scheduleThrottledGcHint() {
        val now = clockMsForTest()
        if (!shouldRunGcHint(now)) return
        val testRunner = gcHintRunnerForTest
        if (testRunner != null) {
            testRunner()
            return
        }
        val job = trimScope.launch {
            delay(DEEP_HIBERNATION_GC_SETTLE_DELAY_MS)
            runCatching { System.gc() }
        }
        job.invokeOnCompletion {
            pendingGcHintJob.compareAndSet(job, null)
        }
        pendingGcHintJob.getAndSet(job)?.cancel()
    }
}
