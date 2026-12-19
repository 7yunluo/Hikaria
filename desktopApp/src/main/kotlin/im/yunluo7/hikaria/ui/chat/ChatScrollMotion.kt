// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.chat

import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first

/**
 * 聊天列表滚动活跃状态（零重组）。
 *
 * 使用 [StateFlow] 而非 Compose `MutableState` 广播“当前是否处于滚动/滚轮惯性期”，
 * 供子项中的动态表情帧循环、多帧 GIF/WebP/APNG 解码、视频首帧抽帧与音频波形分析在滚动期间自动让步，
 * 滚动静置后立即恢复，全程不触发任何消息行重组。
 */
@Stable
class ChatScrollMotionState(
    private val settleDelayMs: Long = DEFAULT_SETTLE_DELAY_MS,
    private val nanoTimeProvider: () -> Long = { System.nanoTime() },
) {
    private val _isScrollingFlow = MutableStateFlow(false)
    val isScrollingFlow: StateFlow<Boolean> = _isScrollingFlow

    val isScrollingNow: Boolean
        get() = _isScrollingFlow.value

    @Volatile
    private var dragOrFlingActive: Boolean = false

    @Volatile
    private var lastActivityNanos: Long = 0L

    fun onScrollInProgressChanged(inProgress: Boolean) {
        dragOrFlingActive = inProgress
        if (inProgress) {
            lastActivityNanos = nanoTimeProvider()
            if (!_isScrollingFlow.value) {
                _isScrollingFlow.value = true
            }
        } else if (lastActivityNanos == 0L) {
            if (_isScrollingFlow.value) {
                _isScrollingFlow.value = false
            }
        }
    }

    fun onScrollActivity() {
        lastActivityNanos = nanoTimeProvider()
        if (!_isScrollingFlow.value) {
            _isScrollingFlow.value = true
        }
    }

    /**
     * 检查距离上次滚动活动是否已达到静置窗口。
     * 返回剩余需等待毫秒数；若返回 0 则表示已进入静置并将 [isScrollingFlow] 置为 `false`。
     */
    fun checkAndComputeRemainingSettleMs(): Long {
        if (!_isScrollingFlow.value) return 0L
        if (dragOrFlingActive) return settleDelayMs
        val elapsedMs = ((nanoTimeProvider() - lastActivityNanos).coerceAtLeast(0L)) / 1_000_000L
        val remaining = settleDelayMs - elapsedMs
        if (remaining <= 0L) {
            _isScrollingFlow.value = false
            return 0L
        }
        return remaining
    }

    fun reset() {
        dragOrFlingActive = false
        lastActivityNanos = 0L
        _isScrollingFlow.value = false
    }

    suspend fun awaitSettled() {
        if (!_isScrollingFlow.value) return
        _isScrollingFlow.first { !it }
    }

    companion object {
        const val DEFAULT_SETTLE_DELAY_MS: Long = 160L
    }
}

val LocalChatScrollMotion = staticCompositionLocalOf<ChatScrollMotionState?> { null }
