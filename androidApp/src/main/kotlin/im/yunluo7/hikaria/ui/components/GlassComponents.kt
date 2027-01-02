// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import im.yunluo7.hikaria.ui.liquid.GlassSurface
import im.yunluo7.hikaria.ui.liquid.LiquidGlassCircleButton
import im.yunluo7.hikaria.ui.liquid.LiquidToggle
import im.yunluo7.hikaria.ui.liquid.iosIndicatorSpecularAlpha70
import im.yunluo7.hikaria.ui.liquid.isInDarkTheme
import im.yunluo7.hikaria.ui.liquid.lens
import im.yunluo7.hikaria.ui.liquid.rememberGravityRotatedHighlight
import im.yunluo7.hikaria.ui.liquid.rememberTiltState
import im.yunluo7.hikaria.ui.liquid.vibrancy
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.theme.LocalBackdropBlurSupported
import im.yunluo7.hikaria.ui.theme.LocalLiquidGlass
import kotlin.math.PI
import kotlin.math.sin
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val GLASS_CARD_ALPHA = 0.45f
private const val HINT_INLINE_LIMIT = 12
private val GROUP_SIDE_PADDING = 28.dp
private val GlassCardShape = RoundedCornerShape(CardDefaults.CornerRadius)
private val GroupedRowShapeBoth = RoundedCornerShape(CardDefaults.CornerRadius)
private val GroupedRowShapeTop = RoundedCornerShape(topStart = CardDefaults.CornerRadius, topEnd = CardDefaults.CornerRadius)
private val GroupedRowShapeBottom = RoundedCornerShape(bottomStart = CardDefaults.CornerRadius, bottomEnd = CardDefaults.CornerRadius)
private val GroupedRowShapeMiddle = RoundedCornerShape(0.dp)
private val GlassPillDarkShadow = Shadow(radius = 10.dp, color = Color.Black, alpha = 0.18f)
private val GlassPillLightShadow = Shadow(radius = 10.dp, color = Color.Black, alpha = 0.08f)

/** 卡片容器：液态玻璃开启时用半透明折射玻璃板，关闭时退回 Miuix Card。 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!LocalLiquidGlass.current) {
        if (onClick != null) {
            Card(onClick = onClick, modifier = modifier, content = content)
        } else {
            Card(modifier = modifier, content = content)
        }
        return
    }
    val shape = GlassCardShape
    Box(modifier = modifier) {
        GlassSurface(
            shape = shape,
            tint = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = GLASS_CARD_ALPHA),
            modifier = Modifier.matchParentSize(),
            blurRadius = 6.dp,
            refractionHeight = 14.dp,
            refractionAmount = 12.dp,
        )
        CompositionLocalProvider(LocalContentColor provides MiuixTheme.colorScheme.onSurfaceContainer) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
                content = content,
            )
        }
    }
}

/** 分组标题 + 卡片容器。 */
@Composable
fun SectionGroup(
    title: String,
    hint: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (hint == null) {
            SmallTitle(text = title)
        } else if (hint.length > HINT_INLINE_LIMIT) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = GROUP_SIDE_PADDING, end = GROUP_SIDE_PADDING, top = 20.dp, bottom = 6.dp),
            ) {
                Text(
                    text = title,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
                Text(
                    text = hint,
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant.copy(alpha = 0.6f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = GROUP_SIDE_PADDING, end = GROUP_SIDE_PADDING, top = 20.dp, bottom = 6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = title,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = hint,
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant.copy(alpha = 0.6f),
                )
            }
        }
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            content = content,
        )
    }
}

/** 面向 LazyColumn 虚拟化列表的轻量分组行容器，避免整组套进单一巨型离屏模糊层。 */
@Composable
fun GroupedListRowContainer(
    isFirst: Boolean,
    isLast: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = when {
        isFirst && isLast -> GroupedRowShapeBoth
        isFirst -> GroupedRowShapeTop
        isLast -> GroupedRowShapeBottom
        else -> GroupedRowShapeMiddle
    }
    val bg = if (LocalLiquidGlass.current) {
        MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f)
    } else {
        MiuixTheme.colorScheme.surfaceContainer
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(shape)
            .background(bg),
    ) {
        if (!isFirst) {
            GroupDivider()
        }
        content()
    }
}

@Composable
fun GroupDivider() {
    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
}

@Composable
fun SettingIcon(icon: ImageVector, tint: Color = MiuixTheme.colorScheme.onBackgroundVariant) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(24.dp),
        tint = tint,
    )
}

@Composable
fun ValueText(text: String) {
    Text(
        text = text,
        style = MiuixTheme.textStyles.body2,
        color = MiuixTheme.colorScheme.onBackgroundVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun GlassSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    surfaceColor: Color = MiuixTheme.colorScheme.surfaceContainer,
) {
    if (LocalLiquidGlass.current) {
        LiquidToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
            enabled = enabled,
            surfaceColor = surfaceColor,
        )
    } else {
        Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier, enabled = enabled)
    }
}

@Composable
fun GlassSwitchPreference(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    startAction: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
    BasicComponent(
        modifier = modifier,
        title = title,
        summary = summary,
        startAction = startAction,
        endActions = {
            GlassSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.padding(start = 12.dp),
                enabled = enabled,
            )
        },
        onClick = { onCheckedChange(!checked) },
        role = Role.Switch,
        enabled = enabled,
    )
}

@Composable
fun GlassSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    expanded: Boolean? = null,
    onExpandedChange: ((Boolean) -> Unit)? = null,
    onSearch: (() -> Unit)? = null,
    aiMode: Boolean = false,
    aiLoading: Boolean = false,
    onToggleAiMode: (() -> Unit)? = null,
) {
    var localExpanded by remember { mutableStateOf(false) }
    val isExpanded = expanded ?: localExpanded
    val changeExpanded: (Boolean) -> Unit = { next ->
        if (enabled || !next) {
            localExpanded = next
            onExpandedChange?.invoke(next)
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    LaunchedEffect(focused, enabled) {
        if (!focused && expanded == null && localExpanded) {
            localExpanded = false
        }
    }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = remember { Animatable(1f) }
    LaunchedEffect(pressed) {
        scale.animateTo(
            targetValue = if (pressed) 0.96f else 1f,
            animationSpec = spring(dampingRatio = 0.42f, stiffness = 520f),
        )
    }
    val aiProgress by animateFloatAsState(
        targetValue = if (aiMode) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (aiMode) 480 else 340,
            easing = FastOutSlowInEasing,
        ),
        label = "android_ai_search_mode_progress",
    )
    val starRotation by animateFloatAsState(
        targetValue = if (aiMode) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 320f),
        label = "android_ai_star_rotation",
    )
    val buttonBounce = remember { Animatable(1f) }
    var aiModeInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(aiMode) {
        if (!aiModeInitialized) {
            aiModeInitialized = true
            return@LaunchedEffect
        }
        buttonBounce.snapTo(if (aiMode) 0.88f else 0.92f)
        buttonBounce.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.45f, stiffness = 460f),
        )
    }

    val glowActive = aiMode || aiProgress > 0.005f
    val glowPhase by rememberContinuousAiPhase(
        active = glowActive,
        fast = aiLoading,
        baseCyclesPerSec = 0.22f,
        fastCyclesPerSec = 0.52f,
    )

    val isDark = isInDarkTheme()
    val activeAiAccent = if (isDark) Color(0xFFC4B5FD) else Color(0xFF7C3AED)
    val isEmpty = query.isEmpty()
    val body1 = MiuixTheme.textStyles.body1
    val onBgVariant = MiuixTheme.colorScheme.onBackgroundVariant
    val hintLerpColor = lerp(onBgVariant.copy(alpha = 0.55f), activeAiAccent.copy(alpha = 0.80f), aiProgress)
    val textStyle = remember(isEmpty, hintLerpColor, body1) {
        if (isEmpty) body1.copy(color = hintLerpColor) else body1
    }
    val baseColors = MiuixTheme.colorScheme
    val fieldColors = remember(isEmpty, hintLerpColor, baseColors) {
        if (isEmpty) {
            baseColors.copy(
                onSurfaceContainerHigh = hintLerpColor,
                onSurfaceContainerHighest = hintLerpColor,
            )
        } else {
            baseColors
        }
    }
    val contentRow: @Composable (Color) -> Unit = { inputColor ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                MiuixTheme(colors = fieldColors, textStyles = MiuixTheme.textStyles) {
                    InputField(
                        query = query,
                        onQueryChange = onQueryChange,
                        onSearch = {
                            if (onSearch != null) {
                                onSearch()
                            } else {
                                changeExpanded(true)
                            }
                        },
                        expanded = isExpanded,
                        onExpandedChange = changeExpanded,
                        label = label,
                        enabled = enabled,
                        textStyle = textStyle,
                        color = inputColor,
                        interactionSource = interactionSource,
                    )
                }
            }
            AnimatedVisibility(
                visible = aiMode && onSearch != null && (!isEmpty || aiLoading),
                enter = fadeIn(tween(200)) + expandHorizontally(tween(220)),
                exit = fadeOut(tween(140)) + shrinkHorizontally(tween(180)),
            ) {
                if (aiLoading) {
                    Box(
                        modifier = Modifier.padding(end = 6.dp).size(26.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        MediaLoadingSpinner(
                            size = 15.dp,
                            strokeWidth = 2.dp,
                            showBackdrop = false,
                            ringColor = activeAiAccent,
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clip(CircleShape)
                            .background(activeAiAccent.copy(alpha = if (isDark) 0.20f else 0.14f))
                            .clickable(enabled = enabled) { onSearch?.invoke() }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "检索",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = activeAiAccent,
                        )
                    }
                }
            }
            if (onToggleAiMode != null) {
                val idleAlpha = (1f - aiProgress).coerceIn(0f, 1f)
                val onSurface = MiuixTheme.colorScheme.onSurface
                val idleBg = onSurface.copy(alpha = (if (isDark) 0.10f else 0.06f) * idleAlpha)
                val idleBorder = onSurface.copy(alpha = (if (isDark) 0.12f else 0.09f) * idleAlpha)
                val idleStar = lerp(onBgVariant, MiuixTheme.colorScheme.primary, 0.86f)
                val starTint = lerp(idleStar, Color.White, aiProgress)
                val labelTint = lerp(onSurface.copy(alpha = 0.78f), Color.White, aiProgress)
                Box(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .height(28.dp)
                        .graphicsLayer {
                            val s = buttonBounce.value
                            scaleX = s
                            scaleY = s
                        }
                        .clip(CircleShape)
                        .background(idleBg, CircleShape)
                        .then(
                            if (aiProgress > 0.01f) {
                                Modifier.drawBehind {
                                    val btnBrush = AiGlowEffect.periodicLinearBrush(
                                        phase = glowPhase,
                                        width = size.width,
                                        height = size.height,
                                        periodScale = 1.8f,
                                        verticalRatio = 0.35f,
                                    )
                                    drawRoundRect(
                                        brush = btnBrush,
                                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                                        alpha = aiProgress,
                                    )
                                }
                            } else {
                                Modifier
                            },
                        )
                        .then(
                            if (idleAlpha > 0.01f) {
                                Modifier.border(
                                    0.75.dp,
                                    idleBorder,
                                    CircleShape,
                                )
                            } else {
                                Modifier
                            },
                        )
                        .clickable(enabled = enabled) { onToggleAiMode() }
                        .padding(horizontal = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = "✦",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = starTint,
                            modifier = Modifier.graphicsLayer { rotationZ = starRotation },
                        )
                        Text(
                            text = "AI",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = labelTint,
                        )
                    }
                }
            }
        }
    }

    val aiGlowModifier = if (glowActive) {
        Modifier.drawBehind {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@drawBehind
            val p = aiProgress.coerceIn(0f, 1f)
            val rimBrush = AiGlowEffect.rotatingSweepBrush(
                phase = glowPhase,
                center = Offset(w / 2f, h / 2f),
            )
            val washBrush = AiGlowEffect.periodicLinearBrush(
                phase = glowPhase,
                width = w,
                height = h,
                periodScale = 1.4f,
                verticalRatio = 0.18f,
            )
            val corner = CornerRadius(h / 2f, h / 2f)
            val pad = 12.dp.toPx()
            val sweepLeft = (w * (1f - p) - pad).coerceAtLeast(-pad)
            clipRect(left = sweepLeft, top = -pad, right = w + pad, bottom = h + pad) {
                val outerSpread = 4.dp.toPx() * p
                drawRoundRect(
                    brush = rimBrush,
                    topLeft = Offset(-outerSpread, -outerSpread),
                    size = Size(w + outerSpread * 2f, h + outerSpread * 2f),
                    cornerRadius = CornerRadius(h / 2f + outerSpread, h / 2f + outerSpread),
                    alpha = (if (aiLoading) 0.26f else 0.17f) * p,
                    style = Stroke(width = (7.dp.toPx() * p).coerceAtLeast(0.5f)),
                )
                val innerSpread = 1.5.dp.toPx() * p
                drawRoundRect(
                    brush = rimBrush,
                    topLeft = Offset(-innerSpread, -innerSpread),
                    size = Size(w + innerSpread * 2f, h + innerSpread * 2f),
                    cornerRadius = CornerRadius(h / 2f + innerSpread, h / 2f + innerSpread),
                    alpha = (if (aiLoading) 0.44f else 0.30f) * p,
                    style = Stroke(width = (3.dp.toPx() * p).coerceAtLeast(0.5f)),
                )
                drawRoundRect(
                    brush = washBrush,
                    cornerRadius = corner,
                    alpha = 0.08f * p,
                )
                drawRoundRect(
                    brush = rimBrush,
                    cornerRadius = corner,
                    alpha = (if (focused || aiLoading) 0.96f else 0.84f) * p,
                    style = Stroke(width = 1.6.dp.toPx()),
                )
            }
            val pulse = sin(p * PI).toFloat().coerceIn(0f, 1f)
            if (pulse > 0.02f) {
                val origin = Offset(w - 28.dp.toPx(), h / 2f)
                val radius = (12.dp.toPx() + w * 0.45f * p).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            AiGlowEffect.AccentViolet.copy(alpha = 0.34f * pulse),
                            AiGlowEffect.AccentCyan.copy(alpha = 0.16f * pulse),
                            Color.Transparent,
                        ),
                        center = origin,
                        radius = radius,
                    ),
                    radius = radius,
                    center = origin,
                )
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .then(aiGlowModifier),
    ) {
        if (LocalLiquidGlass.current) {
            GlassPill { contentRow(Color.Transparent) }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh, CircleShape),
            ) {
                contentRow(Color.Transparent)
            }
        }
    }
}

@Composable
private fun GlassPill(content: @Composable () -> Unit) {
    val shape = CircleShape
    val isDark = isInDarkTheme()
    val tint = MiuixTheme.colorScheme.surfaceContainer
    val blurActive = LocalBackdropBlurSupported.current && isRuntimeShaderSupported()
    val backdrop = if (blurActive) rememberLayerBackdrop() else null
    val tilt = rememberTiltState(active = blurActive)
    val highlight = if (blurActive) {
        rememberGravityRotatedHighlight(
            base = iosIndicatorSpecularAlpha70,
            extraDegrees = -45f,
            tiltState = tilt,
        )
    } else {
        null
    }
    Box {
        if (backdrop != null && highlight != null) {
            Box(
                Modifier
                    .matchParentSize()
                    .layerBackdrop(backdrop)
                    .background(tint, shape),
            )
            Box(
                Modifier
                    .matchParentSize()
                    .dropShadow(
                        shape = shape,
                        shadow = if (isDark) GlassPillDarkShadow else GlassPillLightShadow,
                    )
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { shape },
                        effects = {
                            downscaleFactor = 2
                            vibrancy()
                            blur(4.dp.toPx(), 4.dp.toPx())
                            lens(
                                refractionHeight = 12.dp.toPx(),
                                refractionAmount = 14.dp.toPx(),
                            )
                        },
                        highlight = { highlight.value },
                    ),
            )
        } else {
            Box(
                Modifier
                    .matchParentSize()
                    .dropShadow(
                        shape = shape,
                        shadow = if (isDark) GlassPillDarkShadow else GlassPillLightShadow,
                    )
                    .background(tint, shape),
            )
        }
        content()
    }
}

@Composable
fun BackButton(onClick: () -> Unit, backdrop: LayerBackdrop? = null) {
    if (backdrop != null) {
        LiquidGlassCircleButton(
            icon = MiuixIcons.Back,
            active = false,
            onClick = onClick,
            backdrop = backdrop,
            isBlurActive = LocalLiquidGlass.current,
            sizeDp = 44.dp,
            contentDescription = "返回",
        )
        return
    }
    Box(
        modifier = Modifier
            .size(44.dp)
            .glassPillSurface(shape = CircleShape, backdrop = null)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = MiuixIcons.Back,
            contentDescription = "返回",
            modifier = Modifier.size(22.dp),
            tint = MiuixTheme.colorScheme.onSurface,
        )
    }
}

internal const val CENTERED_DIALOG_MAX_WIDTH_DP = 480f
internal const val CENTERED_DIALOG_HORIZONTAL_MARGIN_DP = 16f
internal const val CENTERED_DIALOG_VERTICAL_MARGIN_DP = 12f
internal const val CENTERED_DIALOG_MIN_WIDTH_DP = 220f
internal const val CENTERED_DIALOG_MIN_HEIGHT_DP = 160f

internal fun resolveCenteredDialogWidthDp(availableWidthDp: Float): Float {
    val safeAvail = availableWidthDp.coerceAtLeast(CENTERED_DIALOG_MIN_WIDTH_DP)
    val usable = (safeAvail - CENTERED_DIALOG_HORIZONTAL_MARGIN_DP * 2f)
        .coerceAtLeast(CENTERED_DIALOG_MIN_WIDTH_DP)
    return minOf(CENTERED_DIALOG_MAX_WIDTH_DP, usable, safeAvail)
}

internal fun resolveCenteredDialogMaxHeightDp(availableHeightDp: Float): Float {
    val safeAvail = availableHeightDp.coerceAtLeast(CENTERED_DIALOG_MIN_HEIGHT_DP)
    val usable = (safeAvail - CENTERED_DIALOG_VERTICAL_MARGIN_DP * 2f)
        .coerceAtLeast(CENTERED_DIALOG_MIN_HEIGHT_DP)
    return minOf(usable, safeAvail)
}

@Composable
fun CenteredDialog(
    show: Boolean = true,
    title: String,
    summary: String? = null,
    onDismissRequest: () -> Unit,
    scrollableBody: Boolean = false,
    footer: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    if (!show) return
    val configuration = LocalConfiguration.current
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
        ) {
            val availableWidth = if (constraints.hasBoundedWidth) {
                maxWidth.value
            } else {
                configuration.screenWidthDp.toFloat()
            }
            val availableHeight = if (constraints.hasBoundedHeight) {
                maxHeight.value
            } else {
                configuration.screenHeightDp.toFloat()
            }
            val cardWidth = resolveCenteredDialogWidthDp(availableWidth).dp
            val cardMaxHeight = resolveCenteredDialogMaxHeightDp(availableHeight).dp

            GlassCard(
                modifier = Modifier
                    .width(cardWidth)
                    .heightIn(max = cardMaxHeight),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                ) {
                    Text(
                        text = title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!summary.isNullOrEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = summary,
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    if (footer != null) {
                        val bodyScrollState = if (scrollableBody) rememberScrollState() else null
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .then(
                                    if (bodyScrollState != null) {
                                        Modifier
                                            .verticalScrollbar(bodyScrollState, compact = true)
                                            .verticalScroll(bodyScrollState)
                                    } else {
                                        Modifier
                                    },
                                ),
                            content = content,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                            content = footer,
                        )
                    } else if (scrollableBody) {
                        val bodyScrollState = rememberScrollState()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScrollbar(bodyScrollState, compact = true)
                                .verticalScroll(bodyScrollState),
                            content = content,
                        )
                    } else {
                        content()
                    }
                }
            }
        }
    }
}
