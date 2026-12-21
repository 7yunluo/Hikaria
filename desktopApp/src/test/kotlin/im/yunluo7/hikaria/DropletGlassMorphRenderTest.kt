// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.ContextMenuState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop as kyantLayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop as rememberKyantLayerBackdrop
import im.yunluo7.hikaria.data.ChatWallpaper
import im.yunluo7.hikaria.data.ChatWallpaperType
import im.yunluo7.hikaria.ui.animation.DropletAdhesionConfig
import im.yunluo7.hikaria.ui.animation.DropletAdhesionPanelHost
import im.yunluo7.hikaria.ui.animation.DropletExpandDirection
import im.yunluo7.hikaria.ui.animation.WarmDropletAdhesionPanelHost
import im.yunluo7.hikaria.ui.animation.dropletAnchorButton
import im.yunluo7.hikaria.ui.animation.rememberDropletAdhesionState
import im.yunluo7.hikaria.ui.components.LiuliContextMenuRepresentation
import im.yunluo7.hikaria.ui.liquid.CachedCombinedRegionBackdrop
import im.yunluo7.hikaria.ui.liquid.GlassPanel
import im.yunluo7.hikaria.ui.liquid.GlassPanelRole
import im.yunluo7.hikaria.ui.liquid.LocalBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalLiquidBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalLiquidRootBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalRootBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalWindowSceneBackdrop
import im.yunluo7.hikaria.ui.liquid.WindowSceneBackdropController
import im.yunluo7.hikaria.ui.liquid.chatMessageEdgeBlurOverlay
import im.yunluo7.hikaria.ui.liquid.computePreBlurDownscale
import im.yunluo7.hikaria.ui.liquid.convertBlurRadiusToSigma
import im.yunluo7.hikaria.ui.liquid.rememberSinglePassLayerBackdrop
import im.yunluo7.hikaria.ui.liquid.singlePassLayerBackdrop
import im.yunluo7.hikaria.ui.media.DesktopMediaDecodeClock
import im.yunluo7.hikaria.ui.media.computeAlignedFrameDelayMs
import im.yunluo7.hikaria.ui.theme.GlassMaterialStyle
import im.yunluo7.hikaria.ui.theme.HikariaDesktopTheme
import im.yunluo7.hikaria.ui.theme.LiuliGlassSettings
import im.yunluo7.hikaria.ui.theme.ThemeMode
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop

class DropletGlassMorphRenderTest {

    private fun readPixelArgb(image: Image, x: Int, y: Int): Int {
        val info = ImageInfo(image.width, image.height, ColorType.BGRA_8888, ColorAlphaType.PREMUL)
        val bmp = Bitmap()
        bmp.allocPixels(info)
        check(image.readPixels(bmp, 0, 0)) { "Failed to read pixels from rendered Skia image" }
        return bmp.getColor(x, y)
    }

    private fun runDropletLifecycleCheck(
        materialStyle: GlassMaterialStyle,
        direction: DropletExpandDirection,
    ) {
        var targetOpen by mutableStateOf(false)
        var mountCount = 0
        var disposeCount = 0
        val wallpaper = ChatWallpaper(
            type = ChatWallpaperType.SOLID,
            primaryColor = 0xFF000000.toInt(),
            secondaryColor = 0xFF000000.toInt(),
        )
        val glassSettings = LiuliGlassSettings(
            materialStyle = materialStyle,
            bubbleClear = true,
        )
        val panelAlign = if (direction == DropletExpandDirection.DOWN) Alignment.TopEnd else Alignment.BottomEnd
        val buttonAlign = if (direction == DropletExpandDirection.DOWN) Alignment.TopEnd else Alignment.BottomEnd
        val panelPaddingTop = if (direction == DropletExpandDirection.DOWN) 64.dp else 0.dp
        val panelPaddingBottom = if (direction == DropletExpandDirection.UP) 64.dp else 0.dp

        val scene = ImageComposeScene(
            width = 400,
            height = 360,
            density = Density(1f),
        ) {
            HikariaDesktopTheme(
                themeMode = ThemeMode.DARK,
                liquidGlassEnabled = true,
                wallpaper = wallpaper,
                glassSettings = glassSettings,
            ) {
                val liquidRoot = rememberKyantLayerBackdrop()
                val frostedRoot = rememberLayerBackdrop()
                CompositionLocalProvider(
                    LocalLiquidRootBackdrop provides liquidRoot,
                    LocalLiquidBackdrop provides liquidRoot,
                    LocalRootBackdrop provides frostedRoot,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .kyantLayerBackdrop(liquidRoot)
                                .layerBackdrop(frostedRoot)
                                .background(Color.Black),
                        )

                        val dropletState = rememberDropletAdhesionState(
                            targetOpen = targetOpen,
                            resetKey = "test-room",
                            buttonRadiusDp = 18f,
                        )

                        Box(
                            modifier = Modifier
                                .align(buttonAlign)
                                .padding(12.dp)
                                .size(36.dp)
                                .dropletAnchorButton(dropletState, direction = direction)
                                .background(Color(0xFF0000FF)),
                        )

                        DropletAdhesionPanelHost(
                            state = dropletState,
                            direction = direction,
                            anchorPivotX = 0.90f,
                            panelCornerRadius = 16.dp,
                            modifier = Modifier
                                .align(panelAlign)
                                .padding(
                                    top = panelPaddingTop,
                                    bottom = panelPaddingBottom,
                                    end = 12.dp,
                                ),
                        ) {
                            GlassPanel(
                                role = GlassPanelRole.POPOVER,
                                elevated = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.size(width = 240.dp, height = 140.dp),
                            ) {
                                DisposableEffect(Unit) {
                                    mountCount += 1
                                    onDispose { disposeCount += 1 }
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(16.dp)
                                        .background(Color(0xFFE53935)),
                                )
                            }
                        }
                    }
                }
            }
        }

        try {
            var nowNs = 0L
            val stepNs = 16_000_000L

            // Initial closed frame
            scene.render(nowNs)
            assertEquals("Panel should not mount while closed", 0, mountCount)

            // Open panel and step through opening animation until settled
            targetOpen = true
            var midFlightImg: Image? = null
            var settledImg: Image? = null
            for (i in 1..45) {
                nowNs += stepNs
                val img = scene.render(nowNs)
                if (i == 18) midFlightImg = img
                settledImg = img
            }

            assertEquals(
                "Panel content must mount ONCE and never tear down on open settle ($materialStyle/$direction)",
                1,
                mountCount,
            )
            assertEquals(
                "Panel content must NOT dispose during opening or settle ($materialStyle/$direction)",
                0,
                disposeCount,
            )

            // Sample pixel at the center of the 240x140 panel (x = 400 - 12 - 120 = 268)
            val sampleX = 268
            val sampleY = if (direction == DropletExpandDirection.DOWN) 64 + 70 else 360 - 64 - 70
            val settledColor = readPixelArgb(settledImg!!, sampleX, sampleY)
            val settledRed = (settledColor ushr 16) and 0xFF
            assertTrue(
                "Settled open panel content must be visibly rendered (red=$settledRed, argb=0x${settledColor.toUInt().toString(16)}) for $materialStyle/$direction",
                settledRed > 150,
            )

            // Sample near the anchor corner during mid-flight expansion (right side of panel)
            val anchorSampleX = 340
            val anchorSampleY = if (direction == DropletExpandDirection.DOWN) 64 + 45 else 360 - 64 - 45
            val midColor = readPixelArgb(midFlightImg!!, anchorSampleX, anchorSampleY)
            val midRed = (midColor ushr 16) and 0xFF
            assertTrue(
                "Mid-flight panel must already be visibly animating near anchor (red=$midRed, argb=0x${midColor.toUInt().toString(16)}) for $materialStyle/$direction",
                midRed > 30,
            )

            // Start closing — verify ZERO teardown/remount AND ZERO 1-frame blackout blink on Frame 1!
            targetOpen = false
            nowNs += stepNs
            val closeFrame1 = scene.render(nowNs)
            val closeFrame1Red = (readPixelArgb(closeFrame1, sampleX, sampleY) ushr 16) and 0xFF
            assertTrue(
                "Close Frame 1 must NOT blink/blackout to alpha=0 (red=$closeFrame1Red) for $materialStyle/$direction",
                closeFrame1Red > 140,
            )
            for (i in 2..5) {
                nowNs += stepNs
                scene.render(nowNs)
            }
            assertEquals(
                "Panel content must NOT tear down or remount when closing starts ($materialStyle/$direction)",
                1,
                mountCount,
            )
            assertEquals(
                "Panel content must remain mounted while closing animation runs ($materialStyle/$direction)",
                0,
                disposeCount,
            )

            // Finish closing — verify it cleanly unmounts and canvas returns to black
            var closedImg: Image? = null
            for (i in 1..45) {
                nowNs += stepNs
                closedImg = scene.render(nowNs)
            }
            assertEquals(
                "Panel content must unmount cleanly once closed ($materialStyle/$direction)",
                1,
                disposeCount,
            )
            val closedColor = readPixelArgb(closedImg!!, sampleX, sampleY)
            val closedRed = (closedColor ushr 16) and 0xFF
            assertTrue(
                "Closed panel region must return to black background (red=$closedRed) for $materialStyle/$direction",
                closedRed < 15,
            )
        } finally {
            scene.close()
        }
    }

    @Test
    fun liquidGlassDropletOpensVisiblyWithoutFlickerUpAndDown() {
        runDropletLifecycleCheck(GlassMaterialStyle.LIQUID, DropletExpandDirection.UP)
        runDropletLifecycleCheck(GlassMaterialStyle.LIQUID, DropletExpandDirection.DOWN)
    }

    @Test
    fun frostedGlassDropletOpensVisiblyWithoutFlickerUpAndDown() {
        runDropletLifecycleCheck(GlassMaterialStyle.FROSTED, DropletExpandDirection.UP)
        runDropletLifecycleCheck(GlassMaterialStyle.FROSTED, DropletExpandDirection.DOWN)
    }

    @Test
    fun contextMenuDirectionFlipOnFrameOneNeverFlashesFullSizeOpaque() {
        var openKey by mutableStateOf<String?>(null)
        var direction by mutableStateOf(DropletExpandDirection.DOWN)
        var pivotX by mutableStateOf(0.15f)
        val wallpaper = ChatWallpaper(
            type = ChatWallpaperType.SOLID,
            primaryColor = 0xFF000000.toInt(),
            secondaryColor = 0xFF000000.toInt(),
        )
        val glassSettings = LiuliGlassSettings(
            materialStyle = GlassMaterialStyle.LIQUID,
            bubbleClear = true,
        )
        val scene = ImageComposeScene(
            width = 400,
            height = 360,
            density = Density(1f),
        ) {
            HikariaDesktopTheme(
                themeMode = ThemeMode.DARK,
                liquidGlassEnabled = true,
                wallpaper = wallpaper,
                glassSettings = glassSettings,
            ) {
                val liquidRoot = rememberKyantLayerBackdrop()
                CompositionLocalProvider(
                    LocalLiquidRootBackdrop provides liquidRoot,
                    LocalLiquidBackdrop provides liquidRoot,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .kyantLayerBackdrop(liquidRoot)
                                .background(Color.Black),
                        )
                        val dropletState = rememberDropletAdhesionState(
                            targetOpen = openKey != null,
                            resetKey = openKey,
                            config = DropletAdhesionConfig.ContextMenu,
                            buttonRadiusDp = 15f,
                            initialOpen = false,
                        )
                        DropletAdhesionPanelHost(
                            state = dropletState,
                            direction = direction,
                            anchorPivotX = pivotX,
                            panelCornerRadius = 12.dp,
                            anchorBelowGap = 0.dp,
                            shadowBleed = 18.dp,
                            includeButtonCap = false,
                            enableBridge = false,
                            modifier = Modifier.align(Alignment.Center),
                        ) {
                            GlassPanel(
                                role = GlassPanelRole.POPOVER,
                                elevated = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.size(width = 200.dp, height = 220.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color(0xFFE53935)),
                                )
                            }
                        }
                    }
                }
            }
        }
        try {
            var nowNs = 0L
            val stepNs = 16_000_000L
            scene.render(nowNs)

            // Open menu and immediately flip direction/pivot on Frame 1 (simulating edge placement)
            openKey = "click-1"
            nowNs += stepNs
            val frame1 = scene.render(nowNs)
            direction = DropletExpandDirection.UP
            pivotX = 0.85f
            nowNs += stepNs
            val frame2 = scene.render(nowNs)

            // Far corner (top-left of 200x220 centered box = x=110, y=80) must NOT flash bright red on Frame 1 or 2!
            val f1Red = (readPixelArgb(frame1, 110, 80) ushr 16) and 0xFF
            val f2Red = (readPixelArgb(frame2, 110, 80) ushr 16) and 0xFF
            assertTrue("Frame 1 must not flash full-size opaque (red=$f1Red)", f1Red < 20)
            assertTrue("Frame 2 after direction/pivot flip must not flash full-size opaque (red=$f2Red)", f2Red < 20)

            // Step to settled open -> far corner MUST now be bright red!
            var settled: Image = frame2
            for (i in 1..40) {
                nowNs += stepNs
                settled = scene.render(nowNs)
            }
            val settledRed = (readPixelArgb(settled, 110, 80) ushr 16) and 0xFF
            assertTrue("Settled menu must be visibly rendered (red=$settledRed)", settledRed > 150)
        } finally {
            scene.close()
        }
    }

    @Test
    fun popupContextMenuSamplesRealWindowContentBehindIt() {
        val menuState = ContextMenuState()
        val wallpaper = ChatWallpaper(
            type = ChatWallpaperType.SOLID,
            primaryColor = 0xFF000000.toInt(),
            secondaryColor = 0xFF000000.toInt(),
        )
        val glassSettings = LiuliGlassSettings(
            materialStyle = GlassMaterialStyle.LIQUID,
            bubbleClear = true,
        )
        val scene = ImageComposeScene(
            width = 480,
            height = 360,
            density = Density(1f),
        ) {
            HikariaDesktopTheme(
                themeMode = ThemeMode.DARK,
                liquidGlassEnabled = true,
                wallpaper = wallpaper,
                glassSettings = glassSettings,
            ) {
                val rootWallpaperBackdrop = rememberSinglePassLayerBackdrop()
                val windowSceneBackdrop = rememberSinglePassLayerBackdrop()
                val controller = remember(windowSceneBackdrop) { WindowSceneBackdropController(windowSceneBackdrop) }
                CompositionLocalProvider(
                    LocalRootBackdrop provides rootWallpaperBackdrop,
                    LocalLiquidRootBackdrop provides rootWallpaperBackdrop,
                    LocalWindowSceneBackdrop provides controller,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .singlePassLayerBackdrop(
                                backdrop = controller.backdrop,
                                enabled = controller.activePopupCount > 0,
                            ),
                    ) {
                        // Black wallpaper
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .singlePassLayerBackdrop(rootWallpaperBackdrop)
                                .background(Color.Black),
                        )
                        // Bright green UI content block (simulating sticker / room avatar) at (180..380, 100..260)
                        Box(
                            modifier = Modifier
                                .offset(x = 180.dp, y = 100.dp)
                                .size(width = 200.dp, height = 160.dp)
                                .background(Color(0xFF00FF00)),
                        )
                        LiuliContextMenuRepresentation.Representation(
                            state = menuState,
                            items = {
                                listOf(
                                    ContextMenuItem("置顶会话") {},
                                    ContextMenuItem("标为已读") {},
                                    ContextMenuItem("删除") {},
                                )
                            },
                        )
                    }
                }
            }
        }
        try {
            var nowNs = 0L
            val stepNs = 16_000_000L
            scene.render(nowNs)

            // Open popup right over the bright green content block at (190, 110)
            menuState.status = ContextMenuState.Status.Open(Rect(190f, 110f, 190f, 110f))
            var settled: Image? = null
            for (i in 1..40) {
                nowNs += stepNs
                settled = scene.render(nowNs)
            }
            // Sample inside the glass menu (x = 260, y = 160) — MUST show blurred green tint from the
            // real UI block behind it (not pure dark gray from the black wallpaper!)
            val argb = readPixelArgb(settled!!, 260, 160)
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            assertTrue(
                "Popup glass menu must blur actual green UI content behind it, not black wallpaper (r=$r, g=$g, b=$b)",
                g > r + 25 && g > b + 25,
            )
        } finally {
            scene.close()
        }
    }

    @Test
    fun dropletPanelHostAvoidsPerFrameRecompositionAndRootWindowRecomposition() {
        var targetOpen by mutableStateOf(false)
        var hostCompositionCount = 0
        var rootWindowCompositionCount = 0
        val menuState = ContextMenuState()
        val wallpaper = ChatWallpaper(
            type = ChatWallpaperType.SOLID,
            primaryColor = 0xFF000000.toInt(),
            secondaryColor = 0xFF000000.toInt(),
        )
        val glassSettings = LiuliGlassSettings(
            materialStyle = GlassMaterialStyle.LIQUID,
            bubbleClear = true,
        )
        val scene = ImageComposeScene(
            width = 480,
            height = 360,
            density = Density(1f),
        ) {
            HikariaDesktopTheme(
                themeMode = ThemeMode.DARK,
                liquidGlassEnabled = true,
                wallpaper = wallpaper,
                glassSettings = glassSettings,
            ) {
                val rootWallpaperBackdrop = rememberSinglePassLayerBackdrop()
                val windowSceneBackdrop = rememberSinglePassLayerBackdrop()
                val controller = remember(windowSceneBackdrop) { WindowSceneBackdropController(windowSceneBackdrop) }
                CompositionLocalProvider(
                    LocalRootBackdrop provides rootWallpaperBackdrop,
                    LocalLiquidRootBackdrop provides rootWallpaperBackdrop,
                    LocalWindowSceneBackdrop provides controller,
                ) {
                    rootWindowCompositionCount += 1
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .singlePassLayerBackdrop(
                                backdrop = controller.backdrop,
                                enabledProvider = { controller.hasActivePopup },
                            ),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .singlePassLayerBackdrop(rootWallpaperBackdrop)
                                .background(Color.Black),
                        )
                        Box(
                            modifier = Modifier
                                .offset(x = 180.dp, y = 100.dp)
                                .size(width = 200.dp, height = 160.dp)
                                .background(Color(0xFF00FF00)),
                        )

                        val dropletState = rememberDropletAdhesionState(
                            targetOpen = targetOpen,
                            resetKey = "perf-test",
                            buttonRadiusDp = 18f,
                        )
                        DropletAdhesionPanelHost(
                            state = dropletState,
                            anchorPivotX = 0.85f,
                            panelCornerRadius = 16.dp,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(bottom = 56.dp, end = 12.dp),
                        ) {
                            hostCompositionCount += 1
                            GlassPanel(
                                role = GlassPanelRole.POPOVER,
                                elevated = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.size(width = 200.dp, height = 120.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color(0xFFE53935)),
                                )
                            }
                        }

                        LiuliContextMenuRepresentation.Representation(
                            state = menuState,
                            items = {
                                listOf(
                                    ContextMenuItem("置顶会话") {},
                                    ContextMenuItem("标为已读") {},
                                )
                            },
                        )
                    }
                }
            }
        }
        try {
            var nowNs = 0L
            val stepNs = 16_000_000L
            scene.render(nowNs)

            // 1. Open and close panel across 90 frames — host content must NOT recompose every frame!
            targetOpen = true
            for (i in 1..45) {
                nowNs += stepNs
                scene.render(nowNs)
            }
            targetOpen = false
            for (i in 1..45) {
                nowNs += stepNs
                scene.render(nowNs)
            }
            assertTrue(
                "Droplet panel host must NOT recompose per frame across 90 ticks (got $hostCompositionCount)",
                hostCompositionCount <= 4,
            )

            // 2. Open and close Popup context menu — root window must experience ZERO recompositions!
            val rootCompsBeforePopup = rootWindowCompositionCount
            menuState.status = ContextMenuState.Status.Open(Rect(190f, 110f, 190f, 110f))
            var settledPopup: Image? = null
            for (i in 1..40) {
                nowNs += stepNs
                settledPopup = scene.render(nowNs)
            }
            val argb = readPixelArgb(settledPopup!!, 260, 160)
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            assertTrue(
                "Popup with enabledProvider must still blur real green content behind it (r=$r, g=$g, b=$b)",
                g > r + 25 && g > b + 25,
            )
            menuState.status = ContextMenuState.Status.Closed
            for (i in 1..40) {
                nowNs += stepNs
                scene.render(nowNs)
            }
            assertEquals(
                "Opening and closing Popup context menu must cause ZERO root window recompositions",
                rootCompsBeforePopup,
                rootWindowCompositionCount,
            )
        } finally {
            scene.close()
        }
    }

    @Test
    fun rtlAndLightAndNoGlassModesRenderVisiblyWithoutDetachment() {
        val wallpaper = ChatWallpaper(
            type = ChatWallpaperType.SOLID,
            primaryColor = 0xFF101010.toInt(),
            secondaryColor = 0xFF101010.toInt(),
        )
        for (glassEnabled in listOf(true, false)) {
            var targetOpen by mutableStateOf(false)
            val scene = ImageComposeScene(
                width = 400,
                height = 320,
                density = Density(1f),
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    HikariaDesktopTheme(
                        themeMode = ThemeMode.LIGHT,
                        liquidGlassEnabled = glassEnabled,
                        wallpaper = wallpaper,
                        glassSettings = LiuliGlassSettings(
                            materialStyle = GlassMaterialStyle.LIQUID,
                            bubbleClear = true,
                        ),
                    ) {
                        val liquidRoot = rememberKyantLayerBackdrop()
                        CompositionLocalProvider(
                            LocalLiquidRootBackdrop provides liquidRoot,
                            LocalLiquidBackdrop provides liquidRoot,
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .kyantLayerBackdrop(liquidRoot)
                                        .background(Color(0xFF101010)),
                                )
                                val dropletState = rememberDropletAdhesionState(
                                    targetOpen = targetOpen,
                                    resetKey = "rtl-$glassEnabled",
                                    buttonRadiusDp = 18f,
                                )
                                DropletAdhesionPanelHost(
                                    state = dropletState,
                                    anchorPivotX = 0.15f,
                                    panelCornerRadius = 16.dp,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 56.dp),
                                ) {
                                    GlassPanel(
                                        role = GlassPanelRole.POPOVER,
                                        elevated = true,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.size(width = 240.dp, height = 140.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(12.dp)
                                                .background(Color(0xFF1E88E5)),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            try {
                var nowNs = 0L
                val stepNs = 16_000_000L
                scene.render(nowNs)
                targetOpen = true
                var settled: Image? = null
                for (i in 1..45) {
                    nowNs += stepNs
                    settled = scene.render(nowNs)
                }
                // Center of centered 240x140 panel (x=200, y=320-56-70=194) must be clearly blue
                val argb = readPixelArgb(settled!!, 200, 194)
                val blue = argb and 0xFF
                assertTrue(
                    "RTL LIGHT glassEnabled=$glassEnabled settled panel must render visibly aligned (blue=$blue)",
                    blue > 140,
                )
            } finally {
                scene.close()
            }
        }
    }

    @Test
    fun classicAnimationModeOpensClosesCleanlyWithoutRemountOrBridge() {
        val wallpaper = ChatWallpaper(
            type = ChatWallpaperType.SOLID,
            primaryColor = 0xFF000000.toInt(),
            secondaryColor = 0xFF000000.toInt(),
        )
        for (style in listOf(GlassMaterialStyle.LIQUID, GlassMaterialStyle.FROSTED)) {
            var targetOpen by mutableStateOf(false)
            var mountCount = 0
            var disposeCount = 0
            val scene = ImageComposeScene(
                width = 400,
                height = 340,
                density = Density(1f),
            ) {
                HikariaDesktopTheme(
                    themeMode = ThemeMode.DARK,
                    liquidGlassEnabled = true,
                    dropletAnimationEnabled = false,
                    wallpaper = wallpaper,
                    glassSettings = LiuliGlassSettings(materialStyle = style, bubbleClear = true),
                ) {
                    val liquidRoot = rememberKyantLayerBackdrop()
                    val frostedRoot = rememberLayerBackdrop()
                    CompositionLocalProvider(
                        LocalLiquidRootBackdrop provides liquidRoot,
                        LocalLiquidBackdrop provides liquidRoot,
                        LocalRootBackdrop provides frostedRoot,
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .kyantLayerBackdrop(liquidRoot)
                                    .layerBackdrop(frostedRoot)
                                    .background(Color.Black),
                            )
                            val state = rememberDropletAdhesionState(
                                targetOpen = targetOpen,
                                resetKey = "classic-$style",
                                buttonRadiusDp = 18f,
                            )
                            DropletAdhesionPanelHost(
                                state = state,
                                anchorPivotX = 0.85f,
                                panelCornerRadius = 16.dp,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(bottom = 56.dp, end = 12.dp),
                            ) {
                                GlassPanel(
                                    role = GlassPanelRole.POPOVER,
                                    elevated = true,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.size(width = 220.dp, height = 130.dp),
                                ) {
                                    DisposableEffect(Unit) {
                                        mountCount += 1
                                        onDispose { disposeCount += 1 }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(12.dp)
                                            .background(Color(0xFF43A047)),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            try {
                var nowNs = 0L
                val stepNs = 16_000_000L
                scene.render(nowNs)
                assertEquals(0, mountCount)

                targetOpen = true
                var settledImg: Image? = null
                for (i in 1..30) {
                    nowNs += stepNs
                    settledImg = scene.render(nowNs)
                }
                assertEquals("Classic mode must mount once ($style)", 1, mountCount)
                assertEquals("Classic mode must not dispose while open ($style)", 0, disposeCount)
                val openColor = readPixelArgb(settledImg!!, 278, 219)
                val openGreen = (openColor ushr 8) and 0xFF
                assertTrue("Classic mode open panel must render green content (green=$openGreen)", openGreen > 130)

                targetOpen = false
                var closedImg: Image? = null
                for (i in 1..30) {
                    nowNs += stepNs
                    closedImg = scene.render(nowNs)
                }
                assertEquals("Classic mode must unmount cleanly after close ($style)", 1, disposeCount)
                val closedGreen = (readPixelArgb(closedImg!!, 278, 219) ushr 8) and 0xFF
                assertTrue("Classic mode closed region must return to black (green=$closedGreen)", closedGreen < 15)
            } finally {
                scene.close()
            }
        }
    }

    @Test
    fun popupContextMenuReleasesWholeWindowRecordingAfterSnapshotAndRefreshesOnReopen() {
        for (style in listOf(GlassMaterialStyle.LIQUID, GlassMaterialStyle.FROSTED)) {
            val menuState = ContextMenuState()
            var rootCompositions = 0
            var redrawTrigger by mutableIntStateOf(0)
            var controllerRef: WindowSceneBackdropController? = null
            val wallpaper = ChatWallpaper(
                type = ChatWallpaperType.SOLID,
                primaryColor = 0xFF000000.toInt(),
                secondaryColor = 0xFF000000.toInt(),
            )
            val scene = ImageComposeScene(
                width = 480,
                height = 360,
                density = Density(1f),
            ) {
                rootCompositions += 1
                HikariaDesktopTheme(
                    themeMode = ThemeMode.DARK,
                    liquidGlassEnabled = true,
                    wallpaper = wallpaper,
                    glassSettings = LiuliGlassSettings(materialStyle = style, bubbleClear = true),
                ) {
                    val rootWallpaperBackdrop = rememberSinglePassLayerBackdrop()
                    val windowSceneBackdrop = rememberSinglePassLayerBackdrop()
                    val controller = remember(windowSceneBackdrop) {
                        WindowSceneBackdropController(windowSceneBackdrop)
                    }
                    controllerRef = controller
                    CompositionLocalProvider(
                        LocalRootBackdrop provides (if (style == GlassMaterialStyle.FROSTED) rootWallpaperBackdrop else null),
                        LocalLiquidRootBackdrop provides (if (style == GlassMaterialStyle.LIQUID) rootWallpaperBackdrop else null),
                        LocalWindowSceneBackdrop provides controller,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .drawBehind {
                                    @Suppress("UNUSED_EXPRESSION")
                                    redrawTrigger
                                }
                                .singlePassLayerBackdrop(
                                    backdrop = controller.backdrop,
                                    enabledProvider = { controller.hasActivePopup },
                                ),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .singlePassLayerBackdrop(rootWallpaperBackdrop)
                                    .background(Color.Black),
                            )
                            // Region 1 (left-top): bright green
                            Box(
                                modifier = Modifier
                                    .offset(x = 20.dp, y = 20.dp)
                                    .size(width = 210.dp, height = 160.dp)
                                    .background(Color(0xFF00FF00)),
                            )
                            // Region 2 (right-bottom): bright blue
                            Box(
                                modifier = Modifier
                                    .offset(x = 240.dp, y = 170.dp)
                                    .size(width = 220.dp, height = 170.dp)
                                    .background(Color(0xFF0066FF)),
                            )
                            LiuliContextMenuRepresentation.Representation(
                                state = menuState,
                                items = {
                                    listOf(
                                        ContextMenuItem("查看资料") {},
                                        ContextMenuItem("发起会话") {},
                                        ContextMenuItem("复制账号") {},
                                    )
                                },
                            )
                        }
                    }
                }
            }
            try {
                var nowNs = 0L
                val stepNs = 16_000_000L
                scene.render(nowNs)
                val rootCompsInitial = rootCompositions
                val ctrl = controllerRef!!

                // 1. Open popup over green region
                menuState.status = ContextMenuState.Status.Open(Rect(40f, 35f, 40f, 35f))
                var settledGreen: Image? = null
                for (i in 1..40) {
                    nowNs += stepNs
                    settledGreen = scene.render(nowNs)
                }
                assertTrue(
                    "Root whole-window recording must release immediately after cropped snapshot capture ($style)",
                    !ctrl.hasActivePopup,
                )
                val versionAfterCapture = ctrl.backdrop.recordVersion
                // Simulate 10 hover/background redraws while menu remains open: root must NOT re-record!
                for (i in 1..10) {
                    redrawTrigger += 1
                    nowNs += stepNs
                    settledGreen = scene.render(nowNs)
                }
                assertEquals(
                    "Hover redraws while popup is open must NOT re-record whole window ($style)",
                    versionAfterCapture,
                    ctrl.backdrop.recordVersion,
                )
                val greenArgb = readPixelArgb(settledGreen!!, 120, 85)
                val gr = (greenArgb ushr 16) and 0xFF
                val gg = (greenArgb ushr 8) and 0xFF
                val gb = greenArgb and 0xFF
                assertTrue(
                    "Popup over green region must blur real green pixels ($style: r=$gr, g=$gg, b=$gb)",
                    gg > gr + 25 && gg > gb + 25,
                )

                // 2. Close popup and reopen over blue region: must capture FRESH blue pixels (never stale green)!
                menuState.status = ContextMenuState.Status.Closed
                for (i in 1..40) {
                    nowNs += stepNs
                    scene.render(nowNs)
                }
                menuState.status = ContextMenuState.Status.Open(Rect(260f, 185f, 260f, 185f))
                var settledBlue: Image? = null
                for (i in 1..40) {
                    nowNs += stepNs
                    settledBlue = scene.render(nowNs)
                }
                assertTrue(
                    "Root recording must also release after second popup open ($style)",
                    !ctrl.hasActivePopup,
                )
                val blueArgb = readPixelArgb(settledBlue!!, 340, 235)
                val br = (blueArgb ushr 16) and 0xFF
                val bg = (blueArgb ushr 8) and 0xFF
                val bb = blueArgb and 0xFF
                assertTrue(
                    "Reopened popup over blue region must blur fresh blue pixels ($style: r=$br, g=$bg, b=$bb)",
                    bb > br + 25 && bb > bg + 15,
                )
                assertEquals(
                    "Popup lifecycle must cause ZERO root window recompositions ($style)",
                    rootCompsInitial,
                    rootCompositions,
                )
            } finally {
                scene.close()
            }
        }
    }

    @Test
    fun cachedCombinedRegionBackdropReusesSnapshotAcrossHoversAndRefreshesOnContentOrScrollChange() {
        for (style in listOf(GlassMaterialStyle.LIQUID, GlassMaterialStyle.FROSTED)) {
            var bgColor by mutableStateOf(Color(0xFF00E676))
            var contentVersion by mutableIntStateOf(1)
            var scrolling by mutableStateOf(false)
            var targetOpen by mutableStateOf(false)
            var cachedBackdropRef: CachedCombinedRegionBackdrop? = null
            val wallpaper = ChatWallpaper(
                type = ChatWallpaperType.SOLID,
                primaryColor = 0xFF101010.toInt(),
                secondaryColor = 0xFF101010.toInt(),
            )
            val scene = ImageComposeScene(
                width = 360,
                height = 280,
                density = Density(1f),
            ) {
                HikariaDesktopTheme(
                    themeMode = ThemeMode.DARK,
                    liquidGlassEnabled = true,
                    wallpaper = wallpaper,
                    glassSettings = LiuliGlassSettings(materialStyle = style, bubbleClear = true),
                ) {
                    val rootLayer = rememberSinglePassLayerBackdrop()
                    val chatLayer = rememberSinglePassLayerBackdrop()
                    val panelCoordsRef = remember { arrayOf<LayoutCoordinates?>(null) }
                    val cachedBackdrop = remember(rootLayer, chatLayer) {
                        CachedCombinedRegionBackdrop(
                            first = rootLayer,
                            second = chatLayer,
                            contentKeyProvider = { contentVersion },
                            bypassCacheProvider = { scrolling },
                            snapshotPaddingPx = 48,
                            anchorRegionCoordsProvider = { panelCoordsRef[0] },
                        )
                    }
                    cachedBackdropRef = cachedBackdrop
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .singlePassLayerBackdrop(rootLayer)
                                .background(Color(0xFF101010)),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .singlePassLayerBackdrop(chatLayer)
                                .background(bgColor),
                        )
                        CompositionLocalProvider(
                            LocalBackdrop provides (if (style == GlassMaterialStyle.FROSTED) cachedBackdrop else null),
                            LocalLiquidBackdrop provides (if (style == GlassMaterialStyle.LIQUID) cachedBackdrop else null),
                            LocalRootBackdrop provides (if (style == GlassMaterialStyle.FROSTED) rootLayer else null),
                            LocalLiquidRootBackdrop provides (if (style == GlassMaterialStyle.LIQUID) rootLayer else null),
                        ) {
                            val dropletState = rememberDropletAdhesionState(
                                targetOpen = targetOpen,
                                resetKey = "cached-bd-$style",
                                config = DropletAdhesionConfig.ContextMenu,
                                buttonRadiusDp = 15f,
                                initialOpen = false,
                            )
                            DropletAdhesionPanelHost(
                                state = dropletState,
                                anchorPivotX = 0.5f,
                                panelCornerRadius = 14.dp,
                                anchorBelowGap = 0.dp,
                                shadowBleed = 20.dp,
                                includeButtonCap = false,
                                enableBridge = false,
                                modifier = Modifier.align(Alignment.Center),
                            ) {
                                GlassPanel(
                                    role = GlassPanelRole.POPOVER,
                                    elevated = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .size(width = 180.dp, height = 120.dp)
                                        .onPlaced { if (it.isAttached) panelCoordsRef[0] = it },
                                ) {
                                    Box(modifier = Modifier.fillMaxSize())
                                }
                            }
                        }
                    }
                }
            }
            try {
                var nowNs = 0L
                val stepNs = 16_000_000L
                scene.render(nowNs)
                val bd = cachedBackdropRef!!

                // Open droplet across 40 morph frames with unchanged contentVersion: must capture ONCE and reuse!
                targetOpen = true
                var img: Image? = null
                for (i in 1..40) {
                    nowNs += stepNs
                    img = scene.render(nowNs)
                }
                assertEquals("Should capture cropped region ONCE across 40 droplet morph frames ($style)", 1, bd.snapshotCaptureCount)
                assertTrue("Should reuse cached snapshot across droplet morph frames ($style, hits=${bd.snapshotHitCount})", bd.snapshotHitCount >= 15)
                val g1 = (readPixelArgb(img!!, 180, 140) ushr 8) and 0xFF
                val r1 = (readPixelArgb(img, 180, 140) ushr 16) and 0xFF
                assertTrue("Cached glass should show blurred green content ($style: r=$r1, g=$g1)", g1 > r1 + 20)

                // Content changes (e.g. new message arrives): Frame N immediately shows fresh red pixels
                // (never stale green!) and subsequent draw captures the refreshed snapshot.
                bgColor = Color(0xFFFF1744)
                contentVersion = 2
                nowNs += stepNs
                img = scene.render(nowNs)
                val r2 = (readPixelArgb(img, 180, 140) ushr 16) and 0xFF
                val g2 = (readPixelArgb(img, 180, 140) ushr 8) and 0xFF
                assertTrue("Refreshed glass must IMMEDIATELY show blurred red content ($style: r=$r2, g=$g2)", r2 > g2 + 20)

                // Trigger a subsequent redraw (e.g. close morph starts) to confirm fresh snapshot capture
                targetOpen = false
                nowNs += stepNs
                scene.render(nowNs)
                assertTrue("Changing contentKey must refresh snapshot once source layer has recorded ($style, caps=${bd.snapshotCaptureCount})", bd.snapshotCaptureCount >= 2)
                targetOpen = true
                for (i in 1..40) {
                    nowNs += stepNs
                    img = scene.render(nowNs)
                }

                // Active scrolling bypasses snapshot cache for live rendering
                scrolling = true
                bgColor = Color(0xFF2979FF)
                nowNs += stepNs
                img = scene.render(nowNs)
                assertTrue("Active scrolling must bypass cache to live replay ($style)", bd.liveReplayCount >= 1)
                val b3 = readPixelArgb(img, 180, 140) and 0xFF
                val r3 = (readPixelArgb(img, 180, 140) ushr 16) and 0xFF
                assertTrue("Live scrolling glass should show blue content ($style: r=$r3, b=$b3)", b3 > r3 + 20)
            } finally {
                scene.close()
            }
        }
    }

    @Test
    fun zeroFboLiquidCutoutShadowRendersVisibleOuterShadowHaloWithoutDarkeningInterior() {
        val wallpaper = ChatWallpaper(
            type = ChatWallpaperType.SOLID,
            primaryColor = 0xFFFFFFFF.toInt(),
            secondaryColor = 0xFFFFFFFF.toInt(),
        )
        val scene = ImageComposeScene(
            width = 360,
            height = 280,
            density = Density(1f),
        ) {
            HikariaDesktopTheme(
                themeMode = ThemeMode.LIGHT,
                liquidGlassEnabled = true,
                wallpaper = wallpaper,
                glassSettings = LiuliGlassSettings(
                    materialStyle = GlassMaterialStyle.LIQUID,
                    liquidShadowStrength = 0.85f,
                    liquidHighlightStrength = 0.85f,
                    bubbleClear = true,
                ),
            ) {
                val liquidRoot = rememberSinglePassLayerBackdrop()
                CompositionLocalProvider(
                    LocalLiquidRootBackdrop provides liquidRoot,
                    LocalLiquidBackdrop provides liquidRoot,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .singlePassLayerBackdrop(liquidRoot)
                                .background(Color.White),
                        )
                        GlassPanel(
                            role = GlassPanelRole.POPOVER,
                            elevated = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(width = 160.dp, height = 100.dp),
                        ) {
                            Box(modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
        try {
            scene.render(0L)
            val img = scene.render(16_000_000L)
            // Far corner (10, 10) is pure white background (255)
            val bgLum = readPixelArgb(img, 10, 10) and 0xFF
            // Just outside bottom edge of centered 160x100 panel (y = 90 + 100 + 6 = 196) must show soft shadow darkening
            val shadowLum = readPixelArgb(img, 180, 196) and 0xFF
            // Interior center of light liquid glass over white must stay bright (cutout prevents interior shadow bleed)
            val interiorLum = readPixelArgb(img, 180, 140) and 0xFF
            assertTrue("Background must be bright white (lum=$bgLum)", bgLum >= 245)
            assertTrue("Outer shadow halo must be visibly darker than background (shadow=$shadowLum, bg=$bgLum)", shadowLum < bgLum - 12)
            assertTrue("Cutout shadow must not darken translucent glass interior (interior=$interiorLum)", interiorLum >= 230)
        } finally {
            scene.close()
        }
    }

    @Test
    fun warmDropletPanelHostPremeasuresSubcomposeGridHiddenWithZeroVisualLeakAndWarmFirstOpen() {
        var targetOpen by mutableStateOf(false)
        var premount by mutableStateOf(false)
        var gridCellMountCount = 0
        var panelMeasureCount = 0
        val wallpaper = ChatWallpaper(
            type = ChatWallpaperType.SOLID,
            primaryColor = 0xFF000000.toInt(),
            secondaryColor = 0xFF000000.toInt(),
        )
        val scene = ImageComposeScene(
            width = 420,
            height = 360,
            density = Density(1f),
        ) {
            HikariaDesktopTheme(
                themeMode = ThemeMode.DARK,
                liquidGlassEnabled = true,
                wallpaper = wallpaper,
                glassSettings = LiuliGlassSettings(materialStyle = GlassMaterialStyle.LIQUID, bubbleClear = true),
            ) {
                val liquidRoot = rememberSinglePassLayerBackdrop()
                CompositionLocalProvider(
                    LocalLiquidRootBackdrop provides liquidRoot,
                    LocalLiquidBackdrop provides liquidRoot,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .singlePassLayerBackdrop(liquidRoot)
                                .background(Color.Black),
                        )
                        val dropletState = rememberDropletAdhesionState(
                            targetOpen = targetOpen,
                            resetKey = Unit,
                            buttonRadiusDp = 18f,
                        )
                        WarmDropletAdhesionPanelHost(
                            state = dropletState,
                            resetKey = Unit,
                            premount = premount,
                            premeasureOnMount = premount,
                            anchorPivotX = 0.10f,
                            panelCornerRadius = 16.dp,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 12.dp, bottom = 52.dp),
                        ) {
                            GlassPanel(
                                role = GlassPanelRole.POPOVER,
                                elevated = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .size(width = 280.dp, height = 180.dp)
                                    .layout { measurable, constraints ->
                                        panelMeasureCount += 1
                                        val p = measurable.measure(constraints)
                                        layout(p.width, p.height) { p.place(0, 0) }
                                    },
                            ) {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(4),
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    items(24, key = { it }) {
                                        DisposableEffect(Unit) {
                                            gridCellMountCount += 1
                                            onDispose {}
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .padding(4.dp)
                                                .background(Color(0xFF43A047)),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        try {
            var nowNs = 0L
            val stepNs = 16_000_000L
            scene.render(nowNs)
            assertEquals("Before idle premount, grid cells must not be mounted", 0, gridCellMountCount)

            // Trigger deferred idle premount + 1-shot hidden premeasure
            premount = true
            nowNs += stepNs
            var hiddenImg = scene.render(nowNs)
            nowNs += stepNs
            hiddenImg = scene.render(nowNs)
            assertTrue(
                "Hidden one-shot premeasure must warm LazyVerticalGrid subcompose cells (mounted=$gridCellMountCount)",
                gridCellMountCount >= 8,
            )
            val measuresAfterPrewarm = panelMeasureCount
            // Additional idle frames while closed must NOT repeatedly measure the hidden panel
            for (i in 1..6) {
                nowNs += stepNs
                hiddenImg = scene.render(nowNs)
            }
            assertEquals(
                "Hidden panel must stop re-measuring once one-shot premeasure completes",
                measuresAfterPrewarm,
                panelMeasureCount,
            )
            // Canvas where hidden panel lives must stay pure black (zero visual leak!)
            val hiddenPixelGreen = (readPixelArgb(hiddenImg, 172, 200) ushr 8) and 0xFF
            assertTrue("Hidden premeasured panel must draw ZERO pixels (green=$hiddenPixelGreen)", hiddenPixelGreen < 5)

            // Very first user open: cells are already warm (no cold rebuild from zero!) and panel renders visibly
            val mountedBeforeFirstOpen = gridCellMountCount
            targetOpen = true
            var settledOpen: Image? = null
            for (i in 1..45) {
                nowNs += stepNs
                settledOpen = scene.render(nowNs)
            }
            assertEquals(
                "First open must reuse already-premeasured grid cells without cold remount",
                mountedBeforeFirstOpen,
                gridCellMountCount,
            )
            // Column 2 (x = 12 + 140..188 = 152..200, fill 156..196), Row 0 (y = 132..172) & Row 1 (y = 180..220)
            val openPixelGreenRow0 = (readPixelArgb(settledOpen!!, 172, 152) ushr 8) and 0xFF
            val openPixelGreenRow1 = (readPixelArgb(settledOpen, 172, 200) ushr 8) and 0xFF
            assertTrue(
                "Settled open warm panel must render green grid cells (row0=$openPixelGreenRow0, row1=$openPixelGreenRow1)",
                openPixelGreenRow0 > 100 && openPixelGreenRow1 > 100,
            )
        } finally {
            scene.close()
        }
    }

    @Test
    fun preBlurredZeroFboGlassHandlesWideStickerPanelAndAnalyticalSpecularRimWithoutSeam() {
        assertEquals(4f, computePreBlurDownscale(24f), 0.001f)
        assertEquals(2f, computePreBlurDownscale(10f), 0.001f)
        assertEquals(1f, computePreBlurDownscale(2f), 0.001f)
        assertTrue(convertBlurRadiusToSigma(20f) > 11f)

        // Coalesced 33ms tick grid snaps staggered sticker frame durations onto shared wall-clock slots
        val delayA = computeAlignedFrameDelayMs(durationMs = 50L, nowMs = 100L, gridMs = 33L)
        val delayB = computeAlignedFrameDelayMs(durationMs = 60L, nowMs = 100L, gridMs = 33L)
        assertEquals("50ms and 60ms stickers should coalesce onto the exact same 33ms wall-clock slot", 0L, (100L + delayA) % 33L)
        assertEquals("50ms and 60ms stickers should coalesce onto the exact same 33ms wall-clock slot", 0L, (100L + delayB) % 33L)

        // Wide sticker-panel geometry (> 2048px total width with padding) must still capture ONCE and reuse
        var redrawTick by mutableIntStateOf(0)
        var cachedBackdropRef: CachedCombinedRegionBackdrop? = null
        val wallpaper = ChatWallpaper(
            type = ChatWallpaperType.SOLID,
            primaryColor = 0xFF102030.toInt(),
            secondaryColor = 0xFF102030.toInt(),
        )
        val scene = ImageComposeScene(
            width = 2240,
            height = 420,
            density = Density(1f),
        ) {
            HikariaDesktopTheme(
                themeMode = ThemeMode.DARK,
                liquidGlassEnabled = true,
                wallpaper = wallpaper,
                glassSettings = LiuliGlassSettings(
                    materialStyle = GlassMaterialStyle.LIQUID,
                    liquidHighlightStrength = 0.90f,
                    liquidDispersion = true,
                    bubbleClear = true,
                ),
            ) {
                val rootLayer = rememberSinglePassLayerBackdrop()
                val chatLayer = rememberSinglePassLayerBackdrop()
                val panelCoordsRef = remember { arrayOf<LayoutCoordinates?>(null) }
                val cachedBackdrop = remember(rootLayer, chatLayer) {
                    CachedCombinedRegionBackdrop(
                        first = rootLayer,
                        second = chatLayer,
                        contentKeyProvider = { DesktopMediaDecodeClock.version },
                        bypassCacheProvider = { false },
                        snapshotPaddingPx = 48,
                        anchorRegionCoordsProvider = { panelCoordsRef[0] },
                    )
                }
                cachedBackdropRef = cachedBackdrop
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .singlePassLayerBackdrop(rootLayer)
                            .background(Color(0xFF0A1428)),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .singlePassLayerBackdrop(chatLayer)
                            .background(Color(0xFF00C853)),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(48.dp)
                            .chatMessageEdgeBlurOverlay(
                                contentBackdrop = chatLayer,
                                fromTop = true,
                                contentKeyProvider = { DesktopMediaDecodeClock.version },
                                bypassCacheProvider = { false },
                            ),
                    )
                    CompositionLocalProvider(
                        LocalLiquidBackdrop provides cachedBackdrop,
                        LocalLiquidRootBackdrop provides rootLayer,
                    ) {
                        GlassPanel(
                            role = GlassPanelRole.POPOVER,
                            elevated = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(width = 2100.dp, height = 300.dp)
                                .onPlaced { if (it.isAttached) panelCoordsRef[0] = it }
                                .drawBehind {
                                    @Suppress("UNUSED_EXPRESSION")
                                    redrawTick
                                },
                        ) {
                            Box(modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
        try {
            var nowNs = 0L
            scene.render(nowNs)
            var img = scene.render(16_000_000L)
            val bd = cachedBackdropRef!!
            assertEquals("Wide 2100px panel (>2048px with padding) must capture pre-blurred snapshot ONCE", 1, bd.snapshotCaptureCount)
            assertEquals("Wide panel must NOT fall back to live replay", 0, bd.liveReplayCount)

            // 10 animated-sticker / hover redraws must reuse cached snapshot with zero re-captures
            for (i in 1..10) {
                redrawTick += 1
                nowNs += 33_000_000L
                img = scene.render(nowNs)
            }
            assertEquals("Idle/hover/sticker redraws must NOT re-capture pre-blurred snapshot", 1, bd.snapshotCaptureCount)
            assertTrue("Redraws must hit pre-blurred snapshot (hits=${bd.snapshotHitCount})", bd.snapshotHitCount >= 10)

            // Verify blurred green interior renders cleanly and inner/rim boundary has zero dark seam
            val interiorArgb = readPixelArgb(img, 1120, 210)
            val interiorR = (interiorArgb ushr 16) and 0xFF
            val interiorG = (interiorArgb ushr 8) and 0xFF
            assertTrue(
                "Wide zero-FBO liquid glass interior must display blurred green backdrop (r=$interiorR, g=$interiorG)",
                interiorG > interiorR + 25,
            )
            // Sample across the refraction rim boundary (top edge of panel is y = 60, inset ~14..22px -> y = 70..95)
            // Every pixel along the transition must stay bright green (no alpha conflation seam)
            for (y in 68..96 step 2) {
                val g = (readPixelArgb(img, 1120, y) ushr 8) and 0xFF
                assertTrue("No seam dip at rim transition y=$y (g=$g, interiorG=$interiorG)", g >= interiorG - 25)
            }

            // Analytical specular highlight on the 45-degree corner rim (top-left of 2100x300 panel centered in 2240x420 -> x=70, y=60)
            // Corner arc point at ~45deg is around (75, 65); must be brighter than flat interior
            val cornerLum = ((readPixelArgb(img, 75, 65) ushr 16) and 0xFF) +
                ((readPixelArgb(img, 75, 65) ushr 8) and 0xFF) +
                (readPixelArgb(img, 75, 65) and 0xFF)
            val interiorLum = interiorR + interiorG + (interiorArgb and 0xFF)
            assertTrue(
                "Analytical specular highlight must visibly brighten 45-degree corner rim (corner=$cornerLum, interior=$interiorLum)",
                cornerLum > interiorLum + 20,
            )

            // Bumping DesktopMediaDecodeClock must invalidate & refresh snapshot cleanly on next draw
            DesktopMediaDecodeClock.bump()
            redrawTick += 1
            nowNs += 33_000_000L
            scene.render(nowNs)
            assertTrue(
                "Media decode clock bump must refresh cached region backdrop (caps=${bd.snapshotCaptureCount})",
                bd.snapshotCaptureCount >= 2,
            )
        } finally {
            scene.close()
        }
    }
}
