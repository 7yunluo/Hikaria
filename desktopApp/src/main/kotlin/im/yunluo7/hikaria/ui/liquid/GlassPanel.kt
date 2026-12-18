// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.liquid

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop as KyantBackdrop
import com.kyant.backdrop.backdrops.LayerBackdrop as KyantLayerBackdrop
import com.kyant.backdrop.drawBackdrop as kyantDrawBackdrop
import com.kyant.backdrop.drawPlainBackdrop as kyantDrawPlainBackdrop
import com.kyant.backdrop.effects.blur as kyantBlur
import com.kyant.backdrop.effects.lens as kyantLens
import com.kyant.backdrop.effects.vibrancy as kyantVibrancy
import com.kyant.backdrop.highlight.Highlight as KyantHighlight
import com.kyant.backdrop.shadow.Shadow as KyantShadow
import im.yunluo7.hikaria.ui.theme.GlassMaterialStyle
import im.yunluo7.hikaria.ui.theme.LocalLiquidGlass
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.BackdropEffectScope
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import com.kyant.backdrop.BackdropEffectScope as KyantBackdropEffectScope

/**
 * 全窗唯一底层采样源（由 WallpaperLayer 提供）。
 * 遵守单层玻璃铁律：只允许外层浮岛面板以及直接铺在壁纸上的聊天气泡/输入控件采样此 Backdrop，
 * 面板内部子组件严禁再挂 drawBackdrop。
 */
val LocalRootBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

/**
 * 当前作用域的 Backdrop 采样源。
 * 默认回退到 [LocalRootBackdrop]；在聊天面板顶栏/底栏等浮层作用域中，可提供合并了消息列表内容的 [CombinedBackdrop]。
 */
val LocalBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * 液态玻璃模式下的全窗底层采样源（由 WallpaperLayer 提供）。
 */
val LocalLiquidRootBackdrop = staticCompositionLocalOf<KyantLayerBackdrop?> { null }

/**
 * 液态玻璃模式下当前作用域的采样源（默认回退到 [LocalLiquidRootBackdrop]）。
 */
val LocalLiquidBackdrop = staticCompositionLocalOf<KyantBackdrop?> { null }

enum class GlassPanelRole {
    PANEL,
    CAPSULE,
    POPOVER,
}

internal fun Shape.supportsLiquidLens(): Boolean =
    this is CornerBasedShape

private fun blendGlassColor(a: Color, b: Color, ratio: Float): Color {
    val t = ratio.coerceIn(0f, 1f)
    val inv = 1f - t
    return Color(
        red = (a.red * inv + b.red * t).coerceIn(0f, 1f),
        green = (a.green * inv + b.green * t).coerceIn(0f, 1f),
        blue = (a.blue * inv + b.blue * t).coerceIn(0f, 1f),
        alpha = 1f,
    )
}

/**
 * 将底层壁纸与上层实时内容（如全铺滚动聊天列表）合成为单个 Backdrop，供浮层面板一次采样模糊。
 */
@Immutable
class CombinedBackdrop(
    private val first: Backdrop,
    private val second: Backdrop,
) : Backdrop {
    override val isCoordinatesDependent: Boolean
        get() = first.isCoordinatesDependent || second.isCoordinatesDependent

    override val offsetResidualX: Float
        get() = second.offsetResidualX

    override val offsetResidualY: Float
        get() = second.offsetResidualY

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
        downscaleFactor: Int,
    ) {
        with(first) {
            drawBackdrop(density, coordinates, layerBlock, downscaleFactor)
        }
        with(second) {
            drawBackdrop(density, coordinates, layerBlock, downscaleFactor)
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CombinedBackdrop) return false
        return first == other.first && second == other.second
    }

    override fun hashCode(): Int = 31 * first.hashCode() + second.hashCode()
}

private val RectangleShapeProvider: () -> Shape = { RectangleShape }
private val EmptyDrawSurface: DrawScope.() -> Unit = {}

private val TopMessageBlurMaskBrush = Brush.verticalGradient(
    0.00f to Color.Transparent,
    0.22f to Color.Black.copy(alpha = 0.25f),
    0.48f to Color.Black.copy(alpha = 0.55f),
    0.78f to Color.Black.copy(alpha = 0.20f),
    1.00f to Color.Transparent,
)

private val BottomMessageBlurMaskBrush = Brush.verticalGradient(
    0.00f to Color.Transparent,
    0.25f to Color.Black.copy(alpha = 0.22f),
    0.52f to Color.Black.copy(alpha = 0.48f),
    0.80f to Color.Black.copy(alpha = 0.18f),
    1.00f to Color.Transparent,
)

private val OffscreenLayerBlock: GraphicsLayerScope.() -> Unit = {
    compositingStrategy = CompositingStrategy.Offscreen
}

/**
 * 仅对消息列表自身应用顶部与底部的边缘垂直淡出（BlendMode.DstIn），不叠加任何背景或矩形遮罩，
 * 避免与壁纸产生分界线。放在 `.layerBackdrop(chatContentBackdrop)` 之外，使浮层仍可采样完整清晰的消息。
 */
fun Modifier.chatMessageEdgeFadeMask(
    topFadeHeight: Dp,
    bottomFadeHeight: Dp,
): Modifier = this
    .graphicsLayer(OffscreenLayerBlock)
    .drawWithCache {
        val h = size.height
        val maskBrush = if (h > 1f) {
            val topF = (topFadeHeight.toPx() / h).coerceIn(0f, 0.45f)
            val botF = (bottomFadeHeight.toPx() / h).coerceIn(0f, 0.45f)
            val stops = ArrayList<Pair<Float, Color>>(10)
            if (topF > 0f) {
                stops.add(0f to Color.Transparent)
                stops.add((topF * 0.28f) to Color.Transparent)
                stops.add((topF * 0.57f) to Color.Black.copy(alpha = 0.32f))
                stops.add((topF * 0.81f) to Color.Black.copy(alpha = 0.78f))
                stops.add(topF to Color.Black)
            } else {
                stops.add(0f to Color.Black)
            }
            if (botF > 0f) {
                stops.add((1f - botF) to Color.Black)
                stops.add((1f - botF * 0.75f) to Color.Black.copy(alpha = 0.82f))
                stops.add((1f - botF * 0.45f) to Color.Black.copy(alpha = 0.42f))
                stops.add((1f - botF * 0.18f) to Color.Black.copy(alpha = 0.10f))
                stops.add(1f to Color.Transparent)
            } else {
                stops.add(1f to Color.Black)
            }
            Brush.verticalGradient(*stops.toTypedArray())
        } else {
            null
        }
        onDrawWithContent {
            drawContent()
            if (maskBrush != null) {
                drawRect(
                    brush = maskBrush,
                    blendMode = BlendMode.DstIn,
                )
            }
        }
    }

/**
 * 仅对消息层（[contentBackdrop]）在顶部/底部边缘采样并模糊后按带状遮罩叠画，
 * 空白壁纸区域 Alpha 为 0，不会形成矩形边界或遮罩色带。
 */
@Composable
fun Modifier.chatMessageEdgeBlurOverlay(
    contentBackdrop: LayerBackdrop,
    fromTop: Boolean,
    blurRadiusDp: Dp = 10.dp,
): Modifier {
    val maskBrush = if (fromTop) TopMessageBlurMaskBrush else BottomMessageBlurMaskBrush
    val effects: BackdropEffectScope.() -> Unit = remember(blurRadiusDp) {
        {
            downscaleFactor = 2
            val px = blurRadiusDp.toPx()
            blur(px, px)
        }
    }
    val drawMask: androidx.compose.ui.graphics.drawscope.ContentDrawScope.() -> Unit = remember(maskBrush) {
        {
            drawContent()
            drawRect(
                brush = maskBrush,
                blendMode = BlendMode.DstIn,
            )
        }
    }
    return this
        .graphicsLayer(OffscreenLayerBlock)
        .drawWithContent(drawMask)
        .drawBackdrop(
            backdrop = contentBackdrop,
            shape = RectangleShapeProvider,
            effects = effects,
            onDrawSurface = EmptyDrawSurface,
        )
}

/**
 * 液态玻璃模式下仅对消息层（[contentBackdrop]）在顶部/底部边缘采样并模糊后按带状遮罩叠画。
 */
@Composable
fun Modifier.liquidChatMessageEdgeBlurOverlay(
    contentBackdrop: KyantLayerBackdrop,
    fromTop: Boolean,
    blurRadiusDp: Dp = 10.dp,
): Modifier {
    val maskBrush = if (fromTop) TopMessageBlurMaskBrush else BottomMessageBlurMaskBrush
    val effects: KyantBackdropEffectScope.() -> Unit = remember(blurRadiusDp) {
        {
            val px = blurRadiusDp.toPx()
            if (px > 0.1f) {
                kyantBlur(px)
            }
        }
    }
    val drawMask: androidx.compose.ui.graphics.drawscope.ContentDrawScope.() -> Unit = remember(maskBrush) {
        {
            drawContent()
            drawRect(
                brush = maskBrush,
                blendMode = BlendMode.DstIn,
            )
        }
    }
    return this
        .graphicsLayer(OffscreenLayerBlock)
        .drawWithContent(drawMask)
        .kyantDrawPlainBackdrop(
            backdrop = contentBackdrop,
            shape = RectangleShapeProvider,
            effects = effects,
        )
}

/**
 * 在开启实时玻璃且模糊半径 > 0.5dp 时，按当前激活的材质（磨砂 / 液态）采样 Backdrop。
 */
@Composable
fun Modifier.liuliBackdropBlur(
    shape: Shape,
    enabled: Boolean = true,
    blurOverrideDp: Float? = null,
): Modifier {
    if (!enabled) return this
    val liuli = LocalLiuliPalette.current
    if (!LocalLiquidGlass.current) return this

    val shapeProvider = remember(shape) { { shape } }
    if (liuli.materialStyle == GlassMaterialStyle.LIQUID) {
        val liquidBackdrop = LocalLiquidBackdrop.current ?: LocalLiquidRootBackdrop.current ?: return this
        val effectiveBlurDp = (blurOverrideDp ?: liuli.liquidBlurDp).coerceAtLeast(0f)
        val liquidVibrancy = liuli.liquidVibrancy
        val canLens = shape.supportsLiquidLens()
        val refHeightDp = liuli.liquidRefractionHeightDp
        val refAmountDp = liuli.liquidRefractionAmountDp
        val effects: KyantBackdropEffectScope.() -> Unit = remember(
            liquidVibrancy,
            effectiveBlurDp,
            canLens,
            refHeightDp,
            refAmountDp,
        ) {
            {
                if (liquidVibrancy) {
                    kyantVibrancy()
                }
                if (effectiveBlurDp > 0.1f) {
                    kyantBlur(effectiveBlurDp.dp.toPx())
                }
                if (canLens && refHeightDp > 0.1f && refAmountDp > 0.1f) {
                    val minDimPx = minOf(size.width, size.height)
                    if (minDimPx > 2f) {
                        val heightPx = minOf((refHeightDp * 0.55f).dp.toPx(), minDimPx * 0.45f)
                        val amountPx = minOf((refAmountDp * 0.50f).dp.toPx(), minDimPx * 0.90f)
                        if (heightPx > 0.5f && amountPx > 0.5f) {
                            kyantLens(
                                refractionHeight = heightPx,
                                refractionAmount = amountPx,
                                depthEffect = false,
                                chromaticAberration = false,
                            )
                        }
                    }
                }
            }
        }
        return this.kyantDrawPlainBackdrop(
            backdrop = liquidBackdrop,
            shape = shapeProvider,
            effects = effects,
        )
    }

    val backdrop: Backdrop = LocalBackdrop.current ?: LocalRootBackdrop.current ?: return this
    val effectiveBlurDp = (blurOverrideDp ?: liuli.blurDp).coerceAtLeast(0f)
    if (effectiveBlurDp <= 0.5f) return this
    val effects: BackdropEffectScope.() -> Unit = remember(effectiveBlurDp) {
        {
            downscaleFactor = 2
            val px = effectiveBlurDp.dp.toPx()
            blur(px, px)
        }
    }
    return this.drawBackdrop(
        backdrop = backdrop,
        shape = shapeProvider,
        effects = effects,
    )
}

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    opacityOverride: Float? = null,
    blurOverrideDp: Float? = null,
    elevated: Boolean = false,
    showGlow: Boolean = true,
    solid: Boolean = false,
    containerColor: Color? = null,
    role: GlassPanelRole = if (elevated) GlassPanelRole.POPOVER else GlassPanelRole.PANEL,
    content: @Composable BoxScope.() -> Unit,
) {
    val liuli = LocalLiuliPalette.current

    if (liuli.materialStyle == GlassMaterialStyle.LIQUID) {
        val liquidBackdrop = LocalLiquidBackdrop.current ?: LocalLiquidRootBackdrop.current
        val useLiquidBackdrop = !solid && LocalLiquidGlass.current && liquidBackdrop != null

        val effectiveAlpha = when {
            solid -> 1f
            containerColor != null -> (liuli.liquidSurfaceAlpha + 0.54f).coerceIn(0.68f, 0.90f)
            !useLiquidBackdrop -> (liuli.liquidSurfaceAlpha + 0.64f).coerceIn(0.84f, 0.96f)
            opacityOverride != null -> opacityOverride.coerceIn(0.02f, 0.96f)
            role == GlassPanelRole.CAPSULE -> liuli.liquidSurfaceAlpha.coerceIn(0.02f, 0.65f)
            role == GlassPanelRole.PANEL -> (liuli.liquidSurfaceAlpha + if (liuli.hasWallpaper) 0.12f else 0.26f).coerceIn(0.10f, 0.78f)
            else -> (liuli.liquidSurfaceAlpha + 0.24f).coerceIn(0.24f, 0.84f)
        }

        val baseSurfaceTint = containerColor ?: if (liuli.isDark) {
            blendGlassColor(Color(0xFF141824), liuli.acrylicBase, 0.42f)
        } else {
            blendGlassColor(Color.White, liuli.acrylicBase, 0.22f)
        }
        val tintColor = baseSurfaceTint.copy(alpha = effectiveAlpha)

        val effectiveBlurDp = (
            blurOverrideDp ?: (
                liuli.liquidBlurDp * when (role) {
                    GlassPanelRole.CAPSULE -> 1.0f
                    GlassPanelRole.PANEL -> 1.35f
                    GlassPanelRole.POPOVER -> 1.50f
                }
                )
            ).coerceIn(0f, 32f)
        val lensHeightScale = when (role) {
            GlassPanelRole.CAPSULE -> 1.0f
            GlassPanelRole.PANEL -> 0.68f
            GlassPanelRole.POPOVER -> 0.72f
        }
        val lensAmountScale = when (role) {
            GlassPanelRole.CAPSULE -> 1.0f
            GlassPanelRole.PANEL -> 0.58f
            GlassPanelRole.POPOVER -> 0.64f
        }
        val depthEffect = role == GlassPanelRole.CAPSULE
        val chromaticAberration = liuli.liquidDispersion

        val highlightAlpha = if (showGlow) {
            (liuli.liquidHighlightStrength * if (liuli.isDark) 0.88f else 1.0f).coerceIn(0f, 1f)
        } else {
            0f
        }
        val highlightWidth = if (role == GlassPanelRole.CAPSULE) 1.0.dp else 0.75.dp
        val shadowRadius = when (role) {
            GlassPanelRole.CAPSULE -> 14.dp
            GlassPanelRole.POPOVER -> 18.dp
            GlassPanelRole.PANEL -> 12.dp
        }
        val liquidShadowAlpha = (
            liuli.shadowAlpha * when (role) {
                GlassPanelRole.POPOVER -> 1.15f
                GlassPanelRole.CAPSULE -> 0.85f
                GlassPanelRole.PANEL -> 0.70f
            }
            ).coerceIn(0f, 0.58f)

        val canLens = shape.supportsLiquidLens()
        val panelModifier = if (useLiquidBackdrop) {
            val shapeProvider = remember(shape) { { shape } }
            val highlightProvider: (() -> KyantHighlight)? = remember(highlightWidth, highlightAlpha, canLens) {
                if (highlightAlpha > 0.01f && canLens) {
                    val cached = KyantHighlight(
                        width = highlightWidth,
                        blurRadius = highlightWidth,
                        alpha = highlightAlpha,
                    )
                    val provider: () -> KyantHighlight = { cached }
                    provider
                } else {
                    null
                }
            }
            val shadowProvider: (() -> KyantShadow)? = remember(shadowRadius, liquidShadowAlpha) {
                if (liquidShadowAlpha > 0.005f) {
                    val cached = KyantShadow(
                        radius = shadowRadius,
                        color = Color.Black.copy(alpha = liquidShadowAlpha),
                    )
                    val provider: () -> KyantShadow = { cached }
                    provider
                } else {
                    null
                }
            }
            val liquidVibrancy = liuli.liquidVibrancy
            val refHeightDp = liuli.liquidRefractionHeightDp
            val refAmountDp = liuli.liquidRefractionAmountDp
            val liquidEffects: KyantBackdropEffectScope.() -> Unit = remember(
                liquidVibrancy,
                effectiveBlurDp,
                canLens,
                refHeightDp,
                refAmountDp,
                lensHeightScale,
                lensAmountScale,
                depthEffect,
                chromaticAberration,
            ) {
                {
                    if (liquidVibrancy) {
                        kyantVibrancy()
                    }
                    if (effectiveBlurDp > 0.1f) {
                        kyantBlur(effectiveBlurDp.dp.toPx())
                    }
                    if (canLens && refHeightDp > 0.1f && refAmountDp > 0.1f) {
                        val minDimPx = minOf(size.width, size.height)
                        if (minDimPx > 2f) {
                            val heightPx = minOf(
                                (refHeightDp * lensHeightScale).dp.toPx(),
                                (minDimPx * 0.45f).coerceAtLeast(1f),
                            )
                            val amountPx = minOf(
                                (refAmountDp * lensAmountScale).dp.toPx(),
                                (minDimPx * 0.90f).coerceAtLeast(1f),
                            )
                            if (heightPx > 0.5f && amountPx > 0.5f) {
                                kyantLens(
                                    refractionHeight = heightPx,
                                    refractionAmount = amountPx,
                                    depthEffect = depthEffect,
                                    chromaticAberration = chromaticAberration,
                                )
                            }
                        }
                    }
                }
            }
            val drawSurface: DrawScope.() -> Unit = remember(tintColor) {
                { drawRect(tintColor) }
            }
            modifier
                .kyantDrawBackdrop(
                    backdrop = liquidBackdrop,
                    shape = shapeProvider,
                    effects = liquidEffects,
                    highlight = highlightProvider,
                    shadow = shadowProvider,
                    onDrawSurface = drawSurface,
                )
                .clip(shape)
                .then(
                    if (highlightAlpha <= 0.05f || !canLens) {
                        Modifier.border(0.75.dp, liuli.hairline, shape)
                    } else {
                        Modifier
                    },
                )
        } else {
            val fallbackShadow = remember(shadowRadius, liquidShadowAlpha) {
                Shadow(
                    radius = shadowRadius,
                    color = Color.Black,
                    alpha = liquidShadowAlpha,
                )
            }
            modifier
                .dropShadow(
                    shape = shape,
                    shadow = fallbackShadow,
                )
                .clip(shape)
                .background(tintColor, shape)
                .border(1.dp, liuli.hairline, shape)
        }

        Box(modifier = panelModifier, content = content)
        return
    }

    val backdrop: Backdrop? = LocalBackdrop.current ?: LocalRootBackdrop.current
    val useGlassBlur = LocalLiquidGlass.current && backdrop != null

    val baseOpacity = opacityOverride ?: if (elevated) {
        maxOf(liuli.materialOpacity + 0.24f, 0.84f).coerceAtMost(0.96f)
    } else {
        liuli.materialOpacity
    }
    val effectiveAlpha = if (solid) {
        1f
    } else {
        when {
            !liuli.hasWallpaper && !elevated -> maxOf(baseOpacity, 0.88f)
            !useGlassBlur -> maxOf(baseOpacity + 0.22f, 0.88f).coerceAtMost(0.96f)
            else -> baseOpacity.coerceIn(0.20f, 0.96f)
        }
    }

    val tintColor = (containerColor ?: if (elevated) liuli.acrylicElevated else liuli.acrylicBase)
        .copy(alpha = effectiveAlpha)
    val shadowRadius = if (elevated) 16.dp else 10.dp
    val shadowAlpha = (liuli.shadowAlpha * if (elevated) 1.25f else 0.75f).coerceIn(0f, 0.85f)
    val panelShadow = remember(shadowRadius, shadowAlpha) {
        Shadow(
            radius = shadowRadius,
            color = Color.Black,
            alpha = shadowAlpha,
        )
    }

    val panelModifier = modifier
        .dropShadow(
            shape = shape,
            shadow = panelShadow,
        )
        .liuliBackdropBlur(
            shape = shape,
            enabled = !solid,
            blurOverrideDp = blurOverrideDp,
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
    val shadowAlpha = LocalLiuliPalette.current.shadowAlpha
    val cardShadow = remember(elevationDp, shadowAlpha) {
        Shadow(
            radius = elevationDp,
            color = Color.Black,
            alpha = shadowAlpha,
        )
    }
    Box(
        modifier = modifier
            .dropShadow(
                shape = shape,
                shadow = cardShadow,
            )
            .clip(shape)
            .background(backgroundColor, shape)
            .border(1.dp, borderColor, shape),
        content = content,
    )
}
