// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import java.awt.Cursor

private val ResizerBarShape = RoundedCornerShape(2.dp)
private val EastResizePointerIcon: PointerIcon by lazy(LazyThreadSafetyMode.NONE) {
    PointerIcon(Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR))
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ResizerHandle(
    onDragDeltaDp: (Float) -> Unit,
    onDragFinished: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val liuli = LocalLiuliPalette.current
    val currentOnDrag by rememberUpdatedState(onDragDeltaDp)
    val currentOnDone by rememberUpdatedState(onDragFinished)
    var hovered by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .width(8.dp)
            .fillMaxHeight()
            .pointerHoverIcon(EastResizePointerIcon)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = {
                        dragging = false
                        currentOnDone()
                    },
                    onDragCancel = {
                        dragging = false
                        currentOnDone()
                    },
                    onHorizontalDrag = { change, dragAmountPx ->
                        change.consume()
                        val deltaDp = with(density) { dragAmountPx.toDp().value }
                        currentOnDrag(deltaDp)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val barColor = when {
            dragging -> liuli.brand.copy(alpha = 0.85f)
            hovered -> liuli.brand.copy(alpha = 0.45f)
            else -> Color.Transparent
        }
        Box(
            modifier = Modifier
                .width(if (dragging) 3.dp else 2.dp)
                .fillMaxHeight(0.28f)
                .padding(vertical = 8.dp)
                .clip(ResizerBarShape)
                .background(barColor),
        )
    }
}
