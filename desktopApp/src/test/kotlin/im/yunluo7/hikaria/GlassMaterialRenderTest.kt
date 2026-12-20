// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop as kyantLayerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop as rememberKyantCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop as rememberKyantLayerBackdrop
import im.yunluo7.hikaria.data.ChatWallpaper
import im.yunluo7.hikaria.data.ChatWallpaperType
import im.yunluo7.hikaria.ui.animation.ComposerDropletStyle
import im.yunluo7.hikaria.ui.animation.ComposerDropletVisibility
import im.yunluo7.hikaria.ui.animation.WarmComposerDropletHost
import im.yunluo7.hikaria.ui.chat.ComposerOverlayPanelShape
import im.yunluo7.hikaria.ui.components.ChatBubbleShape
import im.yunluo7.hikaria.ui.liquid.CombinedBackdrop
import im.yunluo7.hikaria.ui.liquid.GlassPanel
import im.yunluo7.hikaria.ui.liquid.GlassPanelRole
import im.yunluo7.hikaria.ui.liquid.LocalBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalLiquidBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalLiquidRootBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalPreBlurredPanelSnapshot
import im.yunluo7.hikaria.ui.liquid.LocalRootBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalWindowLiveResizing
import im.yunluo7.hikaria.ui.liquid.StaticPanelWallpaperSnapshot
import im.yunluo7.hikaria.ui.liquid.chatMessageEdgeBlurOverlay
import im.yunluo7.hikaria.ui.liquid.chatMessageEdgeFadeMask
import im.yunluo7.hikaria.ui.liquid.liquidChatMessageEdgeBlurOverlay
import im.yunluo7.hikaria.ui.liquid.liuliBackdropBlur
import im.yunluo7.hikaria.ui.theme.GlassMaterialStyle
import im.yunluo7.hikaria.ui.theme.HikariaDesktopTheme
import im.yunluo7.hikaria.ui.theme.LiuliGlassSettings
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import im.yunluo7.hikaria.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Surface
import org.junit.Assert.assertTrue
import org.junit.Test
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import java.util.concurrent.atomic.AtomicReference

class GlassMaterialRenderTest {

    @Test
    fun rendersFrostedAndLiquidGlassScenesHeadlesslyWithoutError() {
        val frostedPng = renderSceneBytes(
            glassSettings = LiuliGlassSettings(
                materialStyle = GlassMaterialStyle.FROSTED,
                bubbleClear = true,
            ),
            themeMode = ThemeMode.DARK,
        )
        assertTrue("Expected non-empty frosted PNG, got ${frostedPng.size}", frostedPng.size > 1000)

        val liquidDarkPng = renderSceneBytes(
            glassSettings = LiuliGlassSettings(
                materialStyle = GlassMaterialStyle.LIQUID,
                bubbleClear = true,
            ),
            themeMode = ThemeMode.DARK,
        )
        assertTrue("Expected non-empty liquid dark PNG, got ${liquidDarkPng.size}", liquidDarkPng.size > 1000)

        val liquidLightPng = renderSceneBytes(
            glassSettings = LiuliGlassSettings(
                materialStyle = GlassMaterialStyle.LIQUID,
                bubbleClear = true,
                liquidDispersion = false,
            ),
            themeMode = ThemeMode.LIGHT,
        )
        assertTrue("Expected non-empty liquid light PNG, got ${liquidLightPng.size}", liquidLightPng.size > 1000)
    }

    @Test
    fun rendersStaticPanelSnapshotAndLiveResizeScenesHeadlessly() {
        val snapshotPng = renderStaticSnapshotSceneBytes(liveResizing = false)
        assertTrue("Expected non-empty static-snapshot PNG, got ${snapshotPng.size}", snapshotPng.size > 1000)

        val liveResizePng = renderStaticSnapshotSceneBytes(liveResizing = true)
        assertTrue("Expected non-empty live-resize PNG, got ${liveResizePng.size}", liveResizePng.size > 1000)
    }

    private fun renderStaticSnapshotSceneBytes(liveResizing: Boolean): ByteArray {
        val wallpaper = ChatWallpaper(
            type = ChatWallpaperType.GRADIENT,
            primaryColor = 0xFF1F3B73.toInt(),
            secondaryColor = 0xFFE06D53.toInt(),
        )
        val glassSettings = LiuliGlassSettings(
            materialStyle = GlassMaterialStyle.LIQUID,
            bubbleClear = true,
        )
        val bakedBitmap: ImageBitmap = Surface.makeRasterN32Premul(320, 200).use { surface ->
            surface.canvas.clear(0xFF2B4570.toInt())
            surface.makeImageSnapshot().use { it.toComposeImageBitmap() }
        }
        val scene = ImageComposeScene(
            width = 900,
            height = 600,
            density = Density(1f),
        ) {
            HikariaDesktopTheme(
                themeMode = ThemeMode.DARK,
                liquidGlassEnabled = true,
                wallpaper = wallpaper,
                glassSettings = glassSettings,
            ) {
                StaticSnapshotGlassRenderFixture(
                    bakedBitmap = bakedBitmap,
                    liveResizing = liveResizing,
                )
            }
        }
        return try {
            scene.render(0L)
            val surface = scene.render(16_000_000L)
            val encoded = surface.encodeToData(EncodedImageFormat.PNG)
                ?: error("Failed to encode static-snapshot GlassMaterialRenderTest PNG")
            encoded.bytes
        } finally {
            scene.close()
        }
    }

    private fun renderSceneBytes(
        glassSettings: LiuliGlassSettings,
        themeMode: ThemeMode,
    ): ByteArray {
        val wallpaper = ChatWallpaper(
            type = ChatWallpaperType.GRADIENT,
            primaryColor = 0xFF1F3B73.toInt(),
            secondaryColor = 0xFFE06D53.toInt(),
        )
        val scene = ImageComposeScene(
            width = 900,
            height = 600,
            density = Density(1f),
        ) {
            HikariaDesktopTheme(
                themeMode = themeMode,
                liquidGlassEnabled = true,
                wallpaper = wallpaper,
                glassSettings = glassSettings,
            ) {
                GlassRenderFixture(glassSettings = glassSettings)
            }
        }
        return try {
            scene.render(0L)
            val surface = scene.render(16_000_000L)
            val encoded = surface.encodeToData(EncodedImageFormat.PNG)
                ?: error("Failed to encode GlassMaterialRenderTest PNG")
            encoded.bytes
        } finally {
            scene.close()
        }
    }
}

@Composable
private fun StaticSnapshotGlassRenderFixture(
    bakedBitmap: ImageBitmap,
    liveResizing: Boolean,
) {
    val liuli = LocalLiuliPalette.current
    val liquidRoot = rememberKyantLayerBackdrop()
    val liquidChat = rememberKyantLayerBackdrop()
    val liquidCombined = rememberKyantCombinedBackdrop(liquidRoot, liquidChat)
    val rootCoordsRef = androidx.compose.runtime.remember { AtomicReference<LayoutCoordinates?>(null) }
    val staticSnapshot = androidx.compose.runtime.remember(bakedBitmap) {
        StaticPanelWallpaperSnapshot(
            bitmap = bakedBitmap,
            fitCover = true,
            rootCoordsProvider = { rootCoordsRef.get() },
        )
    }

    CompositionLocalProvider(
        LocalLiquidRootBackdrop provides liquidRoot,
        LocalPreBlurredPanelSnapshot provides staticSnapshot,
        LocalWindowLiveResizing provides liveResizing,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { if (it.isAttached) rootCoordsRef.set(it) }
                    .kyantLayerBackdrop(liquidRoot)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF0E1B3D), Color(0xFF6B2D5C), Color(0xFFE06D53)),
                        ),
                    ),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(Color(0xFF4CC9F0), radius = 140.dp.toPx(), center = Offset(240f, 220f))
                    drawCircle(Color(0xFFF72585), radius = 140.dp.toPx(), center = Offset(620f, 380f))
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .chatMessageEdgeFadeMask(
                        topFadeHeight = 48.dp,
                        bottomFadeHeight = 48.dp,
                    )
                    .kyantLayerBackdrop(liquidChat)
                    .padding(32.dp),
            ) {
                Text("Chat content", color = liuli.onOtherBubble)
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(48.dp)
                    .liquidChatMessageEdgeBlurOverlay(contentBackdrop = liquidChat, fromTop = true),
            )

            // 静态侧栏：不覆盖 LocalLiquidBackdrop，走直接贴图快路径
            GlassPanel(
                role = GlassPanelRole.PANEL,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.align(Alignment.CenterStart).padding(12.dp).width(160.dp).height(260.dp),
            ) {
                Text("Static Panel", color = liuli.onGlass, modifier = Modifier.align(Alignment.Center))
            }

            CompositionLocalProvider(
                LocalLiquidBackdrop provides liquidCombined,
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassPanel(
                        role = GlassPanelRole.CAPSULE,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.width(180.dp).height(46.dp),
                    ) {
                        Text("Capsule", color = liuli.onGlass, modifier = Modifier.align(Alignment.Center))
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassRenderFixture(glassSettings: LiuliGlassSettings) {
    val liuli = LocalLiuliPalette.current
    val isLiquid = glassSettings.materialStyle == GlassMaterialStyle.LIQUID
    val frostedRoot = if (!isLiquid) rememberLayerBackdrop() else null
    val frostedChat = if (!isLiquid) rememberLayerBackdrop() else null
    val liquidRoot = if (isLiquid) rememberKyantLayerBackdrop() else null
    val liquidChat = if (isLiquid) rememberKyantLayerBackdrop() else null

    val frostedCombined = if (frostedRoot != null && frostedChat != null) {
        CombinedBackdrop(frostedRoot, frostedChat)
    } else {
        frostedRoot
    }
    val liquidCombined = if (liquidRoot != null && liquidChat != null) {
        rememberKyantCombinedBackdrop(liquidRoot, liquidChat)
    } else {
        liquidRoot
    }

    CompositionLocalProvider(
        LocalRootBackdrop provides frostedRoot,
        LocalLiquidRootBackdrop provides liquidRoot,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (frostedRoot != null) Modifier.layerBackdrop(frostedRoot) else Modifier)
                    .then(if (liquidRoot != null) Modifier.kyantLayerBackdrop(liquidRoot) else Modifier)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF0E1B3D), Color(0xFF6B2D5C), Color(0xFFE06D53)),
                        ),
                    ),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(Color(0xFF4CC9F0), radius = 140.dp.toPx(), center = Offset(240f, 220f))
                    drawCircle(Color(0xFFF72585), radius = 140.dp.toPx(), center = Offset(620f, 380f))
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (frostedChat != null) Modifier.layerBackdrop(frostedChat) else Modifier)
                    .then(if (liquidChat != null) Modifier.kyantLayerBackdrop(liquidChat) else Modifier)
                    .padding(32.dp),
            ) {
                val bubbleShape = ChatBubbleShape(isSelf = false, isTopNear = false, isBottomNear = false)
                CompositionLocalProvider(
                    LocalBackdrop provides frostedRoot,
                    LocalLiquidBackdrop provides liquidRoot,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            modifier = Modifier
                                .liuliBackdropBlur(shape = RoundedCornerShape(12.dp), enabled = true)
                                .clip(RoundedCornerShape(12.dp))
                                .background(liuli.otherBubble)
                                .padding(12.dp),
                        ) {
                            Text("Rounded blur card", color = liuli.onOtherBubble)
                        }
                        Box(
                            modifier = Modifier
                                .liuliBackdropBlur(shape = bubbleShape, enabled = true)
                                .clip(bubbleShape)
                                .background(liuli.otherBubble)
                                .padding(start = 18.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                        ) {
                            Text("Custom bubble shape", color = liuli.onOtherBubble)
                        }
                    }
                }
            }

            if (frostedChat != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(48.dp)
                        .chatMessageEdgeBlurOverlay(contentBackdrop = frostedChat, fromTop = true),
                )
            } else if (liquidChat != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(48.dp)
                        .liquidChatMessageEdgeBlurOverlay(contentBackdrop = liquidChat, fromTop = true),
                )
            }

            CompositionLocalProvider(
                LocalBackdrop provides frostedCombined,
                LocalLiquidBackdrop provides liquidCombined,
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassPanel(
                        role = GlassPanelRole.PANEL,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.width(140.dp).height(64.dp),
                    ) {
                        Text("Panel", color = liuli.onGlass, modifier = Modifier.align(Alignment.Center))
                    }
                    GlassPanel(
                        role = GlassPanelRole.CAPSULE,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.width(180.dp).height(46.dp),
                    ) {
                        Text("Capsule", color = liuli.onGlass, modifier = Modifier.align(Alignment.Center))
                    }
                    GlassPanel(
                        role = GlassPanelRole.POPOVER,
                        elevated = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.width(140.dp).height(64.dp),
                    ) {
                        Text("Popover", color = liuli.onGlass, modifier = Modifier.align(Alignment.Center))
                    }
                    GlassPanel(
                        role = GlassPanelRole.CAPSULE,
                        shape = CircleShape,
                        containerColor = liuli.brand,
                        modifier = Modifier.size(46.dp),
                    ) {
                        Text("+", color = liuli.onBrand, modifier = Modifier.align(Alignment.Center))
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 24.dp, end = 24.dp, bottom = 104.dp)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ComposerDropletVisibility(
                        targetState = "Reply droplet preview",
                        style = ComposerDropletStyle.CAPSULE,
                        pivotX = 0.5f,
                        pivotY = 1f,
                        shadowBleed = 20.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) { text ->
                        GlassPanel(
                            role = GlassPanelRole.PANEL,
                            shape = ComposerOverlayPanelShape,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                            Text(text, color = liuli.onGlass, modifier = Modifier.align(Alignment.CenterStart).padding(horizontal = 14.dp))
                        }
                    }
                    WarmComposerDropletHost(
                        visible = true,
                        style = ComposerDropletStyle.PANEL,
                        pivotX = 0.12f,
                        pivotY = 1f,
                        shadowBleed = 20.dp,
                    ) {
                        GlassPanel(
                            role = GlassPanelRole.PANEL,
                            shape = ComposerOverlayPanelShape,
                            modifier = Modifier.width(220.dp).height(64.dp),
                        ) {
                            Text("Warm panel droplet", color = liuli.onGlass, modifier = Modifier.align(Alignment.Center))
                        }
                    }
                }
            }
        }
    }
}
