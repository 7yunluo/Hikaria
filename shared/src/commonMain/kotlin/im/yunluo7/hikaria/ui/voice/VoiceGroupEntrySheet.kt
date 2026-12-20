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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.model.VoiceGroupCallStatus

/**
 * Confirmation / preview dialog shown when starting or joining a group voice call,
 * or when switching away from another ongoing call.
 */
@Composable
fun VoiceGroupEntrySheet(
    groupName: String,
    ongoingStatus: VoiceGroupCallStatus?,
    busyOtherCallName: String?,
    onConfirm: (startMuted: Boolean) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    groupAvatarContent: (@Composable () -> Unit)? = null,
) {
    var startMuted by remember { mutableStateOf(false) }
    val isOngoing = ongoingStatus != null && ongoingStatus.active && ongoingStatus.memberCount > 0
    val isSwitching = !busyOtherCallName.isNullOrBlank()

    val infinite = rememberInfiniteTransition(label = "groupEntryPulse")
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse",
    )

    val title = when {
        isSwitching -> "切换群语音通话"
        isOngoing -> "群语音进行中"
        else -> "发起群语音"
    }
    val description = when {
        isSwitching -> "当前正在与「$busyOtherCallName」通话，是否退出当前通话并加入「$groupName」？"
        isOngoing -> "「$groupName」已有 ${ongoingStatus.memberCount} 人正在语音通话中，离开聊天界面不会中断通话。"
        else -> "将在「$groupName」开启语音通话房间；退出你的语音连接不会影响其他已加入成员。"
    }
    val primaryLabel = when {
        isSwitching -> "切换并加入"
        isOngoing -> "加入群语音"
        else -> "开始群语音"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.52f))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xF71A2232), Color(0xF7131926)),
                    ),
                )
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(24.dp))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {},
                )
                .padding(horizontal = 22.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier.size(92.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .graphicsLayer {
                            val s = 1f + pulse * 0.36f
                            scaleX = s
                            scaleY = s
                            alpha = (1f - pulse) * 0.45f
                        }
                        .clip(CircleShape)
                        .background(if (isOngoing) Color(0xFF19B58C) else Color(0xFF4B84F0)),
                )
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                if (isOngoing) listOf(Color(0xFF0FA783), Color(0xFF2889E0))
                                else listOf(Color(0xFF4576E9), Color(0xFF17AAE4)),
                            ),
                        )
                        .border(1.5.dp, Color.White.copy(alpha = 0.36f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isOngoing && groupAvatarContent != null) {
                        groupAvatarContent()
                    } else {
                        Image(
                            imageVector = VoiceCallIcons.GroupVoice,
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(Color.White),
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            BasicText(
                text = title,
                style = TextStyle(
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(8.dp))

            BasicText(
                text = description,
                style = TextStyle(
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center,
                ),
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (startMuted) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.08f))
                    .border(
                        0.75.dp,
                        if (startMuted) Color.White.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.14f),
                        RoundedCornerShape(999.dp),
                    )
                    .clickable { startMuted = !startMuted }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Image(
                    imageVector = if (startMuted) VoiceCallIcons.MicOff else VoiceCallIcons.MicOn,
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(Color.White),
                    modifier = Modifier.size(16.dp),
                )
                BasicText(
                    text = if (startMuted) "加入时默认静音（已开启）" else "加入时默认静音",
                    style = TextStyle(
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.horizontalGradient(
                            if (isOngoing) listOf(Color(0xFF0FA783), Color(0xFF2889E0))
                            else listOf(Color(0xFF4576E9), Color(0xFF17AAE4)),
                        ),
                    )
                    .clickable { onConfirm(startMuted) },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = primaryLabel,
                    style = TextStyle(
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = "取消",
                    style = TextStyle(
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                )
            }
        }
    }
}
