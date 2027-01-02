// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import im.yunluo7.hikaria.data.ChatWallpaper
import im.yunluo7.hikaria.data.ChatWallpaperType
import im.yunluo7.hikaria.data.argbLuminance
import im.yunluo7.hikaria.data.effectiveWallpaperDimAlpha
import im.yunluo7.hikaria.data.resolveWallpaperIsDark
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import im.yunluo7.hikaria.ui.theme.LocalDimChatWallpaperInDarkMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File
import java.util.concurrent.ConcurrentHashMap

@Immutable
data class ChatWallpaperStyle(
    val isCustomWallpaper: Boolean = false,
    val isDarkBackdrop: Boolean = false,
    val senderNameColor: Color = Color.Unspecified,
    val senderHeaderScrimColor: Color = Color.Transparent,
    val hintTextColor: Color = Color.Unspecified,
    val markdownBadgeBackground: Color = Color.Transparent,
    val markdownBadgeTextColor: Color = Color.Unspecified,
    val topEdgeFadeColor: Color = Color.Unspecified,
    val bottomEdgeFadeColor: Color = Color.Unspecified,
)

val LocalChatWallpaperStyle = compositionLocalOf<ChatWallpaperStyle?> { null }

private data class WallpaperImageMetrics(
    val luminance: Float,
    val topArgb: Int,
    val bottomArgb: Int,
)

private data class WallpaperFileMeta(
    val file: File,
    val exists: Boolean,
    val lastModified: Long,
)

private val wallpaperImageMetricsCache = ConcurrentHashMap<String, WallpaperImageMetrics>()
private val wallpaperFileMetaCache = ConcurrentHashMap<String, WallpaperFileMeta>()

internal fun clearWallpaperMetaCaches() {
    wallpaperImageMetricsCache.clear()
    wallpaperFileMetaCache.clear()
}

@Composable
private fun rememberWallpaperFileMeta(path: String?): WallpaperFileMeta? {
    val cleanPath = path?.takeIf { it.isNotBlank() } ?: return null
    val meta by produceState<WallpaperFileMeta?>(
        initialValue = wallpaperFileMetaCache[cleanPath],
        key1 = cleanPath,
    ) {
        val fresh = withContext(Dispatchers.IO) {
            val f = File(cleanPath)
            val exists = f.exists()
            WallpaperFileMeta(
                file = f,
                exists = exists,
                lastModified = if (exists) f.lastModified() else 0L,
            )
        }
        wallpaperFileMetaCache[cleanPath] = fresh
        value = fresh
    }
    return meta
}

internal fun resolveWallpaperEdgeFadeColors(
    wallpaper: ChatWallpaper,
    fallbackColor: Color,
    sampledTopArgb: Int? = null,
    sampledBottomArgb: Int? = null,
    isDarkTheme: Boolean = false,
    dimInDarkModeEnabled: Boolean = wallpaper.dimInDarkMode,
): Pair<Color, Color> {
    val effectiveDim = effectiveWallpaperDimAlpha(
        wallpaper = wallpaper,
        isDarkTheme = isDarkTheme,
        dimInDarkModeEnabled = dimInDarkModeEnabled,
    )
    val factor = (1f - effectiveDim).coerceIn(0f, 1f)
    val darken: (Color) -> Color = { base ->
        if (effectiveDim <= 0.0001f) {
            base
        } else {
            Color(
                red = (base.red * factor).coerceIn(0f, 1f),
                green = (base.green * factor).coerceIn(0f, 1f),
                blue = (base.blue * factor).coerceIn(0f, 1f),
                alpha = 1f,
            )
        }
    }
    return when (wallpaper.type) {
        ChatWallpaperType.DEFAULT -> fallbackColor to fallbackColor

        ChatWallpaperType.SOLID -> {
            val raw = if (wallpaper.primaryColor != 0) Color(wallpaper.primaryColor) else fallbackColor
            val c = darken(raw)
            c to c
        }

        ChatWallpaperType.GRADIENT -> {
            val rawStart = if (wallpaper.primaryColor != 0) Color(wallpaper.primaryColor) else fallbackColor
            val rawEnd = if (wallpaper.secondaryColor != 0) Color(wallpaper.secondaryColor) else rawStart
            darken(rawStart) to darken(rawEnd)
        }

        ChatWallpaperType.IMAGE -> {
            val fallbackDimmed = darken(fallbackColor)
            val top = sampledTopArgb?.let { darken(Color(it)) } ?: fallbackDimmed
            val bottom = sampledBottomArgb?.let { darken(Color(it)) } ?: fallbackDimmed
            top to bottom
        }
    }
}

private fun computeWallpaperImageMetrics(file: File): WallpaperImageMetrics? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    runCatching {
        BitmapFactory.decodeFile(file.absolutePath, bounds)
    }.onFailure { return null }
    val width = bounds.outWidth
    val height = bounds.outHeight
    if (width <= 0 || height <= 0) return null

    var sample = 1
    while (width / sample > 32 || height / sample > 32) {
        sample *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = sample.coerceAtLeast(1)
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val bitmap = runCatching {
        BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
    }.getOrNull() ?: return null
    return try {
        val bw = bitmap.width
        val bh = bitmap.height
        if (bw <= 0 || bh <= 0) return null
        val pixels = IntArray(bw * bh)
        bitmap.getPixels(pixels, 0, bw, 0, 0, bw, bh)
        val bandRows = maxOf(1, bh / 6)
        val bottomStartRow = (bh - bandRows).coerceAtLeast(0)
        var sum = 0.0
        var topR = 0L
        var topG = 0L
        var topB = 0L
        var topCount = 0L
        var botR = 0L
        var botG = 0L
        var botB = 0L
        var botCount = 0L
        for (y in 0 until bh) {
            val rowOffset = y * bw
            for (x in 0 until bw) {
                val pixel = pixels[rowOffset + x]
                sum += argbLuminance(pixel).toDouble()
                if (y < bandRows) {
                    topR += (pixel shr 16) and 0xFF
                    topG += (pixel shr 8) and 0xFF
                    topB += pixel and 0xFF
                    topCount++
                }
                if (y >= bottomStartRow) {
                    botR += (pixel shr 16) and 0xFF
                    botG += (pixel shr 8) and 0xFF
                    botB += pixel and 0xFF
                    botCount++
                }
            }
        }
        val topArgb = if (topCount > 0L) {
            android.graphics.Color.argb(
                255,
                (topR / topCount).toInt().coerceIn(0, 255),
                (topG / topCount).toInt().coerceIn(0, 255),
                (topB / topCount).toInt().coerceIn(0, 255),
            )
        } else {
            android.graphics.Color.TRANSPARENT
        }
        val bottomArgb = if (botCount > 0L) {
            android.graphics.Color.argb(
                255,
                (botR / botCount).toInt().coerceIn(0, 255),
                (botG / botCount).toInt().coerceIn(0, 255),
                (botB / botCount).toInt().coerceIn(0, 255),
            )
        } else {
            android.graphics.Color.TRANSPARENT
        }
        WallpaperImageMetrics(
            luminance = (sum / pixels.size).toFloat().coerceIn(0f, 1f),
            topArgb = topArgb,
            bottomArgb = bottomArgb,
        )
    } catch (_: Throwable) {
        null
    } finally {
        bitmap.recycle()
    }
}

@Composable
fun rememberChatWallpaperStyle(
    wallpaper: ChatWallpaper,
    dimInDarkMode: Boolean = LocalDimChatWallpaperInDarkMode.current,
): ChatWallpaperStyle {
    val themeIsDark = LocalChatColors.current.isDark
    val fallbackBg = MiuixTheme.colorScheme.background
    val defaultVariant = MiuixTheme.colorScheme.onBackgroundVariant
    val fileMeta = rememberWallpaperFileMeta(
        if (wallpaper.type == ChatWallpaperType.IMAGE) wallpaper.imagePath else null,
    )
    val imageFile = fileMeta?.takeIf { it.exists }?.file
    val cacheKey = remember(fileMeta) {
        fileMeta?.takeIf { it.exists }?.let { "${it.file.absolutePath}:${it.lastModified}" }
    }
    val imageMetrics by produceState<WallpaperImageMetrics?>(
        initialValue = cacheKey?.let { wallpaperImageMetricsCache[it] },
        key1 = cacheKey,
    ) {
        if (imageFile == null || cacheKey == null) {
            value = null
            return@produceState
        }
        val cached = wallpaperImageMetricsCache[cacheKey]
        if (cached != null) {
            value = cached
            return@produceState
        }
        val computed = withContext(Dispatchers.IO) { computeWallpaperImageMetrics(imageFile) }
        if (computed != null) {
            wallpaperImageMetricsCache[cacheKey] = computed
        }
        value = computed
    }

    val hasActiveImage = wallpaper.type == ChatWallpaperType.IMAGE && imageFile != null
    val isDarkBackdrop = remember(wallpaper, themeIsDark, dimInDarkMode, imageMetrics) {
        resolveWallpaperIsDark(
            wallpaper = wallpaper,
            fallbackIsDark = themeIsDark,
            rawImageLuminance = imageMetrics?.luminance,
            isDarkTheme = themeIsDark,
            dimInDarkModeEnabled = dimInDarkMode,
        )
    }
    val (topEdgeFadeColor, bottomEdgeFadeColor) = remember(
        wallpaper,
        hasActiveImage,
        isDarkBackdrop,
        themeIsDark,
        dimInDarkMode,
        fallbackBg,
        imageMetrics,
    ) {
        if (wallpaper.type == ChatWallpaperType.IMAGE && !hasActiveImage) {
            fallbackBg to fallbackBg
        } else {
            resolveWallpaperEdgeFadeColors(
                wallpaper = wallpaper,
                fallbackColor = if (hasActiveImage && isDarkBackdrop) Color.Black else fallbackBg,
                sampledTopArgb = imageMetrics?.topArgb,
                sampledBottomArgb = imageMetrics?.bottomArgb,
                isDarkTheme = themeIsDark,
                dimInDarkModeEnabled = dimInDarkMode,
            )
        }
    }

    return remember(
        wallpaper.type,
        hasActiveImage,
        isDarkBackdrop,
        themeIsDark,
        defaultVariant,
        topEdgeFadeColor,
        bottomEdgeFadeColor,
    ) {
        when {
            wallpaper.type == ChatWallpaperType.DEFAULT ||
                (wallpaper.type == ChatWallpaperType.IMAGE && !hasActiveImage) -> {
                ChatWallpaperStyle(
                    isCustomWallpaper = false,
                    isDarkBackdrop = themeIsDark,
                    senderNameColor = defaultVariant,
                    senderHeaderScrimColor = Color.Transparent,
                    hintTextColor = defaultVariant.copy(alpha = 0.65f),
                    markdownBadgeBackground = defaultVariant.copy(alpha = 0.12f),
                    markdownBadgeTextColor = defaultVariant,
                    topEdgeFadeColor = topEdgeFadeColor,
                    bottomEdgeFadeColor = bottomEdgeFadeColor,
                )
            }

            hasActiveImage -> {
                if (isDarkBackdrop) {
                    ChatWallpaperStyle(
                        isCustomWallpaper = true,
                        isDarkBackdrop = true,
                        senderNameColor = Color.White.copy(alpha = 0.94f),
                        senderHeaderScrimColor = Color.Black.copy(alpha = 0.36f),
                        hintTextColor = Color.White.copy(alpha = 0.86f),
                        markdownBadgeBackground = Color.White.copy(alpha = 0.16f),
                        markdownBadgeTextColor = Color.White.copy(alpha = 0.90f),
                        topEdgeFadeColor = topEdgeFadeColor,
                        bottomEdgeFadeColor = bottomEdgeFadeColor,
                    )
                } else {
                    val darkInk = Color(0xFF1A1E26)
                    ChatWallpaperStyle(
                        isCustomWallpaper = true,
                        isDarkBackdrop = false,
                        senderNameColor = darkInk.copy(alpha = 0.92f),
                        senderHeaderScrimColor = Color.White.copy(alpha = 0.72f),
                        hintTextColor = darkInk.copy(alpha = 0.82f),
                        markdownBadgeBackground = darkInk.copy(alpha = 0.10f),
                        markdownBadgeTextColor = darkInk.copy(alpha = 0.82f),
                        topEdgeFadeColor = topEdgeFadeColor,
                        bottomEdgeFadeColor = bottomEdgeFadeColor,
                    )
                }
            }

            else -> {
                if (isDarkBackdrop) {
                    ChatWallpaperStyle(
                        isCustomWallpaper = true,
                        isDarkBackdrop = true,
                        senderNameColor = Color.White.copy(alpha = 0.88f),
                        senderHeaderScrimColor = Color.Transparent,
                        hintTextColor = Color.White.copy(alpha = 0.72f),
                        markdownBadgeBackground = Color.White.copy(alpha = 0.14f),
                        markdownBadgeTextColor = Color.White.copy(alpha = 0.86f),
                        topEdgeFadeColor = topEdgeFadeColor,
                        bottomEdgeFadeColor = bottomEdgeFadeColor,
                    )
                } else {
                    val darkInk = Color(0xFF1F242D)
                    ChatWallpaperStyle(
                        isCustomWallpaper = true,
                        isDarkBackdrop = false,
                        senderNameColor = darkInk.copy(alpha = 0.84f),
                        senderHeaderScrimColor = Color.Transparent,
                        hintTextColor = darkInk.copy(alpha = 0.68f),
                        markdownBadgeBackground = darkInk.copy(alpha = 0.10f),
                        markdownBadgeTextColor = darkInk.copy(alpha = 0.78f),
                        topEdgeFadeColor = topEdgeFadeColor,
                        bottomEdgeFadeColor = bottomEdgeFadeColor,
                    )
                }
            }
        }
    }
}

@Composable
fun ChatWallpaperBackground(
    wallpaper: ChatWallpaper,
    fallbackColor: Color,
    modifier: Modifier = Modifier,
    isDarkTheme: Boolean = LocalChatColors.current.isDark,
    dimInDarkMode: Boolean = LocalDimChatWallpaperInDarkMode.current,
) {
    val scrimAlpha = effectiveWallpaperDimAlpha(
        wallpaper = wallpaper,
        isDarkTheme = isDarkTheme,
        dimInDarkModeEnabled = dimInDarkMode,
    )
    when (wallpaper.type) {
        ChatWallpaperType.DEFAULT -> {
            Box(modifier = modifier.background(fallbackColor))
        }

        ChatWallpaperType.SOLID -> {
            val color = if (wallpaper.primaryColor != 0) Color(wallpaper.primaryColor) else fallbackColor
            Box(modifier = modifier.background(color)) {
                if (scrimAlpha > 0.005f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = scrimAlpha)),
                    )
                }
            }
        }

        ChatWallpaperType.GRADIENT -> {
            val start = if (wallpaper.primaryColor != 0) Color(wallpaper.primaryColor) else fallbackColor
            val end = if (wallpaper.secondaryColor != 0) Color(wallpaper.secondaryColor) else start
            val gradientBrush = remember(start, end) {
                Brush.verticalGradient(colors = listOf(start, end))
            }
            Box(
                modifier = modifier
                    .graphicsLayer()
                    .background(gradientBrush),
            ) {
                if (scrimAlpha > 0.005f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = scrimAlpha)),
                    )
                }
            }
        }

        ChatWallpaperType.IMAGE -> {
            val fileMeta = rememberWallpaperFileMeta(wallpaper.imagePath)
            val context = LocalContext.current
            val isBlurred = wallpaper.blurDp > 0.5f
            val metrics = context.resources.displayMetrics
            val maxW = metrics.widthPixels.coerceIn(720, 1440)
            val maxH = metrics.heightPixels.coerceIn(720, 2400)
            val targetW = if (isBlurred) (maxW / 4).coerceAtLeast(180) else maxW
            val targetH = if (isBlurred) (maxH / 4).coerceAtLeast(180) else maxH
            val request = remember(fileMeta, context, targetW, targetH) {
                val meta = fileMeta?.takeIf { it.exists }
                if (meta != null) {
                    ImageRequest.Builder(context)
                        .data(meta.file)
                        .size(targetW, targetH)
                        .precision(Precision.INEXACT)
                        .memoryCacheKey("${meta.file.absolutePath}:${meta.lastModified}:${targetW}x$targetH")
                        .crossfade(false)
                        .build()
                } else {
                    null
                }
            }
            val blurModifier = remember(isBlurred, wallpaper.blurDp) {
                if (isBlurred) Modifier.blur(wallpaper.blurDp.dp) else Modifier
            }
            Box(modifier = modifier.graphicsLayer().background(fallbackColor)) {
                if (request != null) {
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(blurModifier),
                    )
                    if (scrimAlpha > 0.005f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = scrimAlpha)),
                        )
                    }
                }
            }
        }
    }
}
