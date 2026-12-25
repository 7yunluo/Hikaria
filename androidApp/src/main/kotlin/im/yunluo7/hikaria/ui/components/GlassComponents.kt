// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import im.yunluo7.hikaria.ui.theme.LocalBackdropBlurSupported
import im.yunluo7.hikaria.ui.theme.LocalLiquidGlass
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
    val isEmpty = query.isEmpty()
    val body1 = MiuixTheme.textStyles.body1
    val onBgVariant = MiuixTheme.colorScheme.onBackgroundVariant
    val textStyle = remember(isEmpty, body1, onBgVariant) {
        if (isEmpty) {
            body1.copy(color = onBgVariant.copy(alpha = 0.55f))
        } else {
            body1
        }
    }
    val baseColors = MiuixTheme.colorScheme
    val fieldColors = remember(isEmpty, baseColors) {
        if (isEmpty) {
            val gray = baseColors.onBackgroundVariant.copy(alpha = 0.55f)
            baseColors.copy(
                onSurfaceContainerHigh = gray,
                onSurfaceContainerHighest = gray,
            )
        } else {
            baseColors
        }
    }
    val field: @Composable (Color) -> Unit = { color ->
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
                color = color,
                interactionSource = interactionSource,
            )
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            },
    ) {
        if (LocalLiquidGlass.current) {
            GlassPill { field(Color.Transparent) }
        } else {
            field(MiuixTheme.colorScheme.surfaceContainerHigh)
        }
    }
}

@Composable
private fun GlassPill(content: @Composable () -> Unit) {
    val shape = CircleShape
    val isDark = isInDarkTheme()
    val tint = MiuixTheme.colorScheme.surfaceContainer
    val backdrop = rememberLayerBackdrop()
    val tilt = rememberTiltState(active = LocalBackdropBlurSupported.current)
    val highlight = rememberGravityRotatedHighlight(
        base = iosIndicatorSpecularAlpha70,
        extraDegrees = -45f,
        tiltState = tilt,
    )
    Box {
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
