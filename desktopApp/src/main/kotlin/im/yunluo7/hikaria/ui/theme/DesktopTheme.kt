// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.theme

import androidx.compose.foundation.LocalContextMenuRepresentation
import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.asComposeFontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.ChatWallpaper
import im.yunluo7.hikaria.data.ChatWallpaperType
import im.yunluo7.hikaria.data.DEFAULT_CHAT_FONT_SIZE_SP
import im.yunluo7.hikaria.data.DEFAULT_UI_SCALE
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.platform.macos.MacOsThemeObserver
import im.yunluo7.hikaria.protocol.ChatTextDisplayOptions
import im.yunluo7.hikaria.ui.animation.LocalDropletAnimationEnabled
import im.yunluo7.hikaria.ui.components.LiuliContextMenuRepresentation
import im.yunluo7.hikaria.ui.components.resolveLiuliScrollbarStyle
import im.yunluo7.hikaria.ui.media.DEFAULT_CHAT_MEDIA_PREVIEW_SCALE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.FontMgr
import top.yukonga.miuix.kmp.basic.SliderColors
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.shader.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.TextStyles
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.defaultTextStyles
import top.yukonga.miuix.kmp.theme.lightColorScheme
import java.io.File

enum class ThemeMode(val id: String, val label: String) {
    SYSTEM("system", "跟随系统"),
    LIGHT("light", "浅色"),
    DARK("dark", "深色");

    companion object {
        fun fromId(id: String?): ThemeMode = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

enum class ColorSource(val id: String, val label: String) {
    SYSTEM("system", "跟随壁纸 / 默认主题色"),
    CUSTOM("custom", "自选颜色");

    companion object {
        fun fromId(id: String?): ColorSource = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

val LocalLiquidGlass = compositionLocalOf { false }
val LocalChatFontSizeSp = compositionLocalOf { DEFAULT_CHAT_FONT_SIZE_SP }
val LocalChatMediaPreviewScale = compositionLocalOf { DEFAULT_CHAT_MEDIA_PREVIEW_SCALE }
val LocalShowMessageSeconds = compositionLocalOf { true }
val LocalChatTextDisplayOptions = compositionLocalOf { ChatTextDisplayOptions() }
val LocalAnimatedEmojiEnabled = compositionLocalOf { true }
val LocalWallpaperAnalysis = compositionLocalOf<WallpaperColorAnalysis?> { null }
val LocalEffectiveSeedArgb = compositionLocalOf { LIULI_DEFAULT_SEED }
val LocalLiuliFontFamily = staticCompositionLocalOf<FontFamily> { FontFamily.Default }
val LocalLiuliPalette = staticCompositionLocalOf {
    val light = MaterialSchemes.tonalSpot(LIULI_DEFAULT_SEED, dark = false)
    val dark = MaterialSchemes.tonalSpot(LIULI_DEFAULT_SEED, dark = true)
    resolveLiuliPalette(light, dark, LiuliColorRoles(), LiuliGlassSettings(), isDark = false, hasWallpaper = false)
}

@Immutable
data class ChatColors(
    val isDark: Boolean,
    val myBubble: Color,
    val onMyBubble: Color,
    val otherBubble: Color,
    val onOtherBubble: Color,
    val cardBackground: Color,
    val unreadBadge: Color,
    val onUnreadBadge: Color,
    val mentionAccent: Color,
    val onlineGreen: Color,
    val offlineGray: Color,
    val replyBar: Color,
)

val LocalChatColors = staticCompositionLocalOf {
    chatColorsFromMaterial(MaterialSchemes.tonalSpot(LIULI_DEFAULT_SEED, dark = false))
}

internal fun chatColorsFromMaterial(
    scheme: MaterialScheme,
    liuli: LiuliPalette? = null,
): ChatColors = ChatColors(
    isDark = scheme.dark,
    myBubble = liuli?.selfBubble ?: Color(scheme.primaryContainer),
    onMyBubble = liuli?.onSelfBubble ?: Color(scheme.onPrimaryContainer),
    otherBubble = liuli?.otherBubble ?: Color(scheme.surfaceContainerHigh),
    onOtherBubble = liuli?.onOtherBubble ?: Color(scheme.onSurface),
    cardBackground = liuli?.acrylicBase ?: Color(scheme.surfaceContainer),
    unreadBadge = liuli?.brand ?: Color(scheme.primary),
    onUnreadBadge = liuli?.onBrand ?: Color(scheme.onPrimary),
    mentionAccent = if (scheme.dark) Color(0xFFF28B82) else Color(0xFFD93025),
    onlineGreen = if (scheme.dark) Color(0xFF81C784) else Color(0xFF2E7D32),
    offlineGray = Color(scheme.outline),
    replyBar = liuli?.brand ?: Color(scheme.primary),
)

internal fun miuixColorsFromMaterial(
    scheme: MaterialScheme,
    liuli: LiuliPalette? = null,
): Colors {
    val primary = liuli?.brand ?: Color(scheme.primary)
    val onPrimary = liuli?.onBrand ?: Color(scheme.onPrimary)
    val selectedContainer = liuli?.selectedContainer ?: Color(scheme.primaryContainer)
    val onSelectedContainer = liuli?.onSelectedContainer ?: Color(scheme.onPrimaryContainer)
    val onSurface = Color(scheme.onSurface)
    val onSurfaceVariant = Color(scheme.onSurfaceVariant)
    val base = if (scheme.dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = selectedContainer,
        onPrimaryContainer = onSelectedContainer,
        primaryVariant = selectedContainer,
        onPrimaryVariant = onSelectedContainer,
        secondary = Color(scheme.secondary),
        onSecondary = Color(scheme.onSecondary),
        secondaryContainer = Color(scheme.secondaryContainer),
        onSecondaryContainer = Color(scheme.onSecondaryContainer),
        secondaryVariant = Color(scheme.surfaceVariant),
        onSecondaryVariant = onSurfaceVariant,
        background = Color(scheme.surface),
        onBackground = onSurface,
        onBackgroundVariant = onSurfaceVariant,
        surface = Color(scheme.surface),
        onSurface = onSurface,
        surfaceVariant = Color(scheme.surfaceVariant),
        onSurfaceSecondary = onSurfaceVariant,
        onSurfaceVariantSummary = onSurfaceVariant,
        onSurfaceVariantActions = onSurfaceVariant,
        surfaceContainer = Color(scheme.surfaceContainer),
        onSurfaceContainer = onSurface,
        onSurfaceContainerVariant = onSurfaceVariant,
        surfaceContainerHigh = Color(scheme.surfaceContainerHigh),
        onSurfaceContainerHigh = onSurface,
        surfaceContainerHighest = Color(scheme.surfaceContainerHighest),
        onSurfaceContainerHighest = onSurface,
        outline = Color(scheme.outline),
        dividerLine = Color(scheme.outlineVariant),
        sliderBackground = Color(scheme.surfaceContainerHighest),
        sliderKeyPoint = primary,
        sliderKeyPointForeground = onPrimary,
        secondaryContainerVariant = Color(scheme.surfaceVariant),
        onSecondaryContainerVariant = onSurfaceVariant,
        tertiaryContainer = Color(scheme.tertiaryContainer),
        onTertiaryContainer = Color(scheme.onTertiaryContainer),
        tertiaryContainerVariant = Color(scheme.surfaceVariant),
        disabledPrimary = primary.copy(alpha = 0.30f),
        disabledOnPrimary = onPrimary.copy(alpha = 0.70f),
        disabledSecondary = Color(scheme.surfaceVariant),
        disabledOnSecondary = onSurfaceVariant.copy(alpha = 0.60f),
        disabledPrimaryButton = primary.copy(alpha = 0.20f),
        disabledOnPrimaryButton = primary.copy(alpha = 0.55f),
        disabledSecondaryVariant = Color(scheme.surfaceContainerHighest),
        disabledOnSecondaryVariant = onSurfaceVariant.copy(alpha = 0.55f),
        disabledPrimarySlider = primary.copy(alpha = 0.38f),
        disabledOnSurface = onSurface.copy(alpha = 0.35f),
    )
}

@Composable
fun themeSliderColors(): SliderColors {
    val scheme = MiuixTheme.colorScheme
    return SliderDefaults.sliderColors(
        foregroundColor = scheme.primary,
        disabledForegroundColor = scheme.primary.copy(alpha = 0.38f),
        backgroundColor = scheme.sliderBackground,
        disabledBackgroundColor = scheme.sliderBackground,
        thumbColor = scheme.onPrimary,
        disabledThumbColor = scheme.onPrimary,
        keyPointColor = scheme.sliderKeyPoint,
        keyPointForegroundColor = scheme.sliderKeyPointForeground,
    )
}

@Composable
fun HikariaDesktopTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    colorSource: ColorSource = ColorSource.SYSTEM,
    seedColor: Int = LIULI_DEFAULT_SEED,
    liquidGlassEnabled: Boolean = true,
    dropletAnimationEnabled: Boolean = true,
    uiScale: Float = DEFAULT_UI_SCALE,
    chatFontSizeSp: Float = DEFAULT_CHAT_FONT_SIZE_SP,
    chatMediaPreviewScale: Float = DEFAULT_CHAT_MEDIA_PREVIEW_SCALE,
    showMessageSeconds: Boolean = true,
    chatTextDisplayOptions: ChatTextDisplayOptions = ChatTextDisplayOptions(),
    animatedEmojiEnabled: Boolean = true,
    wallpaper: ChatWallpaper = ChatWallpaper(),
    colorRoles: LiuliColorRoles = LiuliColorRoles(),
    glassSettings: LiuliGlassSettings = LiuliGlassSettings(),
    content: @Composable () -> Unit,
) {
    val baseDensity = LocalDensity.current
    val scaledDensity = remember(baseDensity, uiScale) {
        if (uiScale == 1f) {
            baseDensity
        } else {
            Density(
                density = baseDensity.density * uiScale,
                fontScale = baseDensity.fontScale,
            )
        }
    }
    val fallbackSystemDark = isSystemInDarkTheme()
    val liveMacDarkFlow = remember {
        if (DesktopPlatform.isMacOs()) MacOsThemeObserver.observeDarkThemeFlow() else null
    }
    val liveMacDark by if (liveMacDarkFlow != null && themeMode == ThemeMode.SYSTEM) {
        liveMacDarkFlow.collectAsState(initial = null)
    } else {
        remember { androidx.compose.runtime.mutableStateOf<Boolean?>(null) }
    }
    val detectedSystemDark = produceState<Boolean?>(
        initialValue = null,
        key1 = themeMode,
    ) {
        value = if (themeMode == ThemeMode.SYSTEM) {
            withContext(Dispatchers.IO) { DesktopPlatform.detectSystemDarkTheme() }
        } else {
            null
        }
    }.value
    val dark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> liveMacDark ?: detectedSystemDark ?: fallbackSystemDark
    }

    val wallpaperAnalysis = produceState<WallpaperColorAnalysis?>(
        initialValue = null,
        key1 = wallpaper.type,
        key2 = wallpaper.imagePath,
        key3 = wallpaper.primaryColor,
    ) {
        value = when (wallpaper.type) {
            ChatWallpaperType.IMAGE -> {
                val path = wallpaper.imagePath?.takeIf { it.isNotBlank() }
                if (path != null) {
                    withContext(Dispatchers.IO) {
                        WallpaperSeedExtractor.analyzeImageFile(File(path))
                    }
                } else {
                    null
                }
            }
            ChatWallpaperType.SOLID -> {
                if (wallpaper.primaryColor != 0) {
                    WallpaperColorAnalysis(
                        seedArgb = wallpaper.primaryColor,
                        averageLuminance = im.yunluo7.hikaria.data.argbLuminance(wallpaper.primaryColor),
                    )
                } else {
                    null
                }
            }
            ChatWallpaperType.GRADIENT -> {
                val c1 = wallpaper.primaryColor.takeIf { it != 0 } ?: wallpaper.secondaryColor
                val c2 = wallpaper.secondaryColor.takeIf { it != 0 } ?: wallpaper.primaryColor
                if (c1 != 0) {
                    val avgLum = (im.yunluo7.hikaria.data.argbLuminance(c1) + im.yunluo7.hikaria.data.argbLuminance(c2)) * 0.5f
                    WallpaperColorAnalysis(seedArgb = c1, averageLuminance = avgLum)
                } else {
                    null
                }
            }
            ChatWallpaperType.DEFAULT -> null
        }
    }.value

    val effectiveSeed = when {
        colorSource == ColorSource.CUSTOM -> seedColor
        glassSettings.followWallpaperSeed && wallpaperAnalysis != null -> wallpaperAnalysis.seedArgb
        else -> LIULI_DEFAULT_SEED
    }
    val hasWallpaper = wallpaper.type != ChatWallpaperType.DEFAULT &&
        (wallpaper.type != ChatWallpaperType.IMAGE || !wallpaper.imagePath.isNullOrBlank())

    val scheme = remember(effectiveSeed, dark) {
        MaterialSchemes.tonalSpot(effectiveSeed, dark)
    }
    val oppositeScheme = remember(effectiveSeed, dark) {
        MaterialSchemes.tonalSpot(effectiveSeed, !dark)
    }
    val liuliPalette = remember(scheme, oppositeScheme, colorRoles, glassSettings, dark, hasWallpaper) {
        resolveLiuliPalette(
            scheme = scheme,
            oppositeScheme = oppositeScheme,
            roles = colorRoles,
            glass = glassSettings,
            isDark = dark,
            hasWallpaper = hasWallpaper,
        )
    }
    val miuixColors = remember(scheme, liuliPalette) { miuixColorsFromMaterial(scheme, liuliPalette) }
    val chatColors = remember(scheme, liuliPalette) { chatColorsFromMaterial(scheme, liuliPalette) }

    val customFontFamily = remember(glassSettings.fontFamilyName) {
        resolveCustomFontFamily(glassSettings.fontFamilyName)
    }
    val desktopTextStyles = remember(customFontFamily) {
        desktopMiuixTextStyles(customFontFamily)
    }
    val scrollbarStyle = remember(liuliPalette.onGlassSecondary, liuliPalette.isDark) {
        resolveLiuliScrollbarStyle(liuliPalette)
    }

    CompositionLocalProvider(LocalDensity provides scaledDensity) {
        MiuixTheme(
            colors = miuixColors,
            textStyles = desktopTextStyles,
        ) {
            val shaderSupported = remember { isRuntimeShaderSupported() }
            val liquidGlass = liquidGlassEnabled && shaderSupported
            CompositionLocalProvider(
                LocalLiquidGlass provides liquidGlass,
                LocalDropletAnimationEnabled provides dropletAnimationEnabled,
                LocalChatColors provides chatColors,
                LocalChatFontSizeSp provides chatFontSizeSp,
                LocalChatMediaPreviewScale provides chatMediaPreviewScale,
                LocalShowMessageSeconds provides showMessageSeconds,
                LocalChatTextDisplayOptions provides chatTextDisplayOptions,
                LocalAnimatedEmojiEnabled provides animatedEmojiEnabled,
                LocalLiuliPalette provides liuliPalette,
                LocalWallpaperAnalysis provides wallpaperAnalysis,
                LocalEffectiveSeedArgb provides effectiveSeed,
                LocalLiuliFontFamily provides customFontFamily,
                LocalAppFontFamily provides customFontFamily,
                LocalContextMenuRepresentation provides LiuliContextMenuRepresentation,
                LocalScrollbarStyle provides scrollbarStyle,
            ) {
                content()
            }
        }
    }
}

@OptIn(ExperimentalTextApi::class)
internal fun resolveCustomFontFamily(fontFamilyName: String): FontFamily {
    val clean = fontFamilyName.trim()
    if (clean.isEmpty()) return FontFamily.Default
    if (clean.equals("Serif", ignoreCase = true)) return FontFamily.Serif
    if (clean.equals("Monospace", ignoreCase = true)) return FontFamily.Monospace
    if (clean.equals("SansSerif", ignoreCase = true)) return FontFamily.SansSerif
    // 优先通过 Skia FontMgr 校验字体族，避免 AWT 无法识别的可变字体（如 OPPO Sans 4.0）被误判为 Dialog
    val existsInSkia = runCatching {
        FontMgr.default.matchFamily(clean).use { styleSet -> styleSet.count() > 0 }
    }.getOrDefault(false)
    if (existsInSkia) {
        return FontFamily(clean)
    }
    val awtFont = runCatching {
        java.awt.Font(clean, java.awt.Font.PLAIN, 14)
    }.getOrNull()
    if (awtFont != null && !awtFont.family.equals("Dialog", ignoreCase = true)) {
        val composed = runCatching { awtFont.asComposeFontFamily() }.getOrNull()
        if (composed != null) return composed
    }
    return FontFamily.SansSerif
}

private fun desktopMiuixTextStyles(fontFamily: FontFamily): TextStyles = defaultTextStyles(
    main = TextStyle(fontFamily = fontFamily, fontSize = 13.sp, lineHeight = 18.sp),
    paragraph = TextStyle(fontFamily = fontFamily, fontSize = 13.sp, lineHeight = 19.sp),
    body1 = TextStyle(fontFamily = fontFamily, fontSize = 13.sp, lineHeight = 18.sp),
    body2 = TextStyle(fontFamily = fontFamily, fontSize = 12.sp, lineHeight = 17.sp),
    button = TextStyle(fontFamily = fontFamily, fontSize = 13.sp, fontWeight = FontWeight.Medium),
    footnote1 = TextStyle(fontFamily = fontFamily, fontSize = 11.sp, lineHeight = 15.sp),
    footnote2 = TextStyle(fontFamily = fontFamily, fontSize = 10.sp, lineHeight = 14.sp),
    headline1 = TextStyle(fontFamily = fontFamily, fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    headline2 = TextStyle(fontFamily = fontFamily, fontSize = 13.sp, fontWeight = FontWeight.Medium),
    subtitle = TextStyle(fontFamily = fontFamily, fontSize = 14.sp, fontWeight = FontWeight.Medium),
    title1 = TextStyle(fontFamily = fontFamily, fontSize = 20.sp, fontWeight = FontWeight.Bold),
    title2 = TextStyle(fontFamily = fontFamily, fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
    title3 = TextStyle(fontFamily = fontFamily, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    title4 = TextStyle(fontFamily = fontFamily, fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
)
