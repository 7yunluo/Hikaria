// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.voice

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun VoiceSignalBars(
    bars: Int,
    modifier: Modifier = Modifier.size(width = 18.dp, height = 14.dp),
    color: Color = Color.White,
) {
    val active = bars.coerceIn(0, 4)
    Canvas(modifier = modifier) {
        val barCount = 4
        val gap = size.width * 0.12f
        val barWidth = (size.width - gap * (barCount - 1)) / barCount
        val minH = size.height * 0.28f
        val maxH = size.height
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)

        for (i in 0 until barCount) {
            val fraction = i.toFloat() / (barCount - 1)
            val h = minH + (maxH - minH) * fraction
            val x = i * (barWidth + gap)
            val y = size.height - h
            drawRoundRect(
                color = if (i < active) color else color.copy(alpha = 0.30f),
                topLeft = Offset(x, y),
                size = Size(barWidth, h),
                cornerRadius = radius,
            )
        }
    }
}
