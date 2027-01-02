// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.ui.liquid.GlassPanel
import im.yunluo7.hikaria.ui.liquid.GlassPanelRole
import im.yunluo7.hikaria.ui.liquid.LocalLiquidRootBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalRootBackdrop
import im.yunluo7.hikaria.ui.liquid.SinglePassLayerBackdrop
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import im.yunluo7.hikaria.ui.theme.WindowTitleBarMode
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Remove
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val WindowControlsCapsuleShape = RoundedCornerShape(12.dp)
private val WindowControlButtonShape = RoundedCornerShape(8.dp)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun BoxScope.WindowControlsOverlay(
    mode: WindowTitleBarMode,
    isMaximized: Boolean,
    onMinimize: () -> Unit,
    onToggleMaximize: () -> Unit,
    onClose: () -> Unit,
) {
    if (mode == WindowTitleBarMode.NATIVE || mode == WindowTitleBarMode.FRAMELESS_CLEAN) {
        return
    }

    var hoveringTopEdge by remember { mutableStateOf(false) }
    var hoveringCapsule by remember { mutableStateOf(false) }
    var visible by remember(mode) { mutableStateOf(mode == WindowTitleBarMode.PINNED_BUTTONS) }

    LaunchedEffect(mode, hoveringTopEdge, hoveringCapsule) {
        if (mode == WindowTitleBarMode.PINNED_BUTTONS) {
            visible = true
        } else if (hoveringTopEdge || hoveringCapsule) {
            visible = true
        } else {
            delay(280L)
            visible = false
        }
    }

    if (mode == WindowTitleBarMode.HOVER_CAPSULE) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .fillMaxWidth(0.32f)
                .height(14.dp)
                .onPointerEvent(PointerEventType.Enter, pass = PointerEventPass.Initial) { hoveringTopEdge = true }
                .onPointerEvent(PointerEventType.Exit, pass = PointerEventPass.Initial) { hoveringTopEdge = false },
        )
    }

    val rootSinglePassBackdrop = (LocalRootBackdrop.current as? SinglePassLayerBackdrop)
        ?: (LocalLiquidRootBackdrop.current as? SinglePassLayerBackdrop)

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically(initialOffsetY = { -it / 2 }),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { -it / 2 }),
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(top = 8.dp, end = 10.dp),
    ) {
        GlassPanel(
            role = GlassPanelRole.CAPSULE,
            shape = WindowControlsCapsuleShape,
            elevated = true,
            modifier = Modifier
                .drawBehind {
                    // Observe root wallpaper static record version in draw phase only so async
                    // image wallpaper decodes invalidate this child layer with zero idle recomposition.
                    rootSinglePassBackdrop?.staticRecordVersion
                }
                .onPointerEvent(PointerEventType.Enter) { hoveringCapsule = true }
                .onPointerEvent(PointerEventType.Exit) { hoveringCapsule = false },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WindowControlButton(
                    tooltip = "最小化",
                    isClose = false,
                    onClick = onMinimize,
                ) { fgColor ->
                    Icon(
                        imageVector = MiuixIcons.Remove,
                        contentDescription = "最小化",
                        tint = fgColor,
                        modifier = Modifier.size(14.dp),
                    )
                }
                WindowControlButton(
                    tooltip = if (isMaximized) "还原" else "最大化",
                    isClose = false,
                    onClick = onToggleMaximize,
                ) { fgColor ->
                    Text(
                        text = if (isMaximized) "❐" else "□",
                        fontSize = 12.sp,
                        color = fgColor,
                    )
                }
                WindowControlButton(
                    tooltip = "关闭",
                    isClose = true,
                    onClick = onClose,
                ) { fgColor ->
                    Icon(
                        imageVector = MiuixIcons.Close,
                        contentDescription = "关闭",
                        tint = fgColor,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun WindowControlButton(
    tooltip: String,
    isClose: Boolean,
    onClick: () -> Unit,
    content: @Composable (Color) -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var hovered by remember { mutableStateOf(false) }
    val bg = when {
        hovered && isClose -> MiuixTheme.colorScheme.error
        hovered -> liuli.brand.copy(alpha = 0.16f)
        else -> Color.Transparent
    }
    val fg = when {
        hovered && isClose -> Color.White
        hovered -> liuli.onGlass
        else -> liuli.onGlassSecondary
    }
    Box(
        modifier = Modifier
            .size(width = 32.dp, height = 26.dp)
            .clip(WindowControlButtonShape)
            .background(bg)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content(fg)
    }
}
