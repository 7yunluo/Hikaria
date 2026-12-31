// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.platform.DesktopInputFocusBridge
import im.yunluo7.hikaria.platform.LocalHostAwtWindow
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.theme.LocalLiuliFontFamily
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Search

@Composable
internal fun rememberSyncedDesktopTextFieldState(
    externalValue: String,
    onValueChange: (String) -> Unit,
): TextFieldState {
    val state = remember {
        TextFieldState(
            initialText = externalValue,
            initialSelection = TextRange(externalValue.length),
        )
    }
    var lastEmitted by remember { mutableStateOf(externalValue) }
    val latestOnValueChange by rememberUpdatedState(onValueChange)

    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }
            .distinctUntilChanged()
            .collect { current ->
                if (current != lastEmitted) {
                    lastEmitted = current
                    latestOnValueChange(current)
                }
            }
    }

    LaunchedEffect(externalValue) {
        if (externalValue != lastEmitted) {
            lastEmitted = externalValue
            if (state.text.toString() != externalValue) {
                state.setTextAndPlaceCursorAtEnd(externalValue)
            }
        }
    }

    return state
}

internal fun resolveDesktopOutputTransformation(
    visualTransformation: VisualTransformation,
): OutputTransformation? {
    if (visualTransformation is PasswordVisualTransformation) {
        val mask = visualTransformation.mask.toString()
        return OutputTransformation {
            for (i in 0 until length) {
                replace(i, i + 1, mask)
            }
        }
    }
    return null
}

private val SearchFieldPillShape = RoundedCornerShape(percent = 50)
private val CompactFieldShape = RoundedCornerShape(10.dp)

@Composable
fun DesktopSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    autoFocus: Boolean = false,
    onSubmit: (() -> Unit)? = null,
    aiMode: Boolean = false,
    aiLoading: Boolean = false,
    onToggleAiMode: (() -> Unit)? = null,
) {
    val liuli = LocalLiuliPalette.current
    val fontFamily = LocalLiuliFontFamily.current
    val hostWindow = LocalHostAwtWindow.current
    val focusRequester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    var fieldBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    val textState = rememberSyncedDesktopTextFieldState(
        externalValue = query,
        onValueChange = onQueryChange,
    )
    val isTextEmpty by remember(textState) {
        derivedStateOf { textState.text.isEmpty() }
    }

    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            withFrameNanos { }
            DesktopInputFocusBridge.ensureCanvasFocusedAndImeReady(hostWindow, fieldBoundsInRoot)
            runCatching { focusRequester.requestFocus() }
            withFrameNanos { }
            DesktopInputFocusBridge.ensureCanvasFocusedAndImeReady(hostWindow, fieldBoundsInRoot)
        }
    }

    LaunchedEffect(focused, textState, hostWindow) {
        if (!focused) return@LaunchedEffect
        snapshotFlow {
            Triple(textState.selection, textState.text.length, textState.composition) to fieldBoundsInRoot
        }
            .distinctUntilChanged()
            .collectLatest { (_, bounds) ->
                withFrameNanos { }
                DesktopInputFocusBridge.syncFocusedFieldCaret(hostWindow, bounds)
            }
    }

    val aiProgress by animateFloatAsState(
        targetValue = if (aiMode) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (aiMode) 480 else 340,
            easing = FastOutSlowInEasing,
        ),
        label = "desktop_ai_search_mode_progress",
    )
    val starRotation by animateFloatAsState(
        targetValue = if (aiMode) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 320f),
        label = "desktop_ai_star_rotation",
    )
    val buttonBounce = remember { Animatable(1f) }
    var aiModeInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(aiMode) {
        if (!aiModeInitialized) {
            aiModeInitialized = true
            return@LaunchedEffect
        }
        buttonBounce.snapTo(if (aiMode) 0.88f else 0.92f)
        buttonBounce.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.45f, stiffness = 460f),
        )
    }

    val glowActive = aiMode || aiProgress > 0.005f
    val glowPhase by rememberContinuousAiPhase(
        active = glowActive,
        fast = aiLoading,
        baseCyclesPerSec = 0.22f,
        fastCyclesPerSec = 0.52f,
    )

    val borderColor = if (focused) liuli.brand.copy(alpha = 0.65f) else liuli.hairline
    val fieldTextStyle = remember(liuli.onGlass, fontFamily) {
        TextStyle(
            color = liuli.onGlass,
            fontSize = 13.sp,
            fontFamily = fontFamily,
        )
    }
    val cursorColor = lerp(liuli.brand, AiGlowEffect.AccentViolet, aiProgress)
    val cursorBrush = remember(cursorColor) { SolidColor(cursorColor) }

    val aiGlowModifier = if (glowActive) {
        Modifier.drawBehind {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@drawBehind
            val p = aiProgress.coerceIn(0f, 1f)
            val rimBrush = AiGlowEffect.rotatingSweepBrush(
                phase = glowPhase,
                center = Offset(w / 2f, h / 2f),
            )
            val washBrush = AiGlowEffect.periodicLinearBrush(
                phase = glowPhase,
                width = w,
                height = h,
                periodScale = 1.4f,
                verticalRatio = 0.18f,
            )
            val corner = CornerRadius(h / 2f, h / 2f)
            val pad = 10.dp.toPx()
            // Sweep light wave from the right-side AI button across the whole search bar
            val sweepLeft = (w * (1f - p) - pad).coerceAtLeast(-pad)
            clipRect(left = sweepLeft, top = -pad, right = w + pad, bottom = h + pad) {
                val outerSpread = 3.5.dp.toPx() * p
                drawRoundRect(
                    brush = rimBrush,
                    topLeft = Offset(-outerSpread, -outerSpread),
                    size = Size(w + outerSpread * 2f, h + outerSpread * 2f),
                    cornerRadius = CornerRadius(h / 2f + outerSpread, h / 2f + outerSpread),
                    alpha = (if (aiLoading) 0.25f else 0.17f) * p,
                    style = Stroke(width = (6.dp.toPx() * p).coerceAtLeast(0.5f)),
                )
                val innerSpread = 1.5.dp.toPx() * p
                drawRoundRect(
                    brush = rimBrush,
                    topLeft = Offset(-innerSpread, -innerSpread),
                    size = Size(w + innerSpread * 2f, h + innerSpread * 2f),
                    cornerRadius = CornerRadius(h / 2f + innerSpread, h / 2f + innerSpread),
                    alpha = (if (aiLoading) 0.44f else 0.30f) * p,
                    style = Stroke(width = (3.dp.toPx() * p).coerceAtLeast(0.5f)),
                )
                drawRoundRect(
                    brush = washBrush,
                    cornerRadius = corner,
                    alpha = 0.08f * p,
                )
                drawRoundRect(
                    brush = rimBrush,
                    cornerRadius = corner,
                    alpha = (if (focused || aiLoading) 0.96f else 0.84f) * p,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
            // Soft ignition burst originating at the AI button during transition
            val pulse = sin(p * PI).toFloat().coerceIn(0f, 1f)
            if (pulse > 0.02f) {
                val origin = Offset(w - 22.dp.toPx(), h / 2f)
                val radius = (10.dp.toPx() + w * 0.42f * p).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            AiGlowEffect.AccentViolet.copy(alpha = 0.34f * pulse),
                            AiGlowEffect.AccentCyan.copy(alpha = 0.16f * pulse),
                            Color.Transparent,
                        ),
                        center = origin,
                        radius = radius,
                    ),
                    radius = radius,
                    center = origin,
                )
            }
        }
    } else {
        Modifier
    }

    val normalBorderAlpha = (1f - aiProgress).coerceIn(0f, 1f)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .then(aiGlowModifier)
            .clip(SearchFieldPillShape)
            .background(liuli.surfaceCardSubtle, SearchFieldPillShape)
            .then(
                if (normalBorderAlpha > 0.01f) {
                    Modifier.border(1.dp, borderColor.copy(alpha = borderColor.alpha * normalBorderAlpha), SearchFieldPillShape)
                } else {
                    Modifier
                },
            )
            .pointerInput(focusRequester, hostWindow) {
                detectTapGestures {
                    DesktopInputFocusBridge.ensureCanvasFocusedAndImeReady(hostWindow, fieldBoundsInRoot)
                    runCatching { focusRequester.requestFocus() }
                }
            }
            .padding(start = 12.dp, end = if (onToggleAiMode != null) 6.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val activeAiAccent = if (liuli.isDark) Color(0xFFC4B5FD) else Color(0xFF7C3AED)
        Box(
            modifier = Modifier.size(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (aiProgress < 0.99f) {
                Icon(
                    imageVector = MiuixIcons.Search,
                    contentDescription = null,
                    tint = if (focused) liuli.brand else liuli.onGlassSecondary.copy(alpha = 0.72f),
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer {
                            alpha = (1f - aiProgress).coerceIn(0f, 1f)
                            val s = 1f - 0.28f * aiProgress
                            scaleX = s
                            scaleY = s
                        },
                )
            }
            if (aiProgress > 0.01f) {
                Text(
                    text = "✦",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = activeAiAccent,
                    modifier = Modifier.graphicsLayer {
                        alpha = aiProgress
                        val s = 0.55f + 0.45f * aiProgress
                        scaleX = s
                        scaleY = s
                        rotationZ = (1f - aiProgress) * -90f
                    },
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (isTextEmpty) {
                val hintColor = lerp(
                    liuli.onGlassSecondary.copy(alpha = 0.60f),
                    activeAiAccent.copy(alpha = 0.80f),
                    aiProgress,
                )
                Text(
                    text = placeholder,
                    fontSize = 13.sp,
                    color = hintColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                state = textState,
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = fieldTextStyle,
                cursorBrush = cursorBrush,
                keyboardOptions = KeyboardOptions(
                    imeAction = if (onSubmit != null) ImeAction.Search else ImeAction.Done,
                ),
                onKeyboardAction = onSubmit?.let { submit ->
                    KeyboardActionHandler { submit() }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onGloballyPositioned { coords ->
                        val nextBounds = coords.boundsInRoot()
                        if (fieldBoundsInRoot != nextBounds) {
                            fieldBoundsInRoot = nextBounds
                        }
                    }
                    .onFocusChanged { state ->
                        focused = state.isFocused
                        if (state.isFocused) {
                            DesktopInputFocusBridge.ensureCanvasFocusedAndImeReady(hostWindow, fieldBoundsInRoot)
                        }
                    },
            )
        }
        if (!isTextEmpty) {
            Spacer(modifier = Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(liuli.hoverOverlay)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable {
                        textState.setTextAndPlaceCursorAtEnd("")
                        onQueryChange("")
                        runCatching { focusRequester.requestFocus() }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.Close,
                    contentDescription = "清除",
                    tint = liuli.onGlassSecondary,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
        AnimatedVisibility(
            visible = aiMode && onSubmit != null && (!isTextEmpty || aiLoading),
            enter = fadeIn(tween(200)) + expandHorizontally(tween(220)),
            exit = fadeOut(tween(140)) + shrinkHorizontally(tween(180)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(modifier = Modifier.width(4.dp))
                if (aiLoading) {
                    Box(
                        modifier = Modifier.size(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        MediaLoadingSpinner(
                            size = 14.dp,
                            strokeWidth = 2.dp,
                            showBackdrop = false,
                            ringColor = activeAiAccent,
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(activeAiAccent.copy(alpha = if (liuli.isDark) 0.20f else 0.14f))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { onSubmit?.invoke() }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "检索",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = activeAiAccent,
                        )
                    }
                }
            }
        }
        if (onToggleAiMode != null) {
            Spacer(modifier = Modifier.width(4.dp))
            val aiBtnInteraction = remember { MutableInteractionSource() }
            val aiBtnHovered by aiBtnInteraction.collectIsHoveredAsState()
            val idleBgBase by animateColorAsState(
                targetValue = when {
                    aiBtnHovered -> liuli.brand.copy(alpha = if (liuli.isDark) 0.20f else 0.13f)
                    liuli.isDark -> Color.White.copy(alpha = 0.08f)
                    else -> Color.Black.copy(alpha = 0.055f)
                },
                animationSpec = tween(durationMillis = 160),
                label = "desktop_ai_btn_idle_bg",
            )
            val idleBorderBase by animateColorAsState(
                targetValue = when {
                    aiBtnHovered -> liuli.brand.copy(alpha = if (liuli.isDark) 0.42f else 0.34f)
                    liuli.isDark -> Color.White.copy(alpha = 0.10f)
                    else -> Color.Black.copy(alpha = 0.08f)
                },
                animationSpec = tween(durationMillis = 160),
                label = "desktop_ai_btn_idle_border",
            )
            val idleStarBase = lerp(liuli.onGlassSecondary, liuli.brand, if (aiBtnHovered) 1f else 0.86f)
            val idleLabelBase = if (aiBtnHovered) liuli.onGlass else liuli.onGlass.copy(alpha = 0.78f)
            val starTint = lerp(idleStarBase, Color.White, aiProgress)
            val labelTint = lerp(idleLabelBase, Color.White, aiProgress)
            val idleAlpha = (1f - aiProgress).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .height(24.dp)
                    .graphicsLayer {
                        val s = buttonBounce.value
                        scaleX = s
                        scaleY = s
                    }
                    .clip(CircleShape)
                    .background(idleBgBase.copy(alpha = idleBgBase.alpha * idleAlpha), CircleShape)
                    .then(
                        if (aiProgress > 0.01f) {
                            Modifier.drawBehind {
                                val btnBrush = AiGlowEffect.periodicLinearBrush(
                                    phase = glowPhase,
                                    width = size.width,
                                    height = size.height,
                                    periodScale = 1.8f,
                                    verticalRatio = 0.35f,
                                )
                                drawRoundRect(
                                    brush = btnBrush,
                                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                                    alpha = aiProgress,
                                )
                            }
                        } else {
                            Modifier
                        },
                    )
                    .then(
                        if (idleAlpha > 0.01f) {
                            Modifier.border(
                                0.75.dp,
                                idleBorderBase.copy(alpha = idleBorderBase.alpha * idleAlpha),
                                CircleShape,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .hoverable(aiBtnInteraction)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(
                        interactionSource = aiBtnInteraction,
                        indication = null,
                    ) {
                        onToggleAiMode()
                        runCatching { focusRequester.requestFocus() }
                    }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = "✦",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = starTint,
                        modifier = Modifier.graphicsLayer { rotationZ = starRotation },
                    )
                    Text(
                        text = "AI",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = labelTint,
                    )
                }
            }
        }
    }
}

@Composable
fun DesktopCompactTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    onSubmit: (() -> Unit)? = null,
) {
    val liuli = LocalLiuliPalette.current
    val fontFamily = LocalLiuliFontFamily.current
    val hostWindow = LocalHostAwtWindow.current
    val focusRequester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    var fieldBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    val textState = rememberSyncedDesktopTextFieldState(
        externalValue = value,
        onValueChange = onValueChange,
    )
    val isTextEmpty by remember(textState) {
        derivedStateOf { textState.text.isEmpty() }
    }
    val outputTransformation = remember(visualTransformation) {
        resolveDesktopOutputTransformation(visualTransformation)
    }

    LaunchedEffect(focused, textState, hostWindow) {
        if (!focused) return@LaunchedEffect
        snapshotFlow {
            Triple(textState.selection, textState.text.length, textState.composition) to fieldBoundsInRoot
        }
            .distinctUntilChanged()
            .collectLatest { (_, bounds) ->
                withFrameNanos { }
                DesktopInputFocusBridge.syncFocusedFieldCaret(hostWindow, bounds)
            }
    }

    val borderColor = if (focused) liuli.brand.copy(alpha = 0.70f) else liuli.hairline
    val fieldTextStyle = remember(liuli.onGlass, fontFamily) {
        TextStyle(
            color = liuli.onGlass,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontFamily = fontFamily,
        )
    }
    val cursorBrush = remember(liuli.brand) { SolidColor(liuli.brand) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp)
            .clip(CompactFieldShape)
            .background(liuli.surfaceCardSubtle, CompactFieldShape)
            .border(1.dp, borderColor, CompactFieldShape)
            .pointerInput(focusRequester, hostWindow) {
                detectTapGestures {
                    DesktopInputFocusBridge.ensureCanvasFocusedAndImeReady(hostWindow, fieldBoundsInRoot)
                    runCatching { focusRequester.requestFocus() }
                }
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
    ) {
        if (isTextEmpty) {
            Text(
                text = placeholder,
                fontSize = 13.sp,
                color = liuli.onGlassSecondary.copy(alpha = 0.60f),
                maxLines = if (singleLine) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        BasicTextField(
            state = textState,
            lineLimits = if (singleLine) {
                TextFieldLineLimits.SingleLine
            } else {
                TextFieldLineLimits.MultiLine(maxHeightInLines = 5)
            },
            textStyle = fieldTextStyle,
            cursorBrush = cursorBrush,
            outputTransformation = outputTransformation,
            keyboardOptions = KeyboardOptions(
                imeAction = if (onSubmit != null) ImeAction.Done else ImeAction.Default,
            ),
            onKeyboardAction = onSubmit?.let { submit ->
                KeyboardActionHandler { submit() }
            },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onGloballyPositioned { coords ->
                    val nextBounds = coords.boundsInRoot()
                    if (fieldBoundsInRoot != nextBounds) {
                        fieldBoundsInRoot = nextBounds
                    }
                }
                .onFocusChanged { state ->
                    focused = state.isFocused
                    if (state.isFocused) {
                        DesktopInputFocusBridge.ensureCanvasFocusedAndImeReady(hostWindow, fieldBoundsInRoot)
                    }
                },
        )
    }
}
