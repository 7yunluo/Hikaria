// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import im.yunluo7.hikaria.data.ChatWallpaper
import im.yunluo7.hikaria.data.ChatWallpaperType
import im.yunluo7.hikaria.ui.media.decodeStaticOrFirstFrame
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.kyant.backdrop.backdrops.LayerBackdrop as KyantLayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop as kyantLayerBackdrop
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File

@Composable
fun WallpaperLayer(
    wallpaper: ChatWallpaper,
    rootBackdrop: LayerBackdrop?,
    liquidRootBackdrop: KyantLayerBackdrop? = null,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val baseColor = if (liuli.isDark) Color.Black else Color.White

    val imageBitmap = produceState<ImageBitmap?>(
        initialValue = null,
        key1 = wallpaper.type,
        key2 = wallpaper.imagePath,
    ) {
        value = if (wallpaper.type == ChatWallpaperType.IMAGE) {
            val path = wallpaper.imagePath?.takeIf { it.isNotBlank() }
            if (path != null) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        val bytes = File(path).readBytes()
                        decodeStaticOrFirstFrame(bytes, maxDimensionPx = 2560)?.bitmap
                    }.getOrNull()
                }
            } else {
                null
            }
        } else {
            null
        }
    }.value

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(if (rootBackdrop != null) Modifier.layerBackdrop(rootBackdrop) else Modifier)
            .then(if (liquidRootBackdrop != null) Modifier.kyantLayerBackdrop(liquidRootBackdrop) else Modifier)
            .background(baseColor),
    ) {
        when (wallpaper.type) {
            ChatWallpaperType.DEFAULT -> {
                val tint = MiuixTheme.colorScheme.primary.copy(alpha = if (liuli.isDark) 0.08f else 0.06f)
                val radialBrush = remember(tint, baseColor) {
                    Brush.radialGradient(colors = listOf(tint, baseColor))
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(radialBrush),
                )
            }

            ChatWallpaperType.SOLID -> {
                val color = if (wallpaper.primaryColor != 0) Color(wallpaper.primaryColor) else baseColor
                Box(modifier = Modifier.fillMaxSize().background(color))
            }

            ChatWallpaperType.GRADIENT -> {
                val c1 = if (wallpaper.primaryColor != 0) Color(wallpaper.primaryColor) else baseColor
                val c2 = if (wallpaper.secondaryColor != 0) Color(wallpaper.secondaryColor) else c1
                val linearBrush = remember(c1, c2) {
                    Brush.linearGradient(colors = listOf(c1, c2))
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(linearBrush),
                )
            }

            ChatWallpaperType.IMAGE -> {
                if (imageBitmap != null) {
                    val imgMod = if (wallpaper.blurDp > 0.5f) {
                        Modifier.fillMaxSize().blur(wallpaper.blurDp.dp)
                    } else {
                        Modifier.fillMaxSize()
                    }
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = null,
                        contentScale = if (liuli.wallpaperFitCover) ContentScale.Crop else ContentScale.Fit,
                        modifier = imgMod,
                    )
                    if (wallpaper.dimAlpha > 0.005f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = wallpaper.dimAlpha)),
                        )
                    }
                }
            }
        }

        if (liuli.hasWallpaper && liuli.scrimAlpha > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(liuli.scrimColor.copy(alpha = liuli.scrimAlpha)),
            )
        }
    }
}
