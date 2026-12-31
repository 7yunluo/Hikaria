// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.lerp

object AiGlowEffect {
    val AccentCyan: Color = Color(0xFF38BDF8)
    val AccentIndigo: Color = Color(0xFF6366F1)
    val AccentViolet: Color = Color(0xFFA855F7)
    val AccentMagenta: Color = Color(0xFFEC4899)

    // Closed periodic color loop (first == last) for seamless TileMode.Repeated linear gradients.
    private val PERIODIC_KEY_COLORS: Array<Color> = arrayOf(
        AccentCyan,
        AccentIndigo,
        AccentViolet,
        AccentMagenta,
    )

    private val PERIODIC_LINEAR_COLORS: List<Color> = listOf(
        AccentCyan,
        AccentIndigo,
        AccentViolet,
        AccentMagenta,
        AccentCyan,
    )

    private const val SWEEP_SEGMENTS = 24

    fun samplePeriodicSpectrum(t: Float): Color {
        val wrapped = ((t % 1f) + 1f) % 1f
        val scaled = wrapped * PERIODIC_KEY_COLORS.size
        val idx0 = scaled.toInt() % PERIODIC_KEY_COLORS.size
        val idx1 = (idx0 + 1) % PERIODIC_KEY_COLORS.size
        val frac = scaled - scaled.toInt()
        return lerp(PERIODIC_KEY_COLORS[idx0], PERIODIC_KEY_COLORS[idx1], frac)
    }

    /**
     * Smoothly orbiting SweepGradient whose color at 0 deg == 360 deg and phase 0 == phase 1.
     * Ideal for liquid-neon perimeter borders and outer halos around rounded rects / pills.
     */
    fun rotatingSweepBrush(
        phase: Float,
        center: Offset,
        alpha: Float = 1f,
    ): Brush {
        val p = ((phase % 1f) + 1f) % 1f
        val clampedAlpha = alpha.coerceIn(0f, 1f)
        val stops = Array(SWEEP_SEGMENTS + 1) { i ->
            val pos = i.toFloat() / SWEEP_SEGMENTS.toFloat()
            val c = samplePeriodicSpectrum(pos - p)
            pos to if (clampedAlpha < 0.999f) c.copy(alpha = c.alpha * clampedAlpha) else c
        }
        return Brush.sweepGradient(
            colorStops = stops,
            center = center,
        )
    }

    /**
     * Mathematically seamless flowing linear gradient using TileMode.Repeated.
     * Moving start/end along the period vector by `phase * vector` makes phase 0 and phase 1 identical
     * at every pixel with zero clamp flat-spots and zero jump.
     */
    fun periodicLinearBrush(
        phase: Float,
        width: Float,
        height: Float,
        periodScale: Float = 1.35f,
        verticalRatio: Float = 0.28f,
    ): Brush {
        val p = ((phase % 1f) + 1f) % 1f
        val dx = (width * periodScale).coerceAtLeast(1f)
        val dy = height * verticalRatio
        val start = Offset(dx * p, dy * p)
        val end = Offset(start.x + dx, start.y + dy)
        return Brush.linearGradient(
            colors = PERIODIC_LINEAR_COLORS,
            start = start,
            end = end,
            tileMode = TileMode.Repeated,
        )
    }

    /**
     * Seamless flowing shimmer ribbon for skeleton loading bars.
     */
    fun periodicShimmerBrush(
        phase: Float,
        width: Float,
        peakAlpha: Float = 0.30f,
    ): Brush {
        val p = ((phase % 1f) + 1f) % 1f
        val dx = (width * 1.45f).coerceAtLeast(1f)
        val startX = dx * p
        return Brush.linearGradient(
            colorStops = arrayOf(
                0.00f to Color.Transparent,
                0.28f to Color.Transparent,
                0.44f to AccentCyan.copy(alpha = peakAlpha * 0.85f),
                0.56f to AccentViolet.copy(alpha = peakAlpha),
                0.68f to AccentMagenta.copy(alpha = peakAlpha * 0.72f),
                0.84f to Color.Transparent,
                1.00f to Color.Transparent,
            ),
            start = Offset(startX, 0f),
            end = Offset(startX + dx, 0f),
            tileMode = TileMode.Repeated,
        )
    }
}

/**
 * Continuous monotonic phase accumulator in [0f, 1f).
 * Speed smoothly interpolates when `fast` toggles, so the animation never resets or jerks.
 */
@Composable
fun rememberContinuousAiPhase(
    active: Boolean,
    fast: Boolean = false,
    baseCyclesPerSec: Float = 0.24f,
    fastCyclesPerSec: Float = 0.54f,
): State<Float> {
    val speed by animateFloatAsState(
        targetValue = if (fast) fastCyclesPerSec else baseCyclesPerSec,
        animationSpec = tween(durationMillis = 520),
        label = "ai_continuous_phase_speed",
    )
    val latestSpeed by rememberUpdatedState(speed)
    val phaseState = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dtSec = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    phaseState.floatValue = (phaseState.floatValue + dtSec * latestSpeed) % 1f
                }
                lastNanos = frameNanos
            }
        }
    }
    return phaseState
}
