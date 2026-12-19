// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.window.WindowScope
import im.yunluo7.hikaria.platform.WindowsNativeTray
import im.yunluo7.hikaria.platform.WindowsWindowIntegration
import java.awt.Frame
import java.awt.MouseInfo
import java.awt.Point
import kotlin.math.abs
import kotlin.math.roundToInt

internal fun windowDragThresholdPx(hasClickAction: Boolean): Int = if (hasClickAction) 5 else 3

internal fun isWindowDragThresholdReached(
    dx: Int,
    dy: Int,
    thresholdPx: Int = 3,
): Boolean = abs(dx) >= thresholdPx || abs(dy) >= thresholdPx

internal fun shouldTriggerWindowDragClick(
    dragStarted: Boolean,
    releaseX: Float?,
    releaseY: Float?,
    width: Int,
    height: Int,
): Boolean = !dragStarted &&
    (
        releaseX == null ||
            releaseY == null ||
            (releaseX in 0f..width.toFloat() && releaseY in 0f..height.toFloat())
        )

internal fun shouldUseNativeWindowsDrag(
    isWindowsOs: Boolean,
    isTouch: Boolean,
): Boolean = isWindowsOs && !isTouch

internal fun isWindowTitleBarDoubleClick(
    prevTimeMs: Long,
    nowMs: Long,
    prevX: Int,
    prevY: Int,
    nowX: Int,
    nowY: Int,
): Boolean = prevTimeMs > 0L &&
    (nowMs - prevTimeMs) in 0L..350L &&
    abs(nowX - prevX) <= 8 &&
    abs(nowY - prevY) <= 8

@Composable
fun WindowScope.HikariaWindowDragArea(
    enabled: Boolean,
    onClick: (() -> Unit)? = null,
    onDoubleClick: (() -> Unit)? = null,
    onRestoreBeforeDrag: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val currentOnClick by rememberUpdatedState(onClick)
    if (!enabled) {
        val disabledModifier = if (onClick != null) {
            modifier.clickable(onClick = { currentOnClick?.invoke() })
        } else {
            modifier
        }
        Box(modifier = disabledModifier, content = content)
        return
    }

    val currentOnDoubleClick by rememberUpdatedState(onDoubleClick)
    val currentOnRestoreBeforeDrag by rememberUpdatedState(onRestoreBeforeDrag)
    val clickTracker = remember(window) {
        object {
            var lastClickTimeMs: Long = 0L
            var lastClickScreen: Point = Point(0, 0)
        }
    }

    Box(
        modifier = modifier.pointerInput(window) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = true)
                val isTouch = down.type == PointerType.Touch
                if (!isTouch && !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
                down.consume()

                val awtScaleX = (window.graphicsConfiguration?.defaultTransform?.scaleX ?: 1.0)
                    .takeIf { it.isFinite() && it > 0.0 } ?: 1.0
                val awtScaleY = (window.graphicsConfiguration?.defaultTransform?.scaleY ?: 1.0)
                    .takeIf { it.isFinite() && it > 0.0 } ?: 1.0

                fun resolveTouchScreenPoint(localX: Float, localY: Float): Point {
                    val loc = window.location
                    return Point(
                        loc.x + (localX / awtScaleX).roundToInt(),
                        loc.y + (localY / awtScaleY).roundToInt(),
                    )
                }

                val hasClickAction = currentOnClick != null
                val thresholdPx = if (isTouch) {
                    maxOf(windowDragThresholdPx(hasClickAction = hasClickAction), 8)
                } else {
                    windowDragThresholdPx(hasClickAction = hasClickAction)
                }
                var downScreen = if (isTouch) {
                    resolveTouchScreenPoint(down.position.x, down.position.y)
                } else {
                    MouseInfo.getPointerInfo()?.location ?: return@awaitEachGesture
                }
                var winStart = window.location
                var dragStarted = false

                while (true) {
                    val event = awaitPointerEvent()
                    val trackedChange = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                    val anyPressed = event.changes.any { it.pressed }
                    if (!anyPressed) {
                        if (hasClickAction) {
                            val releasePos = trackedChange?.position
                            if (shouldTriggerWindowDragClick(
                                    dragStarted = dragStarted,
                                    releaseX = releasePos?.x,
                                    releaseY = releasePos?.y,
                                    width = size.width,
                                    height = size.height,
                                )
                            ) {
                                event.changes.forEach { it.consume() }
                                currentOnClick?.invoke()
                            }
                        } else if (!dragStarted) {
                            val now = System.currentTimeMillis()
                            if (isWindowTitleBarDoubleClick(
                                    prevTimeMs = clickTracker.lastClickTimeMs,
                                    nowMs = now,
                                    prevX = clickTracker.lastClickScreen.x,
                                    prevY = clickTracker.lastClickScreen.y,
                                    nowX = downScreen.x,
                                    nowY = downScreen.y,
                                )
                            ) {
                                clickTracker.lastClickTimeMs = 0L
                                currentOnDoubleClick?.invoke()
                            } else {
                                clickTracker.lastClickTimeMs = now
                                clickTracker.lastClickScreen = downScreen
                            }
                        }
                        break
                    }

                    val curScreen = if (isTouch) {
                        val pos = trackedChange?.position ?: continue
                        resolveTouchScreenPoint(pos.x, pos.y)
                    } else {
                        MouseInfo.getPointerInfo()?.location ?: continue
                    }
                    val dx = curScreen.x - downScreen.x
                    val dy = curScreen.y - downScreen.y
                    if (!dragStarted && isWindowDragThresholdReached(dx, dy, thresholdPx = thresholdPx)) {
                        dragStarted = true
                        clickTracker.lastClickTimeMs = 0L
                        val awtFrame = window as? Frame
                        if (awtFrame != null && (awtFrame.extendedState and Frame.MAXIMIZED_BOTH) != 0) {
                            val ratioX = ((curScreen.x - winStart.x).toDouble() / window.width.coerceAtLeast(1))
                                .coerceIn(0.15, 0.85)
                            currentOnRestoreBeforeDrag?.invoke()
                            awtFrame.extendedState = awtFrame.extendedState and Frame.MAXIMIZED_BOTH.inv()
                            val restoredWidth = window.width.coerceAtLeast(400)
                            winStart = Point(
                                (curScreen.x - (restoredWidth * ratioX).toInt()),
                                (curScreen.y - 20).coerceAtLeast(0),
                            )
                            downScreen = curScreen
                            window.setLocation(winStart.x, winStart.y)
                        }
                        if (shouldUseNativeWindowsDrag(WindowsNativeTray.isWindowsOs(), isTouch) &&
                            WindowsWindowIntegration.beginNativeWindowDrag(window)
                        ) {
                            event.changes.forEach { it.consume() }
                            break
                        }
                    }

                    if (dragStarted) {
                        event.changes.forEach { it.consume() }
                        window.setLocation(
                            winStart.x + (curScreen.x - downScreen.x),
                            winStart.y + (curScreen.y - downScreen.y),
                        )
                    }
                }
            }
        },
        content = content,
    )
}
