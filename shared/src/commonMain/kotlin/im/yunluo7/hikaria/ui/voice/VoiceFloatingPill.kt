// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.voice

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.model.VoiceCallKind
import im.yunluo7.hikaria.model.VoiceCallPhase
import im.yunluo7.hikaria.model.VoiceCallUiState
import im.yunluo7.hikaria.model.formatCallDuration

private val PillShape = RoundedCornerShape(24.dp)
private val PillRed = Color(0xFFEB5545)
private val PillGreen = Color(0xFF2BC866)
private val PillDarkIcon = Color(0xFF1A222C)

/**
 * Compact glass floating call capsule used across Android (in-app & system overlay) and Desktop (always-on-top mini window).
 */
@Composable
fun VoiceFloatingPill(
    state: VoiceCallUiState,
    onExpand: () -> Unit,
    onToggleMute: () -> Unit,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onHangup: () -> Unit,
    modifier: Modifier = Modifier,
    avatarContent: @Composable () -> Unit,
) {
    val infinite = rememberInfiniteTransition(label = "floatingPill")
    val ringPulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ringPulse",
    )
    val muteBg by animateColorAsState(
        targetValue = if (state.muted) Color.White else Color.White.copy(alpha = 0.22f),
        animationSpec = tween(160),
        label = "pillMuteBg",
    )
    val energy = maxOf(
        state.quality.remoteAudioLevel,
        if (state.muted) 0f else state.quality.localAudioLevel * 0.7f,
    )

    Box(
        modifier = modifier
            .width(296.dp)
            .height(74.dp)
            .shadow(
                elevation = 14.dp,
                shape = PillShape,
                ambientColor = Color.Black.copy(alpha = 0.45f),
                spotColor = Color.Black.copy(alpha = 0.50f),
            )
            .clip(PillShape)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.44f),
                        Color.White.copy(alpha = 0.14f),
                    ),
                ),
                shape = PillShape,
            )
            .clickable(onClick = onExpand),
    ) {
        VoiceCallBackdrop(
            phase = state.phase,
            signalBars = state.quality.signalBars,
            darkScrimAlpha = 0.28f,
            avatarCenterFractionY = 0.5f,
            modifier = Modifier.fillMaxSize(),
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .graphicsLayer {
                            val boost = if (state.phase == VoiceCallPhase.ACTIVE && !state.muted) {
                                0.04f + energy * 0.12f
                            } else {
                                ringPulse * 0.08f
                            }
                            scaleX = 1f + boost
                            scaleY = 1f + boost
                            alpha = 0.35f + ringPulse * 0.28f
                        }
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.35f)),
                )
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .border(1.2.dp, Color.White.copy(alpha = 0.72f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    avatarContent()
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                BasicText(
                    text = state.peerName.ifBlank { state.peerUin.toString() },
                    style = TextStyle(
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MiniEqualizer(
                        active = state.phase == VoiceCallPhase.ACTIVE,
                        energy = energy,
                        muted = state.muted,
                        pulse = ringPulse,
                    )
                    val isGroup = state.callKind == VoiceCallKind.GROUP
                    val groupCount = maxOf(
                        state.participants.size,
                        state.groupCallStatuses[state.groupCode]?.memberCount ?: 0,
                        1,
                    )
                    val subtitle = when {
                        isGroup && state.phase == VoiceCallPhase.ACTIVE -> "${groupCount}人 · ${formatCallDuration(state.elapsedSeconds)}"
                        isGroup -> "${groupCount}人 · ${state.statusText.ifBlank { "群语音" }}"
                        state.phase == VoiceCallPhase.ACTIVE -> formatCallDuration(state.elapsedSeconds)
                        else -> state.statusText.ifBlank { "通话中" }
                    }
                    BasicText(
                        text = subtitle,
                        style = TextStyle(
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum",
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (state.phase == VoiceCallPhase.RINGING) {
                PillActionCircle(
                    icon = VoiceCallIcons.Hangup,
                    contentDescription = "拒接",
                    background = PillRed,
                    tint = Color.White,
                    onClick = onReject,
                )
                PillActionCircle(
                    icon = VoiceCallIcons.Phone,
                    contentDescription = "接听",
                    background = PillGreen,
                    tint = Color.White,
                    onClick = onAccept,
                )
            } else {
                PillActionCircle(
                    icon = if (state.muted) VoiceCallIcons.MicOff else VoiceCallIcons.MicOn,
                    contentDescription = if (state.muted) "取消静音" else "静音",
                    background = muteBg,
                    tint = if (state.muted) PillDarkIcon else Color.White,
                    onClick = onToggleMute,
                )
                PillActionCircle(
                    icon = if (state.callKind == VoiceCallKind.GROUP) VoiceCallIcons.Leave else VoiceCallIcons.Hangup,
                    contentDescription = if (state.callKind == VoiceCallKind.GROUP) "退出群语音" else "挂断",
                    background = PillRed,
                    tint = Color.White,
                    onClick = onHangup,
                )
            }
        }
    }
}

@Composable
private fun PillActionCircle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    background: Color,
    tint: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(background)
            .border(0.6.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = icon,
            contentDescription = contentDescription,
            colorFilter = ColorFilter.tint(tint),
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun MiniEqualizer(
    active: Boolean,
    energy: Float,
    muted: Boolean,
    pulse: Float,
) {
    Canvas(modifier = Modifier.size(width = 12.dp, height = 11.dp)) {
        val w = size.width
        val h = size.height
        val barW = w * 0.24f
        val gap = (w - barW * 3f) / 2f
        val levels = when {
            muted -> listOf(0.26f, 0.26f, 0.26f)
            active -> {
                val base = (0.30f + energy * 0.70f).coerceIn(0.30f, 1f)
                listOf(
                    (base * (0.65f + 0.35f * pulse)).coerceIn(0.28f, 1f),
                    base,
                    (base * (1.0f - 0.35f * pulse)).coerceIn(0.28f, 1f),
                )
            }
            else -> listOf(
                0.30f + 0.35f * pulse,
                0.55f - 0.25f * pulse,
                0.30f + 0.45f * pulse,
            )
        }
        val radius = CornerRadius(barW / 2f, barW / 2f)
        for (i in 0..2) {
            val bh = h * levels[i]
            drawRoundRect(
                color = if (muted) Color.White.copy(alpha = 0.55f) else Color.White,
                topLeft = Offset(i * (barW + gap), (h - bh) / 2f),
                size = Size(barW, bh),
                cornerRadius = radius,
            )
        }
    }
}
