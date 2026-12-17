// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.platform.DesktopInputFocusBridge
import im.yunluo7.hikaria.platform.LocalHostAwtWindow
import im.yunluo7.hikaria.ui.theme.LocalLiuliFontFamily
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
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

@Composable
fun DesktopSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    autoFocus: Boolean = false,
    onSubmit: (() -> Unit)? = null,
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

    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            withFrameNanos { }
            DesktopInputFocusBridge.ensureCanvasFocusedAndImeReady(hostWindow, fieldBoundsInRoot)
            runCatching { focusRequester.requestFocus() }
            withFrameNanos { }
            DesktopInputFocusBridge.ensureCanvasFocusedAndImeReady(hostWindow, fieldBoundsInRoot)
        }
    }

    LaunchedEffect(
        focused,
        textState.selection,
        textState.text.length,
        textState.composition,
        fieldBoundsInRoot,
        hostWindow,
    ) {
        if (!focused) return@LaunchedEffect
        withFrameNanos { }
        DesktopInputFocusBridge.syncFocusedFieldCaret(hostWindow, fieldBoundsInRoot)
    }

    val shape = RoundedCornerShape(percent = 50)
    val borderColor = if (focused) liuli.brand.copy(alpha = 0.65f) else liuli.hairline

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .clip(shape)
            .background(liuli.surfaceCardSubtle, shape)
            .border(1.dp, borderColor, shape)
            .pointerInput(focusRequester, hostWindow) {
                detectTapGestures {
                    DesktopInputFocusBridge.ensureCanvasFocusedAndImeReady(hostWindow, fieldBoundsInRoot)
                    runCatching { focusRequester.requestFocus() }
                }
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = MiuixIcons.Search,
            contentDescription = null,
            tint = if (focused) liuli.brand else liuli.onGlassSecondary.copy(alpha = 0.72f),
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (textState.text.isEmpty()) {
                Text(
                    text = placeholder,
                    fontSize = 13.sp,
                    color = liuli.onGlassSecondary.copy(alpha = 0.60f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                state = textState,
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = TextStyle(
                    color = liuli.onGlass,
                    fontSize = 13.sp,
                    fontFamily = fontFamily,
                ),
                cursorBrush = SolidColor(liuli.brand),
                keyboardOptions = KeyboardOptions(
                    imeAction = if (onSubmit != null) ImeAction.Search else ImeAction.Done,
                ),
                onKeyboardAction = onSubmit?.let { submit ->
                    KeyboardActionHandler { submit() }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onGloballyPositioned { fieldBoundsInRoot = it.boundsInRoot() }
                    .onFocusChanged { state ->
                        focused = state.isFocused
                        if (state.isFocused) {
                            DesktopInputFocusBridge.ensureCanvasFocusedAndImeReady(hostWindow, fieldBoundsInRoot)
                        }
                    },
            )
        }
        if (textState.text.isNotEmpty()) {
            Spacer(modifier = Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(liuli.hoverOverlay)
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
    val outputTransformation = remember(visualTransformation) {
        resolveDesktopOutputTransformation(visualTransformation)
    }

    LaunchedEffect(
        focused,
        textState.selection,
        textState.text.length,
        textState.composition,
        fieldBoundsInRoot,
        hostWindow,
    ) {
        if (!focused) return@LaunchedEffect
        withFrameNanos { }
        DesktopInputFocusBridge.syncFocusedFieldCaret(hostWindow, fieldBoundsInRoot)
    }

    val shape = RoundedCornerShape(10.dp)
    val borderColor = if (focused) liuli.brand.copy(alpha = 0.70f) else liuli.hairline

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp)
            .clip(shape)
            .background(liuli.surfaceCardSubtle, shape)
            .border(1.dp, borderColor, shape)
            .pointerInput(focusRequester, hostWindow) {
                detectTapGestures {
                    DesktopInputFocusBridge.ensureCanvasFocusedAndImeReady(hostWindow, fieldBoundsInRoot)
                    runCatching { focusRequester.requestFocus() }
                }
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
    ) {
        if (textState.text.isEmpty()) {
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
            textStyle = TextStyle(
                color = liuli.onGlass,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontFamily = fontFamily,
            ),
            cursorBrush = SolidColor(liuli.brand),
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
                .onGloballyPositioned { fieldBoundsInRoot = it.boundsInRoot() }
                .onFocusChanged { state ->
                    focused = state.isFocused
                    if (state.isFocused) {
                        DesktopInputFocusBridge.ensureCanvasFocusedAndImeReady(hostWindow, fieldBoundsInRoot)
                    }
                },
        )
    }
}
