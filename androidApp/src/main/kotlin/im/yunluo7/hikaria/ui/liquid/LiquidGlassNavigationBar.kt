// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package im.yunluo7.hikaria.ui.liquid

// Adapted from Kyant0/AndroidLiquidGlass — https://github.com/Kyant0/AndroidLiquidGlass (Apache 2.0).

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Alignment.Companion.CenterHorizontally
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import im.yunluo7.hikaria.ui.components.GLASS_FROSTED_BLUR_DP
import im.yunluo7.hikaria.ui.components.GLASS_FROSTED_TINT_ALPHA_DARK
import im.yunluo7.hikaria.ui.components.GLASS_FROSTED_TINT_ALPHA_LIGHT
import im.yunluo7.hikaria.ui.components.UPDATE_ALERT_BADGE_COLOR
import im.yunluo7.hikaria.ui.components.drawUpdateAlertBubble
import im.yunluo7.hikaria.ui.components.glassFrostedRimBrush
import im.yunluo7.hikaria.ui.theme.LocalAnimationsActive
import im.yunluo7.hikaria.ui.theme.LocalAppFontFamily
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BadgedBox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.highlight.BloomStroke
import top.yukonga.miuix.kmp.blur.highlight.Highlight
import top.yukonga.miuix.kmp.blur.highlight.LightPosition
import top.yukonga.miuix.kmp.blur.highlight.LightSource
import top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.sensor.DeviceTilt
import top.yukonga.miuix.kmp.blur.sensor.rememberDeviceTilt
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.Platform
import top.yukonga.miuix.kmp.utils.platform
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

private val LocalIosTabScale = staticCompositionLocalOf { { 1f } }

/** 玻璃底色压上去的不透明度，和 Miuix 示例一致。 */
internal const val BAR_TINT_ALPHA = 0.4f

/** 底栏与侧栏选中那颗胶囊的底色不透明度。 */
internal const val BAR_PILL_ALPHA = 0.15f

/** 底栏固定宽度（4 个标签紧凑排布，右侧留出独立圆形键盘按钮空间）。 */
internal val NAVIGATION_BAR_WIDTH = 268.dp

/** 底栏药丸厚度。 */
internal val NAVIGATION_BAR_THICKNESS = 64.dp

/** 侧栏药丸宽度（比底栏更窄，少占横向空间）。 */
internal val NAVIGATION_RAIL_WIDTH = 58.dp

/** 侧栏内部指示胶囊宽度。 */
private val NAVIGATION_RAIL_PILL_WIDTH = 50.dp

/** 侧栏固定高度（容纳 4 个标签，下方留出独立圆形键盘按钮空间，横屏唤起键盘时亦可完整容纳于状态栏与键盘之间）。 */
internal val NAVIGATION_RAIL_HEIGHT = 216.dp

/** 侧栏距屏幕右缘的间距。 */
internal val NAVIGATION_RAIL_END_MARGIN = 10.dp

internal val iosIndicatorSpecular: Highlight = Highlight(
    width = 1.dp,
    alpha = 1f,
    style = BloomStroke(
        color = Color.White.copy(alpha = 0.12f),
        innerBlurRadius = 2.0.dp,
        primaryLight = LightSource(
            position = LightPosition(0.5f, -0.3f, -0.05f),
            color = Color.White,
            intensity = 1f,
        ),
        secondaryLight = LightSource(
            position = LightPosition(0.5f, 0.8f, -0.5f),
            color = Color.White,
            intensity = 0.4f,
        ),
        dualPeak = true,
    ),
)

internal val zeroAlphaSpecularHighlight: Highlight = iosIndicatorSpecular.copy(alpha = 0f)
internal val iosIndicatorSpecularAlpha70: Highlight = iosIndicatorSpecular.copy(alpha = 0.70f)
internal val iosIndicatorSpecularAlpha75: Highlight = iosIndicatorSpecular.copy(alpha = 0.75f)
internal val iosIndicatorSpecularAlpha85: Highlight = iosIndicatorSpecular.copy(alpha = 0.85f)
internal val iosIndicatorSpecularAlpha92: Highlight = iosIndicatorSpecular.copy(alpha = 0.92f)
internal val iosIndicatorSpecularAlpha95: Highlight = iosIndicatorSpecular.copy(alpha = 0.95f)

private val NavLiquidDarkShadow = Shadow(radius = 10.dp, color = Color.Black, alpha = 0.2f)
private val NavLiquidLightShadow = Shadow(radius = 10.dp, color = Color.Black, alpha = 0.1f)
private val NavFrostedDarkShadow = Shadow(radius = 8.dp, color = Color.Black, alpha = 0.22f)
private val NavFrostedLightShadow = Shadow(radius = 8.dp, color = Color.Black, alpha = 0.10f)
private val TabBadgeEasing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
private val TabBadgeTextStyle = TextStyle(
    fontSize = 10.sp,
    fontWeight = FontWeight.Bold,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

// Mirrors HighlightStyle.kt's LIGHT_REF — keep in sync.
private const val LIGHT_REF_X = 0.5f
private const val LIGHT_REF_Y = 0.7f
private const val GRAVITY_DIR_THRESHOLD_SQ = 0.01f // |g_xy| > 0.1, ≈ 6° tilt

/** 重力方向量化步长：命中台阶才重算高光。 */
private const val GRAVITY_ANGLE_STEP_RAD = (6.0 * PI / 180.0).toFloat()

/**
 * In-screen-plane gravity direction angle (radians, quantized to 3° steps).
 *
 * Returned as [State] so the read can be deferred to the draw phase: the sensor writes tilt
 * state unthrottled (~50Hz), and a composition-time read would recompose the whole caller
 * scope on every tick. The derivedStateOf equality check then drops draw invalidations to
 * quantization-step crossings.
 */
/** 页面级共享的设备倾角状态，所有玻璃高光共用一份传感器监听，未提供或关闭玻璃时为 null。 */
internal val LocalDeviceTilt = compositionLocalOf<State<DeviceTilt>?> { null }

/** 用不到重力方向时给一个恒定值，免得注册传感器。 */
@Composable
private fun rememberDeviceTiltDisabled(): State<DeviceTilt> =
    remember { mutableStateOf(DeviceTilt(0f, 0f, 0f, 0f)) }

/** 仅在启用玻璃高光且界面处于活跃可见态时读取共享倾角或按需注册一次传感器，后台与关闭时零开销。 */
@Composable
internal fun rememberTiltState(active: Boolean): State<DeviceTilt> {
    val effectiveActive = active && LocalAnimationsActive.current
    return when {
        !effectiveActive -> rememberDeviceTiltDisabled()
        else -> LocalDeviceTilt.current ?: rememberDeviceTilt()
    }
}

@Composable
private fun rememberQuantizedGravityAngle(tiltState: State<DeviceTilt>): State<Float> {
    return remember(tiltState) {
        derivedStateOf {
            val tilt = tiltState.value
            val gx = tilt.gravityX
            val gy = tilt.gravityY
            val gMagSq = gx * gx + gy * gy
            if (gMagSq > GRAVITY_DIR_THRESHOLD_SQ) {
                (atan2(gy, gx) / GRAVITY_ANGLE_STEP_RAD).roundToInt() * GRAVITY_ANGLE_STEP_RAD
            } else {
                // Near-flat: the in-plane gravity direction is unstable, pin to (0, -1).
                (-PI / 2).toFloat()
            }
        }
    }
}

/**
 * [base] with its `dualPeak` primary light rotated to the gravity angle plus [extraDegrees].
 * Read `.value` only at draw time (see [rememberQuantizedGravityAngle]); the rotated copy is
 * cached, re-allocating only when the angle crosses a quantization step.
 */
@Composable
internal fun rememberGravityRotatedHighlight(
    base: Highlight,
    extraDegrees: Float = -45f,
    tiltState: State<DeviceTilt>,
): State<Highlight> {
    val gravityAngle = rememberQuantizedGravityAngle(tiltState)
    return remember(gravityAngle, base, extraDegrees) {
        derivedStateOf {
            val baseStyle = base.style as? BloomStroke ?: return@derivedStateOf base
            val basePrimary = baseStyle.primaryLight
            val rad = gravityAngle.value + (extraDegrees * PI / 180.0).toFloat()
            base.copy(
                style = baseStyle.copy(
                    primaryLight = basePrimary.copy(
                        position = LightPosition(
                            x = LIGHT_REF_X + cos(rad),
                            y = LIGHT_REF_Y + sin(rad),
                            z = basePrimary.position.z,
                        ),
                    ),
                ),
            )
        }
    }
}

@Immutable
internal sealed interface NavTabBadge {
    data class Count(
        val text: String,
        val containerColor: Color,
        val contentColor: Color,
    ) : NavTabBadge

    data class AlertExclamation(
        val containerColor: Color = UPDATE_ALERT_BADGE_COLOR,
        val contentColor: Color = Color.White,
    ) : NavTabBadge
}

internal fun formatNavUnreadBadge(count: Int): String? = when {
    count <= 0 -> null
    count > 99 -> "99+"
    else -> count.toString()
}

@Composable
internal fun LiquidGlassNavigationBar(
    items: List<NavigationItem>,
    selectedIndex: Int,
    onItemClick: (Int) -> Unit,
    backdrop: LayerBackdrop?,
    isBlurActive: Boolean,
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
    endInsetOverride: androidx.compose.ui.unit.Dp? = null,
    bottomInsetOverride: androidx.compose.ui.unit.Dp? = null,
    actionIcon: ImageVector? = null,
    actionActive: Boolean = false,
    onActionClick: (() -> Unit)? = null,
    badge: (Int) -> (@Composable () -> Unit)? = { null },
    badgeCount: (Int) -> Int = { 0 },
    badgeContainerColor: Color = MiuixTheme.colorScheme.primary,
    badgeContentColor: Color = MiuixTheme.colorScheme.onPrimary,
    badgeSpec: (Int) -> NavTabBadge? = { null },
) {
    val layoutDirection = LocalLayoutDirection.current
    val navBarBottomPadding = bottomInsetOverride
        ?: WindowInsets.navigationBars.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()
    val bottomPaddingValue = when (platform()) {
        Platform.IOS -> 20.dp

        else -> {
            if (navBarBottomPadding != 0.dp) 8.dp + navBarBottomPadding else 20.dp
        }
    }
    val endInsetPadding = endInsetOverride ?: WindowInsets.navigationBars
        .only(WindowInsetsSides.End)
        .asPaddingValues()
        .calculateEndPadding(layoutDirection)

    // 重力方向只有玻璃高光用得到，扁平版不注册传感器，避免传感器事件一直触发重绘
    val tilt: State<DeviceTilt> = rememberTiltState(active = isBlurActive && backdrop != null)

    if (!vertical) {
        Row(
            modifier = modifier.padding(bottom = bottomPaddingValue, start = 12.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val pillModifier = if (actionIcon != null && onActionClick != null) {
                Modifier.weight(1f, fill = false).widthIn(max = NAVIGATION_BAR_WIDTH)
            } else {
                Modifier.widthIn(max = NAVIGATION_BAR_WIDTH).fillMaxWidth()
            }
            LiquidGlassPillBar(
                count = items.size,
                selectedIndex = selectedIndex,
                onSelect = onItemClick,
                backdrop = backdrop,
                isBlurActive = isBlurActive,
                modifier = pillModifier,
                fill = true,
                fixedHeight = NAVIGATION_BAR_THICKNESS,
                tiltState = tilt,
            ) { index ->
                TabItemContent(
                    item = items[index],
                    vertical = false,
                    badge = badge(index),
                    badgeCount = badgeCount(index),
                    badgeContainerColor = badgeContainerColor,
                    badgeContentColor = badgeContentColor,
                    badgeSpec = badgeSpec(index),
                )
            }

            if (actionIcon != null && onActionClick != null) {
                LiquidGlassCircleButton(
                    icon = actionIcon,
                    active = actionActive,
                    onClick = onActionClick,
                    backdrop = backdrop,
                    isBlurActive = isBlurActive,
                    sizeDp = NAVIGATION_BAR_THICKNESS,
                    tiltState = tilt,
                )
            }
        }
        return
    }

    val isDark = isInDarkTheme()
    val pillShape = remember { CircleShape }
    val accentColor = MiuixTheme.colorScheme.primary
    val tabContentColor = MiuixTheme.colorScheme.onSurface
    val surfaceContainer = MiuixTheme.colorScheme.surfaceContainer
    val useLiquidGlass = isBlurActive && backdrop != null
    val useFrostedGlass = !isBlurActive && backdrop != null
    val containerColor = when {
        useLiquidGlass -> surfaceContainer.copy(alpha = BAR_TINT_ALPHA)
        useFrostedGlass -> if (isDark) {
            surfaceContainer.copy(alpha = GLASS_FROSTED_TINT_ALPHA_DARK)
        } else {
            Color.White.copy(alpha = GLASS_FROSTED_TINT_ALPHA_LIGHT)
        }
        else -> surfaceContainer
    }

    val tabsBackdrop = if (useLiquidGlass) rememberLayerBackdrop() else null
    val density = LocalDensity.current
    val animationScope = rememberCoroutineScope()
    val tabsCount = items.size

    var tabExtentPx by remember { mutableFloatStateOf(0f) }
    var totalExtentPx by remember { mutableFloatStateOf(0f) }

    val offsetAnimation = remember { Animatable(0f) }
    val rubberBandPx = with(density) { 4.dp.toPx() }
    val panelOffset by remember(rubberBandPx) {
        derivedStateOf {
            if (totalExtentPx == 0f) {
                0f
            } else {
                val fraction = (offsetAnimation.value / totalExtentPx).coerceIn(-1f, 1f)
                rubberBandPx * fraction.sign * EaseOut.transform(abs(fraction))
            }
        }
    }

    var currentIndex by remember { mutableIntStateOf(selectedIndex) }
    val onItemClickUpdated by rememberUpdatedState(onItemClick)

    fun indexAt(position: Offset): Int {
        if (tabExtentPx == 0f) return currentIndex
        val paddingPx = with(density) { 4.dp.toPx() }
        return ((position.y - paddingPx) / tabExtentPx)
            .toInt()
            .coerceIn(0, tabsCount - 1)
    }

    val dampedDrag = remember(animationScope, tabsCount, density) {
        DampedDragAnimation(
            animationScope = animationScope,
            initialValue = selectedIndex.toFloat(),
            valueRange = 0f..(tabsCount - 1).toFloat(),
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = 78f / 56f,
            canDrag = { position -> position.y in 0f..totalExtentPx },
            onDragStarted = { position ->
                updateValue(indexAt(position).toFloat())
            },
            onDragStopped = {
                val targetIndex = targetValue.roundToInt().coerceIn(0, tabsCount - 1)
                currentIndex = targetIndex
                onItemClickUpdated(targetIndex)
                updateValue(targetIndex.toFloat())
                animationScope.launch {
                    offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                }
            },
            onDragCancelled = {
                updateValue(currentIndex.toFloat())
                animationScope.launch {
                    offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                }
            },
            onDrag = { _, dragAmount ->
                val rawDelta = dragAmount.y
                if (tabExtentPx > 0f && rawDelta != 0f) {
                    updateValue(
                        (targetValue + rawDelta / tabExtentPx)
                            .coerceIn(0f, (tabsCount - 1).toFloat()),
                    )
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + rawDelta)
                    }
                }
            },
        )
    }

    LaunchedEffect(selectedIndex, dampedDrag) {
        if (currentIndex != selectedIndex) {
            currentIndex = selectedIndex
            dampedDrag.animateToValue(selectedIndex.toFloat())
        }
    }

    fun activateTab(index: Int) {
        currentIndex = index
        onItemClickUpdated(index)
        dampedDrag.animateToValue(index.toFloat())
    }

    // Keyed on dampedDrag: the position lambda captures it; a stale capture would freeze the press spot.
    val interactiveHighlight = if (useLiquidGlass) {
        remember(animationScope, dampedDrag) {
            InteractiveHighlight(
                animationScope = animationScope,
                position = { layerSize, _ ->
                    Offset(
                        x = layerSize.width / 2f,
                        y = (dampedDrag.value + 0.5f) * tabExtentPx + panelOffset,
                    )
                },
            )
        }
    } else {
        null
    }

    val baseHighlight = if (useLiquidGlass) {
        rememberGravityRotatedHighlight(iosIndicatorSpecularAlpha75, extraDegrees = -45f, tiltState = tilt)
    } else {
        null
    }
    val pillHighlight = if (useLiquidGlass) {
        rememberGravityRotatedHighlight(iosIndicatorSpecular, extraDegrees = 90f, tiltState = tilt)
    } else {
        null
    }

    val combinedBackdrop = if (useLiquidGlass && backdrop != null && tabsBackdrop != null) {
        rememberCombinedBackdrop(backdrop, tabsBackdrop)
    } else {
        null
    }

    fun columnTabsContent(interactive: Boolean): @Composable ColumnScope.() -> Unit = {
        items.forEachIndexed { index, item ->
            val tabScale = LocalIosTabScale.current
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .then(
                        if (interactive) {
                            Modifier
                                .semantics(mergeDescendants = true) {
                                    selected = index == currentIndex
                                    role = Role.Tab
                                    onClick {
                                        activateTab(index)
                                        true
                                    }
                                }
                                .onKeyEvent { event ->
                                    val isActivationKey = event.key == Key.Enter ||
                                        event.key == Key.NumPadEnter ||
                                        event.key == Key.Spacebar
                                    if (isActivationKey) {
                                        if (event.type == KeyEventType.KeyUp) activateTab(index)
                                        true
                                    } else {
                                        false
                                    }
                                }
                                .focusable()
                        } else {
                            Modifier
                        },
                    )
                    .graphicsLayer {
                        val s = tabScale()
                        scaleX = s
                        scaleY = s
                    },
                contentAlignment = Alignment.Center,
            ) {
                TabItemContent(
                    item = item,
                    vertical = true,
                    badge = badge(index),
                    badgeCount = badgeCount(index),
                    badgeContainerColor = badgeContainerColor,
                    badgeContentColor = badgeContentColor,
                    badgeSpec = badgeSpec(index),
                )
            }
        }
    }

    val baseSurfaceModifier = Modifier
        .selectableGroup()
        .onSizeChanged { coords ->
            totalExtentPx = coords.height.toFloat()
            val contentExtentPx = totalExtentPx - with(density) { 8.dp.toPx() }
            tabExtentPx = (contentExtentPx / tabsCount).coerceAtLeast(0f)
        }
        .graphicsLayer {
            translationY = panelOffset
        }
        .then(
            when {
                useLiquidGlass -> Modifier.dropShadow(
                    shape = pillShape,
                    shadow = if (isDark) NavLiquidDarkShadow else NavLiquidLightShadow,
                )
                useFrostedGlass -> Modifier.dropShadow(
                    shape = pillShape,
                    shadow = if (isDark) NavFrostedDarkShadow else NavFrostedLightShadow,
                )
                else -> Modifier.shadow(
                    elevation = 4.dp,
                    shape = pillShape,
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.35f else 0.14f),
                    spotColor = Color.Black.copy(alpha = if (isDark) 0.35f else 0.14f),
                )
            },
        )
        .then(
            when {
                useLiquidGlass && backdrop != null && baseHighlight != null -> {
                    Modifier.drawBackdrop(
                        backdrop = backdrop,
                        shape = { pillShape },
                        effects = {
                            // 采样层降一半分辨率，模糊与折射的逐像素开销降到四分之一
                            downscaleFactor = 2
                            // 24dp 折射带 + 按压缩放余量
                            padding = maxOf(padding, 28.dp.toPx())
                            vibrancy()
                            blur(
                                4.dp.toPx(),
                                4.dp.toPx(),
                            )
                            lens(
                                refractionHeight = 24.dp.toPx(),
                                refractionAmount = 24.dp.toPx(),
                            )
                        },
                        highlight = { baseHighlight.value },
                        layerBlock = {
                            val extent = size.height.coerceAtLeast(1f)
                            val s = lerp(1f, 1f + 16.dp.toPx() / extent, dampedDrag.pressProgress)
                            scaleX = s
                            scaleY = s
                        },
                        onDrawSurface = { drawRect(containerColor) },
                    )
                }
                useFrostedGlass && backdrop != null -> {
                    Modifier
                        .drawBackdrop(
                            backdrop = backdrop,
                            shape = { pillShape },
                            effects = {
                                downscaleFactor = 4
                                blur(GLASS_FROSTED_BLUR_DP.dp.toPx(), GLASS_FROSTED_BLUR_DP.dp.toPx())
                            },
                            onDrawSurface = { drawRect(containerColor) },
                        )
                        .border(0.55.dp, glassFrostedRimBrush(isDark), pillShape)
                }
                else -> Modifier.background(containerColor, pillShape)
            },
        )
        .then(
            if (interactiveHighlight != null) {
                interactiveHighlight.modifier.then(interactiveHighlight.gestureModifier)
            } else {
                Modifier
            },
        )
        .then(dampedDrag.modifier)

    val hiddenBackdropModifier = if (useLiquidGlass && backdrop != null && tabsBackdrop != null) {
        Modifier
            .clearAndSetSemantics {}
            .alpha(0f)
            .layerBackdrop(tabsBackdrop)
            .graphicsLayer {
                translationY = panelOffset
            }
            .drawBackdrop(
                backdrop = backdrop,
                shape = { pillShape },
                effects = {
                    // 这一层只被指示胶囊采样，降分辨率后的软化看不出来
                    downscaleFactor = 2
                    blur(4.dp.toPx(), 4.dp.toPx())
                    lens(
                        refractionHeight = 24.dp.toPx(),
                        refractionAmount = 24.dp.toPx(),
                    )
                },
                onDrawSurface = { drawRect(containerColor) },
            )
    } else {
        Modifier
    }

    Column(
        modifier = modifier.padding(end = NAVIGATION_RAIL_END_MARGIN + endInsetPadding),
        horizontalAlignment = CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .width(NAVIGATION_RAIL_WIDTH)
                .height(NAVIGATION_RAIL_HEIGHT),
            contentAlignment = Alignment.TopCenter,
        ) {
            CompositionLocalProvider(LocalContentColor provides tabContentColor) {
                Column(
                    modifier = baseSurfaceModifier
                        .fillMaxHeight()
                        .width(NAVIGATION_RAIL_WIDTH)
                        .padding(4.dp),
                    horizontalAlignment = CenterHorizontally,
                    content = columnTabsContent(interactive = true),
                )
            }

            if (useLiquidGlass && backdrop != null) {
                val railTabScaleProvider = remember(dampedDrag) { { lerp(1f, 1.2f, dampedDrag.pressProgress) } }
                CompositionLocalProvider(
                    LocalIosTabScale provides railTabScaleProvider,
                    LocalContentColor provides accentColor,
                ) {
                    Column(
                        modifier = hiddenBackdropModifier
                            .fillMaxHeight()
                            .width(NAVIGATION_RAIL_PILL_WIDTH)
                            .padding(vertical = 4.dp),
                        horizontalAlignment = CenterHorizontally,
                        content = columnTabsContent(interactive = false),
                    )
                }
            }

            if (tabExtentPx > 0f) {
                val tabHeightDp = with(density) { tabExtentPx.toDp() }
                if (useLiquidGlass && combinedBackdrop != null && pillHighlight != null) {
                    Box(
                        modifier = Modifier
                            .padding(vertical = 4.dp)
                            .graphicsLayer {
                                val progressOffset = dampedDrag.value * tabExtentPx
                                translationY = progressOffset + panelOffset
                            }
                            .drawBackdrop(
                                backdrop = combinedBackdrop,
                                shape = { pillShape },
                                effects = {
                                    val progress = dampedDrag.pressProgress
                                    lens(
                                        refractionHeight = 10.dp.toPx() * progress,
                                        refractionAmount = 14.dp.toPx() * progress,
                                        depthEffect = true,
                                        chromaticAberration = 0.5f,
                                    )
                                },
                                highlight = {
                                    val p = dampedDrag.pressProgress
                                    when {
                                        p <= 0.001f -> zeroAlphaSpecularHighlight
                                        p >= 0.999f -> pillHighlight.value
                                        else -> pillHighlight.value.copy(alpha = p)
                                    }
                                },
                                layerBlock = {
                                    scaleX = dampedDrag.scaleY
                                    scaleY = dampedDrag.scaleX
                                    val v = dampedDrag.velocity / 10f
                                    scaleY /= 1f - (v * 0.75f).coerceIn(-0.2f, 0.2f)
                                    scaleX *= 1f - (v * 0.25f).coerceIn(-0.2f, 0.2f)
                                },
                                onDrawSurface = {
                                    val progress = dampedDrag.pressProgress
                                    drawRect(
                                        color = if (!isDark) Color.Black.copy(alpha = 0.1f) else Color.White.copy(alpha = 0.1f),
                                        alpha = 1f - progress,
                                    )
                                    drawRect(Color.Black.copy(alpha = 0.03f * progress))
                                },
                            )
                            .innerShadow(shape = pillShape) {
                                // 没有按压进度时阴影不可见，直接跳过离屏记录
                                val progress = dampedDrag.pressProgress
                                if (progress <= 0.01f) {
                                    null
                                } else {
                                    InnerShadow(
                                        radius = 8.dp * progress,
                                        color = Color.Black.copy(alpha = 0.15f),
                                        alpha = progress,
                                    )
                                }
                            }
                            .width(NAVIGATION_RAIL_PILL_WIDTH)
                            .height(tabHeightDp),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .padding(vertical = 4.dp)
                            .graphicsLayer {
                                val progressOffset = dampedDrag.value * tabExtentPx
                                translationY = progressOffset + panelOffset
                            }
                            .clip(pillShape)
                            .background(accentColor.copy(alpha = BAR_PILL_ALPHA), pillShape)
                            .width(NAVIGATION_RAIL_PILL_WIDTH)
                            .height(tabHeightDp),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        CompositionLocalProvider(LocalContentColor provides accentColor) {
                            Column(
                                modifier = Modifier
                                    .clearAndSetSemantics {}
                                    .wrapContentHeight(align = Alignment.Top, unbounded = true)
                                    .requiredHeight(with(density) { (totalExtentPx - 8.dp.toPx()).toDp() })
                                    .width(NAVIGATION_RAIL_PILL_WIDTH)
                                    .graphicsLayer {
                                        val progressOffset = dampedDrag.value * tabExtentPx
                                        translationY = -progressOffset
                                    },
                                horizontalAlignment = CenterHorizontally,
                                content = columnTabsContent(interactive = false),
                            )
                        }
                    }
                }
            }
        }

        if (actionIcon != null && onActionClick != null) {
            LiquidGlassCircleButton(
                icon = actionIcon,
                active = actionActive,
                onClick = onActionClick,
                backdrop = backdrop,
                isBlurActive = isBlurActive,
                sizeDp = NAVIGATION_RAIL_WIDTH,
                tiltState = tilt,
            )
        }
    }
}

@Composable
private fun TabItemContent(
    item: NavigationItem,
    vertical: Boolean,
    badge: (@Composable () -> Unit)?,
    badgeCount: Int = 0,
    badgeContainerColor: Color = MiuixTheme.colorScheme.primary,
    badgeContentColor: Color = MiuixTheme.colorScheme.onPrimary,
    badgeSpec: NavTabBadge? = null,
) {
    val resolvedBadge = badgeSpec ?: formatNavUnreadBadge(badgeCount)?.let {
        NavTabBadge.Count(
            text = it,
            containerColor = badgeContainerColor,
            contentColor = badgeContentColor,
        )
    }
    var lastNonEmptyBadge by remember { mutableStateOf(resolvedBadge) }
    if (resolvedBadge != null && lastNonEmptyBadge != resolvedBadge) {
        lastNonEmptyBadge = resolvedBadge
    }

    val badgeScale by animateFloatAsState(
        targetValue = if (resolvedBadge != null) 1f else 0f,
        animationSpec = tween(durationMillis = 380, easing = TabBadgeEasing),
        label = "tabBadgeScale",
    )

    val activeBadge = resolvedBadge ?: lastNonEmptyBadge
    val appFontFamily = LocalAppFontFamily.current
    val badgeTextStyle = remember(appFontFamily) {
        TabBadgeTextStyle.copy(fontFamily = appFontFamily)
    }
    val textMeasurer = rememberTextMeasurer()
    val displayText = (activeBadge as? NavTabBadge.Count)?.text.orEmpty()
    val textLayout = remember(displayText, textMeasurer, badgeTextStyle) {
        if (displayText.isNotEmpty()) {
            textMeasurer.measure(text = displayText, style = badgeTextStyle, maxLines = 1)
        } else {
            null
        }
    }
    val density = LocalDensity.current
    val targetWidthPx = remember(textLayout, density) {
        with(density) {
            val minWidth = 16.dp.toPx()
            if (textLayout != null) {
                maxOf(minWidth, textLayout.size.width + 8.dp.toPx())
            } else {
                minWidth
            }
        }
    }
    val animatedWidthPx by animateFloatAsState(
        targetValue = targetWidthPx,
        animationSpec = tween(durationMillis = 220, easing = TabBadgeEasing),
        label = "tabBadgeWidth",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                compositingStrategy = if (badgeScale > 0.001f) {
                    CompositingStrategy.Offscreen
                } else {
                    CompositingStrategy.Auto
                }
            }
            .drawWithContent {
                drawContent()
                if (badgeScale > 0.001f && activeBadge != null) {
                    val gapPx = 1.33.dp.toPx()
                    val heightPx = 16.dp.toPx()
                    val rInnerPx = 8.dp.toPx()
                    val rOuterPx = rInnerPx + gapPx
                    val cx = size.width / 2f + (if (vertical) 9.5.dp else 10.5.dp).toPx()
                    val cy = size.height / 2f - (if (vertical) 12.5.dp else 13.5.dp).toPx()
                    val badgeCenter = Offset(cx, cy)

                    when (activeBadge) {
                        is NavTabBadge.Count -> {
                            if (textLayout != null) {
                                val widthPx = animatedWidthPx.coerceAtLeast(heightPx)
                                scale(scale = badgeScale, pivot = badgeCenter) {
                                    drawRoundRect(
                                        color = Color.Black,
                                        topLeft = Offset(cx - widthPx / 2f - gapPx, cy - heightPx / 2f - gapPx),
                                        size = Size(widthPx + gapPx * 2f, heightPx + gapPx * 2f),
                                        cornerRadius = CornerRadius(rOuterPx, rOuterPx),
                                        blendMode = BlendMode.Clear,
                                    )
                                    drawRoundRect(
                                        color = activeBadge.containerColor,
                                        topLeft = Offset(cx - widthPx / 2f, cy - heightPx / 2f),
                                        size = Size(widthPx, heightPx),
                                        cornerRadius = CornerRadius(rInnerPx, rInnerPx),
                                    )
                                    drawText(
                                        textLayoutResult = textLayout,
                                        color = activeBadge.contentColor,
                                        topLeft = Offset(
                                            x = cx - textLayout.size.width / 2f,
                                            y = cy - textLayout.size.height / 2f,
                                        ),
                                    )
                                }
                            }
                        }

                        is NavTabBadge.AlertExclamation -> {
                            scale(scale = badgeScale, pivot = badgeCenter) {
                                drawCircle(
                                    color = Color.Black,
                                    radius = rOuterPx,
                                    center = badgeCenter,
                                    blendMode = BlendMode.Clear,
                                )
                                drawUpdateAlertBubble(
                                    center = badgeCenter,
                                    radiusPx = rInnerPx,
                                    containerColor = activeBadge.containerColor,
                                    contentColor = activeBadge.contentColor,
                                )
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
            horizontalAlignment = CenterHorizontally,
        ) {
            if (badge != null) {
                BadgedBox(badge = { badge() }) {
                    Icon(
                        modifier = Modifier.size(if (vertical) 21.dp else 22.dp),
                        imageVector = item.icon,
                        // Decorative: the adjacent label names the item; avoids TalkBack double-read.
                        contentDescription = null,
                    )
                }
            } else {
                Icon(
                    modifier = Modifier.size(if (vertical) 21.dp else 22.dp),
                    imageVector = item.icon,
                    // Decorative: the adjacent label names the item; avoids TalkBack double-read.
                    contentDescription = null,
                )
            }
            Text(
                text = item.label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 水平液态玻璃滑动胶囊轨道：底栏与设置页分段滑块共用同一套阻尼拖动、橡皮筋位移、
 * 按压高光、倾斜高光、透镜折射与非玻璃模式回落。
 *
 * @param backdrop 外部背景捕获层（底栏悬浮在页面上时传它）
 * @param localSurfaceColor 内嵌控件无法采样整页时，用这层不透明底色铺一份局部采样层
 */
@Composable
internal fun LiquidGlassPillBar(
    count: Int,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    backdrop: LayerBackdrop?,
    isBlurActive: Boolean,
    modifier: Modifier = Modifier,
    fill: Boolean = true,
    barTint: Color = MiuixTheme.colorScheme.surfaceContainer,
    localSurfaceColor: Color? = null,
    pressedScale: Float = 78f / 56f,
    barPadding: Dp = 4.dp,
    fixedHeight: Dp? = null,
    tiltState: State<DeviceTilt>? = null,
    elevated: Boolean = true,
    cellContent: @Composable (index: Int) -> Unit,
) {
    if (count <= 0) return
    val safeSelected = selectedIndex.coerceIn(0, count - 1)
    val isDark = isInDarkTheme()
    val pillShape = remember { CircleShape }
    val accentColor = MiuixTheme.colorScheme.primary
    val tabContentColor = MiuixTheme.colorScheme.onSurface
    val shaderSupported = remember { isRuntimeShaderSupported() }
    val liquidGlassActive = isBlurActive && shaderSupported && (backdrop != null || localSurfaceColor != null)
    val frostedActive = !liquidGlassActive && backdrop != null
    val containerColor = when {
        liquidGlassActive -> barTint.copy(alpha = BAR_TINT_ALPHA)
        frostedActive -> if (isDark) {
            barTint.copy(alpha = GLASS_FROSTED_TINT_ALPHA_DARK)
        } else {
            Color.White.copy(alpha = GLASS_FROSTED_TINT_ALPHA_LIGHT)
        }
        else -> barTint
    }

    val localBackdrop = if (liquidGlassActive && backdrop == null) rememberLayerBackdrop() else null
    val effectiveBackdrop = if (liquidGlassActive) backdrop ?: localBackdrop else null
    val tabsBackdrop = if (liquidGlassActive) rememberLayerBackdrop() else null
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val isLtr = layoutDirection == LayoutDirection.Ltr
    val animationScope = rememberCoroutineScope()

    var totalExtentPx by remember { mutableFloatStateOf(0f) }
    var barHeightPx by remember { mutableFloatStateOf(0f) }
    var tabExtentPx by remember { mutableFloatStateOf(0f) }

    val offsetAnimation = remember { Animatable(0f) }
    val rubberBandPx = with(density) { 4.dp.toPx() }
    val panelOffset by remember(rubberBandPx) {
        derivedStateOf {
            if (totalExtentPx == 0f) {
                0f
            } else {
                val fraction = (offsetAnimation.value / totalExtentPx).coerceIn(-1f, 1f)
                rubberBandPx * fraction.sign * EaseOut.transform(abs(fraction))
            }
        }
    }

    var currentIndex by remember(count) { mutableIntStateOf(safeSelected) }
    val onSelectUpdated by rememberUpdatedState(onSelect)

    fun indexAt(position: Offset): Int {
        if (tabExtentPx == 0f) return currentIndex
        val paddingPx = with(density) { barPadding.toPx() }
        val logical = if (isLtr) position.x else totalExtentPx - position.x
        return ((logical - paddingPx) / tabExtentPx)
            .toInt()
            .coerceIn(0, count - 1)
    }

    val dampedDrag = remember(animationScope, count, density, isLtr, pressedScale, barPadding) {
        DampedDragAnimation(
            animationScope = animationScope,
            initialValue = safeSelected.toFloat(),
            valueRange = 0f..(count - 1).toFloat(),
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = pressedScale,
            canDrag = { position -> position.x in 0f..totalExtentPx },
            onDragStarted = { position ->
                updateValue(indexAt(position).toFloat())
            },
            onDragStopped = {
                val targetIndex = targetValue.roundToInt().coerceIn(0, count - 1)
                currentIndex = targetIndex
                onSelectUpdated(targetIndex)
                updateValue(targetIndex.toFloat())
                animationScope.launch {
                    offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                }
            },
            onDragCancelled = {
                updateValue(currentIndex.toFloat())
                animationScope.launch {
                    offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                }
            },
            onDrag = { _, dragAmount ->
                val rawDelta = dragAmount.x
                val signedDelta = dragAmount.x * if (isLtr) 1f else -1f
                if (tabExtentPx > 0f && rawDelta != 0f) {
                    updateValue(
                        (targetValue + signedDelta / tabExtentPx)
                            .coerceIn(0f, (count - 1).toFloat()),
                    )
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + rawDelta)
                    }
                }
            },
        )
    }

    LaunchedEffect(safeSelected, dampedDrag) {
        if (currentIndex != safeSelected) {
            currentIndex = safeSelected
            dampedDrag.animateToValue(safeSelected.toFloat())
        }
    }

    fun activateTab(index: Int) {
        currentIndex = index
        onSelectUpdated(index)
        dampedDrag.animateToValue(index.toFloat())
    }

    // Keyed on dampedDrag: the position lambda captures it; a stale capture would freeze the press spot.
    val interactiveHighlight = if (liquidGlassActive) {
        remember(animationScope, isLtr, dampedDrag, barPadding) {
            InteractiveHighlight(
                animationScope = animationScope,
                position = { layerSize, _ ->
                    val paddingPx = with(density) { barPadding.toPx() }
                    Offset(
                        x = if (isLtr) {
                            paddingPx + (dampedDrag.value + 0.5f) * tabExtentPx + panelOffset
                        } else {
                            layerSize.width - paddingPx - (dampedDrag.value + 0.5f) * tabExtentPx + panelOffset
                        },
                        y = layerSize.height / 2f,
                    )
                },
            )
        }
    } else {
        null
    }

    // Read .value only inside highlight lambdas (draw phase), never in composition.
    // 重力方向只有玻璃高光用得到，扁平版不注册传感器，避免传感器事件一直触发重绘
    val tilt: State<DeviceTilt> = tiltState ?: rememberTiltState(active = liquidGlassActive)
    val baseHighlight = if (liquidGlassActive) {
        rememberGravityRotatedHighlight(iosIndicatorSpecularAlpha75, extraDegrees = -45f, tiltState = tilt)
    } else {
        null
    }
    val pillHighlight = if (liquidGlassActive) {
        rememberGravityRotatedHighlight(iosIndicatorSpecular, extraDegrees = 90f, tiltState = tilt)
    } else {
        null
    }

    val combinedBackdrop = if (liquidGlassActive && effectiveBackdrop != null && tabsBackdrop != null) {
        rememberCombinedBackdrop(effectiveBackdrop, tabsBackdrop)
    } else {
        null
    }

    fun rowTabsContent(interactive: Boolean): @Composable RowScope.() -> Unit = {
        val tabScale = LocalIosTabScale.current
        for (index in 0 until count) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(if (fixedHeight != null) Modifier.fillMaxHeight() else Modifier)
                    .then(
                        if (interactive) {
                            Modifier
                                .semantics(mergeDescendants = true) {
                                    selected = index == currentIndex
                                    role = Role.Tab
                                    onClick {
                                        activateTab(index)
                                        true
                                    }
                                }
                                .onKeyEvent { event ->
                                    val isActivationKey = event.key == Key.Enter ||
                                        event.key == Key.NumPadEnter ||
                                        event.key == Key.Spacebar
                                    if (isActivationKey) {
                                        if (event.type == KeyEventType.KeyUp) activateTab(index)
                                        true
                                    } else {
                                        false
                                    }
                                }
                                .focusable()
                        } else {
                            Modifier
                        },
                    )
                    .graphicsLayer {
                        val s = tabScale()
                        scaleX = s
                        scaleY = s
                    },
                contentAlignment = Alignment.Center,
            ) {
                cellContent(index)
            }
        }
    }

    val baseSurfaceModifier = Modifier
        .selectableGroup()
        .onSizeChanged { coords ->
            totalExtentPx = coords.width.toFloat()
            barHeightPx = coords.height.toFloat()
            val padPx = with(density) { (barPadding * 2).toPx() }
            tabExtentPx = ((totalExtentPx - padPx) / count).coerceAtLeast(0f)
        }
        .graphicsLayer {
            translationX = panelOffset
        }
        .then(
            when {
                liquidGlassActive -> Modifier.dropShadow(
                    shape = pillShape,
                    shadow = if (isDark) NavLiquidDarkShadow else NavLiquidLightShadow,
                )
                frostedActive -> Modifier.dropShadow(
                    shape = pillShape,
                    shadow = if (isDark) NavFrostedDarkShadow else NavFrostedLightShadow,
                )
                elevated -> Modifier.shadow(
                    elevation = 4.dp,
                    shape = pillShape,
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.35f else 0.14f),
                    spotColor = Color.Black.copy(alpha = if (isDark) 0.35f else 0.14f),
                )
                else -> Modifier
            },
        )
        .then(
            when {
                liquidGlassActive && effectiveBackdrop != null && baseHighlight != null -> {
                    Modifier.drawBackdrop(
                        backdrop = effectiveBackdrop,
                        shape = { pillShape },
                        effects = {
                            // 采样层降一半分辨率，模糊与折射的逐像素开销降到四分之一
                            downscaleFactor = 2
                            val refraction = (barHeightPx * 0.375f).coerceAtMost(24.dp.toPx())
                            padding = maxOf(padding, refraction + 4.dp.toPx())
                            vibrancy()
                            blur(
                                4.dp.toPx(),
                                4.dp.toPx(),
                            )
                            lens(
                                refractionHeight = refraction,
                                refractionAmount = refraction,
                            )
                        },
                        highlight = { baseHighlight.value },
                        layerBlock = {
                            val extent = size.width.coerceAtLeast(1f)
                            val maxExpand = minOf(16.dp.toPx(), barHeightPx * 0.25f)
                            val s = lerp(1f, 1f + maxExpand / extent, dampedDrag.pressProgress)
                            scaleX = s
                            scaleY = s
                        },
                        onDrawSurface = { drawRect(containerColor) },
                    )
                }
                frostedActive && backdrop != null -> {
                    Modifier
                        .drawBackdrop(
                            backdrop = backdrop,
                            shape = { pillShape },
                            effects = {
                                downscaleFactor = 4
                                blur(GLASS_FROSTED_BLUR_DP.dp.toPx(), GLASS_FROSTED_BLUR_DP.dp.toPx())
                            },
                            onDrawSurface = { drawRect(containerColor) },
                        )
                        .border(0.55.dp, glassFrostedRimBrush(isDark), pillShape)
                }
                else -> Modifier.background(containerColor, pillShape)
            },
        )
        .then(
            if (interactiveHighlight != null) {
                interactiveHighlight.modifier.then(interactiveHighlight.gestureModifier)
            } else {
                Modifier
            },
        )
        .then(dampedDrag.modifier)

    val hiddenBackdropModifier = if (liquidGlassActive && effectiveBackdrop != null && tabsBackdrop != null) {
        Modifier
            .clearAndSetSemantics {}
            .alpha(0f)
            .layerBackdrop(tabsBackdrop)
            .graphicsLayer {
                translationX = panelOffset
            }
            .drawBackdrop(
                backdrop = effectiveBackdrop,
                shape = { pillShape },
                effects = {
                    // 这一层只被指示胶囊采样，降分辨率后的软化看不出来
                    downscaleFactor = 2
                    val refraction = (barHeightPx * 0.375f).coerceAtMost(24.dp.toPx())
                    blur(4.dp.toPx(), 4.dp.toPx())
                    lens(
                        refractionHeight = refraction,
                        refractionAmount = refraction,
                    )
                },
                onDrawSurface = { drawRect(containerColor) },
            )
    } else {
        Modifier
    }

    val widthModifier = if (fill) Modifier.fillMaxWidth() else Modifier.width(IntrinsicSize.Max)
    val heightModifier = if (fixedHeight != null) Modifier.height(fixedHeight) else Modifier
    val padPx = with(density) { (barPadding * 2).toPx() }
    val innerHeightDp = with(density) { (barHeightPx - padPx).coerceAtLeast(0f).toDp() }
    val totalWidthDp = with(density) { totalExtentPx.toDp() }

    Box(
        modifier = modifier.then(if (fill) Modifier.fillMaxWidth() else Modifier),
        contentAlignment = Alignment.CenterStart,
    ) {
        // 内嵌滑块没有外部页面采样层时，铺一层比自己四周多出一圈的不透明底色供折射采样
        if (liquidGlassActive && backdrop == null && localSurfaceColor != null && localBackdrop != null) {
            val marginPx = with(density) { 28.dp.roundToPx() }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(
                            Constraints.fixed(
                                (constraints.maxWidth + marginPx * 2).coerceAtLeast(1),
                                (constraints.maxHeight + marginPx * 2).coerceAtLeast(1),
                            ),
                        )
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeable.place(-marginPx, -marginPx)
                        }
                    }
                    .clearAndSetSemantics {}
                    .alpha(0f)
                    .layerBackdrop(localBackdrop)
                    .drawBehind { drawRect(localSurfaceColor) },
            )
        }

        CompositionLocalProvider(LocalContentColor provides tabContentColor) {
            Row(
                modifier = baseSurfaceModifier
                    .then(widthModifier)
                    .then(heightModifier)
                    .padding(barPadding),
                verticalAlignment = Alignment.CenterVertically,
                content = rowTabsContent(interactive = true),
            )
        }

        if (liquidGlassActive && effectiveBackdrop != null && totalExtentPx > 0f && barHeightPx > 0f) {
            val pillTabScaleProvider = remember(dampedDrag) { { lerp(1f, 1.2f, dampedDrag.pressProgress) } }
            CompositionLocalProvider(
                LocalIosTabScale provides pillTabScaleProvider,
                LocalContentColor provides accentColor,
            ) {
                Row(
                    modifier = hiddenBackdropModifier
                        .width(totalWidthDp)
                        .height(innerHeightDp)
                        .padding(horizontal = barPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    content = rowTabsContent(interactive = false),
                )
            }
        }

        if (tabExtentPx > 0f && barHeightPx > 0f) {
            val tabWidthDp = with(density) { tabExtentPx.toDp() }
            if (liquidGlassActive && combinedBackdrop != null && pillHighlight != null) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = barPadding)
                        .graphicsLayer {
                            val progressOffset = dampedDrag.value * tabExtentPx
                            translationX = if (isLtr) progressOffset + panelOffset else -progressOffset + panelOffset
                        }
                        .drawBackdrop(
                            backdrop = combinedBackdrop,
                            shape = { pillShape },
                            effects = {
                                val progress = dampedDrag.pressProgress
                                val innerH = (barHeightPx - padPx).coerceAtLeast(0f)
                                lens(
                                    refractionHeight = (innerH * (10f / 56f)).coerceAtMost(10.dp.toPx()) * progress,
                                    refractionAmount = (innerH * (14f / 56f)).coerceAtMost(14.dp.toPx()) * progress,
                                    depthEffect = true,
                                    chromaticAberration = 0.5f,
                                )
                            },
                            highlight = {
                                val p = dampedDrag.pressProgress
                                when {
                                    p <= 0.001f -> zeroAlphaSpecularHighlight
                                    p >= 0.999f -> pillHighlight.value
                                    else -> pillHighlight.value.copy(alpha = p)
                                }
                            },
                            layerBlock = {
                                scaleX = dampedDrag.scaleX
                                scaleY = dampedDrag.scaleY
                                val v = dampedDrag.velocity / 10f
                                scaleX /= 1f - (v * 0.75f).coerceIn(-0.2f, 0.2f)
                                scaleY *= 1f - (v * 0.25f).coerceIn(-0.2f, 0.2f)
                            },
                            onDrawSurface = {
                                val progress = dampedDrag.pressProgress
                                drawRect(
                                    color = if (!isDark) Color.Black.copy(alpha = 0.1f) else Color.White.copy(alpha = 0.1f),
                                    alpha = 1f - progress,
                                )
                                drawRect(Color.Black.copy(alpha = 0.03f * progress))
                            },
                        )
                        .innerShadow(shape = pillShape) {
                            // 没有按压进度时阴影不可见，直接跳过离屏记录
                            val progress = dampedDrag.pressProgress
                            if (progress <= 0.01f) {
                                null
                            } else {
                                InnerShadow(
                                    radius = 8.dp * progress,
                                    color = Color.Black.copy(alpha = 0.15f),
                                    alpha = progress,
                                )
                            }
                        }
                        .height(innerHeightDp)
                        .width(tabWidthDp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .padding(horizontal = barPadding)
                        .graphicsLayer {
                            val progressOffset = dampedDrag.value * tabExtentPx
                            translationX = if (isLtr) progressOffset + panelOffset else -progressOffset + panelOffset
                        }
                        .clip(pillShape)
                        .background(accentColor.copy(alpha = BAR_PILL_ALPHA), pillShape)
                        .height(innerHeightDp)
                        .width(tabWidthDp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    CompositionLocalProvider(LocalContentColor provides accentColor) {
                        Row(
                            modifier = Modifier
                                .clearAndSetSemantics {}
                                .wrapContentWidth(align = Alignment.Start, unbounded = true)
                                .requiredWidth(with(density) { (totalExtentPx - padPx).coerceAtLeast(0f).toDp() })
                                .height(innerHeightDp)
                                .graphicsLayer {
                                    val progressOffset = dampedDrag.value * tabExtentPx
                                    translationX = if (isLtr) -progressOffset else progressOffset
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            content = rowTabsContent(interactive = false),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 与导航栏分离的独立圆形 Miuix 液态玻璃按钮（用于随时呼出/收起键盘预览）。
 */
@Composable
internal fun LiquidGlassCircleButton(
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    backdrop: LayerBackdrop?,
    isBlurActive: Boolean,
    sizeDp: androidx.compose.ui.unit.Dp,
    tiltState: State<DeviceTilt>? = null,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    LiquidGlassButtonSurface(
        active = active,
        onClick = onClick,
        backdrop = backdrop,
        isBlurActive = isBlurActive,
        sizeDp = sizeDp,
        shape = CircleShape,
        tiltState = tiltState,
        modifier = modifier,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription ?: if (active) "收起键盘预览" else "呼出键盘预览",
            modifier = Modifier.size(23.dp),
            tint = if (active) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
        )
    }
}

/** 图标加小字的玻璃按钮，长胶囊形，图标与文字都印在钮里面。 */
@Composable
internal fun LiquidGlassLabelButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    backdrop: LayerBackdrop?,
    isBlurActive: Boolean,
    sizeDp: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    LiquidGlassButtonSurface(
        active = false,
        onClick = { if (enabled) onClick() },
        backdrop = backdrop,
        isBlurActive = isBlurActive,
        sizeDp = sizeDp,
        shape = RoundedCornerShape(sizeDp / 2),
        modifier = modifier,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(19.dp),
                tint = MiuixTheme.colorScheme.onSurface.copy(alpha = if (enabled) 0.9f else 0.45f),
            )
            Text(
                text = label,
                fontSize = 10.sp,
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = if (enabled) 0.8f else 0.4f),
            )
        }
    }
}

@Composable
private fun LiquidGlassButtonSurface(
    active: Boolean,
    onClick: () -> Unit,
    backdrop: LayerBackdrop?,
    isBlurActive: Boolean,
    sizeDp: androidx.compose.ui.unit.Dp,
    shape: androidx.compose.ui.graphics.Shape,
    tiltState: State<DeviceTilt>? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val isDark = isInDarkTheme()
    val accentColor = MiuixTheme.colorScheme.primary
    val surfaceContainer = MiuixTheme.colorScheme.surfaceContainer
    val useLiquidGlass = isBlurActive && backdrop != null
    val useFrostedGlass = !isBlurActive && backdrop != null
    val containerColor = when {
        useLiquidGlass -> if (active) accentColor.copy(alpha = 0.22f) else surfaceContainer.copy(alpha = BAR_TINT_ALPHA)
        useFrostedGlass -> if (active) {
            accentColor.copy(alpha = 0.22f)
        } else if (isDark) {
            surfaceContainer.copy(alpha = GLASS_FROSTED_TINT_ALPHA_DARK)
        } else {
            Color.White.copy(alpha = GLASS_FROSTED_TINT_ALPHA_LIGHT)
        }
        else -> if (active) accentColor.copy(alpha = 0.18f) else surfaceContainer
    }
    val resolvedTilt = tiltState ?: rememberTiltState(active = useLiquidGlass)
    val baseHighlight = if (useLiquidGlass) {
        rememberGravityRotatedHighlight(
            base = if (active) iosIndicatorSpecularAlpha95 else iosIndicatorSpecularAlpha75,
            extraDegrees = -45f,
            tiltState = resolvedTilt,
        )
    } else {
        null
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scaleAnim = remember { Animatable(1f) }
    LaunchedEffect(pressed) {
        scaleAnim.animateTo(
            targetValue = if (pressed) 1.14f else 1f,
            animationSpec = spring(dampingRatio = 0.55f, stiffness = 450f),
        )
    }

    Box(
        modifier = modifier
            .size(sizeDp)
            .graphicsLayer {
                scaleX = scaleAnim.value
                scaleY = scaleAnim.value
            }
            .then(
                when {
                    useLiquidGlass -> Modifier.dropShadow(
                        shape = shape,
                        shadow = if (isDark) NavLiquidDarkShadow else NavLiquidLightShadow,
                    )
                    useFrostedGlass -> Modifier.dropShadow(
                        shape = shape,
                        shadow = if (isDark) NavFrostedDarkShadow else NavFrostedLightShadow,
                    )
                    else -> Modifier.shadow(
                        elevation = 4.dp,
                        shape = shape,
                        ambientColor = Color.Black.copy(alpha = if (isDark) 0.35f else 0.14f),
                        spotColor = Color.Black.copy(alpha = if (isDark) 0.35f else 0.14f),
                    )
                },
            )
            .then(
                when {
                    useLiquidGlass && backdrop != null && baseHighlight != null -> {
                        Modifier.drawBackdrop(
                            backdrop = backdrop,
                            shape = { shape },
                            effects = {
                                downscaleFactor = 2
                                padding = maxOf(padding, 26.dp.toPx())
                                vibrancy()
                                blur(4.dp.toPx(), 4.dp.toPx())
                                lens(
                                    refractionHeight = sizeDp.toPx() * 0.31f,
                                    refractionAmount = sizeDp.toPx() * 0.34f,
                                )
                            },
                            highlight = { baseHighlight.value },
                            onDrawSurface = { drawRect(containerColor) },
                        )
                    }
                    useFrostedGlass && backdrop != null -> {
                        Modifier
                            .drawBackdrop(
                                backdrop = backdrop,
                                shape = { shape },
                                effects = {
                                    downscaleFactor = 4
                                    blur(GLASS_FROSTED_BLUR_DP.dp.toPx(), GLASS_FROSTED_BLUR_DP.dp.toPx())
                                },
                                onDrawSurface = { drawRect(containerColor) },
                            )
                            .border(0.55.dp, glassFrostedRimBrush(isDark), shape)
                    }
                    else -> Modifier.background(containerColor, shape)
                },
            )
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
