// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.platform.PlatformPrefetchRequest
import androidx.compose.ui.platform.PlatformPrefetchRequestScope
import androidx.compose.ui.platform.PlatformPrefetchScheduler
import java.awt.Toolkit
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import javax.swing.SwingUtilities

/**
 * 桌面端 Compose LazyLayout 帧间预取调度器。
 *
 * Compose Desktop 默认提供 `NoOpPlatformPrefetchScheduler`，导致 `LazyColumn` 在桌面端完全不执行预取。
 * 本调度器将高/低优先级预取请求排入双队列，并在 AWT EDT 的空闲间隙按时间片预算执行：
 * - 优先执行高优先级请求（当前滚动方向前方的急迫预取）；
 * - 检测到 AWT 事件队列存在待处理用户输入（滚轮/拖拽/按键）时及时让出 EDT，保障帧输入响应；
 * - 当单个重型消息项的平均耗时高于基础时间片而返回未完成时，自动阶梯提升单次时间片预算，防止队列饿死。
 */
@OptIn(InternalComposeUiApi::class)
class DesktopPrefetchScheduler(
    private val baseSliceBudgetNanos: Long = DEFAULT_BASE_SLICE_BUDGET_NANOS,
    private val maxSliceBudgetNanos: Long = DEFAULT_MAX_SLICE_BUDGET_NANOS,
    private val highPriorityInputYieldAfterNanos: Long = DEFAULT_HIGH_PRIORITY_INPUT_YIELD_AFTER_NANOS,
    private val nanoTimeProvider: () -> Long = { System.nanoTime() },
    private val hasPendingInputProvider: () -> Boolean = { defaultHasPendingUserInput() },
    private val postDrain: (() -> Unit) -> Unit = { task -> SwingUtilities.invokeLater(task) },
) : PlatformPrefetchScheduler {

    private val lock = Any()
    private val highPriorityQueue = ArrayDeque<PlatformPrefetchRequest>()
    private val lowPriorityQueue = ArrayDeque<PlatformPrefetchRequest>()
    private var drainScheduled = false
    private var disposed = false
    private var adaptiveBudgetNanos = baseSliceBudgetNanos
    private var consecutiveStalledSlices = 0
    private var forceSingleStepNextSlice = false
    private var consecutiveForcedStalls = 0

    override fun scheduleHighPriorityPrefetch(request: PlatformPrefetchRequest) {
        val shouldSchedule = synchronized(lock) {
            if (disposed) return
            highPriorityQueue.addLast(request)
            if (!drainScheduled) {
                drainScheduled = true
                true
            } else {
                false
            }
        }
        if (shouldSchedule) {
            postDrain { drainSlice() }
        }
    }

    override fun scheduleLowPriorityPrefetch(request: PlatformPrefetchRequest) {
        val shouldSchedule = synchronized(lock) {
            if (disposed) return
            lowPriorityQueue.addLast(request)
            if (!drainScheduled) {
                drainScheduled = true
                true
            } else {
                false
            }
        }
        if (shouldSchedule) {
            postDrain { drainSlice() }
        }
    }

    fun dispose() {
        synchronized(lock) {
            disposed = true
            highPriorityQueue.clear()
            lowPriorityQueue.clear()
            drainScheduled = false
        }
    }

    internal fun pendingCount(): Int = synchronized(lock) {
        highPriorityQueue.size + lowPriorityQueue.size
    }

    internal fun drainSlice() {
        val forceSingleStep: Boolean
        val sliceBudgetNanos: Long
        synchronized(lock) {
            drainScheduled = false
            if (disposed || (highPriorityQueue.isEmpty() && lowPriorityQueue.isEmpty())) {
                return
            }
            forceSingleStep = forceSingleStepNextSlice
            forceSingleStepNextSlice = false
            sliceBudgetNanos = if (forceSingleStep) {
                GUARANTEED_PROGRESS_BUDGET_NANOS
            } else {
                adaptiveBudgetNanos.coerceIn(baseSliceBudgetNanos, maxSliceBudgetNanos)
            }
        }

        val sliceStartNanos = nanoTimeProvider()
        val sliceDeadlineNanos = sliceStartNanos + sliceBudgetNanos
        val scope = object : PlatformPrefetchRequestScope {
            override fun availableTimeNanos(): Long =
                (sliceDeadlineNanos - nanoTimeProvider()).coerceAtLeast(0L)
        }

        var executedCount = 0
        var stalledWithoutWork = false

        try {
            while (true) {
                if (synchronized(lock) { disposed }) return
                val now = nanoTimeProvider()
                val elapsed = now - sliceStartNanos
                if (now >= sliceDeadlineNanos) break

                val hasHighPriority = synchronized(lock) { highPriorityQueue.isNotEmpty() }
                val hasLowPriority = if (hasHighPriority) false else synchronized(lock) { lowPriorityQueue.isNotEmpty() }
                if (!hasHighPriority && !hasLowPriority) break

                // 若队列前部有待处理的用户输入事件：低优先级请求立即让出，高优先级请求在消耗超过阈值后让出
                if (hasPendingInputProvider()) {
                    if (!hasHighPriority || (executedCount > 0 && elapsed >= highPriorityInputYieldAfterNanos)) {
                        break
                    }
                }

                val request = synchronized(lock) {
                    if (disposed) {
                        null
                    } else if (highPriorityQueue.isNotEmpty()) {
                        highPriorityQueue.first()
                    } else if (lowPriorityQueue.isNotEmpty()) {
                        lowPriorityQueue.first()
                    } else {
                        null
                    }
                } ?: break

                val reqStart = nanoTimeProvider()
                val hasMoreWork = with(request) { scope.execute() }
                val reqElapsed = (nanoTimeProvider() - reqStart).coerceAtLeast(0L)
                executedCount += 1

                if (!hasMoreWork) {
                    synchronized(lock) {
                        removeFrontMatchLocked(request)
                        adaptiveBudgetNanos = baseSliceBudgetNanos
                        consecutiveStalledSlices = 0
                        consecutiveForcedStalls = 0
                    }
                } else {
                    // 未完成：若几乎未消耗时间即返回，通常是 Compose PrefetchMetrics 冷启动 EMA > 当前时间片
                    if (reqElapsed < STALL_ELAPSED_THRESHOLD_NANOS) {
                        stalledWithoutWork = true
                    } else {
                        synchronized(lock) {
                            adaptiveBudgetNanos = baseSliceBudgetNanos
                            consecutiveStalledSlices = 0
                            consecutiveForcedStalls = 0
                        }
                    }
                    break
                }
                // 单步破冰模式仅放行一个请求步骤（用于把冷启动 EMA 拉回真实热路径耗时），随即让出帧预算
                if (forceSingleStep) {
                    break
                }
            }
        } finally {
            val needReschedule = synchronized(lock) {
                if (disposed) {
                    highPriorityQueue.clear()
                    lowPriorityQueue.clear()
                    false
                } else {
                    if (stalledWithoutWork && executedCount == 1) {
                        if (forceSingleStep) {
                            consecutiveForcedStalls += 1
                            if (consecutiveForcedStalls >= MAX_FORCED_STALLS_BEFORE_DROP) {
                                // 极端异常请求在破冰预算下仍零进展返回 true：移出队首防止永久空转
                                dropFrontLocked()
                                consecutiveForcedStalls = 0
                                consecutiveStalledSlices = 0
                                adaptiveBudgetNanos = baseSliceBudgetNanos
                            } else {
                                forceSingleStepNextSlice = true
                            }
                        } else {
                            consecutiveStalledSlices += 1
                            if (adaptiveBudgetNanos < maxSliceBudgetNanos) {
                                adaptiveBudgetNanos = (adaptiveBudgetNanos * 2L).coerceAtMost(maxSliceBudgetNanos)
                            } else {
                                // 达到常规上限仍因 EMA 偏高被跳过：下一片放行单步破冰，使 EMA 迅速收敛回正常值
                                forceSingleStepNextSlice = true
                            }
                        }
                    } else if (executedCount > 0) {
                        consecutiveForcedStalls = 0
                    }
                    val hasRemaining = highPriorityQueue.isNotEmpty() || lowPriorityQueue.isNotEmpty()
                    if (hasRemaining && !drainScheduled) {
                        drainScheduled = true
                        true
                    } else {
                        false
                    }
                }
            }
            if (needReschedule) {
                postDrain { drainSlice() }
            }
        }
    }

    private fun removeFrontMatchLocked(target: PlatformPrefetchRequest) {
        if (highPriorityQueue.firstOrNull() === target) {
            highPriorityQueue.removeFirst()
            return
        }
        if (lowPriorityQueue.firstOrNull() === target) {
            lowPriorityQueue.removeFirst()
            return
        }
        highPriorityQueue.remove(target)
        lowPriorityQueue.remove(target)
    }

    private fun dropFrontLocked() {
        if (highPriorityQueue.isNotEmpty()) {
            highPriorityQueue.removeFirst()
        } else if (lowPriorityQueue.isNotEmpty()) {
            lowPriorityQueue.removeFirst()
        }
    }

    companion object {
        const val DEFAULT_BASE_SLICE_BUDGET_NANOS: Long = 5_000_000L
        const val DEFAULT_MAX_SLICE_BUDGET_NANOS: Long = 14_000_000L
        const val DEFAULT_HIGH_PRIORITY_INPUT_YIELD_AFTER_NANOS: Long = 2_000_000L
        private const val GUARANTEED_PROGRESS_BUDGET_NANOS: Long = 250_000_000L
        private const val STALL_ELAPSED_THRESHOLD_NANOS: Long = 250_000L
        private const val MAX_FORCED_STALLS_BEFORE_DROP: Int = 2

        internal fun defaultHasPendingUserInput(): Boolean = runCatching {
            val queue = Toolkit.getDefaultToolkit().systemEventQueue
            val head = queue.peekEvent()
            if (head is InputEvent) return@runCatching true
            queue.peekEvent(MouseEvent.MOUSE_WHEEL) != null ||
                queue.peekEvent(MouseEvent.MOUSE_DRAGGED) != null ||
                queue.peekEvent(MouseEvent.MOUSE_PRESSED) != null ||
                queue.peekEvent(KeyEvent.KEY_PRESSED) != null
        }.getOrDefault(false)
    }
}
