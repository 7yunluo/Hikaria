// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.voice

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import im.yunluo7.hikaria.model.VoiceCallPhase
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private val CallingPaletteA = listOf(
    Color(0xFFB456D8),
    Color(0xFF8148EC),
    Color(0xFF20A4D7),
    Color(0xFF3F8BEA),
)

private val CallingPaletteB = listOf(
    Color(0xFF4576E9),
    Color(0xFF3B7AF1),
    Color(0xFF08B0A3),
    Color(0xFF17AAE4),
)

private val ConnectedPalette = listOf(
    Color(0xFF07A9AC),
    Color(0xFF07BA63),
    Color(0xFFA9CC66),
    Color(0xFF5AB147),
)

private val AlertPalette = listOf(
    Color(0xFFE86958),
    Color(0xFFE7618F),
    Color(0xFFDB904C),
    Color(0xFFDE7238),
)

/**
 * Animated 4-lobe fluid mesh gradient background for voice calls.
 * Transitions with a circular reveal when the call connects and gently shifts hues when weak/ending.
 */
@Composable
fun VoiceCallBackdrop(
    phase: VoiceCallPhase,
    signalBars: Int,
    modifier: Modifier = Modifier,
    darkScrimAlpha: Float = 0.18f,
    avatarCenterFractionY: Float = 0.36f,
) {
    val infinite = rememberInfiniteTransition(label = "voiceBackdrop")
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "drift",
    )
    val breathe by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4_800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breathe",
    )

    val connectedReveal = remember { Animatable(if (phase == VoiceCallPhase.ACTIVE) 1f else 0f) }
    val alertMix = remember { Animatable(0f) }

    LaunchedEffect(phase) {
        if (phase == VoiceCallPhase.ACTIVE) {
            connectedReveal.animateTo(1f, tween(durationMillis = 560, easing = FastOutSlowInEasing))
        } else if (phase == VoiceCallPhase.DIALING || phase == VoiceCallPhase.RINGING || phase == VoiceCallPhase.IDLE) {
            connectedReveal.snapTo(0f)
        }
    }

    val isAlert = phase == VoiceCallPhase.ENDED || (phase == VoiceCallPhase.ACTIVE && signalBars <= 1)
    LaunchedEffect(isAlert) {
        alertMix.animateTo(if (isAlert) 1f else 0f, tween(durationMillis = 420))
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val angle = drift * (2f * PI.toFloat())

        fun drawMesh(palette: List<Color>, alpha: Float) {
            val baseColor = lerp(palette[0], palette[3], 0.45f).copy(alpha = alpha)
            drawRect(color = baseColor)
            val radius = maxOf(w, h) * 0.92f
            val lobeCenters = listOf(
                Offset(w * (0.20f + 0.18f * cos(angle)), h * (0.18f + 0.14f * sin(angle))),
                Offset(w * (0.82f + 0.14f * sin(angle + 1.4f)), h * (0.24f + 0.16f * cos(angle + 1.4f))),
                Offset(w * (0.22f + 0.16f * sin(angle + 2.9f)), h * (0.78f + 0.14f * cos(angle + 2.9f))),
                Offset(w * (0.80f + 0.18f * cos(angle + 4.2f)), h * (0.80f + 0.16f * sin(angle + 4.2f))),
            )
            for (idx in palette.indices) {
                val c = palette[idx]
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(c.copy(alpha = alpha * 0.95f), c.copy(alpha = 0f)),
                        center = lobeCenters[idx],
                        radius = radius,
                    ),
                )
            }
        }

        val callingBlended = List(4) { i -> lerp(CallingPaletteA[i], CallingPaletteB[i], breathe) }
        val activeMix = connectedReveal.value
        val alert = alertMix.value

        if (activeMix < 0.999f) {
            val base = List(4) { i -> lerp(callingBlended[i], AlertPalette[i], alert) }
            drawMesh(base, 1f)
        }
        if (activeMix > 0.001f) {
            val connected = List(4) { i -> lerp(ConnectedPalette[i], AlertPalette[i], alert) }
            if (activeMix >= 0.999f) {
                drawMesh(connected, 1f)
            } else {
                val cx = w * 0.5f
                val cy = h * avatarCenterFractionY
                val maxR = hypot(maxOf(cx, w - cx), maxOf(cy, h - cy))
                val revealR = (maxR * activeMix).coerceAtLeast(1f)
                // Soft-edged radial crossfade overlay approximates a circular reveal cleanly on all backends.
                val edge = (revealR * 1.18f).coerceAtLeast(2f)
                val centerMix = lerp(connected[0], connected[1], 0.5f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0f to connected[1].copy(alpha = 0.96f),
                            0.65f to centerMix.copy(alpha = 0.92f),
                            1f to connected[2].copy(alpha = 0f),
                        ),
                        center = Offset(cx, cy),
                        radius = edge,
                    ),
                    radius = edge,
                    center = Offset(cx, cy),
                )
                drawMesh(connected, alpha = activeMix * 0.65f)
            }
        }

        if (darkScrimAlpha > 0f) {
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to Color.Black.copy(alpha = darkScrimAlpha * 1.35f),
                        0.45f to Color.Black.copy(alpha = darkScrimAlpha * 0.35f),
                        1f to Color.Black.copy(alpha = darkScrimAlpha * 1.85f),
                    ),
                ),
            )
        }
    }
}
