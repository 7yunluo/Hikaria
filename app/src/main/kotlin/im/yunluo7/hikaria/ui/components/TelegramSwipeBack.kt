// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

internal object TelegramSwipeBackDefaults {
    val LockSlopDp = 24.dp
    const val HorizontalBiasRatio = 3f
    const val DismissDistanceFraction = 1f / 3f
    val FlingDismissVelocityDpPerSec = 1150.dp
    val FlingCancelVelocityDpPerSec = 350.dp
    const val DismissFullDurationMs = 200
    const val DismissMinDurationMs = 50
    const val CancelFullDurationMs = 320
    const val CancelMinDurationMs = 120
    val EdgeShadowWidthDp = 16.dp
    const val EdgeShadowMaxAlpha = 0.16f
}

private val SwipeBackDecelerateEasing = CubicBezierEasing(0f, 0f, 0.2f, 1f)

internal fun shouldLockSwipeBack(
    totalDx: Float,
    totalDy: Float,
    lockSlopPx: Float,
): Boolean = totalDx >= lockSlopPx && totalDx > abs(totalDy) * TelegramSwipeBackDefaults.HorizontalBiasRatio

internal fun shouldAbortSwipeBackBeforeLock(
    totalDx: Float,
    totalDy: Float,
    touchSlopPx: Float,
): Boolean {
    if (totalDx < -touchSlopPx) return true
    return abs(totalDy) > touchSlopPx && abs(totalDy) >= abs(totalDx)
}

internal fun shouldDismissSwipeBack(
    offsetPx: Float,
    containerWidthPx: Float,
    velocityXPxPerSec: Float,
    velocityYPxPerSec: Float,
    flingDismissVelocityPxPerSec: Float,
    flingCancelVelocityPxPerSec: Float,
): Boolean {
    if (containerWidthPx <= 0f) return false
    if (velocityXPxPerSec < -flingCancelVelocityPxPerSec) return false
    if (offsetPx >= containerWidthPx * TelegramSwipeBackDefaults.DismissDistanceFraction) return true
    return velocityXPxPerSec >= flingDismissVelocityPxPerSec && abs(velocityXPxPerSec) >= abs(velocityYPxPerSec)
}

internal fun shouldQuickFlingSwipeBack(
    totalDx: Float,
    touchSlopPx: Float,
    velocityXPxPerSec: Float,
    velocityYPxPerSec: Float,
    flingDismissVelocityPxPerSec: Float,
): Boolean = totalDx > touchSlopPx &&
    velocityXPxPerSec >= flingDismissVelocityPxPerSec &&
    velocityXPxPerSec > abs(velocityYPxPerSec)

internal fun computeSwipeBackFinishDurationMs(
    offsetPx: Float,
    containerWidthPx: Float,
    dismissing: Boolean,
): Int {
    if (containerWidthPx <= 0f) {
        return if (dismissing) TelegramSwipeBackDefaults.DismissFullDurationMs else TelegramSwipeBackDefaults.CancelMinDurationMs
    }
    val clampedOffset = offsetPx.coerceIn(0f, containerWidthPx)
    return if (dismissing) {
        val ratio = (containerWidthPx - clampedOffset) / containerWidthPx
        (TelegramSwipeBackDefaults.DismissFullDurationMs * ratio)
            .toInt()
            .coerceIn(TelegramSwipeBackDefaults.DismissMinDurationMs, TelegramSwipeBackDefaults.DismissFullDurationMs)
    } else {
        val ratio = clampedOffset / containerWidthPx
        (TelegramSwipeBackDefaults.CancelFullDurationMs * ratio)
            .toInt()
            .coerceIn(TelegramSwipeBackDefaults.CancelMinDurationMs, TelegramSwipeBackDefaults.CancelFullDurationMs)
    }
}

@Stable
class TelegramSwipeBackState {
    var progress by mutableFloatStateOf(0f)
        internal set
    var isDragging by mutableStateOf(false)
        internal set
    var isAnimating by mutableStateOf(false)
        internal set
    internal var animJob: Job? = null

    fun reset() {
        animJob?.cancel()
        animJob = null
        isDragging = false
        isAnimating = false
        progress = 0f
    }
}

@Composable
fun rememberTelegramSwipeBackState(): TelegramSwipeBackState = remember { TelegramSwipeBackState() }

fun Modifier.telegramSwipeBack(
    state: TelegramSwipeBackState,
    enabled: Boolean,
    onBeginSlide: () -> Unit = {},
    onDismissComplete: () -> Unit,
): Modifier = telegramSwipeBack(
    state = state,
    enabled = { enabled },
    onBeginSlide = onBeginSlide,
    onDismissComplete = onDismissComplete,
)

fun Modifier.telegramSwipeBack(
    state: TelegramSwipeBackState,
    enabled: () -> Boolean,
    onBeginSlide: () -> Unit = {},
    onDismissComplete: () -> Unit,
): Modifier = composed {
    val density = LocalDensity.current
    val viewConfig = LocalViewConfiguration.current
    val scope = rememberCoroutineScope()

    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnBeginSlide by rememberUpdatedState(onBeginSlide)
    val currentOnDismissComplete by rememberUpdatedState(onDismissComplete)

    val lockSlopPx = with(density) { TelegramSwipeBackDefaults.LockSlopDp.toPx() }
    val touchSlopPx = viewConfig.touchSlop
    val flingDismissVelPx = with(density) { TelegramSwipeBackDefaults.FlingDismissVelocityDpPerSec.toPx() }
    val flingCancelVelPx = with(density) { TelegramSwipeBackDefaults.FlingCancelVelocityDpPerSec.toPx() }

    pointerInput(state, lockSlopPx, touchSlopPx, flingDismissVelPx, flingCancelVelPx) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!currentEnabled() || state.isAnimating) return@awaitEachGesture

            val widthPx = size.width.toFloat().coerceAtLeast(1f)
            val pointerId = down.id
            val startPos = down.position
            val velocityTracker = VelocityTracker()
            velocityTracker.addPosition(down.uptimeMillis, down.position)

            var locked = false
            var aborted = false
            var dragOriginX = 0f
            var completedByRelease = false
            var lastPosition = startPos

            try {
                while (true) {
                    val pass = if (locked) PointerEventPass.Initial else PointerEventPass.Main
                    val event = awaitPointerEvent(pass)
                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                    lastPosition = change.position

                    if (!change.pressed) {
                        if (locked) {
                            completedByRelease = event.type == PointerEventType.Release
                            change.consume()
                        }
                        break
                    }

                    if (!locked) {
                        if (!currentEnabled() || change.isConsumed) {
                            aborted = true
                            break
                        }
                        val totalDx = change.position.x - startPos.x
                        val totalDy = change.position.y - startPos.y
                        if (shouldAbortSwipeBackBeforeLock(totalDx, totalDy, touchSlopPx)) {
                            aborted = true
                            break
                        }
                        if (shouldLockSwipeBack(totalDx, totalDy, lockSlopPx)) {
                            state.animJob?.cancel()
                            state.animJob = null
                            locked = true
                            state.isDragging = true
                            dragOriginX = change.position.x
                            change.consume()
                            currentOnBeginSlide()
                        }
                    } else {
                        change.consume()
                        val offsetPx = (change.position.x - dragOriginX).coerceIn(0f, widthPx)
                        state.progress = (offsetPx / widthPx).coerceIn(0f, 1f)
                    }
                }
            } finally {
                if (locked) {
                    state.isDragging = false
                    val offsetPx = state.progress * widthPx
                    val vel = velocityTracker.calculateVelocity()
                    val shouldDismiss = completedByRelease && shouldDismissSwipeBack(
                        offsetPx = offsetPx,
                        containerWidthPx = widthPx,
                        velocityXPxPerSec = vel.x,
                        velocityYPxPerSec = vel.y,
                        flingDismissVelocityPxPerSec = flingDismissVelPx,
                        flingCancelVelocityPxPerSec = flingCancelVelPx,
                    )
                    val target = if (shouldDismiss) 1f else 0f
                    val durationMs = computeSwipeBackFinishDurationMs(offsetPx, widthPx, shouldDismiss)
                    state.animJob?.cancel()
                    state.isAnimating = true
                    state.animJob = scope.launch {
                        try {
                            animate(
                                initialValue = state.progress,
                                targetValue = target,
                                animationSpec = tween(
                                    durationMillis = durationMs,
                                    easing = SwipeBackDecelerateEasing,
                                ),
                            ) { value, _ ->
                                state.progress = value
                            }
                            state.progress = target
                            state.isAnimating = false
                            if (shouldDismiss) {
                                currentOnDismissComplete()
                            }
                        } catch (t: Throwable) {
                            state.isAnimating = false
                            throw t
                        }
                    }
                } else if (!aborted && completedByRelease.not()) {
                    // Check for ultra-fast right fling that released before LockSlopDp
                    val currentChanges = currentEvent.changes
                    val releaseChange = currentChanges.firstOrNull { it.id == pointerId }
                    val isCleanRelease = currentEvent.type == PointerEventType.Release &&
                        releaseChange != null &&
                        !releaseChange.isConsumed
                    if (isCleanRelease && currentEnabled()) {
                        val totalDx = lastPosition.x - startPos.x
                        val vel = velocityTracker.calculateVelocity()
                        if (shouldQuickFlingSwipeBack(totalDx, touchSlopPx, vel.x, vel.y, flingDismissVelPx)) {
                            releaseChange.consume()
                            currentOnBeginSlide()
                            state.animJob?.cancel()
                            state.isAnimating = true
                            state.animJob = scope.launch {
                                try {
                                    animate(
                                        initialValue = state.progress,
                                        targetValue = 1f,
                                        animationSpec = tween(
                                            durationMillis = TelegramSwipeBackDefaults.DismissFullDurationMs,
                                            easing = SwipeBackDecelerateEasing,
                                        ),
                                    ) { value, _ ->
                                        state.progress = value
                                    }
                                    state.progress = 1f
                                    state.isAnimating = false
                                    currentOnDismissComplete()
                                } catch (t: Throwable) {
                                    state.isAnimating = false
                                    throw t
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun computeOverlayParallaxProgress(
    overlayProgress: Float,
    isVisible: Boolean,
    skipExitAnim: Boolean,
    backProgress: Float,
    swipeProgress: Float,
): Float {
    val effectiveOverlay = if (!isVisible && skipExitAnim) 0f else overlayProgress.coerceIn(0f, 1f)
    val dismissProgress = maxOf(backProgress, swipeProgress).coerceIn(0f, 1f)
    return (effectiveOverlay * (1f - dismissProgress)).coerceIn(0f, 1f)
}

fun DrawScope.drawTelegramSwipeBackEdgeShadow(swipeProgress: Float) {
    if (swipeProgress <= 0.001f || swipeProgress >= 0.999f) return
    val shadowWidthPx = TelegramSwipeBackDefaults.EdgeShadowWidthDp.toPx()
    val rightX = size.width * swipeProgress
    val leftX = rightX - shadowWidthPx
    val alpha = TelegramSwipeBackDefaults.EdgeShadowMaxAlpha * (1f - swipeProgress).coerceIn(0f, 1f)
    if (alpha <= 0.001f) return
    drawRect(
        brush = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, Color.Black.copy(alpha = alpha)),
            startX = leftX,
            endX = rightX,
        ),
        topLeft = Offset(leftX, 0f),
        size = Size(shadowWidthPx, size.height),
    )
}
