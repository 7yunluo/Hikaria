// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import im.yunluo7.hikaria.ui.animation.DropletGlassMorphContainer
import im.yunluo7.hikaria.ui.liquid.iosIndicatorSpecularAlpha85
import im.yunluo7.hikaria.ui.liquid.iosIndicatorSpecularAlpha92
import im.yunluo7.hikaria.ui.liquid.isInDarkTheme
import im.yunluo7.hikaria.ui.liquid.lens
import im.yunluo7.hikaria.ui.liquid.rememberGravityRotatedHighlight
import im.yunluo7.hikaria.ui.liquid.rememberTiltState
import im.yunluo7.hikaria.ui.liquid.vibrancy
import im.yunluo7.hikaria.ui.theme.LocalBackdropBlurSupported
import im.yunluo7.hikaria.ui.theme.LocalLiquidGlass
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val COLLAPSED_TITLE_SP = 24f
private val COLLAPSE_RANGE = 56.dp

/** 顶栏大标题折叠进度。 */
@Stable
class TitleCollapse {
    private var scrolledPx by mutableFloatStateOf(0f)

    fun fraction(rangePx: Float): Float = (scrolledPx / rangePx).coerceIn(0f, 1f)

    fun reset() {
        scrolledPx = 0f
    }

    val connection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (consumed.y != 0f) scrolledPx = (scrolledPx - consumed.y).coerceAtLeast(0f)
            return Offset.Zero
        }
    }
}

@Composable
fun CollapsibleTopBar(
    insets: WindowInsets,
    title: String,
    collapse: TitleCollapse,
    modifier: Modifier = Modifier,
    backdrop: LayerBackdrop? = null,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    extraCollapse: TitleCollapse? = null,
    split: Boolean = false,
    detail: (@Composable RowScope.() -> Unit)? = null,
    compact: Boolean = false,
    topPadding: Dp = 0.dp,
    contentEndPadding: Dp = 0.dp,
) {
    val expandedHeight = when {
        compact -> 58.dp
        split -> 54.dp
        else -> 66.dp
    }
    val fraction: (Float) -> Float = { range ->
        maxOf(collapse.fraction(range), extraCollapse?.fraction(range) ?: 0f)
    }
    val background = MiuixTheme.colorScheme.background
    val dividerColor = MiuixTheme.colorScheme.dividerLine
    Box(modifier = modifier.fillMaxWidth()) {
        if (backdrop != null) {
            Box(modifier = Modifier.matchParentSize().blurFadeBackground(backdrop, background))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (backdrop != null) Modifier else Modifier.background(background))
                .drawWithContent {
                    drawContent()
                    val alpha = if (backdrop != null) 0f else fraction(COLLAPSE_RANGE.toPx())
                    if (alpha > 0f) {
                        val stroke = 0.6.dp.toPx()
                        drawLine(
                            color = dividerColor.copy(alpha = dividerColor.alpha * alpha),
                            start = Offset(0f, size.height - stroke / 2f),
                            end = Offset(size.width, size.height - stroke / 2f),
                            strokeWidth = stroke,
                        )
                    }
                }
                .windowInsetsPadding(insets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(top = topPadding)
                .height(expandedHeight)
                .padding(
                    start = when {
                        split -> 0.dp
                        compact && navigationIcon != null -> 10.dp
                        compact -> 16.dp
                        navigationIcon != null -> 12.dp
                        else -> 24.dp
                    },
                    end = (when {
                        split -> 0.dp
                        compact -> 12.dp
                        else -> 16.dp
                    }) + contentEndPadding,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (navigationIcon != null) {
                navigationIcon()
                Spacer(modifier = Modifier.width(10.dp))
            }
            Text(
                text = title,
                fontSize = if (split || compact) 24.sp else 32.sp,
                fontWeight = FontWeight.Bold,
                color = MiuixTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .then(if (split) Modifier.weight(1f).padding(start = 24.dp) else Modifier.weight(1f))
                    .graphicsLayer {
                        if (split || compact) return@graphicsLayer
                        val progress = fraction(COLLAPSE_RANGE.toPx())
                        val scale = lerp(1f, COLLAPSED_TITLE_SP / 32f, progress)
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    },
            )
            if (actions != null && !split) {
                Spacer(modifier = Modifier.width(8.dp))
                actions()
            }
            if (split) {
                Row(
                    modifier = Modifier
                        .weight(1.35f)
                        .padding(start = TWO_PANE_GAP / 2 + 12.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    detail?.invoke(this)
                }
            }
        }
    }
}

/** 聊天详情等单行紧凑顶栏，三段悬浮液态玻璃胶囊与渐隐底板。 */
@Composable
fun CompactChatTopBar(
    insets: WindowInsets,
    backdrop: LayerBackdrop?,
    modifier: Modifier = Modifier,
    edgeFadeBackdrop: LayerBackdrop? = null,
    edgeFadeColor: Color = MiuixTheme.colorScheme.background,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    onTitleClick: (() -> Unit)? = null,
    contentEndPadding: Dp = 0.dp,
    titleContent: @Composable RowScope.() -> Unit,
) {
    val pillShape = CircleShape
    Box(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .edgeFadeBackground(
                    wallpaperBackdrop = edgeFadeBackdrop,
                    edgeColor = edgeFadeColor,
                    fromTop = true,
                ),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(insets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(
                    start = 10.dp,
                    end = 10.dp + contentEndPadding,
                    top = 6.dp,
                    bottom = 12.dp,
                ),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (navigationIcon != null) {
                navigationIcon()
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .glassPillSurface(
                        shape = pillShape,
                        backdrop = backdrop,
                    )
                    .clip(pillShape)
                    .then(if (onTitleClick != null) Modifier.clickable(onClick = onTitleClick) else Modifier)
                    .padding(start = 5.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                titleContent()
            }
            if (actions != null) {
                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .glassPillSurface(
                            shape = pillShape,
                            backdrop = backdrop,
                        )
                        .clip(pillShape)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    actions()
                }
            }
        }
    }
}

internal const val GLASS_FROSTED_BLUR_DP = 18f
internal const val GLASS_FROSTED_TINT_ALPHA_DARK = 0.76f
internal const val GLASS_FROSTED_TINT_ALPHA_LIGHT = 0.78f

private val GlassFrostedRimBrushDark = Brush.verticalGradient(
    listOf(
        Color.White.copy(alpha = 0.16f),
        Color.White.copy(alpha = 0.07f),
    ),
)

private val GlassFrostedRimBrushLight = Brush.verticalGradient(
    listOf(
        Color.Black.copy(alpha = 0.06f),
        Color.Black.copy(alpha = 0.11f),
    ),
)

private val GlassPillLiquidDarkShadow = Shadow(radius = 10.dp, color = Color.Black, alpha = 0.22f)
private val GlassPillLiquidLightShadow = Shadow(radius = 10.dp, color = Color.Black, alpha = 0.12f)
private val GlassPillFrostedDarkShadow = Shadow(radius = 8.dp, color = Color.Black, alpha = 0.22f)
private val GlassPillFrostedLightShadow = Shadow(radius = 8.dp, color = Color.Black, alpha = 0.10f)

internal fun glassFrostedRimBrush(isDark: Boolean): Brush =
    if (isDark) GlassFrostedRimBrushDark else GlassFrostedRimBrushLight

internal enum class GlassPillRenderMode {
    LIQUID_GLASS,
    FROSTED_GLASS,
    SOLID_FALLBACK,
}

internal fun resolveGlassPillRenderMode(
    liquidGlassEnabled: Boolean,
    hasBackdrop: Boolean,
    backdropBlurSupported: Boolean,
): GlassPillRenderMode = when {
    liquidGlassEnabled && hasBackdrop && backdropBlurSupported -> GlassPillRenderMode.LIQUID_GLASS
    hasBackdrop && backdropBlurSupported -> GlassPillRenderMode.FROSTED_GLASS
    else -> GlassPillRenderMode.SOLID_FALLBACK
}

@Composable
fun Modifier.glassPillSurface(
    shape: Shape,
    backdrop: LayerBackdrop?,
    accentTint: Color? = null,
    forBridge: Boolean = false,
): Modifier {
    val isDark = isInDarkTheme()
    val surfaceColor = MiuixTheme.colorScheme.surfaceContainer
    val liquidGlass = LocalLiquidGlass.current
    val renderMode = resolveGlassPillRenderMode(
        liquidGlassEnabled = liquidGlass,
        hasBackdrop = backdrop != null,
        backdropBlurSupported = LocalBackdropBlurSupported.current,
    )
    val useLiquidGlass = renderMode == GlassPillRenderMode.LIQUID_GLASS
    val useDynamicHighlight = useLiquidGlass && !forBridge
    val tilt = rememberTiltState(active = useDynamicHighlight)
    val dynamicHighlight = if (useDynamicHighlight) {
        rememberGravityRotatedHighlight(
            base = if (accentTint != null) iosIndicatorSpecularAlpha92 else iosIndicatorSpecularAlpha85,
            extraDegrees = -45f,
            tiltState = tilt,
        )
    } else {
        null
    }
    val pillShadow = when {
        useLiquidGlass && isDark -> GlassPillLiquidDarkShadow
        useLiquidGlass -> GlassPillLiquidLightShadow
        isDark -> GlassPillFrostedDarkShadow
        else -> GlassPillFrostedLightShadow
    }
    val liquidFill = remember(accentTint, isDark, surfaceColor) {
        accentTint ?: if (isDark) surfaceColor.copy(alpha = 0.58f) else Color.White.copy(alpha = 0.74f)
    }
    return this
        .then(
            if (!forBridge) {
                Modifier.dropShadow(
                    shape = shape,
                    shadow = pillShadow,
                )
            } else {
                Modifier
            },
        )
        .then(
            when {
                useLiquidGlass && !forBridge && dynamicHighlight != null && backdrop != null -> {
                    Modifier.drawBackdrop(
                        backdrop = backdrop,
                        shape = { shape },
                        effects = {
                            vibrancy()
                            blur(6.dp.toPx(), 6.dp.toPx())
                            lens(
                                refractionHeight = 12.dp.toPx(),
                                refractionAmount = 14.dp.toPx(),
                            )
                        },
                        highlight = { dynamicHighlight.value },
                        onDrawSurface = { drawRect(liquidFill) },
                    )
                }
                useLiquidGlass && forBridge && backdrop != null -> {
                    Modifier.drawBackdrop(
                        backdrop = backdrop,
                        shape = { shape },
                        effects = {
                            vibrancy()
                            blur(6.dp.toPx(), 6.dp.toPx())
                        },
                        onDrawSurface = { drawRect(liquidFill) },
                    )
                }
                renderMode == GlassPillRenderMode.FROSTED_GLASS && backdrop != null -> {
                    val frostedFill = accentTint
                        ?: if (isDark) surfaceColor.copy(alpha = GLASS_FROSTED_TINT_ALPHA_DARK)
                        else Color.White.copy(alpha = GLASS_FROSTED_TINT_ALPHA_LIGHT)
                    Modifier
                        .drawBackdrop(
                            backdrop = backdrop,
                            shape = { shape },
                            effects = {
                                blur(GLASS_FROSTED_BLUR_DP.dp.toPx(), GLASS_FROSTED_BLUR_DP.dp.toPx())
                            },
                            onDrawSurface = { drawRect(frostedFill) },
                        )
                        .then(
                            if (forBridge) {
                                Modifier
                            } else if (accentTint == null) {
                                Modifier.border(0.55.dp, glassFrostedRimBrush(isDark), shape)
                            } else {
                                Modifier.border(
                                    0.55.dp,
                                    Color.White.copy(alpha = if (isDark) 0.18f else 0.24f),
                                    shape,
                                )
                            },
                        )
                }
                else -> {
                    val fillColor = accentTint
                        ?: if (isDark) surfaceColor.copy(alpha = 0.92f)
                        else Color.White.copy(alpha = 0.94f)
                    val borderColor = if (isDark) {
                        Color.White.copy(alpha = 0.14f)
                    } else {
                        Color.Black.copy(alpha = 0.06f)
                    }
                    Modifier
                        .background(fillColor, shape)
                        .then(
                            if (forBridge) Modifier else Modifier.border(0.6.dp, borderColor, shape),
                        )
                }
            },
        )
}

/**
 * 悬浮在输入框上方的统一玻璃浮窗容器（回复胶囊、媒体附件预览、更多菜单、@提及、上传进度、表情面板等）。
 * 将玻璃采样背景层与内容子树解耦，避免 `drawBackdrop` 将滚动/动画子树整体拉入离屏合成，
 * 并自动遵循当前手机端主题（液态玻璃折射或毛玻璃模糊）。
 */
@Composable
fun ComposerGlassSurface(
    shape: Shape,
    backdrop: LayerBackdrop?,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    DropletGlassMorphContainer(
        restingShape = shape,
        modifier = modifier,
        backdropSurface = { surfaceShape, surfaceModifier ->
            Box(
                modifier = surfaceModifier.glassPillSurface(
                    shape = surfaceShape,
                    backdrop = backdrop,
                ),
            )
        },
        bridgeSurface = { bridgeShape, bridgeModifier ->
            Box(
                modifier = bridgeModifier.glassPillSurface(
                    shape = bridgeShape,
                    backdrop = backdrop,
                    forBridge = true,
                ),
            )
        },
        content = content,
    )
}

private val TopEdgeFadeMaskBrush = Brush.verticalGradient(
    0.00f to Color.Black.copy(alpha = 0.82f),
    0.33f to Color.Black.copy(alpha = 0.62f),
    0.67f to Color.Black.copy(alpha = 0.34f),
    1.00f to Color.Transparent,
)

private val BottomEdgeFadeMaskBrush = Brush.verticalGradient(
    0.00f to Color.Transparent,
    0.33f to Color.Black.copy(alpha = 0.34f),
    0.67f to Color.Black.copy(alpha = 0.62f),
    1.00f to Color.Black.copy(alpha = 0.82f),
)

@Composable
fun Modifier.edgeFadeBackground(
    wallpaperBackdrop: LayerBackdrop?,
    edgeColor: Color,
    fromTop: Boolean,
): Modifier {
    if (wallpaperBackdrop != null) {
        val maskBrush = if (fromTop) TopEdgeFadeMaskBrush else BottomEdgeFadeMaskBrush
        return this
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = maskBrush,
                    blendMode = BlendMode.DstIn,
                )
            }
            .drawBackdrop(
                backdrop = wallpaperBackdrop,
                shape = { RectangleShape },
                effects = {
                    downscaleFactor = 4
                    blur(14.dp.toPx(), 14.dp.toPx())
                },
                onDrawSurface = {},
            )
    }
    val fadeBrush = remember(edgeColor, fromTop) {
        if (fromTop) {
            Brush.verticalGradient(
                0.00f to edgeColor.copy(alpha = 0.82f),
                0.33f to edgeColor.copy(alpha = 0.62f),
                0.67f to edgeColor.copy(alpha = 0.34f),
                1.00f to Color.Transparent,
            )
        } else {
            Brush.verticalGradient(
                0.00f to Color.Transparent,
                0.33f to edgeColor.copy(alpha = 0.34f),
                0.67f to edgeColor.copy(alpha = 0.62f),
                1.00f to edgeColor.copy(alpha = 0.82f),
            )
        }
    }
    return this.background(fadeBrush)
}

private val BlurFadeMaskBrush = Brush.verticalGradient(
    0.00f to Color.Black,
    0.52f to Color.Black.copy(alpha = 0.94f),
    0.76f to Color.Black.copy(alpha = 0.62f),
    0.91f to Color.Black.copy(alpha = 0.22f),
    1.00f to Color.Transparent,
)

fun Modifier.blurFadeBackground(backdrop: LayerBackdrop, background: Color): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            brush = BlurFadeMaskBrush,
            blendMode = BlendMode.DstIn,
        )
    }
    .drawBackdrop(
        backdrop = backdrop,
        shape = { RectangleShape },
        effects = {
            downscaleFactor = 4
            blur(16.dp.toPx(), 16.dp.toPx())
        },
        onDrawSurface = { drawRect(background.copy(alpha = 0.82f)) },
    )
