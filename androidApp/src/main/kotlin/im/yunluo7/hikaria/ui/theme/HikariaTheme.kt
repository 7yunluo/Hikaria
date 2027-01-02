// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import im.yunluo7.hikaria.data.AndroidFontManager
import im.yunluo7.hikaria.data.AppFontSelection
import im.yunluo7.hikaria.data.AppFontSource
import im.yunluo7.hikaria.data.DEFAULT_CHAT_FONT_SIZE_SP
import im.yunluo7.hikaria.data.DEFAULT_UI_SCALE
import im.yunluo7.hikaria.protocol.ChatTextDisplayOptions
import im.yunluo7.hikaria.ui.animation.LocalDropletAnimationEnabled
import im.yunluo7.hikaria.ui.liquid.LocalDeviceTilt
import im.yunluo7.hikaria.ui.media.DEFAULT_CHAT_MEDIA_PREVIEW_SCALE
import top.yukonga.miuix.kmp.basic.SliderColors
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.blur.sensor.rememberDeviceTilt
import top.yukonga.miuix.kmp.shader.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.TextStyles
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.defaultTextStyles
import top.yukonga.miuix.kmp.theme.lightColorScheme

/** 当前是否启用液态玻璃（用户开启且设备支持 RuntimeShader）。 */
val LocalLiquidGlass = compositionLocalOf { false }

/** 当前设备是否支持底层毛玻璃/模糊淡出（miuix-blur 依赖 RuntimeShader）。 */
val LocalBackdropBlurSupported = compositionLocalOf { false }

/** 聊天消息正文与输入栏字号（sp）。 */
val LocalChatFontSizeSp = compositionLocalOf { DEFAULT_CHAT_FONT_SIZE_SP }
/** 聊天流中图片与表情包贴图的预览缩放比例。 */
val LocalChatMediaPreviewScale = compositionLocalOf { DEFAULT_CHAT_MEDIA_PREVIEW_SCALE }
val LocalShowMessageSeconds = compositionLocalOf { true }
val LocalChatTextDisplayOptions = compositionLocalOf { ChatTextDisplayOptions() }
val LocalAnimatedEmojiEnabled = compositionLocalOf { true }

/** 深色模式下是否自动压暗自定义聊天背景。 */
val LocalDimChatWallpaperInDarkMode = compositionLocalOf { true }

/** 列表与看图是否默认加载原图（Android 默认关闭，按需点击加载原图）。 */
val LocalLoadOriginalImagesByDefault = compositionLocalOf { false }

/** 当前默认网络是否为 Wi-Fi（Wi-Fi 下所有 GIF 均自动下载原图）。 */
val LocalIsOnWifiNetwork = compositionLocalOf { false }

/** 当前宿主界面是否处于活跃可见态（前后台暂停时冻结非必要动画与传感器监听）。 */
val LocalAnimationsActive = compositionLocalOf { true }

/**
 * 当前宿主窗口是否处于可见态（`Lifecycle.State.STARTED`）。
 * 分屏/多窗口非聚焦、通知栏下拉、权限/生物识别半透明弹窗及最近任务截屏期间保持为 `true`，
 * 仅在真正退入后台（`ON_STOP`）后才变为 `false`，避免可见状态下剥离液态玻璃离屏模糊层。
 */
val LocalWindowVisible = compositionLocalOf { true }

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
    dropletAnimationEnabled: Boolean = true,
    uiScale: Float = DEFAULT_UI_SCALE,
    chatFontSizeSp: Float = DEFAULT_CHAT_FONT_SIZE_SP,
    chatMediaPreviewScale: Float = DEFAULT_CHAT_MEDIA_PREVIEW_SCALE,
    appFont: AppFontSelection = AppFontSelection.DEFAULT,
    onHealAppFont: ((AppFontSelection) -> Unit)? = null,
    showMessageSeconds: Boolean = true,
    chatTextDisplayOptions: ChatTextDisplayOptions = ChatTextDisplayOptions(),
    loadOriginalImagesByDefault: Boolean = false,
    isOnWifi: Boolean = false,
    animatedEmojiEnabled: Boolean = true,
    dimChatWallpaperInDarkMode: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val resolvedFontFamily = remember(appFont, context) {
        AndroidFontManager.resolveFontFamily(context, appFont)
    }
    var healedFontFamily by remember(appFont) { mutableStateOf<FontFamily?>(null) }
    LaunchedEffect(appFont, resolvedFontFamily) {
        if (appFont.source == AppFontSource.SYSTEM_FONT && resolvedFontFamily === FontFamily.Default) {
            val healed = AndroidFontManager.healSelectionIfNeeded(context, appFont)
            if (healed != null) {
                healedFontFamily = AndroidFontManager.resolveFontFamily(context, healed)
                onHealAppFont?.invoke(healed)
            }
        }
    }
    val effectiveFontFamily = healedFontFamily ?: resolvedFontFamily
    val appTextStyles = remember(effectiveFontFamily) {
        androidMiuixTextStyles(effectiveFontFamily)
    }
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
        MiuixTheme(
            controller = themeController,
            textStyles = appTextStyles,
        ) {
            SystemBarAppearance(dark = dark, backgroundColor = miuixColors.background)
            val shaderSupported = remember { isRuntimeShaderSupported() }
            val liquidGlass = liquidGlassEnabled && shaderSupported
            val lifecycleOwner = LocalLifecycleOwner.current
            var isStarted by remember(lifecycleOwner) {
                mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
            }
            var isResumed by remember(lifecycleOwner) {
                mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
            }
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, _ ->
                    val currentState = lifecycleOwner.lifecycle.currentState
                    isStarted = currentState.isAtLeast(Lifecycle.State.STARTED)
                    isResumed = currentState.isAtLeast(Lifecycle.State.RESUMED)
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
            val deviceTilt = if (liquidGlass && isResumed) rememberDeviceTilt() else null
            CompositionLocalProvider(
                LocalLiquidGlass provides liquidGlass,
                LocalDropletAnimationEnabled provides dropletAnimationEnabled,
                LocalBackdropBlurSupported provides shaderSupported,
                LocalDeviceTilt provides deviceTilt,
                LocalAnimationsActive provides isResumed,
                LocalWindowVisible provides isStarted,
                LocalChatColors provides chatColors,
                LocalChatFontSizeSp provides chatFontSizeSp,
                LocalChatMediaPreviewScale provides chatMediaPreviewScale,
                LocalAppFontFamily provides effectiveFontFamily,
                LocalShowMessageSeconds provides showMessageSeconds,
                LocalChatTextDisplayOptions provides chatTextDisplayOptions,
                LocalLoadOriginalImagesByDefault provides loadOriginalImagesByDefault,
                LocalIsOnWifiNetwork provides isOnWifi,
                LocalAnimatedEmojiEnabled provides animatedEmojiEnabled,
                LocalDimChatWallpaperInDarkMode provides dimChatWallpaperInDarkMode,
            ) {
                content()
            }
        }
    }
}

internal fun androidMiuixTextStyles(fontFamily: FontFamily): TextStyles {
    val base = defaultTextStyles()
    if (fontFamily == FontFamily.Default) return base
    return base.copy(
        main = base.main.copy(fontFamily = fontFamily),
        paragraph = base.paragraph.copy(fontFamily = fontFamily),
        body1 = base.body1.copy(fontFamily = fontFamily),
        body2 = base.body2.copy(fontFamily = fontFamily),
        button = base.button.copy(fontFamily = fontFamily),
        footnote1 = base.footnote1.copy(fontFamily = fontFamily),
        footnote2 = base.footnote2.copy(fontFamily = fontFamily),
        headline1 = base.headline1.copy(fontFamily = fontFamily),
        headline2 = base.headline2.copy(fontFamily = fontFamily),
        subtitle = base.subtitle.copy(fontFamily = fontFamily),
        title1 = base.title1.copy(fontFamily = fontFamily),
        title2 = base.title2.copy(fontFamily = fontFamily),
        title3 = base.title3.copy(fontFamily = fontFamily),
        title4 = base.title4.copy(fontFamily = fontFamily),
    )
}

internal fun applyWindowSystemBarAppearance(
    window: Window,
    view: View = window.decorView,
    darkStatusBar: Boolean,
    darkNavigationBar: Boolean = darkStatusBar,
    edgeToEdge: Boolean = true,
    dimAmount: Float? = null,
    transparentWindowBackground: Boolean = false,
) {
    if (transparentWindowBackground) {
        val currentBg = window.decorView.background
        if (currentBg !is ColorDrawable || currentBg.color != AndroidColor.TRANSPARENT) {
            window.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
        }
    }
    if (dimAmount != null) {
        if (dimAmount <= 0f) {
            if ((window.attributes.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND) != 0) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            }
            if (window.attributes.dimAmount != 0f) {
                window.setDimAmount(0f)
            }
        } else {
            if ((window.attributes.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND) == 0) {
                window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            }
            if (window.attributes.dimAmount != dimAmount) {
                window.setDimAmount(dimAmount)
            }
        }
    }
    if (edgeToEdge) {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if ((window.attributes.flags and WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS) == 0) {
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        }
        @Suppress("DEPRECATION")
        if ((window.attributes.flags and WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS) != 0) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS)
        }
        @Suppress("DEPRECATION")
        if ((window.attributes.flags and WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION) != 0) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION)
        }
        @Suppress("DEPRECATION")
        if (window.statusBarColor != AndroidColor.TRANSPARENT) {
            window.statusBarColor = AndroidColor.TRANSPARENT
        }
        @Suppress("DEPRECATION")
        if (window.navigationBarColor != AndroidColor.TRANSPARENT) {
            window.navigationBarColor = AndroidColor.TRANSPARENT
        }
        @Suppress("DEPRECATION")
        if (window.isStatusBarContrastEnforced) {
            @Suppress("DEPRECATION")
            window.isStatusBarContrastEnforced = false
        }
        if (window.isNavigationBarContrastEnforced) {
            window.isNavigationBarContrastEnforced = false
        }
        val attrs = window.attributes
        if (attrs.layoutInDisplayCutoutMode != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS) {
            attrs.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            window.attributes = attrs
        }
    }
    WindowCompat.getInsetsController(window, view).apply {
        isAppearanceLightStatusBars = !darkStatusBar
        isAppearanceLightNavigationBars = !darkNavigationBar
    }
}

/**
 * Synchronizes Android Dialog window system bar appearance (transparent edge-to-edge bars,
 * cutout mode, contrast enforcement, and dark/light status & navigation bar icons) with the
 * dialog's actual surface polarity, re-applying after window attachment so OEM ROMs do not
 * revert light-mode status bar icons on newly created Dialog windows.
 */
@Composable
fun DialogSystemBarAppearance(
    darkStatusBar: Boolean,
    darkNavigationBar: Boolean = darkStatusBar,
    edgeToEdge: Boolean = true,
    dimAmount: Float? = if (edgeToEdge) 0f else null,
) {
    val view = LocalView.current
    val applyToDialogWindow = {
        val window = (view.parent as? DialogWindowProvider)?.window
        if (window != null) {
            applyWindowSystemBarAppearance(
                window = window,
                view = window.decorView,
                darkStatusBar = darkStatusBar,
                darkNavigationBar = darkNavigationBar,
                edgeToEdge = edgeToEdge,
                dimAmount = dimAmount,
                transparentWindowBackground = edgeToEdge,
            )
        }
    }
    SideEffect {
        applyToDialogWindow()
    }
    DisposableEffect(view, darkStatusBar, darkNavigationBar, edgeToEdge, dimAmount) {
        applyToDialogWindow()
        val posted = Runnable { applyToDialogWindow() }
        view.post(posted)
        val attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                applyToDialogWindow()
            }

            override fun onViewDetachedFromWindow(v: View) = Unit
        }
        val focusListener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (hasFocus) {
                applyToDialogWindow()
            }
        }
        view.addOnAttachStateChangeListener(attachListener)
        val treeObserver = view.viewTreeObserver
        if (treeObserver.isAlive) {
            treeObserver.addOnWindowFocusChangeListener(focusListener)
        }
        onDispose {
            view.removeCallbacks(posted)
            view.removeOnAttachStateChangeListener(attachListener)
            val currentObserver = view.viewTreeObserver
            if (currentObserver.isAlive) {
                currentObserver.removeOnWindowFocusChangeListener(focusListener)
            }
        }
    }
}

@Composable
private fun SystemBarAppearance(dark: Boolean, backgroundColor: Color) {
    val view = LocalView.current
    val activity = remember(view) { view.context.findActivity() }
    val backgroundArgb = backgroundColor.toArgb()
    val applyToActivityWindow = {
        val window = activity?.window
        if (window != null) {
            val currentBg = window.decorView.background
            if (currentBg !is ColorDrawable || currentBg.color != backgroundArgb) {
                window.setBackgroundDrawable(ColorDrawable(backgroundArgb))
            }
            applyWindowSystemBarAppearance(
                window = window,
                view = window.decorView,
                darkStatusBar = dark,
                darkNavigationBar = dark,
                edgeToEdge = true,
                dimAmount = null,
            )
        }
    }
    SideEffect {
        applyToActivityWindow()
    }
    DisposableEffect(view, activity, dark, backgroundArgb) {
        applyToActivityWindow()
        val focusListener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (hasFocus) {
                applyToActivityWindow()
            }
        }
        val treeObserver = view.viewTreeObserver
        if (treeObserver.isAlive) {
            treeObserver.addOnWindowFocusChangeListener(focusListener)
        }
        onDispose {
            val currentObserver = view.viewTreeObserver
            if (currentObserver.isAlive) {
                currentObserver.removeOnWindowFocusChangeListener(focusListener)
            }
        }
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
