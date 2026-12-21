// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.animation

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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

private class DropletNullableStateCache<T>(var value: T?)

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
    direction: DropletExpandDirection = DropletExpandDirection.UP,
    pivotX: Float = 0.5f,
    pivotY: Float = 1f,
    shadowBleed: Dp = 18.dp,
    dismissImmediately: Boolean = false,
    anchorBoundsInRoot: Rect? = null,
    anchorBarController: DropletAnchorBarController? = null,
    includeButtonCap: Boolean = false,
    enableBridge: Boolean = true,
    useExternalAnchorX: Boolean = true,
    panelCornerRadius: Dp? = null,
    bridgeColor: Color = Color.Transparent,
    externalState: DropletAdhesionState? = null,
    onMeasuredHeightPx: ((Int) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val state = externalState ?: rememberDropletAdhesionState(
        targetOpen = visible,
        resetKey = resetKey,
        config = if (anchorBarController != null || !includeButtonCap) {
            DropletAdhesionConfig.InputBarOverlay
        } else {
            DropletAdhesionConfig.Default
        },
        dismissImmediately = dismissImmediately,
    )
    if (!visible && dismissImmediately) {
        LaunchedEffect(Unit) {
            onMeasuredHeightPx?.invoke(0)
        }
        return
    }
    val cornerRadius = panelCornerRadius ?: if (style == ComposerDropletStyle.PANEL) 22.dp else 20.dp
    DropletAdhesionPanelHost(
        state = state,
        modifier = modifier,
        direction = direction,
        anchorPivotX = pivotX,
        panelCornerRadius = cornerRadius,
        anchorBelowGap = 8.dp,
        shadowBleed = shadowBleed,
        anchorBoundsInRoot = anchorBoundsInRoot,
        anchorBarController = anchorBarController,
        includeButtonCap = includeButtonCap,
        enableBridge = enableBridge,
        useExternalAnchorX = useExternalAnchorX,
        dismissImmediately = dismissImmediately,
        bridgeColor = bridgeColor,
        onMeasuredHeightPx = onMeasuredHeightPx,
        content = content,
    )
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
    direction: DropletExpandDirection = DropletExpandDirection.UP,
    pivotX: Float = 0.5f,
    pivotY: Float = 1f,
    shadowBleed: Dp = 18.dp,
    dismissImmediately: Boolean = false,
    anchorBoundsInRoot: Rect? = null,
    anchorBarController: DropletAnchorBarController? = null,
    includeButtonCap: Boolean = false,
    enableBridge: Boolean = true,
    useExternalAnchorX: Boolean = true,
    panelCornerRadius: Dp? = null,
    bridgeColor: Color = Color.Transparent,
    externalState: DropletAdhesionState? = null,
    onMeasuredHeightPx: ((Int) -> Unit)? = null,
    content: @Composable (T) -> Unit,
) {
    // Plain non-Compose cache holder: never mutates Compose MutableState during composition.
    val cache = remember(resetKey) { DropletNullableStateCache(targetState) }
    if (targetState != null) {
        cache.value = targetState
    }
    val visible = targetState != null
    val state = externalState ?: rememberDropletAdhesionState(
        targetOpen = visible,
        resetKey = resetKey,
        config = if (anchorBarController != null || !includeButtonCap) {
            DropletAdhesionConfig.InputBarOverlay
        } else {
            DropletAdhesionConfig.Default
        },
        dismissImmediately = dismissImmediately,
    )
    val stateVisible = state.isVisible
    val dismissNow = !visible && dismissImmediately
    val activeState = targetState ?: cache.value
    val mounted = !dismissNow && stateVisible && activeState != null

    SideEffect {
        if (!visible && (dismissNow || !stateVisible) && cache.value != null) {
            cache.value = null
        }
    }

    LaunchedEffect(mounted) {
        if (!mounted) {
            onMeasuredHeightPx?.invoke(0)
        }
    }

    val cornerRadius = panelCornerRadius ?: if (style == ComposerDropletStyle.PANEL) 22.dp else 20.dp
    if (mounted) {
        DropletAdhesionFrame(
            state = state,
            interactive = visible,
            direction = direction,
            anchorPivotX = pivotX,
            panelCornerRadius = cornerRadius,
            anchorBelowGap = 8.dp,
            shadowBleed = shadowBleed,
            anchorBoundsInRoot = anchorBoundsInRoot,
            anchorBarController = anchorBarController,
            includeButtonCap = includeButtonCap,
            enableBridge = enableBridge,
            useExternalAnchorX = useExternalAnchorX,
            modifier = modifier,
            inLayout = true,
            onMeasuredHeightPx = onMeasuredHeightPx,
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
    direction: DropletExpandDirection = DropletExpandDirection.UP,
    pivotX: Float = 0.12f,
    pivotY: Float = 1f,
    shadowBleed: Dp = 20.dp,
    anchorBoundsInRoot: Rect? = null,
    anchorBarController: DropletAnchorBarController? = null,
    includeButtonCap: Boolean = false,
    enableBridge: Boolean = true,
    useExternalAnchorX: Boolean = true,
    panelCornerRadius: Dp? = null,
    bridgeColor: Color = Color.Transparent,
    onMeasuredHeightPx: ((Int) -> Unit)? = null,
    content: @Composable (isVisible: Boolean) -> Unit,
) {
    val state = rememberDropletAdhesionState(
        targetOpen = visible,
        resetKey = resetKey,
        config = if (anchorBarController != null || !includeButtonCap) {
            DropletAdhesionConfig.InputBarOverlay
        } else {
            DropletAdhesionConfig.Default
        },
        dismissImmediately = dismissImmediately,
    )
    val cornerRadius = panelCornerRadius ?: if (style == ComposerDropletStyle.PANEL) 22.dp else 20.dp
    WarmDropletAdhesionPanelHost(
        state = state,
        modifier = modifier,
        resetKey = resetKey,
        premount = premount,
        dismissImmediately = dismissImmediately && !visible,
        externalInLayout = externalInLayout,
        direction = direction,
        anchorPivotX = pivotX,
        panelCornerRadius = cornerRadius,
        anchorBelowGap = 8.dp,
        shadowBleed = shadowBleed,
        anchorBoundsInRoot = anchorBoundsInRoot,
        anchorBarController = anchorBarController,
        includeButtonCap = includeButtonCap,
        enableBridge = enableBridge,
        useExternalAnchorX = useExternalAnchorX,
        bridgeColor = bridgeColor,
        onMeasuredHeightPx = onMeasuredHeightPx,
        content = content,
    )
}
