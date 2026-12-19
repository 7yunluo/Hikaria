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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import com.kyant.backdrop.backdrops.LayerBackdrop as KyantLayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop as kyantLayerBackdrop
import im.yunluo7.hikaria.data.ChatWallpaper
import im.yunluo7.hikaria.data.ChatWallpaperType
import im.yunluo7.hikaria.ui.liquid.SinglePassLayerBackdrop
import im.yunluo7.hikaria.ui.liquid.StaticPanelWallpaperSnapshot
import im.yunluo7.hikaria.ui.liquid.singlePassLayerBackdrop
import im.yunluo7.hikaria.ui.media.decodeStaticOrFirstFrame
import im.yunluo7.hikaria.ui.theme.GlassMaterialStyle
import im.yunluo7.hikaria.ui.theme.LiuliPalette
import im.yunluo7.hikaria.ui.theme.LocalLiquidGlass
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Color4f
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.ColorMatrix
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Gradient
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Paint as SkiaPaint
import org.jetbrains.skia.Rect as SkiaRect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Shader
import org.jetbrains.skia.Surface
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val PREBLUR_MAX_DIM_PX = 1280
private const val PREBLUR_SYNTH_WIDTH_PX = 1280
private const val PREBLUR_SYNTH_HEIGHT_PX = 800

// 饱和度 1.5x 活力增强矩阵（与液态玻璃 vibrancy 效果对齐）
private val VIBRANCY_COLOR_MATRIX = ColorMatrix(
    floatArrayOf(
        1.3935f, -0.3575f, -0.0360f, 0f, 0f,
        -0.1065f, 1.1425f, -0.0360f, 0f, 0f,
        -0.1065f, -0.3575f, 1.4640f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    ),
)

private fun SkiaImage.toImmutableComposeImageBitmap(): ImageBitmap =
    toComposeImageBitmap().apply {
        runCatching { asSkiaBitmap().setImmutable() }
    }

private fun blurSkiaImageOnce(source: SkiaImage, blurSigma: Float): ImageBitmap? {
    val w = source.width
    val h = source.height
    if (w <= 0 || h <= 0) return null
    val sigma = blurSigma.coerceIn(0.5f, 64f)
    return Surface.makeRasterN32Premul(w, h).use { surface ->
        ImageFilter.makeBlur(sigma, sigma, FilterTileMode.CLAMP).use { blurFilter ->
            SkiaPaint().use { paint ->
                paint.imageFilter = blurFilter
                surface.canvas.drawImage(source, 0f, 0f, paint)
            }
        }
        surface.makeImageSnapshot().use { snapshot ->
            snapshot.toImmutableComposeImageBitmap()
        }
    }
}

private fun buildPreBlurredWallpaperBitmap(
    wallpaper: ChatWallpaper,
    imageBitmap: ImageBitmap?,
    baseColor: Color,
    defaultTint: Color,
    dimAlpha: Float,
    scrimColor: Color,
    scrimAlpha: Float,
    blurDp: Float,
    vibrancy: Boolean,
): ImageBitmap? {
    val hasImage = wallpaper.type == ChatWallpaperType.IMAGE && imageBitmap != null
    val targetW: Int
    val targetH: Int
    if (hasImage) {
        val srcW = imageBitmap.width
        val srcH = imageBitmap.height
        if (srcW <= 0 || srcH <= 0) return null
        val downScale = min(1f, PREBLUR_MAX_DIM_PX.toFloat() / max(srcW, srcH).toFloat())
        targetW = (srcW * downScale).roundToInt().coerceAtLeast(1)
        targetH = (srcH * downScale).roundToInt().coerceAtLeast(1)
    } else {
        targetW = PREBLUR_SYNTH_WIDTH_PX
        targetH = PREBLUR_SYNTH_HEIGHT_PX
    }

    val blurScale = targetW.toFloat() / 1700f
    val sigma = (blurDp * blurScale).coerceIn(0f, 48f)

    return runCatching {
        Surface.makeRasterN32Premul(targetW, targetH).use { rawSurface ->
            val rawCanvas = rawSurface.canvas
            rawCanvas.clear(baseColor.toArgb())
            when (wallpaper.type) {
                ChatWallpaperType.DEFAULT -> {
                    val radius = max(targetW, targetH) * 0.65f
                    Shader.makeRadialGradient(
                        x = targetW * 0.5f,
                        y = targetH * 0.5f,
                        radius = radius,
                        gradient = Gradient(
                            Gradient.Colors(
                                colors = arrayOf(Color4f(defaultTint.toArgb()), Color4f(baseColor.toArgb())),
                                positions = null,
                                tileMode = FilterTileMode.CLAMP,
                                colorSpace = null,
                            ),
                        ),
                    ).use { shader ->
                        SkiaPaint().use { paint ->
                            paint.shader = shader
                            rawCanvas.drawRect(SkiaRect.makeWH(targetW.toFloat(), targetH.toFloat()), paint)
                        }
                    }
                }

                ChatWallpaperType.SOLID -> {
                    val c = if (wallpaper.primaryColor != 0) wallpaper.primaryColor else baseColor.toArgb()
                    rawCanvas.clear(c)
                }

                ChatWallpaperType.GRADIENT -> {
                    val c1 = if (wallpaper.primaryColor != 0) wallpaper.primaryColor else baseColor.toArgb()
                    val c2 = if (wallpaper.secondaryColor != 0) wallpaper.secondaryColor else c1
                    Shader.makeLinearGradient(
                        x0 = 0f,
                        y0 = 0f,
                        x1 = targetW.toFloat(),
                        y1 = targetH.toFloat(),
                        gradient = Gradient(
                            Gradient.Colors(
                                colors = arrayOf(Color4f(c1), Color4f(c2)),
                                positions = null,
                                tileMode = FilterTileMode.CLAMP,
                                colorSpace = null,
                            ),
                        ),
                    ).use { shader ->
                        SkiaPaint().use { paint ->
                            paint.shader = shader
                            rawCanvas.drawRect(SkiaRect.makeWH(targetW.toFloat(), targetH.toFloat()), paint)
                        }
                    }
                }

                ChatWallpaperType.IMAGE -> {
                    val bmp = imageBitmap
                    if (bmp != null) {
                        val skiaBmp = bmp.asSkiaBitmap()
                        SkiaImage.makeFromBitmap(skiaBmp).use { srcImg ->
                            rawCanvas.drawImageRect(
                                image = srcImg,
                                src = SkiaRect.makeWH(srcImg.width.toFloat(), srcImg.height.toFloat()),
                                dst = SkiaRect.makeWH(targetW.toFloat(), targetH.toFloat()),
                                samplingMode = SamplingMode.LINEAR,
                                paint = null,
                                strict = false,
                            )
                        }
                        if (dimAlpha > 0.005f) {
                            SkiaPaint().use { paint ->
                                paint.color = Color.Black.copy(alpha = dimAlpha).toArgb()
                                rawCanvas.drawRect(SkiaRect.makeWH(targetW.toFloat(), targetH.toFloat()), paint)
                            }
                        }
                    }
                }
            }

            if (scrimAlpha > 0.005f) {
                SkiaPaint().use { paint ->
                    paint.color = scrimColor.copy(alpha = scrimAlpha).toArgb()
                    rawCanvas.drawRect(SkiaRect.makeWH(targetW.toFloat(), targetH.toFloat()), paint)
                }
            }

            rawSurface.makeImageSnapshot().use { rawSnapshot ->
                if (!vibrancy && sigma <= 0.1f) {
                    return@use rawSnapshot.toImmutableComposeImageBitmap()
                }
                Surface.makeRasterN32Premul(targetW, targetH).use { filteredSurface ->
                    val cf = if (vibrancy) ColorFilter.makeMatrix(VIBRANCY_COLOR_MATRIX) else null
                    val cfFilter = cf?.let { ImageFilter.makeColorFilter(it, null, null) }
                    val finalFilter = if (sigma > 0.1f) {
                        ImageFilter.makeBlur(sigma, sigma, FilterTileMode.CLAMP, cfFilter, null)
                    } else {
                        cfFilter
                    }
                    try {
                        SkiaPaint().use { paint ->
                            paint.imageFilter = finalFilter
                            filteredSurface.canvas.drawImage(rawSnapshot, 0f, 0f, paint)
                        }
                    } finally {
                        if (finalFilter !== cfFilter) finalFilter?.close()
                        cfFilter?.close()
                        cf?.close()
                    }
                    filteredSurface.makeImageSnapshot().use { filteredSnapshot ->
                        filteredSnapshot.toImmutableComposeImageBitmap()
                    }
                }
            }
        }
    }.getOrNull()
}

/**
 * 在 IO 线程解码壁纸图片，并在启用壁纸模糊时执行一次性离线 Skia 模糊，消除每帧 Modifier.blur 开销。
 */
@Composable
fun rememberDecodedWallpaperImageBitmap(wallpaper: ChatWallpaper): ImageBitmap? = produceState<ImageBitmap?>(
    initialValue = null,
    key1 = wallpaper.type,
    key2 = wallpaper.imagePath,
    key3 = wallpaper.blurDp,
) {
    value = if (wallpaper.type == ChatWallpaperType.IMAGE) {
        val path = wallpaper.imagePath?.takeIf { it.isNotBlank() }
        if (path != null) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = File(path).readBytes()
                    val decoded = decodeStaticOrFirstFrame(bytes, maxDimensionPx = 2560)?.bitmap ?: return@runCatching null
                    if (wallpaper.blurDp > 0.5f) {
                        SkiaImage.makeFromBitmap(decoded.asSkiaBitmap()).use { src ->
                            blurSkiaImageOnce(src, wallpaper.blurDp) ?: decoded
                        }
                    } else {
                        decoded.apply { runCatching { asSkiaBitmap().setImmutable() } }
                    }
                }.getOrNull()
            }
        } else {
            null
        }
    } else {
        null
    }
}.value

/**
 * 在后台线程预烘静态侧栏面板专用的“活力 + 模糊 + 暗角遮罩”不可变壁纸纹理快照，
 * 使 RoomsPane / RightSidePanel 等仅采样根壁纸的岛屿直接执行单次 GPU 贴图绘制，不占用每帧离屏模糊预算。
 */
@Composable
fun rememberStaticPanelWallpaperSnapshot(
    wallpaper: ChatWallpaper,
    imageBitmap: ImageBitmap?,
    liuli: LiuliPalette,
    rootCoordsProvider: () -> LayoutCoordinates?,
): StaticPanelWallpaperSnapshot? {
    val isLiquid = liuli.materialStyle == GlassMaterialStyle.LIQUID
    val enabled = LocalLiquidGlass.current && (isLiquid || liuli.blurDp > 0.5f)
    val baseColor = if (liuli.isDark) Color.Black else Color.White
    val defaultTint = MiuixTheme.colorScheme.primary.copy(alpha = if (liuli.isDark) 0.08f else 0.06f)
    val panelBlurDp = if (isLiquid) {
        (liuli.liquidBlurDp * 1.35f).coerceIn(0f, 32f)
    } else {
        liuli.blurDp.coerceIn(0f, 32f)
    }
    val vibrancy = isLiquid && liuli.liquidVibrancy
    val scrimAlpha = if (liuli.hasWallpaper) liuli.scrimAlpha else 0f

    val bakedBitmap = produceState<ImageBitmap?>(
        initialValue = null,
        key1 = enabled,
        key2 = wallpaper to (imageBitmap to panelBlurDp),
        key3 = Triple(liuli.isDark, vibrancy, scrimAlpha to liuli.scrimColor),
    ) {
        if (!enabled) {
            value = null
            return@produceState
        }
        if (wallpaper.type == ChatWallpaperType.IMAGE && imageBitmap == null) {
            value = null
            return@produceState
        }
        value = withContext(Dispatchers.Default) {
            buildPreBlurredWallpaperBitmap(
                wallpaper = wallpaper,
                imageBitmap = imageBitmap,
                baseColor = baseColor,
                defaultTint = defaultTint,
                dimAlpha = wallpaper.dimAlpha,
                scrimColor = liuli.scrimColor,
                scrimAlpha = scrimAlpha,
                blurDp = panelBlurDp,
                vibrancy = vibrancy,
            )
        }
    }.value

    return remember(bakedBitmap, liuli.wallpaperFitCover, rootCoordsProvider) {
        bakedBitmap?.let {
            StaticPanelWallpaperSnapshot(
                bitmap = it,
                fitCover = liuli.wallpaperFitCover,
                rootCoordsProvider = rootCoordsProvider,
            )
        }
    }
}

@Composable
fun WallpaperLayer(
    wallpaper: ChatWallpaper,
    rootBackdrop: LayerBackdrop? = null,
    liquidRootBackdrop: KyantLayerBackdrop? = null,
    singlePassBackdrop: SinglePassLayerBackdrop? = null,
    preDecodedImageBitmap: ImageBitmap? = null,
    onRootCoordinatesChanged: ((LayoutCoordinates) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val baseColor = if (liuli.isDark) Color.Black else Color.White
    val defaultTint = MiuixTheme.colorScheme.primary.copy(alpha = if (liuli.isDark) 0.08f else 0.06f)
    val imageBitmap = preDecodedImageBitmap ?: rememberDecodedWallpaperImageBitmap(wallpaper)
    val wallpaperCacheKey = remember(
        wallpaper,
        imageBitmap,
        baseColor,
        defaultTint,
        liuli.hasWallpaper,
        liuli.scrimColor,
        liuli.scrimAlpha,
        liuli.wallpaperFitCover,
    ) {
        WallpaperStaticCacheKey(
            wallpaper = wallpaper,
            imageBitmap = imageBitmap,
            baseColorArgb = baseColor.toArgb(),
            defaultTintArgb = defaultTint.toArgb(),
            hasWallpaper = liuli.hasWallpaper,
            scrimColorArgb = liuli.scrimColor.toArgb(),
            scrimAlpha = liuli.scrimAlpha,
            fitCover = liuli.wallpaperFitCover,
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (onRootCoordinatesChanged != null) {
                    Modifier.onPlaced { coords ->
                        if (coords.isAttached) {
                            onRootCoordinatesChanged(coords)
                        }
                    }
                } else {
                    Modifier
                },
            )
            .then(
                if (singlePassBackdrop != null) {
                    Modifier.singlePassLayerBackdrop(
                        backdrop = singlePassBackdrop,
                        staticContentKey = wallpaperCacheKey,
                    )
                } else {
                    Modifier
                },
            )
            .then(if (rootBackdrop != null) Modifier.layerBackdrop(rootBackdrop) else Modifier)
            .then(if (liquidRootBackdrop != null) Modifier.kyantLayerBackdrop(liquidRootBackdrop) else Modifier)
            .background(baseColor),
    ) {
        when (wallpaper.type) {
            ChatWallpaperType.DEFAULT -> {
                val radialBrush = remember(defaultTint, baseColor) {
                    Brush.radialGradient(colors = listOf(defaultTint, baseColor))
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
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = null,
                        contentScale = if (liuli.wallpaperFitCover) ContentScale.Crop else ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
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

private data class WallpaperStaticCacheKey(
    val wallpaper: ChatWallpaper,
    val imageBitmap: ImageBitmap?,
    val baseColorArgb: Int,
    val defaultTintArgb: Int,
    val hasWallpaper: Boolean,
    val scrimColorArgb: Int,
    val scrimAlpha: Float,
    val fitCover: Boolean,
)
