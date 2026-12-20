// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.voice

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import im.yunluo7.hikaria.model.VoiceCallPhase
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Dual-layer rotating organic wave halo encircling the peer avatar, reacting smoothly to call state and audio energy.
 */
@Composable
fun VoiceAvatarWaves(
    phase: VoiceCallPhase,
    audioLevel: Float,
    muted: Boolean,
    avatarSize: Dp = 140.dp,
    modifier: Modifier = Modifier,
    avatarContent: @Composable () -> Unit,
) {
    val infinite = rememberInfiniteTransition(label = "voiceWaves")
    val outerRot by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 11_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "outerRot",
    )
    val innerRot by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8_500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "innerRot",
    )
    val idlePulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "idlePulse",
    )

    val effectiveEnergy = when {
        phase == VoiceCallPhase.ENDED || phase == VoiceCallPhase.IDLE -> 0f
        phase == VoiceCallPhase.DIALING || phase == VoiceCallPhase.RINGING || phase == VoiceCallPhase.CONNECTING ->
            0.22f + idlePulse * 0.24f
        muted -> 0.08f
        else -> (0.14f + audioLevel.coerceIn(0f, 1f) * 0.86f)
    }
    val smoothEnergy by animateFloatAsState(
        targetValue = effectiveEnergy,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "smoothEnergy",
    )
    val connectedBounce by animateFloatAsState(
        targetValue = if (phase == VoiceCallPhase.ACTIVE) 1.0f else if (phase == VoiceCallPhase.RINGING) 0.96f + idlePulse * 0.04f else 0.97f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow),
        label = "connectedBounce",
    )

    val haloContainerSize = avatarSize * 1.72f
    Box(
        modifier = modifier.size(haloContainerSize),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val baseR = avatarSize.toPx() * 0.515f
            val amp = baseR * (0.09f + smoothEnergy * 0.22f)

            fun buildBlobPath(radius: Float, waveAmp: Float, phaseShift: Float, lobes: Int): Path {
                val steps = 48
                val path = Path()
                for (i in 0..steps) {
                    val theta = (i.toFloat() / steps) * (2f * PI.toFloat())
                    val wobble =
                        sin(theta * lobes + phaseShift) * 0.62f +
                            cos(theta * (lobes - 2) - phaseShift * 1.3f) * 0.38f
                    val r = radius + waveAmp * wobble
                    val x = cx + cos(theta) * r
                    val y = cy + sin(theta) * r
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                return path
            }

            if (smoothEnergy > 0.01f) {
                rotate(degrees = outerRot, pivot = androidx.compose.ui.geometry.Offset(cx, cy)) {
                    drawPath(
                        path = buildBlobPath(baseR + amp * 0.85f, amp * 0.72f, 0f, 7),
                        color = Color.White.copy(alpha = (0.14f + smoothEnergy * 0.14f).coerceAtMost(0.30f)),
                    )
                }
                rotate(degrees = innerRot, pivot = androidx.compose.ui.geometry.Offset(cx, cy)) {
                    drawPath(
                        path = buildBlobPath(baseR + amp * 0.42f, amp * 0.58f, 1.2f, 6),
                        color = Color.White.copy(alpha = (0.20f + smoothEnergy * 0.18f).coerceAtMost(0.42f)),
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .size(avatarSize)
                .graphicsLayer {
                    scaleX = connectedBounce
                    scaleY = connectedBounce
                }
                .clip(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            avatarContent()
        }
    }
}
