// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ui.animation.DropletAdhesionConfig
import im.yunluo7.hikaria.ui.animation.DropletAdhesionEngine
import im.yunluo7.hikaria.ui.animation.DropletBridgePathBuilder
import im.yunluo7.hikaria.ui.animation.DropletExpandDirection
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DropletAdhesionPhysicsTest {

    @Test
    fun openAndCloseDurationAreSymmetricAndSettleCleanly() {
        val engine = DropletAdhesionEngine(isPlusButton = true, initialOpen = false)
        engine.setTarget(true)

        val dt = 1f / 120f
        var openReachMs = -1f
        var maxP = 0f
        var sawOpenBridge = false
        for (frame in 1..180) {
            val active = engine.step(dt)
            val snap = engine.snapshot()
            val geom = engine.computeGeometry(
                targetW = 274f,
                targetH = 174f,
                targetCornerR = 22f,
                density = 1f,
                anchorPivotX = 0.84f,
            )
            if (geom.isBridged) sawOpenBridge = true
            if (snap.p > maxP) maxP = snap.p
            if (openReachMs < 0f && snap.p >= 0.96f && snap.sx >= 0.92f && snap.sy >= 0.92f) {
                openReachMs = frame * dt * 1000f
            }
            if (!active) break
        }

        assertTrue(sawOpenBridge, "Opening droplet should form a liquid bridge before detaching")
        assertTrue(openReachMs in 200f..310f, "Expected open pacing near ~250ms, got ${openReachMs}ms")
        assertTrue(maxP in 1.01f..1.08f, "Expected restrained buoyant overshoot (~3.5%), got $maxP")
        assertTrue(engine.isSettled(), "Open spring should settle cleanly to zero-idle state")
        assertTrue(abs(engine.iconAnim.x - 45f) < 0.5f, "Plus icon should settle at 45 degrees")

        // Now close and verify matched symmetry + button absorption recoil + magnetic bridge
        engine.setTarget(false)
        var closeDockMs = -1f
        var sawCloseBridge = false
        var sawButtonAbsorptionSwell = false
        for (frame in 1..180) {
            val active = engine.step(dt)
            val snap = engine.snapshot()
            val geom = engine.computeGeometry(
                targetW = 274f,
                targetH = 174f,
                targetCornerR = 22f,
                density = 1f,
                anchorPivotX = 0.84f,
            )
            if (geom.isBridged) sawCloseBridge = true
            if (snap.btnScaleX > 1.03f && snap.btnScaleY < 0.97f) {
                sawButtonAbsorptionSwell = true
            }
            if (closeDockMs < 0f && snap.p <= 0.04f) {
                closeDockMs = frame * dt * 1000f
            }
            if (!active) break
        }

        assertTrue(sawCloseBridge, "Closing droplet should engage the magnetic liquid bridge")
        assertTrue(sawButtonAbsorptionSwell, "Docking droplet should induce volume-conserving button recoil")
        assertTrue(closeDockMs in 200f..310f, "Expected close pacing near ~245ms, got ${closeDockMs}ms")
        assertTrue(abs(openReachMs - closeDockMs) <= 60f, "Open ($openReachMs) and close ($closeDockMs) should be symmetric")
        assertTrue(engine.isSettled(), "Close spring should settle cleanly to zero-idle state")
    }

    @Test
    fun dropletRemainsPurelyRoundAcrossBothOpenAndCloseBridgePhases() {
        val engine = DropletAdhesionEngine(initialOpen = false)
        engine.setTarget(true)
        val dt = 1f / 120f

        var checkedOpenFrames = 0
        for (frame in 1..120) {
            engine.step(dt)
            val geom = engine.computeGeometry(
                targetW = 274f,
                targetH = 174f,
                targetCornerR = 22f,
                density = 1f,
                anchorPivotX = 0.84f,
            )
            if (geom.isBridged && engine.p.x in 0.15f..0.75f) {
                val aspect = geom.widthPx / geom.heightPx
                val maxR = minOf(geom.widthPx, geom.heightPx) * 0.5f
                assertTrue(aspect in 0.94f..1.08f, "Open bridged droplet should be ~1:1 round, got aspect=$aspect")
                assertTrue(geom.cornerRadiusPx >= maxR * 0.95f, "Open bridged droplet should use full circular corner radius")
                checkedOpenFrames += 1
            }
        }
        assertTrue(checkedOpenFrames >= 5, "Expected multiple open bridge frames, got $checkedOpenFrames")

        engine.setTarget(false)
        var checkedCloseFrames = 0
        for (frame in 1..120) {
            engine.step(dt)
            val geom = engine.computeGeometry(
                targetW = 274f,
                targetH = 174f,
                targetCornerR = 22f,
                density = 1f,
                anchorPivotX = 0.84f,
            )
            if (geom.isBridged && engine.p.x in 0.08f..0.48f) {
                val aspect = geom.widthPx / geom.heightPx
                val maxR = minOf(geom.widthPx, geom.heightPx) * 0.5f
                assertTrue(aspect in 0.94f..1.08f, "Close bridged droplet should be ~1:1 round, got aspect=$aspect")
                assertTrue(geom.cornerRadiusPx >= maxR * 0.95f, "Close bridged droplet should use full circular corner radius")
                checkedCloseFrames += 1
            }
        }
        assertTrue(checkedCloseFrames >= 5, "Expected multiple close bridge frames, got $checkedCloseFrames")
    }

    @Test
    fun midFlightInterruptPreservesContinuousPositionAndVelocity() {
        val engine = DropletAdhesionEngine(initialOpen = false)
        engine.setTarget(true)
        val dt = 1f / 120f

        // Advance mid-open (~100ms)
        repeat(12) { engine.step(dt) }
        val pBeforeReverse = engine.p.x
        val vBeforeReverse = engine.p.v
        assertTrue(pBeforeReverse in 0.25f..0.85f)
        assertTrue(vBeforeReverse > 0.5f)

        // Reverse immediately mid-flight -> zero position/velocity reset!
        engine.setTarget(false)
        assertTrue(abs(engine.p.x - pBeforeReverse) < 0.0001f)
        assertTrue(abs(engine.p.v - vBeforeReverse) < 0.0001f)

        // Step smoothly back to closed
        for (i in 1..200) {
            if (!engine.step(dt)) break
        }
        assertTrue(engine.isSettled())
        assertFalse(engine.isOpen)
        assertTrue(engine.p.x == 0f)
    }

    @Test
    fun catenoidBridgeSpecProducesSymmetricConcaveWaistWhenBridgedAndClearsWhenDetached() {
        val engine = DropletAdhesionEngine(initialOpen = false)
        engine.setTarget(true)
        val dt = 1f / 120f

        var builtSpec = false
        for (i in 1..60) {
            engine.step(dt)
            val geom = engine.computeGeometry(
                targetW = 240f,
                targetH = 140f,
                targetCornerR = 22f,
                density = 2f,
                anchorPivotX = 0.84f,
            )
            if (geom.isBridged) {
                val spec = DropletBridgePathBuilder.computeCatenoidBridgeSpec(geom, isClosing = false, density = 2f)
                assertNotNull(spec, "Expected non-null catenoid bridge spec during droplet launch")
                assertTrue(spec.trX > spec.tlX, "Bridge top width should be positive")
                assertTrue(spec.wrX > spec.wlX, "Bridge waist width should be positive")
                assertTrue(spec.wrX - spec.wlX < spec.trX - spec.tlX, "Catenoid waist should be concave (narrower than top root)")
                assertTrue(spec.waistY > spec.topY && spec.waistY < spec.botY, "Waist should lie strictly between droplet and button")
                builtSpec = true
                break
            }
        }
        assertTrue(builtSpec, "Expected non-empty catenoid bridge spec during droplet launch")

        // When settled open, bridge must detach cleanly
        engine.snapTo(true)
        val settledGeom = engine.computeGeometry(
            targetW = 240f,
            targetH = 140f,
            targetCornerR = 22f,
            density = 2f,
            anchorPivotX = 0.84f,
        )
        assertFalse(settledGeom.isBridged)
        assertNull(DropletBridgePathBuilder.computeCatenoidBridgeSpec(settledGeom, isClosing = false, density = 2f))
        assertTrue(DropletAdhesionConfig.Default.bridgeReachOpenDp < DropletAdhesionConfig.Default.restGapDp)
    }

    @Test
    fun edgeAnchoredPanelsSpawnDirectlyAboveButtonAndExpandMonotonicallyWithoutWriggling() {
        val dt = 1f / 120f

        // 1. Far-left emoji button (bx = 31px on a 620x360 panel) -> rises straight UP, expands UP & RIGHT
        val leftEngine = DropletAdhesionEngine(initialOpen = false)
        leftEngine.setTarget(true)
        var prevW = 0f
        var prevH = 0f
        var checkedStart = false
        for (i in 1..90) {
            leftEngine.step(dt)
            val g = leftEngine.computeGeometry(
                targetW = 620f,
                targetH = 360f,
                targetCornerR = 20f,
                density = 1f,
                measuredButtonCenterXPx = 31f,
                measuredButtonCenterYPx = 392f,
                measuredButtonRadiusPx = 19f,
            )
            if (i == 4) {
                assertTrue(abs(g.centerXPx - 31f) < 1f, "Far-left droplet must spawn dead-center over button x=31, got ${g.centerXPx}")
                checkedStart = true
            }
            if (leftEngine.sx.x <= 1f) {
                assertTrue(g.widthPx >= prevW - 0.5f, "Width must expand monotonically without wriggling")
                assertTrue(g.heightPx >= prevH - 0.5f, "Height must expand monotonically without wriggling")
                assertTrue(g.leftPx <= 31f && g.leftPx >= -1f, "Left edge should stay anchored near button while expanding right")
            }
            prevW = g.widthPx
            prevH = g.heightPx
        }
        assertTrue(checkedStart)

        // 2. Far-right plus button (bx = 208px on a 248x172 panel) -> rises straight UP, expands UP & LEFT
        val rightEngine = DropletAdhesionEngine(isPlusButton = true, initialOpen = false)
        rightEngine.setTarget(true)
        prevW = 0f
        prevH = 0f
        var checkedRightStart = false
        for (i in 1..90) {
            rightEngine.step(dt)
            val g = rightEngine.computeGeometry(
                targetW = 248f,
                targetH = 172f,
                targetCornerR = 20f,
                density = 1f,
                measuredButtonCenterXPx = 208f,
                measuredButtonCenterYPx = 204f,
                measuredButtonRadiusPx = 19f,
            )
            if (i == 4) {
                assertTrue(abs(g.centerXPx - 208f) < 1f, "Far-right droplet must spawn dead-center over button x=208, got ${g.centerXPx}")
                checkedRightStart = true
            }
            if (rightEngine.sx.x <= 1f) {
                assertTrue(g.widthPx >= prevW - 0.5f, "Right-anchored width must expand monotonically")
                assertTrue(g.heightPx >= prevH - 0.5f, "Right-anchored height must expand monotonically")
                assertTrue(g.leftPx + g.widthPx >= 208f && g.leftPx + g.widthPx <= 249f, "Right edge should stay anchored near button while expanding left")
            }
            prevW = g.widthPx
            prevH = g.heightPx
        }
        assertTrue(checkedRightStart)
    }

    @Test
    fun flatTopAnchorBridgeFlaresAlongTopRimWithoutStabbingIntoInputField() {
        val engine = DropletAdhesionEngine(initialOpen = false)
        engine.setTarget(true)
        val dt = 1f / 120f

        var checked = false
        for (i in 1..60) {
            engine.step(dt)
            val geom = engine.computeGeometry(
                targetW = 600f,
                targetH = 48f,
                targetCornerR = 20f,
                density = 1f,
                measuredButtonCenterXPx = 300f,
                measuredButtonCenterYPx = 80f,
                measuredButtonRadiusPx = 23f,
            )
            if (geom.isBridged) {
                val flatSpec = DropletBridgePathBuilder.computeCatenoidBridgeSpec(
                    geometry = geom,
                    isClosing = false,
                    density = 1f,
                    flatTopAnchor = true,
                )
                assertNotNull(flatSpec)
                val inputTopEdge = geom.buttonCenterYPx - geom.buttonRyPx
                assertTrue(
                    flatSpec.botY <= inputTopEdge + 6f,
                    "Flat-top input bar bridge should flare near top rim ($inputTopEdge), got botY=${flatSpec.botY}",
                )
                assertTrue(flatSpec.brX - flatSpec.blX > flatSpec.wrX - flatSpec.wlX)
                checked = true
                break
            }
        }
        assertTrue(checked)
    }

    @Test
    fun topRightHeaderSearchButtonExpandsDownAndLeftMonotonically() {
        val engine = DropletAdhesionEngine(buttonRadiusDp = 16f, initialOpen = false)
        engine.setTarget(true)
        val dt = 1f / 120f

        var prevW = 0f
        var checkedStart = false
        var checkedBridge = false
        for (i in 1..90) {
            engine.step(dt)
            val geom = engine.computeGeometry(
                targetW = 620f,
                targetH = 44f,
                targetCornerR = 12f,
                density = 1f,
                measuredButtonCenterXPx = 556f,
                measuredButtonCenterYPx = -24f,
                measuredButtonRadiusPx = 16f,
                direction = DropletExpandDirection.DOWN,
            )
            if (i == 4) {
                assertTrue(abs(geom.centerXPx - 556f) < 1f, "Top-right search droplet must spawn dead-center on button x=556, got ${geom.centerXPx}")
                assertTrue(geom.topPx < 0f, "Downward droplet should emerge from button above panel (topPx < 0), got ${geom.topPx}")
                checkedStart = true
            }
            if (geom.isBridged) {
                val spec = DropletBridgePathBuilder.computeCatenoidBridgeSpec(geom, isClosing = false, density = 1f)
                assertNotNull(spec)
                assertTrue(spec.waistY > spec.topY && spec.waistY < spec.botY, "Downward bridge waist must sit between button and search bar")
                checkedBridge = true
            }
            if (engine.sx.x <= 1f) {
                assertTrue(geom.widthPx >= prevW - 0.5f, "Downward search bar must expand monotonically without wriggling")
                assertTrue(geom.leftPx + geom.widthPx >= 556f && geom.leftPx + geom.widthPx <= 621f, "Right edge should stay anchored near top-right button while expanding left")
            }
            prevW = geom.widthPx
        }
        assertTrue(checkedStart)
        assertTrue(checkedBridge)
    }

    @Test
    fun pressedHoldSettlesToZeroIdleAndNeverKeepsClosedPanelVisible() {
        val engine = DropletAdhesionEngine(initialOpen = false)
        engine.setPressed(true)
        val dt = 1f / 120f
        var settledWhilePressed = false
        for (i in 1..240) {
            val active = engine.step(dt)
            val snap = engine.snapshot()
            assertFalse(snap.isVisible, "Pressing closed anchor button must never keep closed panel mounted")
            if (!active) {
                settledWhilePressed = true
                break
            }
        }
        assertTrue(settledWhilePressed, "Holding pressed must settle to zero-idle pressed pose instead of spinning forever")
        assertTrue(engine.btnScaleX.x > 1.04f && engine.btnScaleY.x < 0.93f)

        engine.setPressed(false)
        var settledAfterRelease = false
        for (i in 1..240) {
            if (!engine.step(dt)) {
                settledAfterRelease = true
                break
            }
        }
        assertTrue(settledAfterRelease, "Releasing pressed button must settle cleanly back to neutral")
        assertTrue(abs(engine.btnScaleX.x - 1f) < 0.001f && abs(engine.btnScaleY.x - 1f) < 0.001f)
    }

    @Test
    fun contextMenuConfigHasZeroPhantomButtonOrIconTail() {
        val engine = DropletAdhesionEngine(
            config = DropletAdhesionConfig.ContextMenu,
            buttonRadiusDp = 15f,
            isPlusButton = false,
            initialOpen = false,
        )
        engine.setTarget(true)
        val dt = 1f / 120f
        var settledFrame = -1
        for (frame in 1..120) {
            val active = engine.step(dt)
            val snap = engine.snapshot()
            assertTrue(abs(snap.btnScaleX - 1f) < 0.0001f, "ContextMenu must not oscillate btnScaleX")
            assertTrue(abs(snap.btnScaleY - 1f) < 0.0001f, "ContextMenu must not oscillate btnScaleY")
            assertTrue(abs(snap.btnOffsetYDp) < 0.0001f, "ContextMenu must not oscillate btnOffsetY")
            assertTrue(abs(snap.iconAnim) < 0.0001f, "ContextMenu must not oscillate iconAnim")
            if (!active) {
                settledFrame = frame
                break
            }
        }
        assertTrue(settledFrame in 1..90, "ContextMenu should settle quickly without phantom tail, got frame=$settledFrame")
    }

    @Test
    fun catenoidBridgeNeverSelfIntersectsAcrossAllStrengthsDirectionsAndAnchors() {
        val engine = DropletAdhesionEngine(initialOpen = false)
        val strengths = floatArrayOf(0.011f, 0.02f, 0.05f, 0.10f, 0.25f, 0.50f, 0.85f, 1.0f)
        for (dir in DropletExpandDirection.entries) {
            for (flatTop in listOf(false, true)) {
                for (closing in listOf(false, true)) {
                    for (s in strengths) {
                        val geom = engine.computeGeometry(
                            targetW = 400f,
                            targetH = 200f,
                            targetCornerR = 20f,
                            density = 1f,
                            measuredButtonCenterXPx = 200f,
                            measuredButtonCenterYPx = if (dir == DropletExpandDirection.DOWN) -24f else 224f,
                            measuredButtonRadiusPx = if (flatTop) 23f else 19f,
                            direction = dir,
                        ).copy(
                            isBridged = true,
                            bridgeStrength = s,
                            visible = true,
                            settledOpen = false,
                        )
                        val spec = DropletBridgePathBuilder.computeCatenoidBridgeSpec(
                            geometry = geom,
                            isClosing = closing,
                            density = 1f,
                            flatTopAnchor = flatTop,
                        )
                        assertNotNull(spec, "Expected spec for dir=$dir flatTop=$flatTop closing=$closing s=$s")
                        if (dir == DropletExpandDirection.UP) {
                            assertTrue(
                                spec.c4x <= spec.c5x + 0.001f,
                                "UP bridge bowtie self-intersection at s=$s flatTop=$flatTop: c4x=${spec.c4x} > c5x=${spec.c5x}",
                            )
                        } else {
                            assertTrue(
                                spec.c1x <= spec.c8x + 0.001f,
                                "DOWN bridge bowtie self-intersection at s=$s flatTop=$flatTop: c1x=${spec.c1x} > c8x=${spec.c8x}",
                            )
                        }
                        assertTrue(spec.waistY > spec.topY && spec.waistY < spec.botY)
                    }
                }
            }
        }
    }

    @Test
    fun midFlightReverseHasContinuousContentAlphaAndScale() {
        val engine = DropletAdhesionEngine(initialOpen = false)
        engine.setTarget(true)
        val dt = 1f / 120f
        repeat(18) { engine.step(dt) }
        val geomBefore = engine.computeGeometry(
            targetW = 280f,
            targetH = 180f,
            targetCornerR = 20f,
            density = 1f,
        )
        engine.setTarget(false)
        val geomAfter = engine.computeGeometry(
            targetW = 280f,
            targetH = 180f,
            targetCornerR = 20f,
            density = 1f,
        )
        assertTrue(
            abs(geomAfter.contentAlpha - geomBefore.contentAlpha) < 0.001f,
            "Mid-flight reverse must not pop contentAlpha: before=${geomBefore.contentAlpha}, after=${geomAfter.contentAlpha}",
        )
        assertTrue(
            abs(geomAfter.contentScale - geomBefore.contentScale) < 0.001f,
            "Mid-flight reverse must not pop contentScale: before=${geomBefore.contentScale}, after=${geomAfter.contentScale}",
        )
    }

    @Test
    fun evalLiftIsSmoothAndGuardsNaNAndTinyPanels() {
        assertTrue(abs(DropletAdhesionEngine.evalLift(1f) - 1f) < 1e-6f)
        assertTrue(DropletAdhesionEngine.evalLift(Float.NaN) == 0f)
        // Right derivative at p = 1.0 should be near 0 (C1 continuity with left side)
        val eps = 0.0005f
        val rightSlope = (DropletAdhesionEngine.evalLift(1f + eps) - 1f) / eps
        assertTrue(rightSlope < 0.05f, "evalLift should have C1 zero slope at p=1+, got slope=$rightSlope")

        val engine = DropletAdhesionEngine(initialOpen = false)
        engine.setTarget(true)
        engine.step(Float.NaN)
        engine.step(1f / 60f)

        val tinyGeom = engine.computeGeometry(
            targetW = 2f,
            targetH = 2f,
            targetCornerR = 20f,
            density = 1f,
        )
        val maxR = minOf(tinyGeom.widthPx, tinyGeom.heightPx) * 0.5f
        assertTrue(tinyGeom.cornerRadiusPx <= maxR + 0.001f, "Tiny panel cornerR=${tinyGeom.cornerRadiusPx} must not exceed maxR=$maxR")

        val nanGeom = engine.computeGeometry(
            targetW = Float.NaN,
            targetH = Float.NaN,
            targetCornerR = Float.NaN,
            density = Float.NaN,
            anchorPivotX = Float.NaN,
        )
        assertTrue(nanGeom.widthPx.isFinite() && nanGeom.heightPx.isFinite() && nanGeom.cornerRadiusPx.isFinite())
    }

    @Test
    fun refreshRateInvarianceAcross30Hz60Hz120Hz240Hz() {
        val rates = listOf(30f, 60f, 120f, 240f)
        val maxPs = mutableListOf<Float>()
        for (hz in rates) {
            val engine = DropletAdhesionEngine(initialOpen = false)
            engine.setTarget(true)
            val dt = 1f / hz
            var maxP = 0f
            val maxFrames = (hz * 2f).toInt()
            for (i in 1..maxFrames) {
                val active = engine.step(dt)
                if (engine.p.x > maxP) maxP = engine.p.x
                if (!active) break
            }
            assertTrue(engine.isSettled(), "Engine must settle cleanly at ${hz}Hz")
            maxPs += maxP
        }
        val spread = (maxPs.maxOrNull() ?: 0f) - (maxPs.minOrNull() ?: 0f)
        assertTrue(spread < 0.008f, "Overshoot spread across 30..240Hz should be <0.008, got $spread ($maxPs)")
    }

    @Test
    fun classicConfigSettlesSnappilyWithZeroBridgeOrButtonSquishWhilePreservingPlusRotation() {
        val dt = 1f / 120f
        val plusEngine = DropletAdhesionEngine(
            config = DropletAdhesionConfig.Classic,
            isPlusButton = true,
            initialOpen = false,
        )
        plusEngine.setTarget(true)
        var openSettleMs = -1f
        for (frame in 1..120) {
            val active = plusEngine.step(dt)
            val snap = plusEngine.snapshot()
            val geom = plusEngine.computeGeometry(
                targetW = 240f,
                targetH = 140f,
                targetCornerR = 16f,
                density = 1f,
            )
            assertFalse(geom.isBridged, "Classic mode must never form a liquid bridge")
            assertTrue(abs(snap.btnScaleX - 1f) < 0.0001f && abs(snap.btnScaleY - 1f) < 0.0001f)
            assertTrue(abs(snap.btnOffsetYDp) < 0.0001f)
            if (!active) {
                openSettleMs = frame * dt * 1000f
                break
            }
        }
        assertTrue(openSettleMs in 120f..420f, "Classic open should settle cleanly, got ${openSettleMs}ms")
        assertTrue(abs(plusEngine.iconAnim.x - 45f) < 0.5f, "Plus button should still rotate cleanly to 45 deg in Classic mode")

        plusEngine.setTarget(false)
        var visualCloseMs = -1f
        var panelCloseSettleMs = -1f
        var closeSettleMs = -1f
        for (frame in 1..120) {
            val active = plusEngine.step(dt)
            if (visualCloseMs < 0f && plusEngine.p.x <= 0.04f) {
                visualCloseMs = frame * dt * 1000f
            }
            if (panelCloseSettleMs < 0f && plusEngine.isPanelSettled()) {
                panelCloseSettleMs = frame * dt * 1000f
            }
            if (!active) {
                closeSettleMs = frame * dt * 1000f
                break
            }
        }
        assertTrue(visualCloseMs in 80f..220f, "Classic visual close (p<=0.04) should be snappy, got ${visualCloseMs}ms")
        assertTrue(panelCloseSettleMs in 150f..440f, "Classic panel close should settle cleanly, got ${panelCloseSettleMs}ms")
        assertTrue(closeSettleMs in 150f..460f, "Classic full close should settle cleanly, got ${closeSettleMs}ms")
        assertTrue(abs(plusEngine.iconAnim.x) < 0.5f, "Plus button should return to 0 deg on close")
    }
}
