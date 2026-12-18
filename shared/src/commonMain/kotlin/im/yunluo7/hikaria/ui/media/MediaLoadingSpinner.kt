// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val SPINNER_ROTATION_SPEC = infiniteRepeatable<Float>(
    animation = tween(durationMillis = 950, easing = LinearEasing),
    repeatMode = RepeatMode.Restart,
)

private val SPINNER_SWEEP_SPEC = infiniteRepeatable<Float>(
    animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
    repeatMode = RepeatMode.Reverse,
)

private val SPINNER_PROGRESS_SPEC = tween<Float>(durationMillis = 180, easing = LinearEasing)

@Composable
fun MediaLoadingSpinner(
    progress: Float? = null,
    size: Dp = 42.dp,
    strokeWidth: Dp = 2.5.dp,
    showBackdrop: Boolean = true,
    backdropColor: Color = Color.Black.copy(alpha = 0.45f),
    ringColor: Color = Color.White,
    trackColor: Color = Color.White.copy(alpha = 0.24f),
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "media_loading_spinner")
    val rotationState = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = SPINNER_ROTATION_SPEC,
        label = "media_loading_spinner_rotation",
    )
    val indeterminateSweepState = transition.animateFloat(
        initialValue = 85f,
        targetValue = 255f,
        animationSpec = SPINNER_SWEEP_SPEC,
        label = "media_loading_spinner_sweep",
    )
    val isDeterminate = progress != null && progress > 0.01f && progress < 0.999f
    val determinateSweepState = if (progress != null) {
        animateFloatAsState(
            targetValue = if (isDeterminate) (progress * 360f).coerceIn(28f, 352f) else 85f,
            animationSpec = SPINNER_PROGRESS_SPEC,
            label = "media_loading_spinner_progress",
        )
    } else {
        null
    }
    val density = LocalDensity.current
    val stroke = remember(strokeWidth, density) {
        Stroke(width = with(density) { strokeWidth.toPx() }, cap = StrokeCap.Round)
    }
    val innerPad = if (showBackdrop) (size * 0.22f).coerceAtLeast(4.dp) else 2.dp

    Canvas(
        modifier = modifier
            .size(size)
            .then(
                if (showBackdrop) {
                    Modifier
                        .clip(CircleShape)
                        .background(backdropColor)
                } else {
                    Modifier
                },
            )
            .padding(innerPad),
    ) {
        val activeSweep = if (isDeterminate && determinateSweepState != null) {
            determinateSweepState.value
        } else {
            indeterminateSweepState.value
        }
        if (showBackdrop || isDeterminate) {
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = stroke,
            )
        }
        drawArc(
            color = ringColor,
            startAngle = rotationState.value - 90f,
            sweepAngle = activeSweep,
            useCenter = false,
            style = stroke,
        )
    }
}
