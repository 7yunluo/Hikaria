// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.animation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Water-droplet emergence animation presets for floating composer overlays.
 *
 * Uses anisotropic liquid surface-tension springs (vertical meniscus swells slightly ahead
 * of horizontal spread with zero vertical translation slide) so translucent glass windows
 * condense and emerge organically above the input bar.
 */
@Immutable
enum class ComposerDropletStyle(
    val enterInitialScaleX: Float,
    val enterInitialScaleY: Float,
    val enterScaleXDamping: Float,
    val enterScaleXStiffness: Float,
    val enterScaleYDamping: Float,
    val enterScaleYStiffness: Float,
    val exitTargetScaleX: Float,
    val exitTargetScaleY: Float,
) {
    /** Compact floating capsules, banners, strips, and icon-grid popovers. */
    CAPSULE(
        enterInitialScaleX = 0.82f,
        enterInitialScaleY = 0.58f,
        enterScaleXDamping = 0.68f,
        enterScaleXStiffness = 390f,
        enterScaleYDamping = 0.60f,
        enterScaleYStiffness = 480f,
        exitTargetScaleX = 0.86f,
        exitTargetScaleY = 0.68f,
    ),

    /** Taller floating panels such as mention lists and emoji/sticker panels. */
    PANEL(
        enterInitialScaleX = 0.88f,
        enterInitialScaleY = 0.76f,
        enterScaleXDamping = 0.70f,
        enterScaleXStiffness = 390f,
        enterScaleYDamping = 0.62f,
        enterScaleYStiffness = 480f,
        exitTargetScaleX = 0.90f,
        exitTargetScaleY = 0.80f,
    ),
}

object ComposerDropletSpec {
    const val ENTER_ALPHA_DURATION_MS = 150
    const val EXIT_ALPHA_DURATION_MS = 115
    const val EXIT_SCALE_DURATION_MS = 130

    val EnterAlphaEasing: Easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    val ExitAlphaEasing: Easing = CubicBezierEasing(0.4f, 0f, 1f, 1f)
    val ExitScaleEasing: Easing = CubicBezierEasing(0.4f, 0f, 0.85f, 1f)

    /**
     * Maps a desired visual transform pivot [pivotX]/[pivotY] (relative to the unpadded visual
     * window) into the coordinates of the shadow-bleed-padded graphics layer.
     */
    fun computePaddedTransformOrigin(
        layerWidthPx: Float,
        layerHeightPx: Float,
        bleedPx: Float,
        pivotX: Float,
        pivotY: Float,
    ): TransformOrigin {
        val safeBleed = bleedPx.coerceAtLeast(0f)
        val clampedX = pivotX.coerceIn(0f, 1f)
        val clampedY = pivotY.coerceIn(0f, 1f)
        if (safeBleed <= 0f) {
            return TransformOrigin(clampedX, clampedY)
        }
        val mappedX = if (layerWidthPx > safeBleed * 2f) {
            (safeBleed + (layerWidthPx - safeBleed * 2f) * clampedX) / layerWidthPx
        } else {
            clampedX
        }
        val mappedY = if (layerHeightPx > safeBleed * 2f) {
            (safeBleed + (layerHeightPx - safeBleed * 2f) * clampedY) / layerHeightPx
        } else {
            clampedY
        }
        return TransformOrigin(
            pivotFractionX = mappedX.coerceIn(0f, 1f),
            pivotFractionY = mappedY.coerceIn(0f, 1f),
        )
    }

    /**
     * Expands incoming constraints by `2 * bleedPx` so an inner `.padding(shadowBleed)` delivers
     * the exact original constraints to the visual child while preserving room for drop shadows
     * inside the animated offscreen compositing layer.
     */
    fun expandConstraintsForShadowBleed(
        constraints: Constraints,
        bleedPx: Int,
    ): Constraints {
        val safeBleed = bleedPx.coerceAtLeast(0)
        if (safeBleed == 0) return constraints
        val extra = safeBleed * 2
        val maxW = if (constraints.hasBoundedWidth && constraints.maxWidth <= Constraints.Infinity - extra) {
            constraints.maxWidth + extra
        } else {
            Constraints.Infinity
        }
        val minW = if (constraints.minWidth > 0) {
            (constraints.minWidth + extra).coerceAtMost(maxW)
        } else {
            0
        }
        val maxH = if (constraints.hasBoundedHeight && constraints.maxHeight <= Constraints.Infinity - extra) {
            constraints.maxHeight + extra
        } else {
            Constraints.Infinity
        }
        val minH = if (constraints.minHeight > 0) {
            (constraints.minHeight + extra).coerceAtMost(maxH)
        } else {
            0
        }
        return Constraints(
            minWidth = minW,
            maxWidth = maxW,
            minHeight = minH,
            maxHeight = maxH,
        )
    }
}

private val ExitPointerBlockModifier = Modifier.pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            event.changes.forEach { it.consume() }
        }
    }
}

@Composable
private fun DropletBleedFrame(
    visible: Boolean,
    alphaProvider: () -> Float,
    scaleXProvider: () -> Float,
    scaleYProvider: () -> Float,
    pivotX: Float,
    pivotY: Float,
    shadowBleed: Dp,
    modifier: Modifier = Modifier,
    inLayout: Boolean = true,
    onMeasuredHeightPx: ((Int) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val bleedPx = with(density) { shadowBleed.roundToPx().coerceAtLeast(0) }
    val bleedPxFloat = bleedPx.toFloat()

    Layout(
        modifier = modifier,
        content = {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        alpha = alphaProvider().coerceIn(0f, 1f)
                        scaleX = scaleXProvider().coerceAtLeast(0.01f)
                        scaleY = scaleYProvider().coerceAtLeast(0.01f)
                        transformOrigin = ComposerDropletSpec.computePaddedTransformOrigin(
                            layerWidthPx = size.width,
                            layerHeightPx = size.height,
                            bleedPx = bleedPxFloat,
                            pivotX = pivotX,
                            pivotY = pivotY,
                        )
                    }
                    .then(if (bleedPx > 0) Modifier.padding(shadowBleed) else Modifier),
                propagateMinConstraints = true,
            ) {
                Box(
                    modifier = if (visible) Modifier else ExitPointerBlockModifier,
                    propagateMinConstraints = true,
                ) {
                    content()
                }
            }
        },
    ) { measurables, constraints ->
        if (!inLayout) {
            onMeasuredHeightPx?.invoke(0)
            layout(0, 0) {}
        } else {
            val measurable = measurables.firstOrNull()
            if (measurable == null) {
                onMeasuredHeightPx?.invoke(0)
                layout(0, 0) {}
            } else {
                val childConstraints = ComposerDropletSpec.expandConstraintsForShadowBleed(constraints, bleedPx)
                val placeable = measurable.measure(childConstraints)
                val trimmedW = (placeable.width - bleedPx * 2).coerceAtLeast(0)
                val trimmedH = (placeable.height - bleedPx * 2).coerceAtLeast(0)
                onMeasuredHeightPx?.invoke(trimmedH)
                if (trimmedW == 0 || trimmedH == 0) {
                    layout(0, 0) {}
                } else {
                    layout(trimmedW, trimmedH) {
                        placeable.placeRelative(-bleedPx, -bleedPx)
                    }
                }
            }
        }
    }
}

/**
 * Unmounted-when-hidden droplet emergence container for floating composer banners and popovers.
 *
 * When hidden, emits zero layout nodes so parent `Column(spacedBy(...))` containers add zero
 * phantom gaps. Changing [resetKey] (for example, switching chat rooms) resets state immediately
 * without playing a phantom exit transition from the previous room.
 */
@Composable
fun ComposerDropletVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    resetKey: Any? = Unit,
    style: ComposerDropletStyle = ComposerDropletStyle.CAPSULE,
    pivotX: Float = 0.5f,
    pivotY: Float = 1f,
    shadowBleed: Dp = 18.dp,
    dismissImmediately: Boolean = false,
    content: @Composable () -> Unit,
) {
    var isMounted by remember(resetKey) { mutableStateOf(visible) }
    val alphaAnim = remember(resetKey) { Animatable(if (visible) 1f else 0f) }
    val scaleXAnim = remember(resetKey) { Animatable(if (visible) 1f else style.enterInitialScaleX) }
    val scaleYAnim = remember(resetKey) { Animatable(if (visible) 1f else style.enterInitialScaleY) }

    val effectiveMounted = if (!visible && dismissImmediately) {
        false
    } else {
        isMounted || visible
    }

    SideEffect {
        if (visible && !isMounted) {
            isMounted = true
        } else if (!visible && dismissImmediately && isMounted) {
            isMounted = false
        }
    }

    LaunchedEffect(resetKey, visible, dismissImmediately) {
        if (visible) {
            isMounted = true
            coroutineScope {
                launch {
                    alphaAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = ComposerDropletSpec.ENTER_ALPHA_DURATION_MS,
                            easing = ComposerDropletSpec.EnterAlphaEasing,
                        ),
                    )
                }
                launch {
                    scaleXAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = style.enterScaleXDamping,
                            stiffness = style.enterScaleXStiffness,
                        ),
                    )
                }
                launch {
                    scaleYAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = style.enterScaleYDamping,
                            stiffness = style.enterScaleYStiffness,
                        ),
                    )
                }
            }
        } else if (dismissImmediately) {
            alphaAnim.snapTo(0f)
            scaleXAnim.snapTo(style.enterInitialScaleX)
            scaleYAnim.snapTo(style.enterInitialScaleY)
            isMounted = false
        } else if (isMounted || alphaAnim.value > 0f) {
            coroutineScope {
                launch {
                    alphaAnim.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(
                            durationMillis = ComposerDropletSpec.EXIT_ALPHA_DURATION_MS,
                            easing = ComposerDropletSpec.ExitAlphaEasing,
                        ),
                    )
                }
                launch {
                    scaleXAnim.animateTo(
                        targetValue = style.exitTargetScaleX,
                        animationSpec = tween(
                            durationMillis = ComposerDropletSpec.EXIT_SCALE_DURATION_MS,
                            easing = ComposerDropletSpec.ExitScaleEasing,
                        ),
                    )
                }
                launch {
                    scaleYAnim.animateTo(
                        targetValue = style.exitTargetScaleY,
                        animationSpec = tween(
                            durationMillis = ComposerDropletSpec.EXIT_SCALE_DURATION_MS,
                            easing = ComposerDropletSpec.ExitScaleEasing,
                        ),
                    )
                }
            }
            isMounted = false
            alphaAnim.snapTo(0f)
            scaleXAnim.snapTo(style.enterInitialScaleX)
            scaleYAnim.snapTo(style.enterInitialScaleY)
        }
    }

    if (effectiveMounted) {
        DropletBleedFrame(
            visible = visible,
            alphaProvider = { alphaAnim.value },
            scaleXProvider = { scaleXAnim.value },
            scaleYProvider = { scaleYAnim.value },
            pivotX = pivotX,
            pivotY = pivotY,
            shadowBleed = shadowBleed,
            modifier = modifier,
            content = content,
        )
    }
}

/**
 * Nullable-state overload of [ComposerDropletVisibility] that retains the last non-null value
 * while the droplet exit animation plays, then releases the cached snapshot once hidden.
 */
@Composable
fun <T : Any> ComposerDropletVisibility(
    targetState: T?,
    modifier: Modifier = Modifier,
    resetKey: Any? = Unit,
    style: ComposerDropletStyle = ComposerDropletStyle.CAPSULE,
    pivotX: Float = 0.5f,
    pivotY: Float = 1f,
    shadowBleed: Dp = 18.dp,
    dismissImmediately: Boolean = false,
    content: @Composable (T) -> Unit,
) {
    var cachedState by remember(resetKey) { mutableStateOf(targetState) }
    if (targetState != null) {
        cachedState = targetState
    }
    val visible = targetState != null

    var isMounted by remember(resetKey) { mutableStateOf(visible) }
    val alphaAnim = remember(resetKey) { Animatable(if (visible) 1f else 0f) }
    val scaleXAnim = remember(resetKey) { Animatable(if (visible) 1f else style.enterInitialScaleX) }
    val scaleYAnim = remember(resetKey) { Animatable(if (visible) 1f else style.enterInitialScaleY) }

    val effectiveMounted = if (!visible && dismissImmediately) {
        false
    } else {
        isMounted || visible
    }

    SideEffect {
        if (visible && !isMounted) {
            isMounted = true
        } else if (!visible && dismissImmediately) {
            if (isMounted) isMounted = false
            if (cachedState != null) cachedState = null
        }
    }

    LaunchedEffect(resetKey, visible, dismissImmediately) {
        if (visible) {
            isMounted = true
            coroutineScope {
                launch {
                    alphaAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = ComposerDropletSpec.ENTER_ALPHA_DURATION_MS,
                            easing = ComposerDropletSpec.EnterAlphaEasing,
                        ),
                    )
                }
                launch {
                    scaleXAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = style.enterScaleXDamping,
                            stiffness = style.enterScaleXStiffness,
                        ),
                    )
                }
                launch {
                    scaleYAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = style.enterScaleYDamping,
                            stiffness = style.enterScaleYStiffness,
                        ),
                    )
                }
            }
        } else if (dismissImmediately) {
            alphaAnim.snapTo(0f)
            scaleXAnim.snapTo(style.enterInitialScaleX)
            scaleYAnim.snapTo(style.enterInitialScaleY)
            isMounted = false
            cachedState = null
        } else if (isMounted || alphaAnim.value > 0f) {
            coroutineScope {
                launch {
                    alphaAnim.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(
                            durationMillis = ComposerDropletSpec.EXIT_ALPHA_DURATION_MS,
                            easing = ComposerDropletSpec.ExitAlphaEasing,
                        ),
                    )
                }
                launch {
                    scaleXAnim.animateTo(
                        targetValue = style.exitTargetScaleX,
                        animationSpec = tween(
                            durationMillis = ComposerDropletSpec.EXIT_SCALE_DURATION_MS,
                            easing = ComposerDropletSpec.ExitScaleEasing,
                        ),
                    )
                }
                launch {
                    scaleYAnim.animateTo(
                        targetValue = style.exitTargetScaleY,
                        animationSpec = tween(
                            durationMillis = ComposerDropletSpec.EXIT_SCALE_DURATION_MS,
                            easing = ComposerDropletSpec.ExitScaleEasing,
                        ),
                    )
                }
            }
            isMounted = false
            cachedState = null
            alphaAnim.snapTo(0f)
            scaleXAnim.snapTo(style.enterInitialScaleX)
            scaleYAnim.snapTo(style.enterInitialScaleY)
        }
    }

    val activeState = targetState ?: cachedState
    if (effectiveMounted && activeState != null) {
        DropletBleedFrame(
            visible = visible,
            alphaProvider = { alphaAnim.value },
            scaleXProvider = { scaleXAnim.value },
            scaleYProvider = { scaleYAnim.value },
            pivotX = pivotX,
            pivotY = pivotY,
            shadowBleed = shadowBleed,
            modifier = modifier,
        ) {
            content(activeState)
        }
    }
}

/**
 * Keep-alive warm droplet host for heavy floating panels (such as emoji/sticker panels)
 * that should remain composed once opened while removing themselves from layout when closed.
 */
@Composable
fun WarmComposerDropletHost(
    visible: Boolean,
    modifier: Modifier = Modifier,
    resetKey: Any? = Unit,
    premount: Boolean = false,
    dismissImmediately: Boolean = false,
    externalInLayout: Boolean? = null,
    style: ComposerDropletStyle = ComposerDropletStyle.PANEL,
    pivotX: Float = 0.12f,
    pivotY: Float = 1f,
    shadowBleed: Dp = 20.dp,
    onMeasuredHeightPx: ((Int) -> Unit)? = null,
    content: @Composable (isVisible: Boolean) -> Unit,
) {
    var hasMounted by remember(resetKey) {
        mutableStateOf(visible || premount || externalInLayout == true)
    }
    var localInLayout by remember(resetKey) { mutableStateOf(visible) }
    val alphaAnim = remember(resetKey) { Animatable(if (visible) 1f else 0f) }
    val scaleXAnim = remember(resetKey) { Animatable(if (visible) 1f else style.enterInitialScaleX) }
    val scaleYAnim = remember(resetKey) { Animatable(if (visible) 1f else style.enterInitialScaleY) }

    val effectiveMounted = hasMounted || visible || premount || externalInLayout == true
    val effectiveInLayout = when {
        externalInLayout != null -> externalInLayout || (visible && !dismissImmediately)
        !visible && dismissImmediately -> false
        else -> localInLayout || visible
    }

    SideEffect {
        if ((visible || premount || externalInLayout == true) && !hasMounted) {
            hasMounted = true
        }
        if (visible && !localInLayout) {
            localInLayout = true
        } else if (!visible && dismissImmediately && localInLayout) {
            localInLayout = false
        }
    }

    LaunchedEffect(resetKey, visible, dismissImmediately) {
        if (visible) {
            localInLayout = true
            coroutineScope {
                launch {
                    alphaAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = ComposerDropletSpec.ENTER_ALPHA_DURATION_MS,
                            easing = ComposerDropletSpec.EnterAlphaEasing,
                        ),
                    )
                }
                launch {
                    scaleXAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = style.enterScaleXDamping,
                            stiffness = style.enterScaleXStiffness,
                        ),
                    )
                }
                launch {
                    scaleYAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = style.enterScaleYDamping,
                            stiffness = style.enterScaleYStiffness,
                        ),
                    )
                }
            }
        } else if (dismissImmediately) {
            alphaAnim.snapTo(0f)
            scaleXAnim.snapTo(style.enterInitialScaleX)
            scaleYAnim.snapTo(style.enterInitialScaleY)
            localInLayout = false
        } else if (hasMounted && (localInLayout || externalInLayout == true || alphaAnim.value > 0f)) {
            coroutineScope {
                launch {
                    alphaAnim.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(
                            durationMillis = ComposerDropletSpec.EXIT_ALPHA_DURATION_MS,
                            easing = ComposerDropletSpec.ExitAlphaEasing,
                        ),
                    )
                }
                launch {
                    scaleXAnim.animateTo(
                        targetValue = style.exitTargetScaleX,
                        animationSpec = tween(
                            durationMillis = ComposerDropletSpec.EXIT_SCALE_DURATION_MS,
                            easing = ComposerDropletSpec.ExitScaleEasing,
                        ),
                    )
                }
                launch {
                    scaleYAnim.animateTo(
                        targetValue = style.exitTargetScaleY,
                        animationSpec = tween(
                            durationMillis = ComposerDropletSpec.EXIT_SCALE_DURATION_MS,
                            easing = ComposerDropletSpec.ExitScaleEasing,
                        ),
                    )
                }
            }
            localInLayout = false
            alphaAnim.snapTo(0f)
            scaleXAnim.snapTo(style.enterInitialScaleX)
            scaleYAnim.snapTo(style.enterInitialScaleY)
        }
    }

    if (effectiveMounted) {
        DropletBleedFrame(
            visible = visible,
            alphaProvider = { alphaAnim.value },
            scaleXProvider = { scaleXAnim.value },
            scaleYProvider = { scaleYAnim.value },
            pivotX = pivotX,
            pivotY = pivotY,
            shadowBleed = shadowBleed,
            modifier = modifier,
            inLayout = effectiveInLayout,
            onMeasuredHeightPx = onMeasuredHeightPx,
        ) {
            content(visible)
        }
    }
}
