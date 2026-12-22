// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.voice

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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

/**
 * Inline pinned section rendered directly below the conversation search bar and above pinned rooms.
 * Displays only the user's current active voice call (private or group) so unjoined ongoing group
 * calls never flood the top of the chat list. Takes zero height when idle.
 */
@Composable
fun VoiceRoomsPinnedSection(
    state: VoiceCallUiState,
    resolveRoomName: (roomId: Long) -> String,
    onExpandActiveCall: () -> Unit,
    onRequestSidecarLogin: (() -> Unit)? = null,
    avatarContent: @Composable (id: Long, name: String, isGroup: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasActiveLocal = state.phase != VoiceCallPhase.IDLE && state.phase != VoiceCallPhase.ENDED
    val needsSidecarLogin = !hasActiveLocal &&
        state.sidecarStatus.enabled &&
        state.sidecarStatus.connected &&
        !state.sidecarStatus.ntqqLoggedIn &&
        onRequestSidecarLogin != null
    if (!hasActiveLocal && !needsSidecarLogin) {
        return
    }

    if (needsSidecarLogin) {
        SidecarLoginPromptBanner(
            onClick = { onRequestSidecarLogin() },
            modifier = modifier,
        )
        return
    }

    val infinite = rememberInfiniteTransition(label = "roomsPinnedVoice")
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val isGroup = state.callKind == VoiceCallKind.GROUP
        val avatarId = if (isGroup) -state.groupCode else state.peerUin
        val displayName = state.peerName.ifBlank {
            resolveRoomName(avatarId).ifBlank { if (isGroup) state.groupCode.toString() else state.peerUin.toString() }
        }
        val groupCount = maxOf(
            state.participants.size,
            state.groupCallStatuses[state.groupCode]?.memberCount ?: 0,
            1,
        )
        val subtitle = when {
            isGroup && state.isMediaReady ->
                "群语音中 · $groupCount 人 · ${formatCallDuration(state.elapsedSeconds)}"
            isGroup ->
                "群语音 · ${state.statusText.ifBlank { "正在连接语音媒体…" }}"
            state.isMediaReady ->
                "语音通话中 · ${formatCallDuration(state.elapsedSeconds)}"
            else ->
                state.statusText.ifBlank { "正在建立语音媒体…" }
        }
        PinnedVoiceCard(
            id = avatarId,
            name = displayName,
            subtitle = subtitle,
            isGroup = isGroup,
            actionLabel = "回到通话",
            accentGradient = listOf(Color(0xEE0B8D73), Color(0xEE139D85), Color(0xEE2382DA)),
            actionTextColor = Color(0xFF0A6F5A),
            pulse = pulse,
            onCardClick = onExpandActiveCall,
            onActionClick = onExpandActiveCall,
            avatarContent = avatarContent,
        )
    }
}

@Composable
private fun SidecarLoginPromptBanner(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(Color(0xEEB45309), Color(0xEED97706)),
                ),
            )
            .border(1.dp, Color.White.copy(alpha = 0.24f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                text = "语音 Sidecar 未登录",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            BasicText(
                text = "点击弹出二维码重新扫码登录",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 11.sp,
                ),
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(Color.White)
                .padding(horizontal = 11.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = "扫码登录",
                style = TextStyle(
                    color = Color(0xFF92400E),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
    }
}

@Composable
private fun PinnedVoiceCard(
    id: Long,
    name: String,
    subtitle: String,
    isGroup: Boolean,
    actionLabel: String,
    accentGradient: List<Color>,
    actionTextColor: Color,
    pulse: Float,
    onCardClick: () -> Unit,
    onActionClick: () -> Unit,
    avatarContent: @Composable (id: Long, name: String, isGroup: Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.horizontalGradient(accentGradient))
            .border(0.75.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
            .clickable(onClick = onCardClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(
            modifier = Modifier.size(38.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .graphicsLayer {
                        val s = 1f + pulse * 0.12f
                        scaleX = s
                        scaleY = s
                        alpha = 0.28f + pulse * 0.28f
                    }
                    .clip(CircleShape)
                    .background(Color.White),
            )
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .border(1.dp, Color.White.copy(alpha = 0.72f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                avatarContent(id, name, isGroup)
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            BasicText(
                text = name,
                style = TextStyle(
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Canvas(modifier = Modifier.size(width = 10.dp, height = 9.dp)) {
                    val barW = size.width * 0.24f
                    val gap = (size.width - barW * 3f) / 2f
                    val levels = listOf(
                        0.36f + 0.54f * pulse,
                        0.96f - 0.36f * pulse,
                        0.44f + 0.48f * (1f - pulse),
                    )
                    val radius = CornerRadius(barW / 2f, barW / 2f)
                    for (i in 0..2) {
                        val h = size.height * levels[i]
                        drawRoundRect(
                            color = Color.White,
                            topLeft = Offset(i * (barW + gap), (size.height - h) / 2f),
                            size = Size(barW, h),
                            cornerRadius = radius,
                        )
                    }
                }
                BasicText(
                    text = subtitle,
                    style = TextStyle(
                        color = Color.White.copy(alpha = 0.90f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(Color.White)
                .clickable(onClick = onActionClick)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = actionLabel,
                style = TextStyle(
                    color = actionTextColor,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
            )
        }
    }
}
