// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color

/**
 * 默认人形轮廓头像占位组件，用于匿名截图等需要屏蔽真实头像的场景。
 */
@Composable
fun DefaultAvatarSilhouette(
    backgroundColor: Color,
    foregroundColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(backgroundColor),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            val tint = foregroundColor.copy(alpha = 0.88f)
            drawCircle(
                color = tint,
                radius = w * 0.18f,
                center = Offset(w * 0.5f, h * 0.38f),
            )
            drawOval(
                color = tint,
                topLeft = Offset(w * 0.16f, h * 0.61f),
                size = Size(w * 0.68f, h * 0.54f),
            )
        }
    }
}
