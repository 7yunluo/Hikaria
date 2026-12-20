// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.voice

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.model.VoiceCallPhase
import im.yunluo7.hikaria.model.VoiceCallUiState
import im.yunluo7.hikaria.model.formatCallDuration

/**
 * Slim animated gradient banner pinned to the top of the main chat window when a call is minimized.
 */
@Composable
fun VoiceCallTopBanner(
    state: VoiceCallUiState,
    onExpand: () -> Unit,
    onToggleMute: () -> Unit,
    onHangup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "topBannerDot")
    val dotAlpha by infinite.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "dotAlpha",
    )

    val text = if (state.phase == VoiceCallPhase.ACTIVE) {
        "正在与 ${state.peerName.ifBlank { state.peerUin.toString() }} 通话 · ${formatCallDuration(state.elapsedSeconds)}"
    } else {
        "${state.peerName.ifBlank { state.peerUin.toString() }} · ${state.statusText.ifBlank { "语音通话中" }}"
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .clickable(onClick = onExpand),
    ) {
        VoiceCallBackdrop(
            phase = state.phase,
            signalBars = state.quality.signalBars,
            darkScrimAlpha = 0.14f,
            avatarCenterFractionY = 0.5f,
            modifier = Modifier.fillMaxSize(),
        )
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .graphicsLayer { alpha = dotAlpha }
                    .clip(CircleShape)
                    .background(Color.White),
            )
            BasicText(
                text = text,
                style = TextStyle(
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (state.muted) Color.White else Color.White.copy(alpha = 0.20f))
                    .clickable(onClick = onToggleMute),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    imageVector = if (state.muted) VoiceCallIcons.MicOff else VoiceCallIcons.MicOn,
                    contentDescription = "静音切换",
                    colorFilter = ColorFilter.tint(if (state.muted) Color(0xFF1A222C) else Color.White),
                    modifier = Modifier.size(15.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFEB5545))
                    .clickable(onClick = onHangup),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    imageVector = VoiceCallIcons.Hangup,
                    contentDescription = "挂断",
                    colorFilter = ColorFilter.tint(Color.White),
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}
