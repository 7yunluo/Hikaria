// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.animation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Global toggle switching floating panels, composer overlays, and context menus between
 * water-droplet adhesion morphing (`true`, default) and traditional scale+fade animation (`false`).
 */
val LocalDropletAnimationEnabled = compositionLocalOf { true }

/**
 * Compose-observable holder around [DropletAdhesionEngine] with live root-space button anchor
 * tracking so floating panels ALWAYS spawn directly out of their actual trigger button center
 * and expand strictly away from the anchor edge with zero wriggling.
 */
@Stable
class DropletAdhesionState(
    val config: DropletAdhesionConfig = DropletAdhesionConfig.Default,
    val buttonRadiusDp: Float = 19f,
    val isPlusButton: Boolean = false,
    initialOpen: Boolean = false,
    initialDropletEnabled: Boolean = true,
) {
    var dropletEnabled: Boolean by mutableStateOf(initialDropletEnabled)
        internal set

    internal val engine: DropletAdhesionEngine = DropletAdhesionEngine(
        config = if (initialDropletEnabled) config else DropletAdhesionConfig.Classic,
        buttonRadiusDp = buttonRadiusDp,
        isPlusButton = isPlusButton,
        initialOpen = initialOpen,
    )

    var frame: DropletFrameSnapshot by mutableStateOf(
        DropletFrameSnapshot.settled(initialOpen, isPlusButton),
    )
        private set

    /**
     * Granular Compose-observable lifecycle flags updated ONLY when their boolean value flips.
     * Hosts and context menus should read these instead of [frame] in composition to avoid
     * 60–120 Hz recomposition storms.
     */
    var isOpen: Boolean by mutableStateOf(initialOpen)
        private set

    var isSettled: Boolean by mutableStateOf(true)
        private set

    var isPanelSettled: Boolean by mutableStateOf(true)
        private set

    var isVisible: Boolean by mutableStateOf(initialOpen)
        private set

    internal val wakeupChannel: Channel<Unit> = Channel(Channel.CONFLATED)

    /**
     * Untransformed resting bounds of the trigger button in root window coordinates.
     * Updated by [Modifier.dropletAnchorButton] before its recoil graphicsLayer so button
     * bounce never feeds back into anchor position.
     */
    internal var anchorBoundsInRoot: Rect? by mutableStateOf(null)
        private set

    val progress: Float get() = frame.p
    val iconRotationDeg: Float get() = frame.iconAnim

    private fun publishSnapshot() {
        val snap = engine.snapshot()
        frame = snap
        if (isOpen != snap.isOpen) isOpen = snap.isOpen
        if (isSettled != snap.isSettled) isSettled = snap.isSettled
        if (isPanelSettled != snap.isPanelSettled) isPanelSettled = snap.isPanelSettled
        if (isVisible != snap.isVisible) isVisible = snap.isVisible
    }

    internal fun updateAnchorBoundsInRoot(bounds: Rect) {
        if (bounds.width <= 0f || bounds.height <= 0f) return
        val prev = anchorBoundsInRoot
        if (prev == null ||
            kotlin.math.abs(prev.left - bounds.left) > 0.5f ||
            kotlin.math.abs(prev.top - bounds.top) > 0.5f ||
            kotlin.math.abs(prev.width - bounds.width) > 0.5f ||
            kotlin.math.abs(prev.height - bounds.height) > 0.5f
        ) {
            anchorBoundsInRoot = bounds
        }
    }

    internal fun updateAnimationMode(enabled: Boolean) {
        val targetConfig = if (enabled) config else DropletAdhesionConfig.Classic
        if (dropletEnabled != enabled || engine.config != targetConfig) {
            dropletEnabled = enabled
            engine.updateConfig(targetConfig)
            if (!enabled && engine.pressed) {
                engine.setPressed(false)
            }
            publishSnapshot()
            if (!engine.isSettled()) {
                wakeupChannel.trySend(Unit)
            }
        }
    }

    fun setPressed(pressed: Boolean) {
        val effective = pressed && dropletEnabled
        if (engine.pressed != effective) {
            engine.setPressed(effective)
            publishSnapshot()
            wakeupChannel.trySend(Unit)
        }
    }

    internal fun setTarget(open: Boolean) {
        engine.setTarget(open)
        publishSnapshot()
        wakeupChannel.trySend(Unit)
    }

    fun snapTo(open: Boolean) {
        engine.snapTo(open)
        publishSnapshot()
    }

    internal fun step(rawDtSeconds: Float): Boolean {
        val active = engine.step(rawDtSeconds)
        publishSnapshot()
        return active
    }
}

/**
 * Ambient droplet morph context provided by [DropletAdhesionPanelHost] /
 * [WarmDropletAdhesionPanelHost] so the host panel's own real glass surface
 * (`GlassPanel` on Desktop, `ComposerGlassSurface` on Android) morphs directly as the
 * water droplet and liquid bridge — with ZERO opaque color mask and ZERO tree-swap flicker.
 */
@Stable
class DropletMorphContext(
    val state: DropletAdhesionState,
    direction: DropletExpandDirection = DropletExpandDirection.UP,
    anchorPivotX: Float,
    anchorBelowGapPx: Float,
    restingCornerRadiusPx: Float,
    includeButtonCap: Boolean = true,
    enableBridge: Boolean = true,
    useExternalAnchorX: Boolean = true,
    private val externalAnchorBoundsProvider: () -> Rect? = { null },
    private val panelOriginProvider: () -> Offset?,
) {
    var direction: DropletExpandDirection by mutableStateOf(direction)
    var anchorPivotX: Float by mutableStateOf(anchorPivotX)
    var anchorBelowGapPx: Float by mutableStateOf(anchorBelowGapPx)
    var restingCornerRadiusPx: Float by mutableStateOf(restingCornerRadiusPx)
    var includeButtonCap: Boolean by mutableStateOf(includeButtonCap)
    var enableBridge: Boolean by mutableStateOf(enableBridge)
    var useExternalAnchorX: Boolean by mutableStateOf(useExternalAnchorX)

    private var glassClaimCount: Int = 0

    internal val claimedByGlassSurface: Boolean
        get() = glassClaimCount > 0

    internal fun acquireGlassClaim() {
        glassClaimCount += 1
    }

    internal fun releaseGlassClaim() {
        glassClaimCount = (glassClaimCount - 1).coerceAtLeast(0)
    }

    internal fun currentAnchorRect(): Rect? = state.anchorBoundsInRoot ?: externalAnchorBoundsProvider()

    internal fun currentPanelOrigin(): Offset? = panelOriginProvider()

    fun computeGeometry(
        targetW: Float,
        targetH: Float,
        density: Float,
        targetCornerR: Float = restingCornerRadiusPx,
    ): DropletPanelGeometry {
        val anchorRect = currentAnchorRect()
        val panelOrigin = currentPanelOrigin()
        val measuredBx = if (useExternalAnchorX && anchorRect != null && panelOrigin != null) {
            anchorRect.center.x - panelOrigin.x
        } else {
            null
        }
        val measuredBy = if (anchorRect != null && panelOrigin != null) {
            anchorRect.center.y - panelOrigin.y
        } else {
            null
        }
        val measuredR = if (anchorRect != null) {
            min(anchorRect.width, anchorRect.height) * 0.5f
        } else {
            null
        }
        return DropletAdhesionEngine.computeGeometryFromSnapshot(
            snapshot = state.frame,
            config = state.engine.config,
            buttonRadiusDp = state.buttonRadiusDp,
            targetW = targetW,
            targetH = targetH,
            targetCornerR = targetCornerR,
            density = density,
            anchorPivotX = anchorPivotX,
            anchorBelowGapPx = anchorBelowGapPx,
            measuredButtonCenterXPx = measuredBx,
            measuredButtonCenterYPx = measuredBy,
            measuredButtonRadiusPx = measuredR,
            direction = direction,
        )
    }
}

val LocalDropletMorphContext = compositionLocalOf<DropletMorphContext?> { null }

/**
 * Shared coordinator for a horizontal composer input pill that acts as the physical droplet
 * anchor for one or more floating overlay bars (reply preview, edit-and-resend, pending
 * attachments, upload progress, mention autocomplete).
 */
@Stable
class DropletAnchorBarController {
    internal var anchorBoundsInRoot: Rect? by mutableStateOf(null)
        private set

    internal val attachedStates = mutableStateListOf<DropletAdhesionState>()

    internal fun updateBoundsInRoot(bounds: Rect) {
        if (bounds.width <= 0f || bounds.height <= 0f) return
        val prev = anchorBoundsInRoot
        if (prev == null ||
            kotlin.math.abs(prev.left - bounds.left) > 0.5f ||
            kotlin.math.abs(prev.top - bounds.top) > 0.5f ||
            kotlin.math.abs(prev.width - bounds.width) > 0.5f ||
            kotlin.math.abs(prev.height - bounds.height) > 0.5f
        ) {
            anchorBoundsInRoot = bounds
        }
    }

    internal fun register(state: DropletAdhesionState) {
        if (state !in attachedStates) {
            attachedStates.add(state)
        }
    }

    internal fun unregister(state: DropletAdhesionState) {
        attachedStates.remove(state)
    }

    /**
     * Zero-allocation recoil aggregation across all floating bars anchored to this composer pill.
     * Tuned for a subtle, single-beat tactile micro-bounce (~1.6dp lift/cushion, ~2.5% vertical
     * breath, <0.8% horizontal) with zero shaking or text distortion.
     */
    internal inline fun withCombinedRecoil(block: (scaleX: Float, scaleY: Float, offsetYDp: Float) -> Unit) {
        var deltaSX = 0f
        var deltaSY = 0f
        var offsetYDp = 0f
        for (i in 0 until attachedStates.size) {
            val st = attachedStates[i]
            if (st.isSettled) continue
            val f = st.frame
            deltaSX += (f.btnScaleX - 1f)
            deltaSY += (f.btnScaleY - 1f)
            offsetYDp += f.btnOffsetYDp
        }
        val scaleX = (1f + deltaSX * 0.06f).coerceIn(0.994f, 1.008f)
        val scaleY = (1f + deltaSY * 0.24f).coerceIn(0.968f, 1.032f)
        val clampedOffsetY = (offsetYDp * 0.36f).coerceIn(-1.8f, 2.0f)
        block(scaleX, scaleY, clampedOffsetY)
    }

    fun computeCombinedRecoil(): Triple<Float, Float, Float> {
        var outX = 1f
        var outY = 1f
        var outOy = 0f
        withCombinedRecoil { sx, sy, oy ->
            outX = sx
            outY = sy
            outOy = oy
        }
        return Triple(outX, outY, outOy)
    }
}

@Composable
fun rememberDropletAnchorBarController(resetKey: Any? = Unit): DropletAnchorBarController =
    remember(resetKey) { DropletAnchorBarController() }

/**
 * Attaches live root-coordinate measurement + restrained droplet surface-tension micro-bounce
 * directly to the composer input pill.
 */
fun Modifier.dropletAnchorBar(
    controller: DropletAnchorBarController,
    enabled: Boolean = true,
): Modifier {
    if (!enabled) return this
    return this
        .onGloballyPositioned { coords ->
            if (coords.isAttached) {
                controller.updateBoundsInRoot(coords.boundsInRoot())
            }
        }
        .graphicsLayer {
            controller.withCombinedRecoil { sx, sy, oyDp ->
                scaleX = sx
                scaleY = sy
                translationY = oyDp.dp.toPx()
                transformOrigin = TransformOrigin(0.5f, 0.5f)
            }
        }
}

/**
 * Remembers and drives a zero-idle [DropletAdhesionState] for a button-triggered floating panel.
 */
@Composable
fun rememberDropletAdhesionState(
    targetOpen: Boolean,
    resetKey: Any? = Unit,
    config: DropletAdhesionConfig = DropletAdhesionConfig.Default,
    buttonRadiusDp: Float = 19f,
    isPlusButton: Boolean = false,
    dismissImmediately: Boolean = false,
    initialOpen: Boolean = targetOpen,
): DropletAdhesionState {
    val dropletEnabled = LocalDropletAnimationEnabled.current
    val state = remember(resetKey, config, buttonRadiusDp, isPlusButton) {
        DropletAdhesionState(
            config = config,
            buttonRadiusDp = buttonRadiusDp,
            isPlusButton = isPlusButton,
            initialOpen = initialOpen,
            initialDropletEnabled = dropletEnabled,
        )
    }

    // Apply animation mode & target changes synchronously so rapid clicks or live Settings
    // toggles redirect immediately with zero coroutine restart or dropped vsync frames!
    SideEffect {
        state.updateAnimationMode(dropletEnabled)
        if (!targetOpen && dismissImmediately) {
            if (state.engine.isOpen || !state.engine.isSettled()) {
                state.snapTo(false)
            }
        } else if (state.engine.isOpen != targetOpen) {
            state.setTarget(targetOpen)
        }
    }

    // ONE permanent zero-idle physics loop per state: never cancels on rapid clicks or press/release.
    LaunchedEffect(state) {
        while (true) {
            if (state.engine.isSettled()) {
                state.wakeupChannel.receive()
                continue
            }
            var lastFrameNanos = withFrameNanos { it }
            // Immediate seed step on wakeup so Frame 1 already moves instead of wasting a full 16ms!
            if (!state.engine.isSettled()) {
                val stillRunning = state.step(1f / 120f)
                if (!stillRunning) continue
            }
            while (!state.engine.isSettled()) {
                val nowNanos = withFrameNanos { it }
                val dtSec = ((nowNanos - lastFrameNanos).coerceAtLeast(0L)) / 1_000_000_000f
                lastFrameNanos = nowNanos
                if (dtSec > 0f) {
                    val keepRunning = state.step(dtSec)
                    if (!keepRunning) break
                }
            }
        }
    }

    return state
}

/**
 * Attaches live trigger-button root-coordinate anchor measurement + water-droplet surface-tension
 * pull, snap-off rebound, docking volume-absorption squish, and pointer-down micro-squish.
 *
 * Pass [direction] = [DropletExpandDirection.DOWN] for top header buttons (such as Search) so
 * vertical recoil mirrors downward launch pull and upward absorption cushion.
 */
fun Modifier.dropletAnchorButton(
    state: DropletAdhesionState,
    enabled: Boolean = true,
    direction: DropletExpandDirection = DropletExpandDirection.UP,
): Modifier {
    if (!enabled) return this
    val ySign = if (direction == DropletExpandDirection.DOWN) -1f else 1f
    return this
        .onGloballyPositioned { coords ->
            if (coords.isAttached) {
                state.updateAnchorBoundsInRoot(coords.boundsInRoot())
            }
        }
        .pointerInput(state) {
            try {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Exit) {
                            state.setPressed(false)
                            continue
                        }
                        val anyPressed = event.changes.any { change ->
                            if (!change.pressed) return@any false
                            if (change.type == PointerType.Mouse && !event.buttons.isPrimaryPressed) {
                                return@any false
                            }
                            val pos = change.position
                            pos.x >= 0f && pos.y >= 0f && pos.x <= size.width && pos.y <= size.height
                        }
                        state.setPressed(anyPressed)
                    }
                }
            } finally {
                state.setPressed(false)
            }
        }
        .graphicsLayer {
            if (!state.dropletEnabled || (state.isSettled && !state.engine.pressed)) {
                scaleX = 1f
                scaleY = 1f
                translationY = 0f
                return@graphicsLayer
            }
            val snap = state.frame
            scaleX = snap.btnScaleX
            scaleY = snap.btnScaleY
            translationY = (snap.btnOffsetYDp * ySign).dp.toPx()
        }
}

private fun Modifier.dropletExitPointerBlocker(
    morph: DropletMorphContext,
    density: Float,
): Modifier = this.pointerInput(morph, density) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val snap = morph.state.frame
            if (!snap.isVisible || snap.p <= DropletAdhesionEngine.VISIBLE_THRESHOLD) {
                continue
            }
            if (!morph.state.dropletEnabled) {
                for (i in 0 until event.changes.size) {
                    event.changes[i].consume()
                }
                continue
            }
            val w = size.width.toFloat()
            val h = size.height.toFloat()
            if (w <= 0f || h <= 0f) continue
            val geom = morph.computeGeometry(
                targetW = w,
                targetH = h,
                density = density,
            )
            if (!geom.visible) continue
            val minX = geom.leftPx
            val maxX = geom.leftPx + geom.widthPx
            val minY = geom.topPx
            val maxY = geom.topPx + geom.heightPx
            for (i in 0 until event.changes.size) {
                val change = event.changes[i]
                val pos = change.position
                if (pos.x in minX..maxX && pos.y in minY..maxY) {
                    change.consume()
                }
            }
        }
    }
}

private class GlassSurfaceClaimObserver(
    private val morph: DropletMorphContext,
) : RememberObserver {
    private var active: Boolean = true

    init {
        morph.acquireGlassClaim()
    }

    override fun onRemembered() {
        if (!active) {
            active = true
            morph.acquireGlassClaim()
        }
    }

    override fun onForgotten() {
        release()
    }

    override fun onAbandoned() {
        release()
    }

    private fun release() {
        if (active) {
            active = false
            morph.releaseGlassClaim()
        }
    }
}

/**
 * Non-Compose mutable frame ref updated synchronously in `Layout` measure pass and read during
 * the same frame's draw/graphicsLayer pass — eliminates double-frame recomposition flicker while
 * checking all geometry inputs so direction/pivot/anchor updates never return stale geometry.
 */
private class DropletLiveFrameRef(
    var geometry: DropletPanelGeometry? = null,
    var measuredFrame: DropletFrameSnapshot? = null,
    var fullW: Float = 0f,
    var fullH: Float = 0f,
    var cornerRadiusPx: Float = 0f,
    var bridgePlaceX: Int = 0,
    var bridgePlaceY: Int = 0,
) {
    private var cachedDirection: DropletExpandDirection = DropletExpandDirection.UP
    private var cachedAnchorPivotX: Float = Float.NaN
    private var cachedAnchorBelowGapPx: Float = Float.NaN
    private var cachedRestingCornerRPx: Float = Float.NaN
    private var cachedDensity: Float = Float.NaN
    private var cachedUseExternalAnchorX: Boolean = true
    private var cachedAnchorRect: Rect? = null
    private var cachedPanelOrigin: Offset? = null
    private var cachedFullW: Float = Float.NaN
    private var cachedFullH: Float = Float.NaN

    fun resolveRestingCornerRPx(
        restingShape: Shape,
        restingCornerRadius: Dp?,
        morph: DropletMorphContext,
        density: Density,
    ): Float {
        if (restingCornerRadius != null) {
            return with(density) { restingCornerRadius.toPx() }
        }
        if (restingShape is CornerBasedShape && fullW > 0f && fullH > 0f) {
            val s = Size(fullW, fullH)
            val avg = (
                restingShape.topStart.toPx(s, density) +
                    restingShape.topEnd.toPx(s, density) +
                    restingShape.bottomStart.toPx(s, density) +
                    restingShape.bottomEnd.toPx(s, density)
                ) * 0.25f
            if (avg.isFinite() && avg > 0f) {
                return avg
            }
        }
        return morph.restingCornerRadiusPx
    }

    fun resolveGeometry(
        morph: DropletMorphContext,
        snap: DropletFrameSnapshot,
        density: Float,
        restingCornerRPx: Float,
    ): DropletPanelGeometry? {
        if (fullW <= 0f || fullH <= 0f) return null
        val dir = morph.direction
        val pivotX = morph.anchorPivotX
        val belowGap = morph.anchorBelowGapPx
        val useExtX = morph.useExternalAnchorX
        val anchorRect = morph.currentAnchorRect()
        val panelOrigin = morph.currentPanelOrigin()
        val cached = geometry
        if (cached != null &&
            measuredFrame === snap &&
            cachedFullW == fullW &&
            cachedFullH == fullH &&
            cachedDirection == dir &&
            cachedAnchorPivotX == pivotX &&
            cachedAnchorBelowGapPx == belowGap &&
            cachedRestingCornerRPx == restingCornerRPx &&
            cachedDensity == density &&
            cachedUseExternalAnchorX == useExtX &&
            cachedAnchorRect == anchorRect &&
            cachedPanelOrigin == panelOrigin
        ) {
            return cached
        }
        val fresh = morph.computeGeometry(
            targetW = fullW,
            targetH = fullH,
            density = density,
            targetCornerR = restingCornerRPx,
        )
        geometry = fresh
        measuredFrame = snap
        cornerRadiusPx = fresh.cornerRadiusPx
        cachedFullW = fullW
        cachedFullH = fullH
        cachedDirection = dir
        cachedAnchorPivotX = pivotX
        cachedAnchorBelowGapPx = belowGap
        cachedRestingCornerRPx = restingCornerRPx
        cachedDensity = density
        cachedUseExternalAnchorX = useExtX
        cachedAnchorRect = anchorRect
        cachedPanelOrigin = panelOrigin
        return fresh
    }
}

private data class MorphClipRectShape(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val radius: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline = Outline.Rounded(
        RoundRect(
            left = left,
            top = top,
            right = right,
            bottom = bottom,
            cornerRadius = CornerRadius(radius, radius),
        ),
    )
}

private val EmptyClipShape: Shape = MorphClipRectShape(0f, 0f, 0f, 0f, 0f)

@Composable
private fun DropletBackdropSurfaceSlot(
    morph: DropletMorphContext,
    liveRef: DropletLiveFrameRef,
    restingShape: Shape,
    restingCornerRadius: Dp?,
    backdropSurface: @Composable (shape: Shape, surfaceModifier: Modifier) -> Unit,
) {
    val density = LocalDensity.current
    val dropletEnabled = morph.state.dropletEnabled
    val settledOpen = morph.state.isOpen && morph.state.isPanelSettled
    // When classic mode is active OR settled open, switch directly to caller's exact restingShape
    // (zero stale corners, full parity for asymmetric / circular shapes, zero per-frame resize).
    // While droplet-morphing, quantize cornerRadiusPx to 2px steps as a real RoundedCornerShape
    // so both GPU liquid lens (`CornerBasedShape`) and Kyant/Miuix `ShapeProvider` outline cache
    // stay in sync while cutting per-frame RenderEffect rebuilds by 4x without touching content slots.
    val activeShape: Shape = if (!dropletEnabled || settledOpen) {
        restingShape
    } else {
        val quantizedCornerPx by remember(morph, liveRef, restingShape, restingCornerRadius, density) {
            derivedStateOf {
                val snap = morph.state.frame
                val targetCornerRPx = liveRef.resolveRestingCornerRPx(restingShape, restingCornerRadius, morph, density)
                val geom = liveRef.resolveGeometry(morph, snap, density.density, targetCornerRPx)
                val r = geom?.cornerRadiusPx ?: liveRef.cornerRadiusPx
                ((r * 0.5f).roundToInt().coerceAtLeast(0) * 2).toFloat()
            }
        }
        remember(quantizedCornerPx) { RoundedCornerShape(CornerSize(quantizedCornerPx)) }
    }

    Box(
        modifier = Modifier.graphicsLayer {
            if (!morph.state.dropletEnabled || (morph.state.isOpen && morph.state.isPanelSettled)) {
                alpha = 1f
                return@graphicsLayer
            }
            val snap = morph.state.frame
            val targetCornerRPx = liveRef.resolveRestingCornerRPx(restingShape, restingCornerRadius, morph, density)
            val geom = liveRef.resolveGeometry(morph, snap, density.density, targetCornerRPx)
            if (geom == null || !geom.visible) {
                alpha = 0f
                return@graphicsLayer
            }
            if (geom.settledOpen) {
                alpha = 1f
                return@graphicsLayer
            }
            alpha = if (morph.includeButtonCap) {
                DropletAdhesionEngine.smoothstep(0.01f, 0.14f, snap.p)
            } else {
                DropletAdhesionEngine.smoothstep(0.06f, 0.28f, snap.p)
            }
        },
    ) {
        backdropSurface(activeShape, Modifier.matchParentSize())
    }
}

@Composable
private fun DropletBridgeSurfaceSlot(
    morph: DropletMorphContext,
    liveRef: DropletLiveFrameRef,
    restingShape: Shape,
    restingCornerRadius: Dp?,
    bridgeSurface: (@Composable (shape: Shape, bridgeModifier: Modifier) -> Unit)?,
) {
    if (bridgeSurface == null || !morph.enableBridge || !morph.state.dropletEnabled) {
        Box(modifier = Modifier)
        return
    }
    // Completely skip bridge surface composition & DrawBackdropNode instantiation when panel
    // motion is settled (halves persistent backdrop nodes on both Desktop and Android).
    if (morph.state.isPanelSettled) {
        Box(modifier = Modifier)
        return
    }
    val density = LocalDensity.current
    val isActivelyBridged by remember(morph, liveRef, restingShape, restingCornerRadius, density) {
        derivedStateOf {
            val snap = morph.state.frame
            if (snap.isPanelSettled) return@derivedStateOf false
            val targetCornerRPx = liveRef.resolveRestingCornerRPx(restingShape, restingCornerRadius, morph, density)
            val geom = liveRef.resolveGeometry(morph, snap, density.density, targetCornerRPx)
            geom != null && !geom.settledOpen && geom.isBridged
        }
    }
    if (!isActivelyBridged) {
        Box(modifier = Modifier)
        return
    }

    val bridgePathScratch = remember { Path() }
    val combinedScratch = remember { Path() }
    val panelMaskScratch = remember { Path() }
    // Read state.frame ONLY during the brief ~100ms actively-bridged window so the bridge
    // GenericShape updates smoothly without wasting recompositions or allocations once detached.
    val snap = morph.state.frame
    val frameBridgeShape: Shape = GenericShape { _, _ ->
        val targetCornerRPx = liveRef.resolveRestingCornerRPx(restingShape, restingCornerRadius, morph, density)
        val geom = liveRef.resolveGeometry(morph, snap, density.density, targetCornerRPx) ?: return@GenericShape
        if (!geom.isBridged) return@GenericShape
        val dx = -liveRef.bridgePlaceX.toFloat()
        val dy = -liveRef.bridgePlaceY.toFloat()
        combinedScratch.reset()
        if (morph.includeButtonCap) {
            combinedScratch.addOval(
                Rect(
                    left = geom.buttonCenterXPx - geom.buttonRxPx + dx,
                    top = geom.buttonCenterYPx - geom.buttonRyPx + dy,
                    right = geom.buttonCenterXPx + geom.buttonRxPx + dx,
                    bottom = geom.buttonCenterYPx + geom.buttonRyPx + dy,
                ),
            )
        }
        if (DropletBridgePathBuilder.buildCatenoidBridgePath(
                geometry = geom,
                isClosing = !snap.isOpen,
                density = density.density,
                targetPath = bridgePathScratch,
                flatTopAnchor = !morph.includeButtonCap,
            )
        ) {
            if (dx != 0f || dy != 0f) {
                bridgePathScratch.translate(Offset(dx, dy))
            }
            combinedScratch.addPath(bridgePathScratch)
        }
        // Punch out the morphing panel interior (inset by 0.5px for watertight AA join) so
        // translucent bridge glass NEVER double-blends underneath translucent panel glass.
        if (geom.widthPx > 2f && geom.heightPx > 2f) {
            val inset = 0.5f
            val r = (geom.cornerRadiusPx - inset).coerceAtLeast(0f)
            panelMaskScratch.reset()
            panelMaskScratch.addRoundRect(
                RoundRect(
                    left = geom.leftPx + dx + inset,
                    top = geom.topPx + dy + inset,
                    right = geom.leftPx + geom.widthPx + dx - inset,
                    bottom = geom.topPx + geom.heightPx + dy - inset,
                    cornerRadius = CornerRadius(r, r),
                ),
            )
            op(combinedScratch, panelMaskScratch, PathOperation.Difference)
        } else {
            addPath(combinedScratch)
        }
    }
    Box(
        modifier = Modifier.graphicsLayer {
            val liveSnap = morph.state.frame
            val geom = liveRef.geometry
            alpha = if (!liveSnap.isPanelSettled && geom != null && !geom.settledOpen && geom.isBridged) {
                (geom.bridgeStrength * 1.1f).coerceIn(0f, 1f)
            } else {
                0f
            }
        },
    ) {
        bridgeSurface(frameBridgeShape, Modifier.matchParentSize())
    }
}

/**
 * Morphs a panel's **real glass material** (`backdropSurface` & optional `bridgeSurface`) directly
 * from a pure 1:1 circular glass water droplet into the resting panel shape, with ZERO opaque mask
 * and ZERO structural tree-swap flicker across `opening -> settledOpen -> closing`!
 */
@Composable
fun DropletGlassMorphContainer(
    restingShape: Shape,
    modifier: Modifier = Modifier,
    restingCornerRadius: Dp? = null,
    backdropSurface: @Composable (shape: Shape, surfaceModifier: Modifier) -> Unit,
    bridgeSurface: (@Composable (shape: Shape, bridgeModifier: Modifier) -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val morph = LocalDropletMorphContext.current
    if (morph == null) {
        Box(modifier = modifier, propagateMinConstraints = true) {
            backdropSurface(restingShape, Modifier.matchParentSize())
            Box(
                modifier = Modifier.clip(restingShape),
                propagateMinConstraints = true,
                content = content,
            )
        }
        return
    }

    // Ref-counted claim acquired synchronously on init and released on dispose/abandonment so
    // DropletAdhesionFrame never runs a fallback pass on Frame 1 AND cleanly restores fallback
    // if this glass container unmounts.
    remember(morph) { GlassSurfaceClaimObserver(morph) }

    val density = LocalDensity.current
    val initialCornerRPx = if (restingCornerRadius != null) {
        with(density) { restingCornerRadius.toPx() }
    } else if (!morph.state.isOpen) {
        morph.state.buttonRadiusDp * DropletAdhesionEngine.DROPLET_DIAMETER_RATIO * 0.5f * density.density
    } else {
        morph.restingCornerRadiusPx
    }
    val liveRef = remember(morph) { DropletLiveFrameRef(cornerRadiusPx = initialCornerRPx) }

    Layout(
        modifier = modifier.graphicsLayer {
            if (morph.state.dropletEnabled || (morph.state.isOpen && morph.state.isPanelSettled)) {
                alpha = 1f
                scaleX = 1f
                scaleY = 1f
                translationY = 0f
                return@graphicsLayer
            }
            val p = morph.state.frame.p.coerceIn(0f, 1.04f)
            if (p <= DropletAdhesionEngine.VISIBLE_THRESHOLD) {
                alpha = 0f
                return@graphicsLayer
            }
            alpha = DropletAdhesionEngine.smoothstep(0.02f, 0.72f, p)
            scaleX = DropletAdhesionEngine.lerp(0.90f, 1f, p)
            scaleY = DropletAdhesionEngine.lerp(0.84f, 1f, p)
            val slidePx = (1f - p.coerceIn(0f, 1f)) * 6f * density.density
            translationY = if (morph.direction == DropletExpandDirection.DOWN) -slidePx else slidePx
            transformOrigin = TransformOrigin(
                pivotFractionX = morph.anchorPivotX.coerceIn(0f, 1f),
                pivotFractionY = if (morph.direction == DropletExpandDirection.DOWN) 0f else 1f,
            )
        },
        content = {
            // Child 0: Real glass liquid bridge (mounted ONLY during the brief ~100ms bridged window)
            DropletBridgeSurfaceSlot(
                morph = morph,
                liveRef = liveRef,
                restingShape = restingShape,
                restingCornerRadius = restingCornerRadius,
                bridgeSurface = bridgeSurface,
            )

            // Child 1: THE REAL GLASS SURFACE ITSELF — permanently mounted in the same Compose slot
            // across opening -> settledOpen -> closing so GPU backdrop FBOs are never destroyed/recreated!
            DropletBackdropSurfaceSlot(
                morph = morph,
                liveRef = liveRef,
                restingShape = restingShape,
                restingCornerRadius = restingCornerRadius,
                backdropSurface = backdropSurface,
            )

            // Child 2: Inner panel content — permanently mounted at the exact same Compose slot so
            // images/thumbnails/scroll states never re-bind or flash when closing starts!
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        if (!morph.state.dropletEnabled || (morph.state.isOpen && morph.state.isPanelSettled)) {
                            shape = restingShape
                            clip = true
                            return@graphicsLayer
                        }
                        val snap = morph.state.frame
                        val targetCornerRPx = liveRef.resolveRestingCornerRPx(
                            restingShape,
                            restingCornerRadius,
                            morph,
                            density,
                        )
                        val geom = liveRef.resolveGeometry(morph, snap, density.density, targetCornerRPx)
                        if (geom == null || !geom.visible) {
                            shape = EmptyClipShape
                            clip = true
                            return@graphicsLayer
                        }
                        if (geom.settledOpen) {
                            shape = restingShape
                            clip = true
                        } else {
                            shape = MorphClipRectShape(
                                left = geom.leftPx,
                                top = geom.topPx,
                                right = geom.leftPx + geom.widthPx,
                                bottom = geom.topPx + geom.heightPx,
                                radius = geom.cornerRadiusPx,
                            )
                            clip = true
                        }
                    },
                propagateMinConstraints = true,
            ) {
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            if (!morph.state.dropletEnabled || (morph.state.isOpen && morph.state.isPanelSettled)) {
                                alpha = 1f
                                scaleX = 1f
                                scaleY = 1f
                                translationX = 0f
                                translationY = 0f
                                return@graphicsLayer
                            }
                            val snap = morph.state.frame
                            val targetCornerRPx = liveRef.resolveRestingCornerRPx(
                                restingShape,
                                restingCornerRadius,
                                morph,
                                density,
                            )
                            val geom = liveRef.resolveGeometry(morph, snap, density.density, targetCornerRPx)
                            if (geom == null || !geom.visible) {
                                alpha = 0f
                                return@graphicsLayer
                            }
                            if (geom.settledOpen) {
                                alpha = 1f
                                scaleX = 1f
                                scaleY = 1f
                                translationX = 0f
                                translationY = 0f
                                return@graphicsLayer
                            }
                            alpha = geom.contentAlpha
                            scaleX = geom.contentScale
                            scaleY = geom.contentScale
                            translationX = 0f
                            if (geom.direction == DropletExpandDirection.DOWN) {
                                translationY = geom.topPx
                                transformOrigin = TransformOrigin(geom.anchorFractionX, 0f)
                            } else {
                                translationY = geom.bottomPx - size.height
                                transformOrigin = TransformOrigin(geom.anchorFractionX, 1f)
                            }
                        },
                    propagateMinConstraints = true,
                ) {
                    CompositionLocalProvider(LocalDropletMorphContext provides null) {
                        content()
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val contentPlaceable = measurables[2].measure(constraints)
        val fullW = contentPlaceable.width.coerceAtLeast(1)
        val fullH = contentPlaceable.height.coerceAtLeast(1)
        liveRef.fullW = fullW.toFloat()
        liveRef.fullH = fullH.toFloat()
        val targetCornerRPx = liveRef.resolveRestingCornerRPx(restingShape, restingCornerRadius, morph, density)

        // When classic mode is active OR settled open, measure glass ONCE at resting full size
        // and skip reading morph.state.frame (zero per-frame re-measures & zero FBO resize!).
        if (!morph.state.dropletEnabled || (morph.state.isOpen && morph.state.isPanelSettled)) {
            liveRef.cornerRadiusPx = targetCornerRPx
            liveRef.bridgePlaceX = 0
            liveRef.bridgePlaceY = 0
            val glassPlaceable = measurables[1].measure(Constraints.fixed(fullW, fullH))
            val bridgePlaceable = measurables[0].measure(Constraints.fixed(0, 0))
            layout(fullW, fullH) {
                if (bridgePlaceable.width > 0 && bridgePlaceable.height > 0) {
                    bridgePlaceable.place(0, 0)
                }
                glassPlaceable.place(0, 0)
                contentPlaceable.place(0, 0)
            }
        } else {
            val snap = morph.state.frame
            val geom = liveRef.resolveGeometry(morph, snap, density.density, targetCornerRPx)
                ?: morph.computeGeometry(
                    targetW = fullW.toFloat(),
                    targetH = fullH.toFloat(),
                    density = density.density,
                    targetCornerR = targetCornerRPx,
                )
            liveRef.cornerRadiusPx = geom.cornerRadiusPx

            val glassW = geom.widthPx.roundToInt().coerceAtLeast(2)
            val glassH = geom.heightPx.roundToInt().coerceAtLeast(2)
            val glassPlaceable = measurables[1].measure(Constraints.fixed(glassW, glassH))

            val padPx = (4f * density.density).roundToInt()
            val bridgePlaceX: Int
            val bridgePlaceY: Int
            val bridgeWidth: Int
            val bridgeHeight: Int
            val bridgeSpec = if (bridgeSurface != null && morph.enableBridge && geom.isBridged) {
                DropletBridgePathBuilder.computeCatenoidBridgeSpec(
                    geometry = geom,
                    isClosing = !snap.isOpen,
                    density = density.density,
                    flatTopAnchor = !morph.includeButtonCap,
                )
            } else {
                null
            }
            if (bridgeSpec != null) {
                // Measure bridge to its tight catenoid + cap bounding box instead of full panel size
                // (reduces 2nd backdrop blur pixel area by ~60-95%).
                var minX = min(min(bridgeSpec.tlX, bridgeSpec.blX), bridgeSpec.wlX)
                var maxX = max(max(bridgeSpec.trX, bridgeSpec.brX), bridgeSpec.wrX)
                var minY = min(bridgeSpec.topY, bridgeSpec.botY)
                var maxY = max(bridgeSpec.topY, bridgeSpec.botY)
                if (morph.includeButtonCap) {
                    minX = min(minX, geom.buttonCenterXPx - geom.buttonRxPx)
                    maxX = max(maxX, geom.buttonCenterXPx + geom.buttonRxPx)
                    minY = min(minY, geom.buttonCenterYPx - geom.buttonRyPx)
                    maxY = max(maxY, geom.buttonCenterYPx + geom.buttonRyPx)
                }
                val maxSpanW = fullW + (120f * density.density).roundToInt()
                val maxSpanH = fullH + (220f * density.density).roundToInt()
                bridgePlaceX = floor(minX).toInt() - padPx
                bridgePlaceY = floor(minY).toInt() - padPx
                bridgeWidth = (ceil(maxX).toInt() + padPx - bridgePlaceX).coerceIn(2, maxSpanW.coerceAtLeast(2))
                bridgeHeight = (ceil(maxY).toInt() + padPx - bridgePlaceY).coerceIn(2, maxSpanH.coerceAtLeast(2))
                liveRef.bridgePlaceX = bridgePlaceX
                liveRef.bridgePlaceY = bridgePlaceY
            } else {
                bridgePlaceX = 0
                bridgePlaceY = 0
                bridgeWidth = 0
                bridgeHeight = 0
                liveRef.bridgePlaceX = 0
                liveRef.bridgePlaceY = 0
            }

            val bridgePlaceable = if (bridgeWidth > 0 && bridgeHeight > 0) {
                measurables[0].measure(Constraints.fixed(bridgeWidth, bridgeHeight))
            } else {
                measurables[0].measure(Constraints.fixed(0, 0))
            }

            layout(fullW, fullH) {
                if (bridgePlaceable.width > 0 && bridgePlaceable.height > 0) {
                    bridgePlaceable.place(bridgePlaceX, bridgePlaceY)
                }
                glassPlaceable.place(
                    x = geom.leftPx.roundToInt(),
                    y = geom.topPx.roundToInt(),
                )
                contentPlaceable.place(0, 0)
            }
        }
    }
}

private fun expandConstraintsForDirectionalBleed(
    constraints: Constraints,
    sideBleedPx: Int,
    topBleedPx: Int,
    bottomBleedPx: Int,
): Constraints {
    val safeSide = sideBleedPx.coerceAtLeast(0)
    val safeTop = topBleedPx.coerceAtLeast(0)
    val safeBottom = bottomBleedPx.coerceAtLeast(0)
    val extraW = safeSide * 2
    val extraH = safeTop + safeBottom
    if (extraW == 0 && extraH == 0) return constraints
    val maxW = if (constraints.hasBoundedWidth && constraints.maxWidth <= Constraints.Infinity - extraW) {
        constraints.maxWidth + extraW
    } else {
        Constraints.Infinity
    }
    val minW = if (constraints.minWidth > 0) (constraints.minWidth + extraW).coerceAtMost(maxW) else 0
    val maxH = if (constraints.hasBoundedHeight && constraints.maxHeight <= Constraints.Infinity - extraH) {
        constraints.maxHeight + extraH
    } else {
        Constraints.Infinity
    }
    val minH = if (constraints.minHeight > 0) (constraints.minHeight + extraH).coerceAtMost(maxH) else 0
    return Constraints(
        minWidth = minW,
        maxWidth = maxW,
        minHeight = minH,
        maxHeight = maxH,
    )
}

private class DropletHeightReporter {
    var pendingHeightPx: Int = -1
    var lastDispatchedHeightPx: Int = -1
}

@Composable
internal fun DropletAdhesionFrame(
    state: DropletAdhesionState,
    interactive: Boolean,
    anchorPivotX: Float,
    panelCornerRadius: Dp,
    anchorBelowGap: Dp,
    shadowBleed: Dp,
    direction: DropletExpandDirection = DropletExpandDirection.UP,
    anchorBoundsInRoot: Rect? = null,
    anchorBarController: DropletAnchorBarController? = null,
    includeButtonCap: Boolean = true,
    enableBridge: Boolean = true,
    useExternalAnchorX: Boolean = true,
    modifier: Modifier = Modifier,
    inLayout: Boolean = true,
    premeasureWhenHidden: Boolean = false,
    onMeasuredHeightPx: ((Int) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    DisposableEffect(anchorBarController, state) {
        anchorBarController?.register(state)
        onDispose {
            anchorBarController?.unregister(state)
        }
    }
    val density = LocalDensity.current
    val effectiveEnableBridge = enableBridge && state.dropletEnabled
    val bleedPx = with(density) { shadowBleed.roundToPx().coerceAtLeast(0) }
    val bridgeSideBleedDp = if (effectiveEnableBridge) {
        maxOf(shadowBleed, anchorBelowGap + (state.buttonRadiusDp * 3.4f).dp)
    } else {
        shadowBleed
    }
    val topBleedDp = if (direction == DropletExpandDirection.DOWN) bridgeSideBleedDp else shadowBleed
    val bottomBleedDp = if (direction == DropletExpandDirection.UP) bridgeSideBleedDp else shadowBleed
    val topBleedPx = with(density) { topBleedDp.roundToPx().coerceAtLeast(bleedPx) }
    val bottomBleedPx = with(density) { bottomBleedDp.roundToPx().coerceAtLeast(bleedPx) }
    val cornerRPx = with(density) { panelCornerRadius.toPx() }
    val gapPx = with(density) { anchorBelowGap.toPx() }
    var panelOriginInRoot by remember { mutableStateOf<Offset?>(null) }
    // Read anchorBarController?.anchorBoundsInRoot lazily inside externalAnchorBoundsProvider so
    // composer pill multiline height changes never recompose every attached overlay frame!
    val latestControllerRef = remember { arrayOf<DropletAnchorBarController?>(anchorBarController) }
    latestControllerRef[0] = anchorBarController
    val latestStaticAnchorRef = remember { arrayOf<Rect?>(anchorBoundsInRoot) }
    latestStaticAnchorRef[0] = anchorBoundsInRoot
    val heightReporter = remember { DropletHeightReporter() }

    // Keep ONE stable DropletMorphContext per state so resolving direction/anchorPivotX on
    // Frame 1 (e.g. context menu edge flip) NEVER recreates liveRef or flashes full-size opaque!
    val morphContext = remember(state) {
        DropletMorphContext(
            state = state,
            direction = direction,
            anchorPivotX = anchorPivotX,
            anchorBelowGapPx = gapPx,
            restingCornerRadiusPx = cornerRPx,
            includeButtonCap = includeButtonCap,
            enableBridge = enableBridge,
            useExternalAnchorX = useExternalAnchorX,
            externalAnchorBoundsProvider = {
                latestControllerRef[0]?.anchorBoundsInRoot ?: latestStaticAnchorRef[0]
            },
            panelOriginProvider = { panelOriginInRoot },
        )
    }
    SideEffect {
        if (morphContext.direction != direction) morphContext.direction = direction
        if (morphContext.anchorPivotX != anchorPivotX) morphContext.anchorPivotX = anchorPivotX
        if (morphContext.anchorBelowGapPx != gapPx) morphContext.anchorBelowGapPx = gapPx
        if (morphContext.restingCornerRadiusPx != cornerRPx) morphContext.restingCornerRadiusPx = cornerRPx
        if (morphContext.includeButtonCap != includeButtonCap) morphContext.includeButtonCap = includeButtonCap
        if (morphContext.enableBridge != enableBridge) morphContext.enableBridge = enableBridge
        if (morphContext.useExternalAnchorX != useExternalAnchorX) morphContext.useExternalAnchorX = useExternalAnchorX
        val pendingH = heightReporter.pendingHeightPx
        if (pendingH >= 0 && pendingH != heightReporter.lastDispatchedHeightPx) {
            heightReporter.lastDispatchedHeightPx = pendingH
            onMeasuredHeightPx?.invoke(pendingH)
        }
    }

    Layout(
        modifier = modifier.onGloballyPositioned { coords ->
            if (coords.isAttached && coords.size.width > 0 && coords.size.height > 0) {
                val pos = coords.positionInRoot()
                val prev = panelOriginInRoot
                if (prev == null ||
                    kotlin.math.abs(prev.x - pos.x) > 0.5f ||
                    kotlin.math.abs(prev.y - pos.y) > 0.5f
                ) {
                    panelOriginInRoot = pos
                }
            }
            val pendingH = heightReporter.pendingHeightPx
            if (pendingH >= 0 && pendingH != heightReporter.lastDispatchedHeightPx) {
                heightReporter.lastDispatchedHeightPx = pendingH
                onMeasuredHeightPx?.invoke(pendingH)
            }
        },
        content = {
            Box(
                modifier = Modifier
                    .then(
                        if (bleedPx > 0 || topBleedPx > 0 || bottomBleedPx > 0) {
                            Modifier.padding(
                                start = shadowBleed,
                                top = topBleedDp,
                                end = shadowBleed,
                                bottom = bottomBleedDp,
                            )
                        } else {
                            Modifier
                        },
                    )
                    // Fallback morph ONLY if child did not claim native glass morphing (zero opaque mask!)
                    .graphicsLayer {
                        if (morphContext.claimedByGlassSurface) {
                            alpha = 1f
                            scaleX = 1f
                            scaleY = 1f
                            translationY = 0f
                            return@graphicsLayer
                        }
                        if (state.isOpen && state.isPanelSettled) {
                            alpha = 1f
                            scaleX = 1f
                            scaleY = 1f
                            translationY = 0f
                            return@graphicsLayer
                        }
                        if (!state.dropletEnabled) {
                            val p = state.frame.p.coerceIn(0f, 1.04f)
                            if (p <= DropletAdhesionEngine.VISIBLE_THRESHOLD) {
                                alpha = 0f
                                return@graphicsLayer
                            }
                            alpha = DropletAdhesionEngine.smoothstep(0.02f, 0.72f, p)
                            scaleX = DropletAdhesionEngine.lerp(0.90f, 1f, p)
                            scaleY = DropletAdhesionEngine.lerp(0.84f, 1f, p)
                            val slidePx = (1f - p.coerceIn(0f, 1f)) * 6f * density.density
                            translationY = if (morphContext.direction == DropletExpandDirection.DOWN) -slidePx else slidePx
                            transformOrigin = TransformOrigin(
                                pivotFractionX = morphContext.anchorPivotX.coerceIn(0f, 1f),
                                pivotFractionY = if (morphContext.direction == DropletExpandDirection.DOWN) 0f else 1f,
                            )
                            return@graphicsLayer
                        }
                        val snap = state.frame
                        val geom = morphContext.computeGeometry(
                            targetW = size.width.coerceAtLeast(1f),
                            targetH = size.height.coerceAtLeast(1f),
                            density = density.density,
                        )
                        alpha = DropletAdhesionEngine.smoothstep(0.02f, 0.30f, snap.p)
                        scaleX = (geom.widthPx / size.width.coerceAtLeast(1f)).coerceIn(0.08f, 1.06f)
                        scaleY = (geom.heightPx / size.height.coerceAtLeast(1f)).coerceIn(0.08f, 1.08f)
                        if (morphContext.direction == DropletExpandDirection.DOWN) {
                            translationY = geom.topPx
                            transformOrigin = TransformOrigin(geom.anchorFractionX, 0f)
                        } else {
                            translationY = geom.bottomPx - size.height
                            transformOrigin = TransformOrigin(geom.anchorFractionX, 1f)
                        }
                    },
                propagateMinConstraints = true,
            ) {
                // Keep exit pointer blocker strictly INSIDE the unpadded panel bounds and scoped
                // to the live morphing droplet rect (never blocking clicks outside the shrinking
                // droplet or over invisible warm-kept-in-layout panels!).
                val exitBlockerModifier = if (!interactive && state.isVisible) {
                    Modifier.dropletExitPointerBlocker(morphContext, density.density)
                } else {
                    Modifier
                }
                Box(
                    modifier = exitBlockerModifier,
                    propagateMinConstraints = true,
                ) {
                    CompositionLocalProvider(LocalDropletMorphContext provides morphContext) {
                        content()
                    }
                }
            }
        },
    ) { measurables, constraints ->
        if (!inLayout) {
            heightReporter.pendingHeightPx = 0
            if (premeasureWhenHidden) {
                val measurable = measurables.firstOrNull()
                if (measurable != null && constraints.maxWidth > 0 && constraints.maxHeight > 0) {
                    val childConstraints = expandConstraintsForDirectionalBleed(
                        constraints = constraints,
                        sideBleedPx = bleedPx,
                        topBleedPx = topBleedPx,
                        bottomBleedPx = bottomBleedPx,
                    )
                    measurable.measure(childConstraints)
                }
            }
            layout(0, 0) {}
        } else {
            val measurable = measurables.firstOrNull()
            if (measurable == null) {
                heightReporter.pendingHeightPx = 0
                layout(0, 0) {}
            } else {
                val childConstraints = expandConstraintsForDirectionalBleed(
                    constraints = constraints,
                    sideBleedPx = bleedPx,
                    topBleedPx = topBleedPx,
                    bottomBleedPx = bottomBleedPx,
                )
                val placeable = measurable.measure(childConstraints)
                val trimmedW = (placeable.width - bleedPx * 2).coerceAtLeast(0)
                val trimmedH = (placeable.height - topBleedPx - bottomBleedPx).coerceAtLeast(0)
                heightReporter.pendingHeightPx = trimmedH
                if (trimmedW == 0 || trimmedH == 0) {
                    layout(0, 0) {}
                } else {
                    layout(trimmedW, trimmedH) {
                        placeable.place(-bleedPx, -topBleedPx)
                    }
                }
            }
        }
    }
}

/**
 * Unmounted-when-hidden water-droplet adhesion panel host.
 *
 * Uses the panel's own real glass material (`GlassPanel` / `ComposerGlassSurface`) via
 * [LocalDropletMorphContext] with zero opaque mask and zero flicker.
 */
@Composable
fun DropletAdhesionPanelHost(
    state: DropletAdhesionState,
    modifier: Modifier = Modifier,
    direction: DropletExpandDirection = DropletExpandDirection.UP,
    anchorPivotX: Float = 0.5f,
    panelCornerRadius: Dp = 22.dp,
    anchorBelowGap: Dp = 10.dp,
    shadowBleed: Dp = 20.dp,
    anchorBoundsInRoot: Rect? = null,
    anchorBarController: DropletAnchorBarController? = null,
    includeButtonCap: Boolean = true,
    enableBridge: Boolean = true,
    useExternalAnchorX: Boolean = true,
    dismissImmediately: Boolean = false,
    @Suppress("UNUSED_PARAMETER") bridgeColor: Color = Color.Transparent,
    @Suppress("UNUSED_PARAMETER") bridgeRimColor: Color = Color.Transparent,
    onMeasuredHeightPx: ((Int) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val visible = state.isVisible
    val open = state.isOpen
    val mounted = !(dismissImmediately && !open) && visible
    LaunchedEffect(mounted) {
        if (!mounted) {
            onMeasuredHeightPx?.invoke(0)
        }
    }
    if (mounted) {
        DropletAdhesionFrame(
            state = state,
            interactive = open,
            direction = direction,
            anchorPivotX = anchorPivotX,
            panelCornerRadius = panelCornerRadius,
            anchorBelowGap = anchorBelowGap,
            shadowBleed = shadowBleed,
            anchorBoundsInRoot = anchorBoundsInRoot,
            anchorBarController = anchorBarController,
            includeButtonCap = includeButtonCap,
            enableBridge = enableBridge,
            useExternalAnchorX = useExternalAnchorX,
            modifier = modifier,
            inLayout = true,
            onMeasuredHeightPx = onMeasuredHeightPx,
            content = content,
        )
    }
}

/**
 * Keep-alive warm water-droplet adhesion host for heavy panels (such as Emoji/Sticker panels)
 * that stay composed once opened while taking `0×0` layout space when closed and settled.
 */
@Composable
fun WarmDropletAdhesionPanelHost(
    state: DropletAdhesionState,
    modifier: Modifier = Modifier,
    resetKey: Any? = Unit,
    premount: Boolean = false,
    premeasureOnMount: Boolean = false,
    dismissImmediately: Boolean = false,
    externalInLayout: Boolean? = null,
    direction: DropletExpandDirection = DropletExpandDirection.UP,
    anchorPivotX: Float = 0.10f,
    panelCornerRadius: Dp = 22.dp,
    anchorBelowGap: Dp = 10.dp,
    shadowBleed: Dp = 20.dp,
    anchorBoundsInRoot: Rect? = null,
    anchorBarController: DropletAnchorBarController? = null,
    includeButtonCap: Boolean = true,
    enableBridge: Boolean = true,
    useExternalAnchorX: Boolean = true,
    @Suppress("UNUSED_PARAMETER") bridgeColor: Color = Color.Transparent,
    @Suppress("UNUSED_PARAMETER") bridgeRimColor: Color = Color.Transparent,
    onMeasuredHeightPx: ((Int) -> Unit)? = null,
    idleUnmountDelayMs: Long = 0L,
    forceUnmountWhenHidden: Boolean = false,
    content: @Composable (isVisible: Boolean) -> Unit,
) {
    val visible = state.isVisible
    val open = state.isOpen
    val visibleForLayout = !(dismissImmediately && !open) && visible
    val effectiveInLayout = when {
        externalInLayout != null -> externalInLayout || visibleForLayout
        else -> visibleForLayout
    }
    val isHiddenAndSettled = !effectiveInLayout && !open && !visibleForLayout
    val suppressMount = forceUnmountWhenHidden && isHiddenAndSettled

    var hasMounted by remember(resetKey) {
        mutableStateOf(visibleForLayout || externalInLayout == true || (premount && !suppressMount))
    }
    var hasCompletedPremeasure by remember(resetKey) {
        mutableStateOf(visibleForLayout || externalInLayout == true)
    }
    SideEffect {
        if ((visibleForLayout || externalInLayout == true || (premount && !suppressMount)) && !hasMounted) {
            hasMounted = true
        }
        if ((visibleForLayout || externalInLayout == true) && !hasCompletedPremeasure) {
            hasCompletedPremeasure = true
        }
    }

    LaunchedEffect(forceUnmountWhenHidden, isHiddenAndSettled, resetKey) {
        if (forceUnmountWhenHidden && isHiddenAndSettled && hasMounted) {
            hasMounted = false
            hasCompletedPremeasure = false
        }
    }

    LaunchedEffect(idleUnmountDelayMs, hasMounted, isHiddenAndSettled, premount, resetKey) {
        if (idleUnmountDelayMs > 0L && hasMounted && isHiddenAndSettled && !premount) {
            delay(idleUnmountDelayMs)
            hasMounted = false
            hasCompletedPremeasure = false
        }
    }

    val effectiveMounted = if (suppressMount) {
        false
    } else {
        hasMounted || visibleForLayout || premount || externalInLayout == true
    }
    val shouldRunHiddenPremeasure = effectiveMounted &&
        !effectiveInLayout &&
        premeasureOnMount &&
        !hasCompletedPremeasure

    LaunchedEffect(shouldRunHiddenPremeasure, resetKey) {
        if (shouldRunHiddenPremeasure) {
            withFrameNanos { }
            hasCompletedPremeasure = true
        }
    }

    if (effectiveMounted) {
        DropletAdhesionFrame(
            state = state,
            interactive = open,
            direction = direction,
            anchorPivotX = anchorPivotX,
            panelCornerRadius = panelCornerRadius,
            anchorBelowGap = anchorBelowGap,
            shadowBleed = shadowBleed,
            anchorBoundsInRoot = anchorBoundsInRoot,
            anchorBarController = anchorBarController,
            includeButtonCap = includeButtonCap,
            enableBridge = enableBridge,
            useExternalAnchorX = useExternalAnchorX,
            modifier = modifier,
            inLayout = effectiveInLayout,
            premeasureWhenHidden = shouldRunHiddenPremeasure,
            onMeasuredHeightPx = onMeasuredHeightPx,
        ) {
            content(open)
        }
    }
}
