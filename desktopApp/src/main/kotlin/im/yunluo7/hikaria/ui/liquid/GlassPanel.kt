// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.liquid

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import im.yunluo7.hikaria.ui.theme.LocalLiquidGlass
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop

/**
 * 全窗唯一底层采样源（由 WallpaperLayer 提供）。
 * 遵守单层玻璃铁律：只允许外层浮岛面板采样此 Backdrop，面板内部子组件严禁再挂 drawBackdrop。
 */
val LocalRootBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    opacityOverride: Float? = null,
    blurOverrideDp: Float? = null,
    elevated: Boolean = false,
    showGlow: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val backdrop = LocalRootBackdrop.current
    val useGlassBlur = LocalLiquidGlass.current && backdrop != null

    val effectiveBlurDp = (blurOverrideDp ?: liuli.blurDp).coerceAtLeast(0f)
    val baseOpacity = opacityOverride ?: if (elevated) {
        maxOf(liuli.materialOpacity + 0.24f, 0.84f).coerceAtMost(0.96f)
    } else {
        liuli.materialOpacity
    }
    val effectiveAlpha = when {
        !liuli.hasWallpaper && !elevated -> maxOf(baseOpacity, 0.88f)
        !useGlassBlur -> maxOf(baseOpacity + 0.22f, 0.88f).coerceAtMost(0.96f)
        else -> baseOpacity.coerceIn(0.20f, 0.96f)
    }

    val tintColor = (if (elevated) liuli.acrylicElevated else liuli.acrylicBase).copy(alpha = effectiveAlpha)
    val shadowRadius = if (elevated) 16.dp else 10.dp
    val shadowAlpha = (liuli.shadowAlpha * if (elevated) 1.25f else 0.75f).coerceIn(0f, 0.85f)

    val panelModifier = modifier
        .dropShadow(
            shape = shape,
            shadow = Shadow(
                radius = shadowRadius,
                color = Color.Black,
                alpha = shadowAlpha,
            ),
        )
        .then(
            if (useGlassBlur && effectiveBlurDp > 0.5f) {
                Modifier.drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    effects = {
                        downscaleFactor = 2
                        val px = effectiveBlurDp.dp.toPx()
                        blur(px, px)
                    },
                )
            } else {
                Modifier
            },
        )
        .clip(shape)
        .background(tintColor, shape)
        .then(
            if (showGlow && liuli.glowColor.alpha > 0.005f) {
                Modifier.border(
                    width = 1.dp,
                    color = liuli.glowColor.copy(alpha = (liuli.glowColor.alpha * 1.15f).coerceAtMost(0.45f)),
                    shape = shape,
                )
            } else {
                Modifier.border(1.dp, liuli.hairline, shape)
            },
        )

    Box(modifier = panelModifier, content = content)
}

@Composable
fun SolidFloatingCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    backgroundColor: Color = LocalLiuliPalette.current.acrylicElevated.copy(alpha = 0.94f),
    borderColor: Color = LocalLiuliPalette.current.hairline,
    elevationDp: Dp = 8.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .dropShadow(
                shape = shape,
                shadow = Shadow(
                    radius = elevationDp,
                    color = Color.Black,
                    alpha = LocalLiuliPalette.current.shadowAlpha,
                ),
            )
            .clip(shape)
            .background(backgroundColor, shape)
            .border(1.dp, borderColor, shape),
        content = content,
    )
}
