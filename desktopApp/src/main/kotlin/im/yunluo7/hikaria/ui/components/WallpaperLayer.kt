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
import androidx.compose.ui.platform.LocalDensity
import com.kyant.backdrop.backdrops.LayerBackdrop as KyantLayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop as kyantLayerBackdrop
import im.yunluo7.hikaria.data.ChatWallpaper
import im.yunluo7.hikaria.data.ChatWallpaperType
import im.yunluo7.hikaria.platform.LocalWindowDeepHibernating
import im.yunluo7.hikaria.ui.liquid.SinglePassLayerBackdrop
import im.yunluo7.hikaria.ui.liquid.StaticPanelWallpaperSnapshot
import im.yunluo7.hikaria.ui.liquid.convertBlurRadiusToSigma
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
import java.awt.GraphicsEnvironment
import java.io.File
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val PREBLUR_MAX_DIM_PX = 1280
private const val PREBLUR_SYNTH_WIDTH_PX = 1280
private const val PREBLUR_SYNTH_HEIGHT_PX = 800
internal const val WALLPAPER_COVER_MAX_DIM_PX = 2560

internal fun computeWallpaperDecodeMaxDimensionPx(
    screenWidthLogicalPx: Int,
    screenHeightLogicalPx: Int,
    scaleX: Double = 1.0,
    scaleY: Double = 1.0,
    fitCover: Boolean = true,
): Int {
    if (fitCover) return WALLPAPER_COVER_MAX_DIM_PX
    val safeScaleX = if (scaleX.isFinite() && scaleX > 0.0) scaleX else 1.0
    val safeScaleY = if (scaleY.isFinite() && scaleY > 0.0) scaleY else 1.0
    val physW = ceil(screenWidthLogicalPx.coerceAtLeast(0).toDouble() * safeScaleX).toInt()
    val physH = ceil(screenHeightLogicalPx.coerceAtLeast(0).toDouble() * safeScaleY).toInt()
    val maxEdge = max(physW, physH)
    if (maxEdge <= 0) return WALLPAPER_COVER_MAX_DIM_PX
    return maxEdge.coerceIn(1280, WALLPAPER_COVER_MAX_DIM_PX)
}

internal fun resolveRawDisplaySizePx(): Pair<Int, Int> = runCatching {
    val ge = GraphicsEnvironment.getLocalGraphicsEnvironment()
    if (ge.isHeadlessInstance) return@runCatching 1920 to 1080
    var bestW = 0
    var bestH = 0
    var bestEdge = 0
    for (gd in ge.screenDevices) {
        val gc = gd.defaultConfiguration ?: continue
        val bounds = gc.bounds
        val tx = gc.defaultTransform
        val safeScaleX = tx?.scaleX?.takeIf { it.isFinite() && it > 0.0 } ?: 1.0
        val safeScaleY = tx?.scaleY?.takeIf { it.isFinite() && it > 0.0 } ?: 1.0
        val physW = ceil(bounds.width.coerceAtLeast(0).toDouble() * safeScaleX).toInt()
        val physH = ceil(bounds.height.coerceAtLeast(0).toDouble() * safeScaleY).toInt()
        val edge = max(physW, physH)
        if (edge > bestEdge) {
            bestEdge = edge
            bestW = physW
            bestH = physH
        }
    }
    if (bestEdge > 0) bestW to bestH else 1920 to 1080
}.getOrDefault(1920 to 1080)

internal fun resolveRawDisplayMaxEdgePx(): Int {
    val (w, h) = resolveRawDisplaySizePx()
    return max(w, h)
}

internal fun resolveActiveDisplayMaxEdgePx(): Int =
    resolveRawDisplayMaxEdgePx().coerceIn(1280, WALLPAPER_COVER_MAX_DIM_PX)

/**
 * Computes pixel-space Gaussian blur sigma for an offline-blurred wallpaper bitmap rendered into a
 * container of physical size `(containerWidthPx, containerHeightPx)` using either `ContentScale.Crop`
 * (`fitCover = true`) or `ContentScale.Fit` (`fitCover = false`), matching live `Modifier.blur(blurDp.dp)`.
 */
internal fun computeWallpaperBlurSigmaForContainerPx(
    blurDp: Float,
    density: Float,
    bitmapWidthPx: Int,
    bitmapHeightPx: Int,
    containerWidthPx: Float,
    containerHeightPx: Float,
    fitCover: Boolean,
): Float {
    if (!blurDp.isFinite() || blurDp <= 0.5f) return 0f
    val safeDensity = if (density.isFinite() && density > 0f) density else 1f
    val displaySigmaPx = convertBlurRadiusToSigma(blurDp * safeDensity)
    val bmpW = bitmapWidthPx.coerceAtLeast(1).toFloat()
    val bmpH = bitmapHeightPx.coerceAtLeast(1).toFloat()
    val safeContainerW = containerWidthPx.takeIf { it.isFinite() && it > 1f }
    val safeContainerH = containerHeightPx.takeIf { it.isFinite() && it > 1f }
    val drawScale = if (safeContainerW != null && safeContainerH != null) {
        if (fitCover) {
            max(safeContainerW / bmpW, safeContainerH / bmpH)
        } else {
            min(safeContainerW / bmpW, safeContainerH / bmpH)
        }
    } else {
        1f
    }.coerceIn(0.1f, 8.0f)
    return (displaySigmaPx / drawScale).coerceIn(0.5f, 64f)
}

/**
 * Computes pixel-space Gaussian blur sigma for an offline-blurred wallpaper bitmap so visual
 * blur strength matches `Modifier.blur(blurDp.dp)` consistently across 1×/1.5×/2× displays,
 * decoded bitmap resolutions (1280–2560px), and Settings preview cards.
 */
internal fun computeWallpaperBlurSigmaPx(
    blurDp: Float,
    density: Float,
    bitmapMaxEdgePx: Int,
    renderedMaxEdgePx: Float,
): Float {
    if (!blurDp.isFinite() || blurDp <= 0.5f) return 0f
    val safeDensity = if (density.isFinite() && density > 0f) density else 1f
    val displaySigmaPx = convertBlurRadiusToSigma(blurDp * safeDensity)
    val safeRendered = renderedMaxEdgePx.takeIf { it.isFinite() && it > 1f }
        ?: bitmapMaxEdgePx.coerceAtLeast(1).toFloat()
    val bitmapToDisplayScale = (bitmapMaxEdgePx.coerceAtLeast(1).toFloat() / safeRendered)
        .coerceIn(0.1f, 2.0f)
    return (displaySigmaPx * bitmapToDisplayScale).coerceIn(0.5f, 64f)
}

internal fun computePreBlurTargetSize(
    type: ChatWallpaperType,
    srcWidth: Int,
    srcHeight: Int,
    blurDp: Float,
): Pair<Int, Int>? = when {
    type == ChatWallpaperType.SOLID -> 4 to 4
    type == ChatWallpaperType.IMAGE && srcWidth > 0 && srcHeight > 0 -> {
        val downScale = min(1f, PREBLUR_MAX_DIM_PX.toFloat() / max(srcWidth, srcHeight).toFloat())
        (srcWidth * downScale).roundToInt().coerceAtLeast(1) to
            (srcHeight * downScale).roundToInt().coerceAtLeast(1)
    }
    type == ChatWallpaperType.IMAGE -> null
    else -> PREBLUR_SYNTH_WIDTH_PX to PREBLUR_SYNTH_HEIGHT_PX
}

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

internal fun blurImageBitmapOnce(source: ImageBitmap, blurSigma: Float): ImageBitmap? {
    val skBmp = source.asSkiaBitmap()
    if (skBmp.width <= 0 || skBmp.height <= 0) return null
    return runCatching {
        SkiaImage.makeFromBitmap(skBmp).use { src ->
            blurSkiaImageOnce(src, blurSigma)
        }
    }.getOrNull()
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
    val targetSize = computePreBlurTargetSize(
        type = wallpaper.type,
        srcWidth = imageBitmap?.width ?: 0,
        srcHeight = imageBitmap?.height ?: 0,
        blurDp = blurDp,
    ) ?: return null
    val targetW = targetSize.first
    val targetH = targetSize.second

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
                            paint.isDither = true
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
                            paint.isDither = true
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
                                samplingMode = SamplingMode.MITCHELL,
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
fun rememberDecodedWallpaperImageBitmap(wallpaper: ChatWallpaper): ImageBitmap? {
    val isDeepHibernating = LocalWindowDeepHibernating.current
    val fitCover = LocalLiuliPalette.current.wallpaperFitCover
    val density = LocalDensity.current.density
    val rawDisplaySizePx = remember(density) { resolveRawDisplaySizePx() }
    val rawDisplayMaxEdgePx = max(rawDisplaySizePx.first, rawDisplaySizePx.second)
    val maxDimPx = remember(rawDisplayMaxEdgePx, fitCover) {
        if (fitCover) WALLPAPER_COVER_MAX_DIM_PX else rawDisplayMaxEdgePx.coerceIn(1280, WALLPAPER_COVER_MAX_DIM_PX)
    }
    return produceState<ImageBitmap?>(
        initialValue = null,
        key1 = wallpaper.type to isDeepHibernating,
        key2 = wallpaper.imagePath to (maxDimPx to fitCover),
        key3 = Triple(wallpaper.blurDp, density, rawDisplaySizePx),
    ) {
        if (isDeepHibernating) {
            value = null
            return@produceState
        }
        value = if (wallpaper.type == ChatWallpaperType.IMAGE) {
            val path = wallpaper.imagePath?.takeIf { it.isNotBlank() }
            if (path != null) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        val bytes = File(path).readBytes()
                        val decoded = decodeStaticOrFirstFrame(bytes, maxDimensionPx = maxDimPx)?.bitmap
                            ?: return@runCatching null
                        if (wallpaper.blurDp > 0.5f) {
                            val sigmaPx = computeWallpaperBlurSigmaForContainerPx(
                                blurDp = wallpaper.blurDp,
                                density = density,
                                bitmapWidthPx = decoded.width,
                                bitmapHeightPx = decoded.height,
                                containerWidthPx = rawDisplaySizePx.first.toFloat(),
                                containerHeightPx = rawDisplaySizePx.second.toFloat(),
                                fitCover = fitCover,
                            )
                            val blurred = SkiaImage.makeFromBitmap(decoded.asSkiaBitmap()).use { src ->
                                blurSkiaImageOnce(src, sigmaPx)
                            }
                            if (blurred != null && blurred !== decoded) {
                                runCatching { decoded.asSkiaBitmap().close() }
                                blurred
                            } else {
                                decoded.apply { runCatching { asSkiaBitmap().setImmutable() } }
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
}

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
    val isDeepHibernating = LocalWindowDeepHibernating.current
    val isLiquid = liuli.materialStyle == GlassMaterialStyle.LIQUID
    val enabled = !isDeepHibernating && LocalLiquidGlass.current && (isLiquid || liuli.blurDp > 0.5f)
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
