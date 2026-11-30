// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import im.yunluo7.hikaria.protocol.VoiceHoldReleaseAction
import im.yunluo7.hikaria.protocol.VoiceRecordingGesturePolicy
import im.yunluo7.hikaria.protocol.VoiceRecordingMode
import kotlinx.coroutines.CancellationException
import kotlin.math.hypot

@Composable
fun Modifier.voiceStandbyPressGesture(
    key: Any,
    mode: VoiceRecordingMode,
    shouldIgnoreDown: (Offset) -> Boolean = { false },
    onBeginHoldCapture: () -> Boolean,
    onLock: () -> Unit,
    onDiscardToReady: () -> Unit,
    onSend: () -> Unit,
    onHoldStateChanged: (active: Boolean, inCancelZone: Boolean, cancelFraction: Float, lockFraction: Float) -> Unit,
    onLockedByDrag: () -> Unit = {},
): Modifier {
    val currentMode by rememberUpdatedState(mode)
    val currentShouldIgnoreDown by rememberUpdatedState(shouldIgnoreDown)
    val currentOnBeginHoldCapture by rememberUpdatedState(onBeginHoldCapture)
    val currentOnLock by rememberUpdatedState(onLock)
    val currentOnDiscardToReady by rememberUpdatedState(onDiscardToReady)
    val currentOnSend by rememberUpdatedState(onSend)
    val currentOnHoldStateChanged by rememberUpdatedState(onHoldStateChanged)
    val currentOnLockedByDrag by rememberUpdatedState(onLockedByDrag)

    val density = LocalDensity.current
    val cancelThresholdPx = with(density) { VoiceRecordingGesturePolicy.CANCEL_SWIPE_THRESHOLD_DP.dp.toPx() }
    val lockThresholdPx = with(density) { VoiceRecordingGesturePolicy.LOCK_SWIPE_THRESHOLD_DP.dp.toPx() }
    val tapSlopPx = with(density) { VoiceRecordingGesturePolicy.TAP_MAX_SLOP_DP.dp.toPx() }

    return pointerInput(key) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = true)
            if (currentMode != VoiceRecordingMode.READY || currentShouldIgnoreDown(down.position)) {
                return@awaitEachGesture
            }
            down.consume()
            if (!currentOnBeginHoldCapture()) {
                return@awaitEachGesture
            }

            val pressStartMs = System.currentTimeMillis()
            val downPos = down.position
            var maxDragDistPx = 0f
            var lockedByDrag = false
            var inCancel = false

            fun stillInHoldPhase(): Boolean =
                !lockedByDrag && (currentMode == VoiceRecordingMode.HOLD_RECORDING || currentMode == VoiceRecordingMode.READY)

            currentOnHoldStateChanged(true, false, 0f, 0f)
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                    if (change == null || !change.pressed) {
                        change?.consume()
                        break
                    }
                    change.consume()
                    val dx = change.position.x - downPos.x
                    val dy = change.position.y - downPos.y
                    maxDragDistPx = maxOf(maxDragDistPx, hypot(dx, dy))

                    if (stillInHoldPhase()) {
                        val feedback = VoiceRecordingGesturePolicy.evaluateDrag(
                            dragX = dx,
                            dragY = dy,
                            cancelThresholdPx = cancelThresholdPx,
                            lockThresholdPx = lockThresholdPx,
                        )
                        if (feedback.shouldLockNow) {
                            lockedByDrag = true
                            currentOnLock()
                            currentOnLockedByDrag()
                            currentOnHoldStateChanged(true, false, 0f, 1f)
                        } else {
                            inCancel = feedback.inCancelZone
                            currentOnHoldStateChanged(
                                true,
                                feedback.inCancelZone,
                                feedback.cancelFraction,
                                feedback.lockFraction,
                            )
                        }
                    }
                }

                if (stillInHoldPhase()) {
                    when (
                        VoiceRecordingGesturePolicy.resolveRelease(
                            heldDurationMs = System.currentTimeMillis() - pressStartMs,
                            dragDistancePx = maxDragDistPx,
                            tapSlopPx = tapSlopPx,
                            inCancelZone = inCancel,
                        )
                    ) {
                        VoiceHoldReleaseAction.CANCEL_TO_READY -> currentOnDiscardToReady()
                        VoiceHoldReleaseAction.LOCK_FOR_HANDS_FREE -> currentOnLock()
                        VoiceHoldReleaseAction.SEND -> currentOnSend()
                    }
                }
            } catch (cancelled: CancellationException) {
                if (stillInHoldPhase()) {
                    currentOnDiscardToReady()
                }
                throw cancelled
            } finally {
                currentOnHoldStateChanged(false, false, 0f, 0f)
            }
        }
    }
}
