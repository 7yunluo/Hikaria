// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import im.yunluo7.hikaria.platform.DesktopPlatform
import org.json.JSONObject
import java.io.File
import kotlin.math.roundToInt

const val LIULI_DEFAULT_SEED = 0xFF1D9BF0.toInt()

enum class WindowTitleBarMode(val id: String, val label: String, val hint: String) {
    HOVER_CAPSULE("hover_capsule", "悬浮唤出（默认）", "无边框窗口，鼠标移近顶部唤出窗口控制胶囊"),
    PINNED_BUTTONS("pinned_buttons", "无边框常驻按钮", "无边框窗口，右上角常驻显示磨砂窗口控制胶囊"),
    FRAMELESS_CLEAN("frameless_clean", "无边框无按钮", "无边框纯净模式（平铺 WM 友好）"),
    NATIVE("native", "系统原生标题栏", "使用操作系统原生标题栏与窗口边框"),
    ;

    fun displayLabel(isMacOs: Boolean = DesktopPlatform.isMacOs()): String = when {
        isMacOs && this == NATIVE -> "融合透明标题栏（macOS 默认）"
        isMacOs && this == HOVER_CAPSULE -> "悬浮唤出（无边框）"
        else -> label
    }

    fun displayHint(isMacOs: Boolean = DesktopPlatform.isMacOs()): String = when {
        isMacOs && this == NATIVE -> "保留原生红绿灯、全屏与圆角阴影，琉光壁纸延伸至顶部整窗"
        else -> hint
    }

    companion object {
        fun defaultForPlatform(isMacOs: Boolean = DesktopPlatform.isMacOs()): WindowTitleBarMode =
            if (isMacOs) NATIVE else HOVER_CAPSULE

        fun fromId(
            id: String?,
            defaultMode: WindowTitleBarMode = defaultForPlatform(),
        ): WindowTitleBarMode = entries.firstOrNull { it.id == id } ?: defaultMode
    }
}

enum class LeftNavMode(val id: String, val label: String) {
    AUTO_HIDE("auto_hide", "左缘自动隐藏"),
    PINNED("pinned", "常驻显示"),
    HIDDEN("hidden", "关闭"),
    ;

    companion object {
        fun fromId(id: String?): LeftNavMode =
            entries.firstOrNull { it.id == id } ?: AUTO_HIDE
    }
}

enum class SenderNameColorMode(val id: String, val label: String) {
    ANDROID_SEVEN_COLOR("seven_color", "安卓 7 色"),
    LIULI_TERTIARY("liuli_tertiary", "主题第三色"),
    ;

    companion object {
        fun fromId(id: String?): SenderNameColorMode =
            entries.firstOrNull { it.id == id } ?: ANDROID_SEVEN_COLOR
    }
}

enum class AccentSlotChoice(val id: String, val label: String) {
    PRIMARY("primary", "主色"),
    SECONDARY("secondary", "次色"),
    TERTIARY("tertiary", "第三色"),
    ;

    companion object {
        fun fromId(id: String?): AccentSlotChoice =
            entries.firstOrNull { it.id == id } ?: PRIMARY
    }
}

enum class SelfBubbleChoice(val id: String, val label: String) {
    PRIMARY("primary", "主色"),
    SECONDARY("secondary", "次色"),
    TERTIARY("tertiary", "第三色"),
    SOLID("solid", "实底"),
    SURFACE("surface", "中性"),
    INVERSE("inverse", "反相"),
    ;

    companion object {
        fun fromId(id: String?): SelfBubbleChoice =
            entries.firstOrNull { it.id == id } ?: PRIMARY
    }
}

enum class OtherBubbleChoice(val id: String, val label: String) {
    SURFACE("surface", "中性"),
    PRIMARY("primary", "主色"),
    SECONDARY("secondary", "次色"),
    TERTIARY("tertiary", "第三色"),
    ;

    companion object {
        fun fromId(id: String?): OtherBubbleChoice =
            entries.firstOrNull { it.id == id } ?: SURFACE
    }
}

enum class GlassMaterialStyle(val id: String, val label: String, val hint: String) {
    FROSTED("frosted", "磨砂玻璃", "经典亚克力高斯模糊，柔和均匀、高可读性"),
    LIQUID("liquid", "液态玻璃", "曲面透镜光学折射、镜面高光与色彩活力"),
    ;

    companion object {
        fun fromId(id: String?): GlassMaterialStyle =
            entries.firstOrNull { it.id == id } ?: FROSTED
    }
}

@Immutable
data class LiuliColorRoles(
    val accent: AccentSlotChoice = AccentSlotChoice.PRIMARY,
    val selected: AccentSlotChoice = AccentSlotChoice.PRIMARY,
    val selfBubble: SelfBubbleChoice = SelfBubbleChoice.PRIMARY,
    val otherBubble: OtherBubbleChoice = OtherBubbleChoice.SURFACE,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("accent", accent.id)
        put("selected", selected.id)
        put("selfBubble", selfBubble.id)
        put("otherBubble", otherBubble.id)
    }

    companion object {
        fun fromJson(obj: JSONObject?): LiuliColorRoles {
            if (obj == null) return LiuliColorRoles()
            return LiuliColorRoles(
                accent = AccentSlotChoice.fromId(obj.optString("accent")),
                selected = AccentSlotChoice.fromId(obj.optString("selected")),
                selfBubble = SelfBubbleChoice.fromId(obj.optString("selfBubble")),
                otherBubble = OtherBubbleChoice.fromId(obj.optString("otherBubble")),
            )
        }
    }
}

@Immutable
data class LiuliGlassSettings(
    val materialStyle: GlassMaterialStyle = GlassMaterialStyle.FROSTED,
    val blurDp: Float = 18f,
    val opacityLight: Float = 0.55f,
    val opacityDark: Float = 0.50f,
    val glowStrength: Float = 0.15f,
    val shadowStrength: Float = 0.60f,
    val liquidBlurDp: Float = 4f,
    val liquidRefractionHeightDp: Float = 14f,
    val liquidRefractionAmountDp: Float = 28f,
    val liquidSurfaceAlphaLight: Float = 0.18f,
    val liquidSurfaceAlphaDark: Float = 0.22f,
    val liquidHighlightStrength: Float = 0.75f,
    val liquidShadowStrength: Float = 0.55f,
    val liquidVibrancy: Boolean = true,
    val liquidDispersion: Boolean = true,
    val scrimLightAlpha: Float = 0.18f,
    val scrimLightDarkTint: Boolean = false,
    val scrimDarkAlpha: Float = 0.18f,
    val scrimDarkLightTint: Boolean = false,
    val bubbleClear: Boolean = false,
    val wallpaperFitCover: Boolean = true,
    val followWallpaperSeed: Boolean = true,
    val fontFamilyName: String = "",
) {
    fun normalized(): LiuliGlassSettings = copy(
        blurDp = blurDp.coerceIn(0f, 40f),
        opacityLight = opacityLight.coerceIn(0.10f, 0.92f),
        opacityDark = opacityDark.coerceIn(0.10f, 0.92f),
        glowStrength = glowStrength.coerceIn(0f, 1.0f),
        shadowStrength = shadowStrength.coerceIn(0f, 1.0f),
        liquidBlurDp = liquidBlurDp.coerceIn(0f, 32f),
        liquidRefractionHeightDp = liquidRefractionHeightDp.coerceIn(0f, 32f),
        liquidRefractionAmountDp = liquidRefractionAmountDp.coerceIn(0f, 64f),
        liquidSurfaceAlphaLight = liquidSurfaceAlphaLight.coerceIn(0.02f, 0.60f),
        liquidSurfaceAlphaDark = liquidSurfaceAlphaDark.coerceIn(0.02f, 0.60f),
        liquidHighlightStrength = liquidHighlightStrength.coerceIn(0f, 1.0f),
        liquidShadowStrength = liquidShadowStrength.coerceIn(0f, 1.0f),
        scrimLightAlpha = scrimLightAlpha.coerceIn(0f, 0.80f),
        scrimDarkAlpha = scrimDarkAlpha.coerceIn(0f, 0.80f),
    )

    /**
     * Resets only the currently active glass material parameters along with bubble/scrim defaults,
     * keeping [materialStyle], wallpaper/font options, and the inactive material's custom settings intact.
     */
    fun resetActiveMaterialDefaults(): LiuliGlassSettings {
        val defaults = LiuliGlassSettings()
        return when (materialStyle) {
            GlassMaterialStyle.FROSTED -> copy(
                blurDp = defaults.blurDp,
                opacityLight = defaults.opacityLight,
                opacityDark = defaults.opacityDark,
                glowStrength = defaults.glowStrength,
                shadowStrength = defaults.shadowStrength,
                scrimLightAlpha = defaults.scrimLightAlpha,
                scrimLightDarkTint = defaults.scrimLightDarkTint,
                scrimDarkAlpha = defaults.scrimDarkAlpha,
                scrimDarkLightTint = defaults.scrimDarkLightTint,
                bubbleClear = defaults.bubbleClear,
            )
            GlassMaterialStyle.LIQUID -> copy(
                liquidBlurDp = defaults.liquidBlurDp,
                liquidRefractionHeightDp = defaults.liquidRefractionHeightDp,
                liquidRefractionAmountDp = defaults.liquidRefractionAmountDp,
                liquidSurfaceAlphaLight = defaults.liquidSurfaceAlphaLight,
                liquidSurfaceAlphaDark = defaults.liquidSurfaceAlphaDark,
                liquidHighlightStrength = defaults.liquidHighlightStrength,
                liquidShadowStrength = defaults.liquidShadowStrength,
                liquidVibrancy = defaults.liquidVibrancy,
                liquidDispersion = defaults.liquidDispersion,
                scrimLightAlpha = defaults.scrimLightAlpha,
                scrimLightDarkTint = defaults.scrimLightDarkTint,
                scrimDarkAlpha = defaults.scrimDarkAlpha,
                scrimDarkLightTint = defaults.scrimDarkLightTint,
                bubbleClear = defaults.bubbleClear,
            )
        }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("materialStyle", materialStyle.id)
        put("blurDp", blurDp.toDouble())
        put("opacityLight", opacityLight.toDouble())
        put("opacityDark", opacityDark.toDouble())
        put("glowStrength", glowStrength.toDouble())
        put("shadowStrength", shadowStrength.toDouble())
        put("liquidBlurDp", liquidBlurDp.toDouble())
        put("liquidRefractionHeightDp", liquidRefractionHeightDp.toDouble())
        put("liquidRefractionAmountDp", liquidRefractionAmountDp.toDouble())
        put("liquidSurfaceAlphaLight", liquidSurfaceAlphaLight.toDouble())
        put("liquidSurfaceAlphaDark", liquidSurfaceAlphaDark.toDouble())
        put("liquidHighlightStrength", liquidHighlightStrength.toDouble())
        put("liquidShadowStrength", liquidShadowStrength.toDouble())
        put("liquidVibrancy", liquidVibrancy)
        put("liquidDispersion", liquidDispersion)
        put("scrimLightAlpha", scrimLightAlpha.toDouble())
        put("scrimLightDarkTint", scrimLightDarkTint)
        put("scrimDarkAlpha", scrimDarkAlpha.toDouble())
        put("scrimDarkLightTint", scrimDarkLightTint)
        put("bubbleClear", bubbleClear)
        put("wallpaperFitCover", wallpaperFitCover)
        put("followWallpaperSeed", followWallpaperSeed)
        put("fontFamilyName", fontFamilyName)
    }

    companion object {
        fun fromJson(obj: JSONObject?): LiuliGlassSettings {
            if (obj == null) return LiuliGlassSettings()
            return LiuliGlassSettings(
                materialStyle = GlassMaterialStyle.fromId(obj.optString("materialStyle", "")),
                blurDp = obj.optDouble("blurDp", 18.0).toFloat(),
                opacityLight = obj.optDouble("opacityLight", 0.55).toFloat(),
                opacityDark = obj.optDouble("opacityDark", 0.50).toFloat(),
                glowStrength = obj.optDouble("glowStrength", 0.15).toFloat(),
                shadowStrength = obj.optDouble("shadowStrength", 0.60).toFloat(),
                liquidBlurDp = obj.optDouble("liquidBlurDp", 4.0).toFloat(),
                liquidRefractionHeightDp = obj.optDouble("liquidRefractionHeightDp", 14.0).toFloat(),
                liquidRefractionAmountDp = obj.optDouble("liquidRefractionAmountDp", 28.0).toFloat(),
                liquidSurfaceAlphaLight = obj.optDouble("liquidSurfaceAlphaLight", 0.18).toFloat(),
                liquidSurfaceAlphaDark = obj.optDouble("liquidSurfaceAlphaDark", 0.22).toFloat(),
                liquidHighlightStrength = obj.optDouble("liquidHighlightStrength", 0.75).toFloat(),
                liquidShadowStrength = obj.optDouble("liquidShadowStrength", 0.55).toFloat(),
                liquidVibrancy = obj.optBoolean("liquidVibrancy", true),
                liquidDispersion = obj.optBoolean("liquidDispersion", true),
                scrimLightAlpha = obj.optDouble("scrimLightAlpha", 0.18).toFloat(),
                scrimLightDarkTint = obj.optBoolean("scrimLightDarkTint", false),
                scrimDarkAlpha = obj.optDouble("scrimDarkAlpha", 0.18).toFloat(),
                scrimDarkLightTint = obj.optBoolean("scrimDarkLightTint", false),
                bubbleClear = obj.optBoolean("bubbleClear", false),
                wallpaperFitCover = obj.optBoolean("wallpaperFitCover", true),
                followWallpaperSeed = obj.optBoolean("followWallpaperSeed", true),
                fontFamilyName = obj.optString("fontFamilyName", ""),
            ).normalized()
        }
    }
}

@Immutable
data class WallpaperColorAnalysis(
    val seedArgb: Int,
    val averageLuminance: Float,
)

object WallpaperSeedExtractor {
    private const val SAMPLE_SIZE = 48
    private const val HUE_BUCKETS = 36
    private const val MAX_FILE_ANALYSIS_CACHE_ENTRIES = 16

    private data class FileStampKey(
        val path: String,
        val length: Long,
        val lastModified: Long,
    )

    private val fileAnalysisCache = object : LinkedHashMap<FileStampKey, WallpaperColorAnalysis>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<FileStampKey, WallpaperColorAnalysis>?): Boolean =
            size > MAX_FILE_ANALYSIS_CACHE_ENTRIES
    }

    fun analyzeImageFile(file: File): WallpaperColorAnalysis? {
        if (!file.exists() || !file.isFile) return null
        val key = FileStampKey(file.absolutePath, file.length(), file.lastModified())
        synchronized(fileAnalysisCache) {
            fileAnalysisCache[key]?.let { return it }
        }
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        val analysis = analyzeImageBytes(bytes) ?: return null
        synchronized(fileAnalysisCache) {
            fileAnalysisCache[key] = analysis
        }
        return analysis
    }

    fun analyzeImageBytes(bytes: ByteArray): WallpaperColorAnalysis? {
        if (bytes.isEmpty()) return null
        return runCatching {
            Image.makeFromEncoded(bytes).use { image ->
                if (image.width <= 0 || image.height <= 0) return@use null
                val bmp = Bitmap()
                bmp.allocN32Pixels(SAMPLE_SIZE, SAMPLE_SIZE)
                try {
                    Canvas(bmp).use { canvas ->
                        Paint().use { paint ->
                            canvas.drawImageRect(
                                image = image,
                                src = Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
                                dst = Rect.makeWH(SAMPLE_SIZE.toFloat(), SAMPLE_SIZE.toFloat()),
                                samplingMode = SamplingMode.LINEAR,
                                paint = paint,
                                strict = false,
                            )
                        }
                    }
                    val pixels = IntArray(SAMPLE_SIZE * SAMPLE_SIZE)
                    var idx = 0
                    for (y in 0 until SAMPLE_SIZE) {
                        for (x in 0 until SAMPLE_SIZE) {
                            pixels[idx++] = bmp.getColor(x, y)
                        }
                    }
                    analyzeRawArgbPixels(pixels)
                } finally {
                    bmp.close()
                }
            }
        }.getOrNull()
    }

    internal fun analyzeRawArgbPixels(pixels: IntArray): WallpaperColorAnalysis {
        if (pixels.isEmpty()) {
            return WallpaperColorAnalysis(seedArgb = LIULI_DEFAULT_SEED, averageLuminance = 0.5f)
        }
        val bucketScores = DoubleArray(HUE_BUCKETS)
        val bucketBestArgb = IntArray(HUE_BUCKETS)
        val bucketBestChroma = DoubleArray(HUE_BUCKETS)
        var lumSum = 0.0
        var count = 0

        for (argb in pixels) {
            val alpha = (argb ushr 24) and 0xFF
            if (alpha < 64) continue
            val r = ((argb ushr 16) and 0xFF) / 255.0
            val g = ((argb ushr 8) and 0xFF) / 255.0
            val b = (argb and 0xFF) / 255.0
            val lum = (0.299 * r + 0.587 * g + 0.114 * b).coerceIn(0.0, 1.0)
            lumSum += lum
            count++

            val lch = ColorMath.lch(argb)
            val lightness = lch[0]
            val chroma = lch[1]
            if (chroma < 10.0 || lightness < 10.0 || lightness > 94.0) continue

            val hue = ((lch[2] % 360.0) + 360.0) % 360.0
            val bucket = ((hue / 360.0) * HUE_BUCKETS).toInt().coerceIn(0, HUE_BUCKETS - 1)
            val weight = chroma * (1.0 - kotlin.math.abs(lightness - 55.0) / 100.0)
            bucketScores[bucket] += weight
            if (chroma > bucketBestChroma[bucket]) {
                bucketBestChroma[bucket] = chroma
                bucketBestArgb[bucket] = argb or (0xFF shl 24)
            }
        }

        val avgLum = if (count > 0) (lumSum / count).toFloat().coerceIn(0f, 1f) else 0.5f
        var bestBucket = -1
        var bestScore = 0.0
        for (i in 0 until HUE_BUCKETS) {
            if (bucketScores[i] > bestScore && bucketBestArgb[i] != 0) {
                bestScore = bucketScores[i]
                bestBucket = i
            }
        }
        val seed = if (bestBucket >= 0) bucketBestArgb[bestBucket] else LIULI_DEFAULT_SEED
        return WallpaperColorAnalysis(seedArgb = seed, averageLuminance = avgLum)
    }

    fun isWallpaperThemeMismatch(wallpaperLuminance: Float?, isDark: Boolean): Boolean {
        val lum = wallpaperLuminance ?: return false
        return if (isDark) lum > 0.68f else lum < 0.35f
    }
}

private val DarkHoverOverlayColor = Color.White.copy(alpha = 0.08f)
private val LightHoverOverlayColor = Color.Black.copy(alpha = 0.055f)

@Immutable
data class LiuliPalette(
    val isDark: Boolean,
    val hasWallpaper: Boolean,
    val brand: Color,
    val onBrand: Color,
    val tertiary: Color,
    val selectedContainer: Color,
    val onSelectedContainer: Color,
    val selfBubble: Color,
    val onSelfBubble: Color,
    val selfBubbleLink: Color,
    val otherBubble: Color,
    val onOtherBubble: Color,
    val otherBubbleLink: Color,
    val acrylicBase: Color,
    val acrylicElevated: Color,
    val surfaceCard: Color,
    val surfaceCardSubtle: Color,
    val dialogSurface: Color,
    val onGlass: Color,
    val onGlassSecondary: Color,
    val onGlassTertiary: Color,
    val hairline: Color,
    val materialOpacity: Float,
    val blurDp: Float,
    val glowColor: Color,
    val shadowAlpha: Float,
    val scrimColor: Color,
    val scrimAlpha: Float,
    val mentionAtMeBg: Color,
    val mentionAtMeFg: Color,
    val wallpaperFitCover: Boolean = true,
    val bubbleClear: Boolean = false,
    val materialStyle: GlassMaterialStyle = GlassMaterialStyle.FROSTED,
    val liquidBlurDp: Float = 4f,
    val liquidRefractionHeightDp: Float = 14f,
    val liquidRefractionAmountDp: Float = 28f,
    val liquidSurfaceAlpha: Float = 0.18f,
    val liquidHighlightStrength: Float = 0.75f,
    val liquidVibrancy: Boolean = true,
    val liquidDispersion: Boolean = true,
) {
    val hoverOverlay: Color
        get() = if (isDark) DarkHoverOverlayColor else LightHoverOverlayColor
}

private fun blendArgb(baseArgb: Int, tintArgb: Int, ratio: Float): Int {
    val t = ratio.coerceIn(0f, 1f)
    val inv = 1f - t
    val r1 = (baseArgb ushr 16) and 0xFF
    val g1 = (baseArgb ushr 8) and 0xFF
    val b1 = baseArgb and 0xFF
    val r2 = (tintArgb ushr 16) and 0xFF
    val g2 = (tintArgb ushr 8) and 0xFF
    val b2 = tintArgb and 0xFF
    val r = (r1 * inv + r2 * t).roundToInt().coerceIn(0, 255)
    val g = (g1 * inv + g2 * t).roundToInt().coerceIn(0, 255)
    val b = (b1 * inv + b2 * t).roundToInt().coerceIn(0, 255)
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

private fun containerColors(
    scheme: MaterialScheme,
    slot: AccentSlotChoice,
): Triple<Color, Color, Color> = when (slot) {
    AccentSlotChoice.PRIMARY -> Triple(
        Color(scheme.primaryContainer),
        Color(scheme.onPrimaryContainer),
        Color(scheme.tertiary),
    )
    AccentSlotChoice.SECONDARY -> Triple(
        Color(scheme.secondaryContainer),
        Color(scheme.onSecondaryContainer),
        Color(scheme.tertiary),
    )
    AccentSlotChoice.TERTIARY -> Triple(
        Color(scheme.tertiaryContainer),
        Color(scheme.onTertiaryContainer),
        Color(scheme.primary),
    )
}

fun resolveLiuliPalette(
    scheme: MaterialScheme,
    oppositeScheme: MaterialScheme,
    roles: LiuliColorRoles,
    glass: LiuliGlassSettings,
    isDark: Boolean,
    hasWallpaper: Boolean,
): LiuliPalette {
    val cleanGlass = glass.normalized()
    val brand = when (roles.accent) {
        AccentSlotChoice.PRIMARY -> Color(scheme.primary)
        AccentSlotChoice.SECONDARY -> Color(scheme.secondary)
        AccentSlotChoice.TERTIARY -> Color(scheme.tertiary)
    }
    val onBrand = when (roles.accent) {
        AccentSlotChoice.PRIMARY -> Color(scheme.onPrimary)
        AccentSlotChoice.SECONDARY -> Color(scheme.onSecondary)
        AccentSlotChoice.TERTIARY -> Color(scheme.onTertiary)
    }

    val (selectedContainer, onSelectedContainer, _) = containerColors(scheme, roles.selected)

    // M3 中性亚克力基准色 + 轻微品牌色相混合，确保亮/暗主题均具备高对比与一致性
    val acrylicBase = Color(blendArgb(scheme.surfaceContainer, scheme.primary, if (isDark) 0.08f else 0.04f))
    val acrylicElevated = Color(blendArgb(scheme.surfaceContainerHigh, scheme.primary, if (isDark) 0.10f else 0.05f))
    val surfaceCard = if (isDark) {
        Color(scheme.surfaceContainerHigh).copy(alpha = 0.62f)
    } else {
        Color(scheme.surface).copy(alpha = 0.82f)
    }
    val surfaceCardSubtle = if (isDark) {
        Color(scheme.surfaceContainer).copy(alpha = 0.48f)
    } else {
        Color(scheme.surfaceContainerLow).copy(alpha = 0.72f)
    }
    val dialogSurface = if (isDark) {
        Color(blendArgb(scheme.surfaceContainer, scheme.primary, 0.04f)).copy(alpha = 0.96f)
    } else {
        Color(blendArgb(scheme.surface, scheme.primary, 0.02f)).copy(alpha = 0.97f)
    }

    val onGlass = Color(scheme.onSurface)
    val onGlassSecondary = Color(scheme.onSurfaceVariant)
    val onGlassTertiary = Color(scheme.outline)

    val liquidSurfaceAlpha = if (isDark) cleanGlass.liquidSurfaceAlphaDark else cleanGlass.liquidSurfaceAlphaLight
    val materialOpacity = if (cleanGlass.materialStyle == GlassMaterialStyle.LIQUID) {
        (liquidSurfaceAlpha + 0.18f).coerceIn(0.20f, 0.85f)
    } else if (isDark) {
        cleanGlass.opacityDark
    } else {
        cleanGlass.opacityLight
    }
    val bubbleAlpha = if (cleanGlass.bubbleClear) {
        if (!hasWallpaper) maxOf(materialOpacity, 0.88f) else materialOpacity.coerceIn(0.20f, 0.96f)
    } else {
        1f
    }

    val (rawSelfBubble, onSelfBubble, selfBubbleLink) = when (roles.selfBubble) {
        SelfBubbleChoice.PRIMARY -> containerColors(scheme, AccentSlotChoice.PRIMARY)
        SelfBubbleChoice.SECONDARY -> containerColors(scheme, AccentSlotChoice.SECONDARY)
        SelfBubbleChoice.TERTIARY -> containerColors(scheme, AccentSlotChoice.TERTIARY)
        SelfBubbleChoice.SOLID -> Triple(brand, onBrand, onBrand)
        SelfBubbleChoice.SURFACE -> Triple(
            acrylicBase,
            onGlass,
            brand,
        )
        SelfBubbleChoice.INVERSE -> Triple(
            Color(oppositeScheme.primaryContainer),
            Color(oppositeScheme.onPrimaryContainer),
            Color(oppositeScheme.tertiary),
        )
    }
    val selfBubble = rawSelfBubble.copy(alpha = bubbleAlpha)

    val (rawOtherBubble, onOtherBubble, otherBubbleLink) = when (roles.otherBubble) {
        OtherBubbleChoice.SURFACE -> Triple(
            if (hasWallpaper) {
                acrylicBase
            } else {
                Color(scheme.surfaceContainerHigh)
            },
            onGlass,
            brand,
        )
        OtherBubbleChoice.PRIMARY -> containerColors(scheme, AccentSlotChoice.PRIMARY)
        OtherBubbleChoice.SECONDARY -> containerColors(scheme, AccentSlotChoice.SECONDARY)
        OtherBubbleChoice.TERTIARY -> containerColors(scheme, AccentSlotChoice.TERTIARY)
    }
    val otherBubble = rawOtherBubble.copy(alpha = bubbleAlpha)

    val scrimAlpha = if (!hasWallpaper) 0f else if (isDark) cleanGlass.scrimDarkAlpha else cleanGlass.scrimLightAlpha
    val scrimColor = if (isDark) {
        if (cleanGlass.scrimDarkLightTint) Color(0xFFFAFBFD) else Color.Black
    } else {
        if (cleanGlass.scrimLightDarkTint) Color.Black else Color(0xFFFAFBFD)
    }

    val hairline = if (isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.08f)
    val mentionAtMeBg = if (isDark) Color(0xFF4A2518).copy(alpha = 0.85f) else Color(0xFFFFE4D6)
    val mentionAtMeFg = if (isDark) Color(0xFFFFB59D) else Color(0xFFB33814)
    val activeShadowStrength = if (cleanGlass.materialStyle == GlassMaterialStyle.LIQUID) {
        cleanGlass.liquidShadowStrength
    } else {
        cleanGlass.shadowStrength
    }
    val effectiveShadowAlpha = (activeShadowStrength * 0.45f * if (isDark) 1f else 0.6f).coerceIn(0f, 0.70f)

    return LiuliPalette(
        isDark = isDark,
        hasWallpaper = hasWallpaper,
        brand = brand,
        onBrand = onBrand,
        tertiary = Color(scheme.tertiary),
        selectedContainer = selectedContainer,
        onSelectedContainer = onSelectedContainer,
        selfBubble = selfBubble,
        onSelfBubble = onSelfBubble,
        selfBubbleLink = selfBubbleLink,
        otherBubble = otherBubble,
        onOtherBubble = onOtherBubble,
        otherBubbleLink = otherBubbleLink,
        acrylicBase = acrylicBase,
        acrylicElevated = acrylicElevated,
        surfaceCard = surfaceCard,
        surfaceCardSubtle = surfaceCardSubtle,
        dialogSurface = dialogSurface,
        onGlass = onGlass,
        onGlassSecondary = onGlassSecondary,
        onGlassTertiary = onGlassTertiary,
        hairline = hairline,
        materialOpacity = materialOpacity,
        blurDp = cleanGlass.blurDp,
        glowColor = brand.copy(alpha = (cleanGlass.glowStrength * 0.55f).coerceIn(0f, 0.55f)),
        shadowAlpha = effectiveShadowAlpha,
        scrimColor = scrimColor,
        scrimAlpha = scrimAlpha,
        mentionAtMeBg = mentionAtMeBg,
        mentionAtMeFg = mentionAtMeFg,
        wallpaperFitCover = cleanGlass.wallpaperFitCover,
        bubbleClear = cleanGlass.bubbleClear,
        materialStyle = cleanGlass.materialStyle,
        liquidBlurDp = cleanGlass.liquidBlurDp,
        liquidRefractionHeightDp = cleanGlass.liquidRefractionHeightDp,
        liquidRefractionAmountDp = cleanGlass.liquidRefractionAmountDp,
        liquidSurfaceAlpha = liquidSurfaceAlpha,
        liquidHighlightStrength = cleanGlass.liquidHighlightStrength,
        liquidVibrancy = cleanGlass.liquidVibrancy,
        liquidDispersion = cleanGlass.liquidDispersion,
    )
}
