// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.menu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.math.abs

private val FocusOpenSpring: SpringSpec<Float> = spring(
    dampingRatio = 0.86f,
    stiffness = 460f,
    visibilityThreshold = 0.001f,
)

private val FocusCloseSpring: SpringSpec<Float> = spring(
    dampingRatio = 0.92f,
    stiffness = 500f,
    visibilityThreshold = 0.001f,
)

/**
 * Coordinates message focus highlighting, background dimming, and smooth upward/downward pushing
 * of neighboring messages when a message context menu is opened on Android or Desktop.
 *
 * All per-frame animated values ([progressAnim], [focusShiftYPx], [pushAbovePx], [pushBelowPx])
 * are intended to be read strictly inside `graphicsLayer { ... }` or `drawBehind { ... }` so
 * list items animate at 60–120 Hz with zero Compose recompositions.
 */
@Stable
class MessageFocusController {
    /** Stable key of the currently focused (or animating-out) message; null when settled idle. */
    var focusedMessageKey: String? by mutableStateOf(null)
        private set

    /**
     * Chronological index of the focused message in the active message list
     * (smaller index = visually above; larger index = visually below).
     */
    var focusedChronoIndex: Int by mutableIntStateOf(-1)
        private set

    /** True while focus is open OR animating closed back to rest. */
    var isActive: Boolean by mutableStateOf(false)
        private set

    /** True while a focus session is currently open (target = 1f). */
    var targetFocused: Boolean by mutableStateOf(false)
        private set

    /** True while the spring is actively running (useful to bypass cached backdrop snapshots). */
    var isAnimating: Boolean by mutableStateOf(false)
        private set

    /** Monotonic session counter incremented when focusing a different message. */
    var sessionSeq: Int by mutableIntStateOf(0)
        private set

    /** Animated 0f..1f focus progress. Read inside draw/graphicsLayer phases only. */
    val progressAnim: Animatable<Float, *> = Animatable(0f)

    val progress: Float
        get() = progressAnim.value

    var focusShiftYPx: Float by mutableFloatStateOf(0f)
        private set

    var pushAbovePx: Float by mutableFloatStateOf(0f)
        private set

    var pushBelowPx: Float by mutableFloatStateOf(0f)
        private set

    fun beginFocus(messageKey: String, chronoIndex: Int) {
        val isDifferentMessage = focusedMessageKey != null && focusedMessageKey != messageKey
        if (isDifferentMessage || !targetFocused) {
            sessionSeq += 1
        }
        focusedMessageKey = messageKey
        focusedChronoIndex = chronoIndex
        if (isDifferentMessage) {
            focusShiftYPx = 0f
            pushAbovePx = 0f
            pushBelowPx = 0f
        }
        targetFocused = true
        isActive = true
    }

    fun updateFocusedChronoIndex(chronoIndex: Int) {
        if (focusedChronoIndex != chronoIndex) {
            focusedChronoIndex = chronoIndex
        }
    }

    fun updateTargets(
        focusShiftYPx: Float,
        pushAbovePx: Float,
        pushBelowPx: Float,
    ) {
        val safeAbove = pushAbovePx.coerceAtLeast(0f)
        val safeBelow = pushBelowPx.coerceAtLeast(0f)
        if (abs(this.focusShiftYPx - focusShiftYPx) > 0.5f) {
            this.focusShiftYPx = focusShiftYPx
        }
        if (abs(this.pushAbovePx - safeAbove) > 0.5f) {
            this.pushAbovePx = safeAbove
        }
        if (abs(this.pushBelowPx - safeBelow) > 0.5f) {
            this.pushBelowPx = safeBelow
        }
    }

    fun endFocus() {
        targetFocused = false
    }

    suspend fun snapIdle() {
        targetFocused = false
        isAnimating = false
        progressAnim.snapTo(0f)
        clearSettledState()
    }

    internal fun clearSettledState() {
        focusedMessageKey = null
        focusedChronoIndex = -1
        focusShiftYPx = 0f
        pushAbovePx = 0f
        pushBelowPx = 0f
        isActive = false
        isAnimating = false
    }

    internal fun setAnimatingFlag(animating: Boolean) {
        if (isAnimating != animating) {
            isAnimating = animating
        }
    }

    fun isFocusedItem(chronoIndex: Int): Boolean =
        isActive && focusedChronoIndex >= 0 && chronoIndex == focusedChronoIndex

    /**
     * Live vertical translation in pixels for a row at [chronoIndex].
     * Also used to recover resting layout bounds when re-triggering a menu mid-animation.
     */
    fun translationYForItem(chronoIndex: Int): Float {
        val focusedIdx = focusedChronoIndex
        val p = progressAnim.value
        if (focusedIdx < 0 || p <= 0.0005f) return 0f
        return when {
            chronoIndex < focusedIdx -> -pushAbovePx * p
            chronoIndex > focusedIdx -> pushBelowPx * p
            else -> focusShiftYPx * p
        }
    }

    /** Push translation for date dividers or headers situated immediately above the focused row. */
    fun translationYForAboveOfFocused(): Float {
        val p = progressAnim.value
        if (focusedChronoIndex < 0 || p <= 0.0005f) return 0f
        return -pushAbovePx * p
    }

    /** Push translation for footer rows situated below all messages (e.g. load-newer pill). */
    fun translationYForBelowOfFocused(): Float {
        val p = progressAnim.value
        if (focusedChronoIndex < 0 || p <= 0.0005f) return 0f
        return pushBelowPx * p
    }

    /** Live alpha for a message row at [chronoIndex]; the focused row stays crisp at 1f. */
    fun alphaForItem(
        chronoIndex: Int,
        unfocusedMinAlpha: Float = 0.38f,
    ): Float {
        val focusedIdx = focusedChronoIndex
        val p = progressAnim.value
        if (focusedIdx < 0 || p <= 0.0005f || chronoIndex == focusedIdx) return 1f
        return (1f - (1f - unfocusedMinAlpha) * p).coerceIn(0f, 1f)
    }

    /** Live alpha for any non-focused element (date headers, loaders, floating banners). */
    fun unfocusedAlpha(minAlpha: Float = 0.38f): Float {
        val p = progressAnim.value
        if (focusedChronoIndex < 0 || p <= 0.0005f) return 1f
        return (1f - (1f - minAlpha) * p).coerceIn(0f, 1f)
    }

    /** Subtle depth recession scale for unfocused items while the focused item remains 1f. */
    fun scaleForItem(
        chronoIndex: Int,
        unfocusedMinScale: Float = 0.985f,
    ): Float {
        val focusedIdx = focusedChronoIndex
        val p = progressAnim.value
        if (focusedIdx < 0 || p <= 0.0005f || chronoIndex == focusedIdx) return 1f
        return 1f - (1f - unfocusedMinScale) * p
    }

    /** Background scrim dim alpha drawn behind the message list so the focused bubble pops out. */
    fun backdropDimAlpha(maxAlpha: Float = 0.20f): Float {
        val p = progressAnim.value
        if (p <= 0.0005f) return 0f
        return (maxAlpha * p).coerceIn(0f, maxAlpha)
    }
}

@Composable
fun rememberMessageFocusController(resetKey: Any? = Unit): MessageFocusController {
    val controller = remember(resetKey) { MessageFocusController() }
    val lastKeyRef = remember(controller) { arrayOf<String?>(null) }
    LaunchedEffect(controller, controller.targetFocused, controller.sessionSeq) {
        if (controller.targetFocused) {
            val prevKey = lastKeyRef[0]
            val currentKey = controller.focusedMessageKey
            if (prevKey != null && currentKey != null && prevKey != currentKey && controller.progressAnim.value > 0.01f) {
                controller.progressAnim.snapTo(0f)
            }
            lastKeyRef[0] = currentKey
            controller.setAnimatingFlag(true)
            try {
                controller.progressAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = FocusOpenSpring,
                )
            } finally {
                controller.setAnimatingFlag(false)
            }
        } else if (controller.isActive || controller.progressAnim.value > 0.0005f) {
            controller.setAnimatingFlag(true)
            try {
                controller.progressAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = FocusCloseSpring,
                )
                if (!controller.targetFocused) {
                    lastKeyRef[0] = null
                    controller.clearSettledState()
                }
            } finally {
                controller.setAnimatingFlag(false)
            }
        }
    }
    return controller
}
