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
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.model.formatCallDuration

/**
 * Slim live banner shown at the top of a group chat whenever a group voice call is ongoing
 * or the local user is already participating in that group's call.
 */
@Composable
fun VoiceGroupOngoingBanner(
    memberCount: Int,
    joinedHere: Boolean,
    elapsedSeconds: Long,
    onBannerClick: () -> Unit,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "groupVoiceBanner")
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )

    val gradient = if (joinedHere) {
        Brush.horizontalGradient(listOf(Color(0xE80A8C72), Color(0xE8109A82), Color(0xE82684D9)))
    } else {
        Brush.horizontalGradient(listOf(Color(0xE81B5FB8), Color(0xE82684D9), Color(0xE80F9C84)))
    }

    val safeCount = memberCount.coerceAtLeast(1)
    val title = if (joinedHere) "你正在群语音中" else "群语音进行中"
    val subtitle = if (joinedHere) {
        "$safeCount 人参与 · ${formatCallDuration(elapsedSeconds)}"
    } else {
        "已有 $safeCount 人正在通话 · 点击加入"
    }
    val actionLabel = if (joinedHere) "回到通话" else "加入"

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(gradient)
            .border(0.75.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
            .clickable(onClick = onBannerClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.20f)),
            contentAlignment = Alignment.Center,
        ) {
            LiveWaveBars(pulse = pulse)
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            BasicText(
                text = title,
                style = TextStyle(
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BasicText(
                text = subtitle,
                style = TextStyle(
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(Color.White)
                .clickable(onClick = onActionClick)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = actionLabel,
                style = TextStyle(
                    color = if (joinedHere) Color(0xFF0A755E) else Color(0xFF1553A3),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
            )
        }
    }
}

/**
 * Compact live voice badge rendered inside group rows in the room list when a group call is ongoing.
 */
@Composable
fun VoiceGroupListBadge(
    memberCount: Int,
    joinedHere: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val bg = if (joinedHere) Color(0xFF10A37F) else Color(0xFF199577).copy(alpha = 0.90f)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Canvas(modifier = Modifier.size(width = 8.dp, height = 8.dp)) {
            val barW = size.width * 0.24f
            val gap = (size.width - barW * 3f) / 2f
            val heights = listOf(0.50f, 1.0f, 0.65f)
            val r = CornerRadius(barW / 2f, barW / 2f)
            for (i in 0..2) {
                val h = size.height * heights[i]
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(i * (barW + gap), (size.height - h) / 2f),
                    size = Size(barW, h),
                    cornerRadius = r,
                )
            }
        }
        BasicText(
            text = "${memberCount.coerceAtLeast(1)}",
            style = TextStyle(
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun LiveWaveBars(pulse: Float) {
    Canvas(modifier = Modifier.size(width = 14.dp, height = 13.dp)) {
        val barW = size.width * 0.22f
        val gap = (size.width - barW * 3f) / 2f
        val levels = listOf(
            0.38f + 0.50f * pulse,
            0.95f - 0.35f * pulse,
            0.46f + 0.44f * (1f - pulse),
        )
        val r = CornerRadius(barW / 2f, barW / 2f)
        for (i in 0..2) {
            val h = size.height * levels[i]
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(i * (barW + gap), (size.height - h) / 2f),
                size = Size(barW, h),
                cornerRadius = r,
            )
        }
    }
}
