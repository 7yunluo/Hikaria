// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import im.yunluo7.hikaria.data.DEFAULT_CHAT_FONT_SIZE_SP
import im.yunluo7.hikaria.data.DEFAULT_UI_SCALE
import im.yunluo7.hikaria.protocol.ChatTextDisplayOptions
import im.yunluo7.hikaria.ui.liquid.LocalDeviceTilt
import top.yukonga.miuix.kmp.basic.SliderColors
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.blur.sensor.rememberDeviceTilt
import top.yukonga.miuix.kmp.shader.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/** 当前是否启用液态玻璃（用户开启且设备支持 RuntimeShader）。 */
val LocalLiquidGlass = compositionLocalOf { false }

/** 当前设备是否支持底层毛玻璃/模糊淡出（miuix-blur 依赖 RuntimeShader）。 */
val LocalBackdropBlurSupported = compositionLocalOf { false }

/** 聊天消息正文与输入栏字号（sp）。 */
val LocalChatFontSizeSp = compositionLocalOf { DEFAULT_CHAT_FONT_SIZE_SP }
val LocalShowMessageSeconds = compositionLocalOf { true }
val LocalChatTextDisplayOptions = compositionLocalOf { ChatTextDisplayOptions() }
val LocalAnimatedEmojiEnabled = compositionLocalOf { true }

/** 列表与看图是否默认加载原图（Android 默认关闭，按需点击加载原图）。 */
val LocalLoadOriginalImagesByDefault = compositionLocalOf { false }

/** 当前宿主界面是否处于活跃可见态（前后台暂停时冻结非必要动画）。 */
val LocalAnimationsActive = compositionLocalOf { true }

/** 媒体/文件缓存版本读取器（按需在副作用或派生状态中读取，避免全列表重组）。 */
val LocalCacheRevisionProvider = compositionLocalOf<() -> Int> { { 0 } }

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
    chatColorsFromMaterial(MaterialSchemes.tonalSpot(PaletteSeeds.DEFAULT, dark = false))
}

internal fun chatColorsFromMaterial(scheme: MaterialScheme): ChatColors = ChatColors(
    isDark = scheme.dark,
    myBubble = Color(scheme.primaryContainer),
    onMyBubble = Color(scheme.onPrimaryContainer),
    otherBubble = Color(scheme.surfaceContainerHigh),
    onOtherBubble = Color(scheme.onSurface),
    cardBackground = Color(scheme.surfaceContainer),
    unreadBadge = Color(scheme.primary),
    onUnreadBadge = Color(scheme.onPrimary),
    mentionAccent = if (scheme.dark) Color(0xFFF28B82) else Color(0xFFD93025),
    onlineGreen = if (scheme.dark) Color(0xFF81C784) else Color(0xFF2E7D32),
    offlineGray = Color(scheme.outline),
    replyBar = Color(scheme.primary),
)

internal fun miuixColorsFromMaterial(scheme: MaterialScheme): Colors {
    val primary = Color(scheme.primary)
    val onSurface = Color(scheme.onSurface)
    val onSurfaceVariant = Color(scheme.onSurfaceVariant)
    val uncheckedThumb = if (scheme.dark) onSurface else Color(scheme.surfaceContainerLowest)
    val base = if (scheme.dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = primary,
        onPrimary = Color(scheme.onPrimary),
        primaryContainer = Color(scheme.primaryContainer),
        onPrimaryContainer = Color(scheme.onPrimaryContainer),
        primaryVariant = Color(scheme.primaryContainer),
        onPrimaryVariant = Color(scheme.onPrimaryContainer),
        secondary = Color(scheme.outlineVariant),
        onSecondary = uncheckedThumb,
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
        sliderKeyPointForeground = Color(scheme.onPrimary),
        secondaryContainerVariant = Color(scheme.surfaceVariant),
        onSecondaryContainerVariant = onSurfaceVariant,
        tertiaryContainer = Color(scheme.secondaryContainer),
        onTertiaryContainer = Color(scheme.onSecondaryContainer),
        tertiaryContainerVariant = Color(scheme.surfaceVariant),
        disabledPrimary = primary.copy(alpha = 0.30f),
        disabledOnPrimary = Color(scheme.onPrimary).copy(alpha = 0.70f),
        disabledSecondary = Color(scheme.surfaceContainerHigh),
        disabledOnSecondary = uncheckedThumb.copy(alpha = 0.55f),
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
fun HikariaTheme(
    themeMode: ThemeMode,
    colorSource: ColorSource,
    seedColor: Int,
    liquidGlassEnabled: Boolean,
    uiScale: Float = DEFAULT_UI_SCALE,
    chatFontSizeSp: Float = DEFAULT_CHAT_FONT_SIZE_SP,
    showMessageSeconds: Boolean = true,
    chatTextDisplayOptions: ChatTextDisplayOptions = ChatTextDisplayOptions(),
    loadOriginalImagesByDefault: Boolean = false,
    animatedEmojiEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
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
    val dark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val scheme = remember(colorSource, seedColor, dark) {
        AppPalettes.scheme(context, colorSource, seedColor, dark)
    }
    val miuixColors = remember(scheme) { miuixColorsFromMaterial(scheme) }
    val chatColors = remember(scheme) { chatColorsFromMaterial(scheme) }
    val themeController = remember(dark, miuixColors) {
        ThemeController(
            colorSchemeMode = if (dark) ColorSchemeMode.Dark else ColorSchemeMode.Light,
            lightColors = miuixColors,
            darkColors = miuixColors,
        )
    }

    CompositionLocalProvider(LocalDensity provides scaledDensity) {
        MiuixTheme(controller = themeController) {
            SystemBarAppearance(dark = dark, backgroundColor = miuixColors.background)
            val shaderSupported = remember { isRuntimeShaderSupported() }
            val liquidGlass = liquidGlassEnabled && shaderSupported
            val lifecycleOwner = LocalLifecycleOwner.current
            var isResumed by remember(lifecycleOwner) {
                mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
            }
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, _ ->
                    isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
            val deviceTilt = if (liquidGlass && isResumed) rememberDeviceTilt() else null
            CompositionLocalProvider(
                LocalLiquidGlass provides liquidGlass,
                LocalBackdropBlurSupported provides shaderSupported,
                LocalDeviceTilt provides deviceTilt,
                LocalAnimationsActive provides isResumed,
                LocalChatColors provides chatColors,
                LocalChatFontSizeSp provides chatFontSizeSp,
                LocalShowMessageSeconds provides showMessageSeconds,
                LocalChatTextDisplayOptions provides chatTextDisplayOptions,
                LocalLoadOriginalImagesByDefault provides loadOriginalImagesByDefault,
                LocalAnimatedEmojiEnabled provides animatedEmojiEnabled,
            ) {
                content()
            }
        }
    }
}

@Composable
private fun SystemBarAppearance(dark: Boolean, backgroundColor: Color) {
    val view = LocalView.current
    val activity = remember(view) { view.context.findActivity() }
    val backgroundArgb = backgroundColor.toArgb()
    SideEffect {
        val window = activity?.window ?: return@SideEffect
        window.setBackgroundDrawable(ColorDrawable(backgroundArgb))
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
