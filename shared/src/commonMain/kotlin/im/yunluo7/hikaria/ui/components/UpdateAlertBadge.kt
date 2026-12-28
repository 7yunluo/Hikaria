// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val UPDATE_ALERT_BADGE_COLOR: Color = Color(0xFFE53935)

fun DrawScope.drawUpdateAlertBubble(
    center: Offset,
    radiusPx: Float,
    containerColor: Color = UPDATE_ALERT_BADGE_COLOR,
    contentColor: Color = Color.White,
) {
    if (radiusPx <= 0f) return
    drawCircle(
        color = containerColor,
        radius = radiusPx,
        center = center,
    )
    drawLine(
        color = contentColor,
        start = Offset(center.x, center.y - radiusPx * 0.48f),
        end = Offset(center.x, center.y - radiusPx * 0.04f),
        strokeWidth = (radiusPx * 0.25f).coerceAtLeast(1.25f),
        cap = StrokeCap.Round,
    )
    drawCircle(
        color = contentColor,
        radius = (radiusPx * 0.14f).coerceAtLeast(1f),
        center = Offset(center.x, center.y + radiusPx * 0.46f),
    )
}

@Composable
fun UpdateAlertBadge(
    modifier: Modifier = Modifier,
    size: Dp = 15.dp,
    containerColor: Color = UPDATE_ALERT_BADGE_COLOR,
    contentColor: Color = Color.White,
    contentDescription: String? = "有可用更新",
) {
    val semanticsModifier = if (contentDescription != null) {
        modifier.semantics { this.contentDescription = contentDescription }
    } else {
        modifier
    }
    Canvas(modifier = semanticsModifier.size(size)) {
        val radiusPx = minOf(this.size.width, this.size.height) / 2f
        drawUpdateAlertBubble(
            center = center,
            radiusPx = radiusPx,
            containerColor = containerColor,
            contentColor = contentColor,
        )
    }
}
