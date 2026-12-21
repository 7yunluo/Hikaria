// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.animation

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Canonical Hikaria water-droplet adhesion physics parameters.
 *
 * Tuned for symmetric ~275 ms open/close pacing, pure 1:1 circular water droplet birth
 * and condensation, tactile concave liquid-bridge tension, restrained anisotropic bloom,
 * and 100% velocity-preserving interruptibility.
 */
@Immutable
data class DropletAdhesionConfig(
    val openK: Float = 375f,
    val openC: Float = 24.5f,
    val closeK: Float = 128f,
    val closeC: Float = 18.2f,
    val viscousDrag: Float = 12.5f,
    val magnetKBoost: Float = 215f,
    val sizeKOpen: Float = 390f,
    val sizeCOpen: Float = 29.0f,
    val sizeKClose: Float = 360f,
    val sizeCClose: Float = 31.0f,
    val bridgeReachOpenDp: Float = 20.5f,
    val bridgeReachCloseDp: Float = 20.5f,
    val restGapDp: Float = 23.5f,
    val absorbSquish: Float = 1.05f,
    val snapImpulse: Float = 0.28f,
    val buttonK: Float = 450f,
    val buttonC: Float = 17.8f,
    val buttonOffsetC: Float = 18.5f,
    val iconK: Float = 360f,
    val iconC: Float = 16.5f,
    val substeps: Int = 4,
    val enableIconAnim: Boolean = true,
    val delaySizeMorph: Boolean = true,
) {
    companion object {
        val Default: DropletAdhesionConfig = DropletAdhesionConfig()

        /**
         * Refined tuning for floating bars emerging from the horizontal composer input pill:
         * keeps identical ~275 ms droplet bloom/condense timing while using a smoothly damped
         * single-beat micro-bounce on the input bar (zero multi-cycle jitter).
         */
        val InputBarOverlay: DropletAdhesionConfig = DropletAdhesionConfig(
            absorbSquish = 0.68f,
            buttonK = 380f,
            buttonC = 27.5f,
            buttonOffsetC = 28.5f,
            enableIconAnim = false,
        )

        /**
         * Crisp symmetric droplet morph for cursor/long-press context menus & reaction pickers:
         * pure circular droplet bloom/condense right at the click/touch point with zero phantom
         * bridge tail and zero post-close button oscillation.
         */
        val ContextMenu: DropletAdhesionConfig = DropletAdhesionConfig(
            openK = 420f,
            openC = 26.8f,
            closeK = 360f,
            closeC = 28.5f,
            viscousDrag = 0f,
            magnetKBoost = 0f,
            sizeKOpen = 430f,
            sizeCOpen = 30.0f,
            sizeKClose = 410f,
            sizeCClose = 31.5f,
            bridgeReachOpenDp = 0f,
            bridgeReachCloseDp = 0f,
            restGapDp = 4f,
            absorbSquish = 0f,
            snapImpulse = 0f,
            enableIconAnim = false,
        )

        /**
         * Traditional smooth scale + fade transition (used when water-droplet animation is disabled):
         * crisp ~165 ms open / ~145 ms close, zero liquid bridge, zero circular droplet morph,
         * zero trigger-button squish, and zero input-bar micro-bounce.
         */
        val Classic: DropletAdhesionConfig = DropletAdhesionConfig(
            openK = 560f,
            openC = 42.0f,
            closeK = 680f,
            closeC = 50.0f,
            viscousDrag = 0f,
            magnetKBoost = 0f,
            sizeKOpen = 560f,
            sizeCOpen = 42.0f,
            sizeKClose = 680f,
            sizeCClose = 50.0f,
            bridgeReachOpenDp = 0f,
            bridgeReachCloseDp = 0f,
            restGapDp = 0f,
            absorbSquish = 0f,
            snapImpulse = 0f,
            iconK = 680f,
            iconC = 48.0f,
            enableIconAnim = false,
            delaySizeMorph = false,
        )
    }
}

/**
 * Continuous 2nd-order damped harmonic oscillator state.
 * Never reset on mid-flight direction changes so interrupts preserve instantaneous velocity.
 */
class DropletSpringState(
    var x: Float = 0f,
    var v: Float = 0f,
) {
    fun step(target: Float, k: Float, c: Float, dt: Float) {
        val a = -k * (x - target) - c * v
        v += a * dt
        x += v * dt
    }

    fun snapTo(value: Float) {
        x = value
        v = 0f
    }

    fun isSettledNear(target: Float, posEps: Float = 0.002f, velEps: Float = 0.01f): Boolean =
        abs(x - target) <= posEps && abs(v) <= velEps
}

/**
 * Immutable snapshot of the live physics state for a single animation frame.
 */
@Immutable
data class DropletFrameSnapshot(
    val p: Float,
    val sx: Float,
    val sy: Float,
    val btnScaleX: Float,
    val btnScaleY: Float,
    val btnOffsetYDp: Float,
    val iconAnim: Float,
    val isOpen: Boolean,
    val isSettled: Boolean,
    val isVisible: Boolean,
    val isPanelSettled: Boolean = isSettled,
) {
    companion object {
        fun settled(open: Boolean, isPlusButton: Boolean = false): DropletFrameSnapshot =
            DropletFrameSnapshot(
                p = if (open) 1f else 0f,
                sx = if (open) 1f else 0f,
                sy = if (open) 1f else 0f,
                btnScaleX = 1f,
                btnScaleY = 1f,
                btnOffsetYDp = 0f,
                iconAnim = if (open && isPlusButton) 45f else 0f,
                isOpen = open,
                isSettled = true,
                isVisible = open,
                isPanelSettled = true,
            )
    }
}

/**
 * Vertical expansion direction relative to the trigger anchor:
 * - [UP]: Panel sits ABOVE a bottom composer button or input bar (droplet pulls UP out of anchor).
 * - [DOWN]: Panel sits BELOW a top header button (droplet pulls DOWN out of anchor, e.g., Search bar).
 */
enum class DropletExpandDirection {
    UP,
    DOWN,
}

/**
 * Computed morph geometry for a single frame in local panel coordinates (px).
 *
 * Local panel coordinate system: `(0, 0)` is top-left of the full open panel (`targetW × targetH`).
 * For [DropletExpandDirection.UP], the anchor sits below (`y > targetH`);
 * for [DropletExpandDirection.DOWN], the anchor sits above (`y < 0`).
 */
@Immutable
data class DropletPanelGeometry(
    val leftPx: Float,
    val topPx: Float,
    val widthPx: Float,
    val heightPx: Float,
    val cornerRadiusPx: Float,
    val gapPx: Float,
    val maxBridgeGapPx: Float,
    val anchorXPx: Float,
    val anchorFractionX: Float,
    val buttonCenterXPx: Float,
    val buttonCenterYPx: Float,
    val buttonRxPx: Float,
    val buttonRyPx: Float,
    val bridgeStrength: Float,
    val isBridged: Boolean,
    val contentAlpha: Float,
    val contentScale: Float,
    val shadowAlpha: Float,
    val sheenAlpha: Float,
    val visible: Boolean,
    val settledOpen: Boolean,
    val direction: DropletExpandDirection = DropletExpandDirection.UP,
) {
    val centerXPx: Float get() = leftPx + widthPx * 0.5f
    val centerYPx: Float get() = topPx + heightPx * 0.5f
    val bottomPx: Float get() = topPx + heightPx
}

/**
 * Deterministic, platform-independent 2nd-order water-droplet adhesion physics engine.
 */
class DropletAdhesionEngine(
    config: DropletAdhesionConfig = DropletAdhesionConfig.Default,
    val buttonRadiusDp: Float = 19f,
    val isPlusButton: Boolean = false,
    initialOpen: Boolean = false,
) {
    var config: DropletAdhesionConfig = config
        private set

    fun updateConfig(next: DropletAdhesionConfig) {
        if (config != next) {
            config = next
        }
    }
    var isOpen: Boolean = initialOpen
        private set

    var pressed: Boolean = false
        private set

    val p: DropletSpringState = DropletSpringState(if (initialOpen) 1f else 0f)
    val sx: DropletSpringState = DropletSpringState(if (initialOpen) 1f else 0f)
    val sy: DropletSpringState = DropletSpringState(if (initialOpen) 1f else 0f)
    val btnScaleX: DropletSpringState = DropletSpringState(1f)
    val btnScaleY: DropletSpringState = DropletSpringState(1f)
    val btnOffsetY: DropletSpringState = DropletSpringState(0f)
    val iconAnim: DropletSpringState = DropletSpringState(if (initialOpen && isPlusButton) 45f else 0f)

    private var prevP: Float = p.x
    private var snappedThisOpen: Boolean = initialOpen
    private var absorbedThisClose: Boolean = !initialOpen

    fun setPressed(isPressed: Boolean) {
        pressed = isPressed
    }

    /**
     * Smoothly redirects all continuous springs toward [open] without resetting positions
     * or velocities, ensuring seamless mid-flight interruption.
     */
    fun setTarget(open: Boolean) {
        val wasOpen = isOpen
        isOpen = open
        if (open && !wasOpen) {
            snappedThisOpen = false
            absorbedThisClose = false
            if (config.absorbSquish > 0f) {
                btnScaleX.v -= 1.6f * config.absorbSquish
                btnScaleY.v += 1.9f * config.absorbSquish
                btnOffsetY.v -= 36f * config.absorbSquish
            }
            if (!isPlusButton && config.enableIconAnim) {
                iconAnim.v -= 120f
            }
        } else if (!open && wasOpen) {
            snappedThisOpen = false
            absorbedThisClose = false
            if (!isPlusButton && config.enableIconAnim) {
                iconAnim.v += 95f
            }
            if (p.x < 0.12f && config.absorbSquish > 0f) {
                btnScaleX.v += 1.5f * config.absorbSquish
                btnScaleY.v -= 1.5f * config.absorbSquish
            }
        }
    }

    /**
     * Immediately snaps all springs to a resting open or closed state (e.g., room change
     * or immediate keyboard handoff).
     */
    fun snapTo(open: Boolean) {
        isOpen = open
        pressed = false
        val v = if (open) 1f else 0f
        p.snapTo(v)
        sx.snapTo(v)
        sy.snapTo(v)
        btnScaleX.snapTo(1f)
        btnScaleY.snapTo(1f)
        btnOffsetY.snapTo(0f)
        iconAnim.snapTo(if (open && isPlusButton) 45f else 0f)
        prevP = v
        snappedThisOpen = open
        absorbedThisClose = !open
    }

    fun isPanelSettled(): Boolean {
        val target = if (isOpen) 1f else 0f
        return p.isSettledNear(target, posEps = 0.002f, velEps = 0.01f) &&
            sx.isSettledNear(target, posEps = 0.002f, velEps = 0.01f) &&
            sy.isSettledNear(target, posEps = 0.002f, velEps = 0.01f)
    }

    fun isSettled(): Boolean {
        if (!isPanelSettled()) return false
        val btnTargetSX = if (pressed) PRESSED_BTN_SCALE_X else 1f
        val btnTargetSY = if (pressed) PRESSED_BTN_SCALE_Y else 1f
        val btnTargetOY = if (pressed) PRESSED_BTN_OFFSET_Y_DP else 0f
        val iconActive = isPlusButton || config.enableIconAnim
        val iconTarget = if (isPlusButton && isOpen) 45f else 0f
        return btnScaleX.isSettledNear(btnTargetSX, posEps = 0.002f, velEps = 0.01f) &&
            btnScaleY.isSettledNear(btnTargetSY, posEps = 0.002f, velEps = 0.01f) &&
            btnOffsetY.isSettledNear(btnTargetOY, posEps = 0.05f, velEps = 0.25f) &&
            (!iconActive || iconAnim.isSettledNear(iconTarget, posEps = 0.15f, velEps = 0.5f))
    }

    /**
     * Advances the physics simulation by [rawDtSeconds] using fixed-cap substeps.
     * Returns `true` if the simulation is still active, or `false` once completely settled.
     */
    fun step(rawDtSeconds: Float): Boolean {
        val safeDt = if (rawDtSeconds.isFinite()) rawDtSeconds else 0f
        val clampedDt = safeDt.coerceIn(0f, MAX_RAW_DT_SECONDS)
        if (clampedDt > 0f) {
            val stabilitySteps = ceil(clampedDt / MAX_SUBSTEP_DT_SECONDS).toInt()
            val steps = max(config.substeps.coerceAtLeast(1), stabilitySteps)
            val subDt = clampedDt / steps
            repeat(steps) {
                stepSubstep(subDt)
            }
        }
        val settled = isSettled()
        if (settled) {
            val target = if (isOpen) 1f else 0f
            p.snapTo(target)
            sx.snapTo(target)
            sy.snapTo(target)
            btnScaleX.snapTo(if (pressed) PRESSED_BTN_SCALE_X else 1f)
            btnScaleY.snapTo(if (pressed) PRESSED_BTN_SCALE_Y else 1f)
            btnOffsetY.snapTo(if (pressed) PRESSED_BTN_OFFSET_Y_DP else 0f)
            iconAnim.snapTo(if (isPlusButton && isOpen) 45f else 0f)
            prevP = target
        }
        return !settled
    }

    private fun stepSubstep(dt: Float) {
        val curGap = estimateGapDp(max(0f, p.x))

        // 1. Unified non-wriggling morph spring (sx, sy stay tightly coupled so large panels
        //    never oscillate out-of-phase or reverse-bulge mid-bloom)
        val morphTarget = if (isOpen) {
            if (config.delaySizeMorph) smoothstep(0.24f, 0.88f, p.x) else 1f
        } else {
            0f
        }

        val kS: Float
        val cS: Float
        if (isOpen) {
            kS = config.sizeKOpen
            cS = config.sizeCOpen
        } else {
            kS = config.sizeKClose
            cS = config.sizeCClose
        }

        sx.step(morphTarget, kS, cS, dt)
        sy.step(morphTarget, kS, cS, dt)

        if (sx.x < 0f) {
            sx.x = 0f
            if (sx.v < 0f) sx.v = 0f
        }
        if (sy.x < 0f) {
            sy.x = 0f
            if (sy.v < 0f) sy.v = 0f
        }

        // 2. Continuous stall-free vertical lift / dive spring (p)
        val sizeProgress = max(sx.x, sy.x)
        val pTarget = if (isOpen) 1f else 0f

        var kP = if (isOpen) config.openK else config.closeK
        var cP = if (isOpen) config.openC else config.closeC

        // Surface-tension viscous resistance while stretching the liquid bridge on OPEN
        if (isOpen && curGap > -6f && curGap < config.bridgeReachOpenDp && p.v > 0.05f) {
            val stretchZone = sin(
                clamp((curGap + 6f) / (config.bridgeReachOpenDp + 6f), 0f, 1f) * PI.toFloat(),
            )
            kP *= (1f - 0.28f * stretchZone)
            cP += config.viscousDrag * stretchZone
        }

        val isDropletReady = sizeProgress < 0.45f
        val inCloseMagnet = !isOpen && isDropletReady && p.x > 0.04f && curGap < config.bridgeReachCloseDp
        if (inCloseMagnet) {
            val prox = smoothstep(config.bridgeReachCloseDp, -4f, curGap) * smoothstep(0.03f, 0.24f, p.x)
            kP += config.magnetKBoost * prox
            cP += (4.0f + config.viscousDrag * 0.20f) * prox
        }

        p.step(pTarget, kP, cP, dt)

        if (p.x < -0.025f) {
            p.x = -0.025f
            if (p.v < 0f) p.v *= -0.15f
        }

        val nextGap = estimateGapDp(max(0f, p.x))
        val prevGap = estimateGapDp(max(0f, prevP))

        // 3. Button physical surface-tension & tactile press reaction
        var btnTargetSX = if (pressed) PRESSED_BTN_SCALE_X else 1f
        var btnTargetSY = if (pressed) PRESSED_BTN_SCALE_Y else 1f
        var btnTargetOY = if (pressed) PRESSED_BTN_OFFSET_Y_DP else 0f

        if (!pressed && config.absorbSquish > 0f) {
            if (isOpen && config.bridgeReachOpenDp > 0f && p.x > 0.08f && nextGap < config.bridgeReachOpenDp && p.v > 0.08f) {
                val pull = sin(
                    clamp((nextGap + 14f) / (config.bridgeReachOpenDp + 14f), 0f, 1f) * PI.toFloat(),
                )
                btnTargetOY = -3.8f * pull * config.absorbSquish
                btnTargetSY = 1f + 0.11f * pull * config.absorbSquish
                btnTargetSX = 1f - 0.07f * pull * config.absorbSquish
            } else if (!isOpen && config.bridgeReachCloseDp > 0f && isDropletReady && nextGap > -6f && nextGap < config.bridgeReachCloseDp && p.v < -0.06f) {
                val kiss = sin(
                    clamp((nextGap + 6f) / (config.bridgeReachCloseDp + 6f), 0f, 1f) * PI.toFloat(),
                )
                btnTargetOY = -4.2f * kiss * config.absorbSquish
                btnTargetSY = 1f + 0.12f * kiss * config.absorbSquish
                btnTargetSX = 1f - 0.08f * kiss * config.absorbSquish
            }
        }

        // Filament snap-off impulse on OPEN -> buoyant release + button rebound (latched once per open)
        if (isOpen && !snappedThisOpen && config.bridgeReachOpenDp > 0f &&
            prevGap < config.bridgeReachOpenDp && nextGap >= config.bridgeReachOpenDp
        ) {
            snappedThisOpen = true
            if (config.absorbSquish > 0f) {
                btnOffsetY.v += 52f * config.absorbSquish
                btnScaleY.v -= 2.1f * config.absorbSquish
                btnScaleX.v += 1.7f * config.absorbSquish
            }
            if (config.snapImpulse > 0f) {
                p.v += 0.28f * config.snapImpulse
                sy.v += 0.45f * config.snapImpulse
                sx.v += 0.22f * config.snapImpulse
            }
        }

        // Round droplet docking / absorption on CLOSE -> volume-conserving button squish
        if (!isOpen && !absorbedThisClose && config.absorbSquish > 0f && prevGap >= -8f && nextGap < -8f && p.v < -0.2f) {
            absorbedThisClose = true
            val impact = clamp(abs(p.v) / 2.8f, 0.65f, 1.3f) * config.absorbSquish
            btnScaleX.v += 3.5f * impact
            btnScaleY.v -= 3.1f * impact
            btnOffsetY.v += 46f * impact
        }

        val btnActive = pressed || config.absorbSquish > 0f ||
            btnScaleX.x != 1f || btnScaleX.v != 0f ||
            btnScaleY.x != 1f || btnScaleY.v != 0f ||
            btnOffsetY.x != 0f || btnOffsetY.v != 0f
        if (btnActive) {
            btnScaleX.step(btnTargetSX, config.buttonK, config.buttonC, dt)
            btnScaleY.step(btnTargetSY, config.buttonK, config.buttonC, dt)
            btnOffsetY.step(btnTargetOY, config.buttonK, config.buttonOffsetC, dt)
        }

        if (isPlusButton || config.enableIconAnim || iconAnim.x != 0f || iconAnim.v != 0f) {
            val iconTarget = if (isPlusButton && isOpen) 45f else 0f
            iconAnim.step(iconTarget, config.iconK, config.iconC, dt)
        }

        prevP = p.x
    }

    fun estimateGapDp(clampedP: Float): Float {
        val dropletD = buttonRadiusDp * DROPLET_DIAMETER_RATIO
        val closedGap = -(buttonRadiusDp + dropletD * 0.5f)
        return lerp(closedGap, config.restGapDp, evalLift(clampedP))
    }

    fun snapshot(): DropletFrameSnapshot {
        val clampedP = max(0f, if (p.x.isFinite()) p.x else 0f)
        val panelSettled = isPanelSettled()
        val settled = isSettled()
        return DropletFrameSnapshot(
            p = clampedP,
            sx = clamp(sx.x, 0f, 1.12f),
            sy = clamp(sy.x, 0f, 1.12f),
            btnScaleX = clamp(btnScaleX.x, 0.78f, 1.28f),
            btnScaleY = clamp(btnScaleY.x, 0.78f, 1.28f),
            btnOffsetYDp = clamp(btnOffsetY.x, -7f, 7f),
            iconAnim = if (iconAnim.x.isFinite()) iconAnim.x else 0f,
            isOpen = isOpen,
            isSettled = settled,
            isVisible = isOpen || clampedP > VISIBLE_THRESHOLD || !panelSettled,
            isPanelSettled = panelSettled,
        )
    }

    /**
     * Evaluates pure-round droplet & panel silhouette geometry in local panel pixel coordinates.
     *
     * @param targetW Full resting panel width in px.
     * @param targetH Full resting panel height in px.
     * @param targetCornerR Resting panel corner radius in px.
     * @param density Screen density (`px / dp`).
     * @param anchorPivotX Normalized horizontal anchor position (`0f..1f`) of the trigger button
     *   relative to the full open panel width.
     * @param anchorBelowGapPx Actual resting visual vertical gap (px) between panel bottom and
     *   trigger button top edge.
     */
    fun computeGeometry(
        targetW: Float,
        targetH: Float,
        targetCornerR: Float,
        density: Float,
        anchorPivotX: Float = 0.5f,
        anchorBelowGapPx: Float = config.restGapDp * density,
        measuredButtonCenterXPx: Float? = null,
        measuredButtonCenterYPx: Float? = null,
        measuredButtonRadiusPx: Float? = null,
        direction: DropletExpandDirection = DropletExpandDirection.UP,
    ): DropletPanelGeometry = computeGeometryFromSnapshot(
        snapshot = snapshot(),
        config = config,
        buttonRadiusDp = buttonRadiusDp,
        targetW = targetW,
        targetH = targetH,
        targetCornerR = targetCornerR,
        density = density,
        anchorPivotX = anchorPivotX,
        anchorBelowGapPx = anchorBelowGapPx,
        measuredButtonCenterXPx = measuredButtonCenterXPx,
        measuredButtonCenterYPx = measuredButtonCenterYPx,
        measuredButtonRadiusPx = measuredButtonRadiusPx,
        direction = direction,
    )

    companion object {
        const val MAX_RAW_DT_SECONDS: Float = 0.05f
        const val MAX_SUBSTEP_DT_SECONDS: Float = 1f / 240f
        const val DROPLET_DIAMETER_RATIO: Float = 1.72f
        const val VISIBLE_THRESHOLD: Float = 0.004f
        private const val PRESSED_BTN_SCALE_X: Float = 1.06f
        private const val PRESSED_BTN_SCALE_Y: Float = 0.91f
        private const val PRESSED_BTN_OFFSET_Y_DP: Float = 1.4f

        fun evalLift(p: Float): Float = when {
            !p.isFinite() || p <= 0f -> 0f
            p <= 1f -> 1f - (1f - p).pow(1.65f)
            else -> {
                val over = p - 1f
                1f + 0.65f * over * (over / (over + 0.015f))
            }
        }

        fun clamp(v: Float, lo: Float, hi: Float): Float {
            if (!v.isFinite()) return lo
            return max(lo, min(hi, v))
        }

        fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

        fun smoothstep(e0: Float, e1: Float, x: Float): Float {
            if (e0 == e1) return if (x < e0) 0f else 1f
            val t = clamp((x - e0) / (e1 - e0), 0f, 1f)
            return t * t * (3f - 2f * t)
        }

        fun computeGeometryFromSnapshot(
            snapshot: DropletFrameSnapshot,
            config: DropletAdhesionConfig = DropletAdhesionConfig.Default,
            buttonRadiusDp: Float = 19f,
            targetW: Float,
            targetH: Float,
            targetCornerR: Float,
            density: Float,
            anchorPivotX: Float = 0.5f,
            anchorBelowGapPx: Float = config.restGapDp * density,
            measuredButtonCenterXPx: Float? = null,
            measuredButtonCenterYPx: Float? = null,
            measuredButtonRadiusPx: Float? = null,
            direction: DropletExpandDirection = DropletExpandDirection.UP,
        ): DropletPanelGeometry {
            val safeW = if (targetW.isFinite()) targetW.coerceAtLeast(1f) else 1f
            val safeH = if (targetH.isFinite()) targetH.coerceAtLeast(1f) else 1f
            val safeDensity = if (density.isFinite()) density.coerceAtLeast(0.5f) else 1f
            val safeTargetCornerR = if (targetCornerR.isFinite()) targetCornerR.coerceAtLeast(0f) else 0f
            val safeAnchorBelowGapPx = if (anchorBelowGapPx.isFinite()) anchorBelowGapPx else config.restGapDp * safeDensity
            val safeMeasuredBx = measuredButtonCenterXPx?.takeIf { it.isFinite() }
            val safeMeasuredBy = measuredButtonCenterYPx?.takeIf { it.isFinite() }
            val safeMeasuredR = measuredButtonRadiusPx?.takeIf { it.isFinite() }
            val isDown = direction == DropletExpandDirection.DOWN

            val btnR = (safeMeasuredR ?: (buttonRadiusDp * safeDensity)).coerceAtLeast(8f * safeDensity)
            val dropletDiameter = min(btnR * DROPLET_DIAMETER_RATIO, min(safeW, safeH) * 0.96f)
            val bx = safeMeasuredBx ?: (clamp(anchorPivotX, 0f, 1f) * safeW)
            val by = safeMeasuredBy ?: if (isDown) {
                -(safeAnchorBelowGapPx + btnR)
            } else {
                safeH + safeAnchorBelowGapPx + btnR
            }
            val effectiveRestGapPx = if (isDown) {
                (-(by + btnR)).coerceAtLeast(4f * safeDensity)
            } else {
                ((by - btnR) - safeH).coerceAtLeast(4f * safeDensity)
            }

            val p = if (snapshot.p.isFinite()) max(0f, snapshot.p) else 0f
            val sRaw = clamp((snapshot.sx + snapshot.sy) * 0.5f, 0f, 1.06f)
            val sUnit = clamp(sRaw, 0f, 1f)

            val rxB = btnR * clamp(snapshot.btnScaleX, 0.78f, 1.28f)
            val ryB = btnR * clamp(snapshot.btnScaleY, 0.78f, 1.28f)
            val safeBtnOffsetY = clamp(snapshot.btnOffsetYDp, -7f, 7f)
            val btnCy = if (isDown) {
                by - safeBtnOffsetY * safeDensity
            } else {
                by + safeBtnOffsetY * safeDensity
            }

            // Strictly monotonic width/height morph (zero wriggling on wide panels)
            val wExp = if (safeW > safeH) 1.28f else 1.0f
            val hExp = if (safeH > safeW) 1.28f else 1.0f
            val overshootW = if (sRaw > 1f) 1f + (sRaw - 1f) * 0.45f else 1f
            val overshootH = if (sRaw > 1f) 1f + (sRaw - 1f) * 0.55f else 1f
            val pw = lerp(dropletDiameter, safeW, sUnit.pow(wExp)) * overshootW
            val ph = lerp(dropletDiameter, safeH, sUnit.pow(hExp)) * overshootH

            val hasBridge = config.bridgeReachOpenDp > 0f || config.bridgeReachCloseDp > 0f
            val activeBridgeReachDp = if (snapshot.isOpen) config.bridgeReachOpenDp else config.bridgeReachCloseDp
            val hasActiveBridge = activeBridgeReachDp > 0f
            val py: Float
            val gapPx: Float
            if (isDown) {
                val openTopY = 0f
                val closedTopY = if (hasBridge || safeMeasuredBy != null) {
                    by - dropletDiameter * 0.5f
                } else {
                    0f
                }
                py = lerp(closedTopY, openTopY, evalLift(p))
                gapPx = py - (btnCy + ryB)
            } else {
                val openBottomY = safeH
                val closedBottomY = if (hasBridge || safeMeasuredBy != null) {
                    by + dropletDiameter * 0.5f
                } else {
                    safeH
                }
                val panelBottomY = lerp(closedBottomY, openBottomY, evalLift(p))
                py = panelBottomY - ph
                gapPx = (btnCy - ryB) - panelBottomY
            }

            val startLeft = clamp(bx - dropletDiameter * 0.5f, 0f, max(0f, safeW - dropletDiameter))
            val anchorFrac = if (safeW > dropletDiameter + 0.5f) {
                clamp(startLeft / (safeW - dropletDiameter), 0f, 1f)
            } else {
                0.5f
            }
            val px = anchorFrac * (safeW - pw)
            val cx = px + pw * 0.5f

            val visible = p > VISIBLE_THRESHOLD
            val maxR = min(pw, ph) * 0.5f
            val cornerMorph = smoothstep(0.35f, 0.92f, sUnit)
            val cornerR = clamp(lerp(maxR, safeTargetCornerR.coerceAtMost(maxR), cornerMorph), min(2f, maxR), maxR)

            val bridgeReachRatio = activeBridgeReachDp / config.restGapDp.coerceAtLeast(1f)
            val maxBridgeGapPx = if (hasActiveBridge) {
                min(
                    activeBridgeReachDp * safeDensity,
                    effectiveRestGapPx * bridgeReachRatio.coerceAtMost(0.92f),
                ).coerceAtLeast(4f * safeDensity)
            } else {
                0f
            }

            val isBridged = hasActiveBridge && visible && p > 0.03f && gapPx < maxBridgeGapPx
            val rawBridgeT = if (isBridged) {
                clamp(1f - max(gapPx, -12f * safeDensity) / maxBridgeGapPx, 0f, 1f)
            } else {
                0f
            }
            val bridgeStrength = rawBridgeT * rawBridgeT * (3f - 2f * rawBridgeT)

            val flatHalf = max(0f, pw * 0.5f - cornerR)
            val ax = clamp(bx, cx - flatHalf, cx + flatHalf)

            // Single continuous phase-coupled visibility/scale curve: eliminates mid-flight
            // interrupt alpha/scale pops while still fading content cleanly ahead of close docking.
            val contentProgress = clamp(p * 0.55f + sUnit * 0.45f, 0f, 1f)
            val contentAlpha = smoothstep(0.28f, 0.80f, contentProgress)
            val contentScale = lerp(0.86f, 1f, smoothstep(0.22f, 0.94f, contentProgress))

            val shadowAlpha = smoothstep(0.12f, 0.68f, p)
            val sheenAlpha = smoothstep(0.36f, 0.88f, p) * 0.78f
            val settledOpen = snapshot.isOpen && snapshot.isPanelSettled

            return DropletPanelGeometry(
                leftPx = px,
                topPx = py,
                widthPx = pw,
                heightPx = ph,
                cornerRadiusPx = cornerR,
                gapPx = gapPx,
                maxBridgeGapPx = maxBridgeGapPx,
                anchorXPx = ax,
                anchorFractionX = anchorFrac,
                buttonCenterXPx = bx,
                buttonCenterYPx = btnCy,
                buttonRxPx = rxB,
                buttonRyPx = ryB,
                bridgeStrength = bridgeStrength,
                isBridged = isBridged && bridgeStrength > 0.01f,
                contentAlpha = contentAlpha,
                contentScale = contentScale,
                shadowAlpha = shadowAlpha,
                sheenAlpha = sheenAlpha,
                visible = visible,
                settledOpen = settledOpen,
                direction = direction,
            )
        }
    }
}

/**
 * Pure Kotlin cubic-Bezier control points for a C1-continuous concave catenoid liquid bridge.
 * Platform-independent (no native Skia/Android `Path` dependency) so it can be unit-tested
 * directly in `:shared:commonTest`.
 */
@Immutable
data class CatenoidBridgeSpec(
    val tlX: Float,
    val trX: Float,
    val topY: Float,
    val wlX: Float,
    val wrX: Float,
    val waistY: Float,
    val blX: Float,
    val brX: Float,
    val botY: Float,
    val c1x: Float,
    val c1y: Float,
    val c2x: Float,
    val c2y: Float,
    val c3x: Float,
    val c3y: Float,
    val c4x: Float,
    val c4y: Float,
    val c5x: Float,
    val c5y: Float,
    val c6x: Float,
    val c6y: Float,
    val c7x: Float,
    val c7y: Float,
    val c8x: Float,
    val c8y: Float,
)

/**
 * Builds the C1-continuous concave cubic-Bezier catenoid liquid bridge connecting a
 * morphing panel/droplet underside to its circular trigger button.
 */
object DropletBridgePathBuilder {

    fun computeCatenoidBridgeSpec(
        geometry: DropletPanelGeometry,
        isClosing: Boolean,
        density: Float,
        flatTopAnchor: Boolean = false,
    ): CatenoidBridgeSpec? {
        if (!geometry.isBridged || !(geometry.bridgeStrength > 0.01f)) return null

        val s = DropletAdhesionEngine.clamp(geometry.bridgeStrength, 0f, 1f)
        val safeDensity = if (density.isFinite()) density.coerceAtLeast(0.5f) else 1f
        val ax = geometry.anchorXPx
        val panelW = geometry.widthPx
        val bx = geometry.buttonCenterXPx
        val by = geometry.buttonCenterYPx
        val rxB = geometry.buttonRxPx
        val ryB = geometry.buttonRyPx

        if (geometry.direction == DropletExpandDirection.DOWN) {
            // Vertical mirror for top-header buttons: button sits ABOVE the panel (`by < topPx`)
            val btnBotY = by + ryB
            val panelTopY = geometry.topPx
            val maxPanelHalf = max(8f * safeDensity, min(panelW * 0.38f, 25f * safeDensity))
            val panelHalf = DropletAdhesionEngine.lerp(2.6f * safeDensity, maxPanelHalf, s.pow(0.62f))
            val panelInset = DropletAdhesionEngine.lerp(2.0f * safeDensity, 6.5f * safeDensity, s)
            val panelAttachY = max(panelTopY + panelInset, btnBotY + 3f * safeDensity)

            val btnLeftX: Float
            val btnRightX: Float
            val btnAttachY: Float
            val tanX: Float
            val tanY: Float
            if (flatTopAnchor) {
                val botHalf = DropletAdhesionEngine.lerp(5f * safeDensity, 28f * safeDensity, s.pow(0.66f))
                btnLeftX = bx - botHalf
                btnRightX = bx + botHalf
                btnAttachY = min(btnBotY - 1.5f * safeDensity, panelAttachY - 5f * safeDensity)
                tanX = 0.9967949f
                tanY = 0.08f
            } else {
                val phi = DropletAdhesionEngine.lerp(0.16f, if (isClosing) 1.04f else 0.96f, s.pow(0.68f))
                val sinP = sin(phi)
                val cosP = cos(phi)
                val txRaw = rxB * cosP
                val tyRaw = ryB * sinP
                val tLen = hypot(txRaw.toDouble(), tyRaw.toDouble()).toFloat().coerceAtLeast(1e-4f)
                tanX = txRaw / tLen
                tanY = tyRaw / tLen
                btnLeftX = bx - rxB * sinP
                btnRightX = bx + rxB * sinP
                btnAttachY = min(by + ryB * cosP, panelAttachY - 6f * safeDensity)
            }

            val pLeftX = ax - panelHalf
            val pRightX = ax + panelHalf
            val waistBias = if (isClosing) 0.56f else 0.46f
            val my = DropletAdhesionEngine.lerp(max(panelTopY, btnBotY), min(btnBotY, panelAttachY - 3f * safeDensity), waistBias)
            val safeMy = DropletAdhesionEngine.clamp(my, btnAttachY + 2f * safeDensity, panelAttachY - 2f * safeDensity)
            val mx = DropletAdhesionEngine.lerp(ax, bx, waistBias)

            val waistFactor = s.pow(1.08f)
            val waistHalf = panelHalf * (0.05f + 0.56f * waistFactor)
            val wlX = mx - waistHalf
            val wrX = mx + waistHalf

            val dyBtn = max(1.5f * safeDensity, safeMy - btnAttachY)
            val dyPanel = max(1.5f * safeDensity, panelAttachY - safeMy)
            val maxHorizontalHandle = ((btnRightX - btnLeftX) * 0.45f) / tanX.coerceAtLeast(0.15f)
            val hBtn = min(min(dyBtn * 0.68f, rxB * 0.56f), maxHorizontalHandle)

            // Trace from button lower arc -> waist -> panel upper edge -> back up to button
            val c1x = min(btnLeftX + tanX * hBtn, bx)
            val c1y = btnAttachY + tanY * hBtn
            val c2x = wlX
            val c2y = safeMy - dyBtn * 0.50f

            val c3x = wlX
            val c3y = panelAttachY - dyPanel * 0.54f
            val c4x = pLeftX + (wlX - pLeftX) * 0.60f
            val c4y = panelAttachY - dyPanel * 0.04f

            val c5x = pRightX - (pRightX - wrX) * 0.60f
            val c5y = panelAttachY - dyPanel * 0.04f
            val c6x = wrX
            val c6y = panelAttachY - dyPanel * 0.54f

            val c7x = wrX
            val c7y = safeMy - dyBtn * 0.50f
            val c8x = max(btnRightX - tanX * hBtn, bx)
            val c8y = btnAttachY + tanY * hBtn

            return CatenoidBridgeSpec(
                tlX = btnLeftX,
                trX = btnRightX,
                topY = btnAttachY,
                wlX = wlX,
                wrX = wrX,
                waistY = safeMy,
                blX = pLeftX,
                brX = pRightX,
                botY = panelAttachY,
                c1x = c1x,
                c1y = c1y,
                c2x = c2x,
                c2y = c2y,
                c3x = c3x,
                c3y = c3y,
                c4x = c4x,
                c4y = c4y,
                c5x = c5x,
                c5y = c5y,
                c6x = c6x,
                c6y = c6y,
                c7x = c7x,
                c7y = c7y,
                c8x = c8x,
                c8y = c8y,
            )
        }

        val panelBottomY = geometry.bottomPx

        val btnTopY = by - ryB
        val maxTopHalf = max(8f * safeDensity, min(panelW * 0.38f, 25f * safeDensity))
        val topHalf = DropletAdhesionEngine.lerp(2.6f * safeDensity, maxTopHalf, s.pow(0.62f))
        val topInset = DropletAdhesionEngine.lerp(2.0f * safeDensity, 6.5f * safeDensity, s)
        val topY = min(panelBottomY - topInset, btnTopY - 3f * safeDensity)

        val blX: Float
        val brX: Float
        val blY: Float
        val brY: Float
        val tanX: Float
        val tanY: Float
        if (flatTopAnchor) {
            // Flat horizontal glass top rim (composer input pill): flare cleanly along the top edge
            // without stabbing downward over the input text field!
            val botHalf = DropletAdhesionEngine.lerp(5f * safeDensity, 28f * safeDensity, s.pow(0.66f))
            blX = bx - botHalf
            brX = bx + botHalf
            blY = max(btnTopY + 1.5f * safeDensity, topY + 5f * safeDensity)
            brY = blY
            // Tangent flares horizontally along the flat glass rim
            tanX = 0.9967949f
            tanY = 0.08f
        } else {
            val phi = DropletAdhesionEngine.lerp(0.16f, if (isClosing) 1.04f else 0.96f, s.pow(0.68f))
            val sinP = sin(phi)
            val cosP = cos(phi)
            val txRaw = rxB * cosP
            val tyRaw = ryB * sinP
            val tLen = hypot(txRaw.toDouble(), tyRaw.toDouble()).toFloat().coerceAtLeast(1e-4f)
            tanX = txRaw / tLen
            tanY = tyRaw / tLen
            blX = bx - rxB * sinP
            blY = max(by - ryB * cosP, topY + 6f * safeDensity)
            brX = bx + rxB * sinP
            brY = blY
        }

        val tlX = ax - topHalf
        val trX = ax + topHalf

        val waistBias = if (isClosing) 0.56f else 0.46f
        val my = DropletAdhesionEngine.lerp(min(panelBottomY, btnTopY), max(btnTopY, topY + 3f * safeDensity), waistBias)
        val safeMy = DropletAdhesionEngine.clamp(my, topY + 2f * safeDensity, blY - 2f * safeDensity)
        val mx = DropletAdhesionEngine.lerp(ax, bx, waistBias)

        val waistFactor = s.pow(1.08f)
        val waistHalf = topHalf * (0.05f + 0.56f * waistFactor)
        val wlX = mx - waistHalf
        val wrX = mx + waistHalf

        val dyTop = max(1.5f * safeDensity, safeMy - topY)
        val dyBot = max(1.5f * safeDensity, blY - safeMy)
        val maxHorizontalHandle = ((brX - blX) * 0.45f) / tanX.coerceAtLeast(0.15f)
        val hBot = min(min(dyBot * 0.68f, rxB * 0.56f), maxHorizontalHandle)

        val c1x = tlX + (wlX - tlX) * 0.60f
        val c1y = topY + dyTop * 0.04f
        val c2x = wlX
        val c2y = topY + dyTop * 0.54f

        val c3x = wlX
        val c3y = safeMy + dyBot * 0.50f
        val c4x = min(blX + tanX * hBot, bx)
        val c4y = blY - tanY * hBot

        val c5x = max(brX - tanX * hBot, bx)
        val c5y = brY - tanY * hBot
        val c6x = wrX
        val c6y = safeMy + dyBot * 0.50f

        val c7x = wrX
        val c7y = topY + dyTop * 0.54f
        val c8x = trX - (trX - wrX) * 0.60f
        val c8y = topY + dyTop * 0.04f

        return CatenoidBridgeSpec(
            tlX = tlX,
            trX = trX,
            topY = topY,
            wlX = wlX,
            wrX = wrX,
            waistY = safeMy,
            blX = blX,
            brX = brX,
            botY = blY,
            c1x = c1x,
            c1y = c1y,
            c2x = c2x,
            c2y = c2y,
            c3x = c3x,
            c3y = c3y,
            c4x = c4x,
            c4y = c4y,
            c5x = c5x,
            c5y = c5y,
            c6x = c6x,
            c6y = c6y,
            c7x = c7x,
            c7y = c7y,
            c8x = c8x,
            c8y = c8y,
        )
    }

    fun buildCatenoidBridgePath(
        geometry: DropletPanelGeometry,
        isClosing: Boolean,
        density: Float,
        targetPath: Path = Path(),
        flatTopAnchor: Boolean = false,
    ): Boolean {
        targetPath.reset()
        val spec = computeCatenoidBridgeSpec(geometry, isClosing, density, flatTopAnchor = flatTopAnchor) ?: return false
        targetPath.moveTo(spec.tlX, spec.topY)
        targetPath.cubicTo(spec.c1x, spec.c1y, spec.c2x, spec.c2y, spec.wlX, spec.waistY)
        targetPath.cubicTo(spec.c3x, spec.c3y, spec.c4x, spec.c4y, spec.blX, spec.botY)
        targetPath.lineTo(spec.brX, spec.botY)
        targetPath.cubicTo(spec.c5x, spec.c5y, spec.c6x, spec.c6y, spec.wrX, spec.waistY)
        targetPath.cubicTo(spec.c7x, spec.c7y, spec.c8x, spec.c8y, spec.trX, spec.topY)
        targetPath.close()
        return true
    }
}
