// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import im.yunluo7.hikaria.data.MAX_TWO_PANE_LEFT_RATIO
import im.yunluo7.hikaria.data.MIN_TWO_PANE_LEFT_RATIO
import im.yunluo7.hikaria.data.sanitizeTwoPaneLeftRatio
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.roundToInt

val TWO_PANE_MIN_WIDTH: Dp = 680.dp
val TWO_PANE_GAP: Dp = 4.dp

/** 左栏（会话列表）最小宽度。 */
val TWO_PANE_MIN_LEFT_WIDTH: Dp = 250.dp

/** 右栏（聊天）最小宽度。 */
val TWO_PANE_MIN_RIGHT_WIDTH: Dp = 340.dp

val TWO_PANE_DIVIDER_THICKNESS: Dp = 0.6.dp

fun isTwoPane(contentWidth: Dp): Boolean = contentWidth >= TWO_PANE_MIN_WIDTH

/**
 * 当前容器宽度下，左栏占比允许的范围：同时受比例上下限与两栏最小宽度约束。
 * 极窄时若范围反转，则退化为单点范围，避免 coerceIn 抛异常。
 */
fun computeTwoPaneRatioBounds(totalWidthDp: Float): ClosedFloatingPointRange<Float> {
    if (!totalWidthDp.isFinite() || totalWidthDp <= 0f) {
        return MIN_TWO_PANE_LEFT_RATIO..MAX_TWO_PANE_LEFT_RATIO
    }
    val minByWidth = TWO_PANE_MIN_LEFT_WIDTH.value / totalWidthDp
    val maxByWidth = 1f - (TWO_PANE_MIN_RIGHT_WIDTH.value / totalWidthDp)
    val lower = maxOf(MIN_TWO_PANE_LEFT_RATIO, minByWidth)
    val upper = minOf(MAX_TWO_PANE_LEFT_RATIO, maxByWidth)
    if (lower <= upper) return lower..upper
    val fallback = (
        TWO_PANE_MIN_LEFT_WIDTH.value / (TWO_PANE_MIN_LEFT_WIDTH.value + TWO_PANE_MIN_RIGHT_WIDTH.value)
        ).coerceIn(MIN_TWO_PANE_LEFT_RATIO, MAX_TWO_PANE_LEFT_RATIO)
    return fallback..fallback
}

fun clampTwoPaneLeftRatio(ratio: Float, totalWidthDp: Float): Float {
    val bounds = computeTwoPaneRatioBounds(totalWidthDp)
    return sanitizeTwoPaneLeftRatio(ratio).coerceIn(bounds.start, bounds.endInclusive)
}

fun applyTwoPaneDragDelta(
    currentRatio: Float,
    dragDeltaPx: Float,
    totalWidthPx: Float,
    totalWidthDp: Float,
    isRtl: Boolean = false,
): Float {
    val base = clampTwoPaneLeftRatio(currentRatio, totalWidthDp)
    if (!totalWidthPx.isFinite() || totalWidthPx <= 0f || !dragDeltaPx.isFinite()) return base
    val signedDeltaPx = if (isRtl) -dragDeltaPx else dragDeltaPx
    val bounds = computeTwoPaneRatioBounds(totalWidthDp)
    return (base + signedDeltaPx / totalWidthPx).coerceIn(bounds.start, bounds.endInclusive)
}

/**
 * 横屏双栏分隔线上的拖动把手：拖动调节左右占比（有上下限），双击恢复默认。
 * 手指 X 坐标在不随把手移动的外层容器坐标系内测量，避免把手自身位移造成抖动。
 */
@Composable
fun TwoPaneResizeHandleOverlay(
    leftRatio: Float,
    containerWidthDp: Dp,
    containerWidthPx: Float,
    dividerThicknessPx: Float,
    containerCoordinates: () -> LayoutCoordinates?,
    isDragging: Boolean,
    onDragStart: () -> Unit,
    onRatioChange: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onResetToDefault: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val usableWidthPx = (containerWidthPx - dividerThicknessPx).coerceAtLeast(1f)

    val currentLeftRatio by rememberUpdatedState(leftRatio)
    val currentContainerWidthDp by rememberUpdatedState(containerWidthDp)
    val currentUsableWidthPx by rememberUpdatedState(usableWidthPx)
    val currentIsRtl by rememberUpdatedState(isRtl)
    val currentContainerCoordinates by rememberUpdatedState(containerCoordinates)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnRatioChange by rememberUpdatedState(onRatioChange)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnResetToDefault by rememberUpdatedState(onResetToDefault)

    val handleCoordsHolder = remember { mutableStateOf<LayoutCoordinates?>(null) }

    val dragProgress by animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        animationSpec = tween(140),
        label = "twoPaneHandleDrag",
    )
    val pillWidth by animateDpAsState(if (isDragging) 12.dp else 10.dp, tween(140), label = "pillW")
    val pillHeight by animateDpAsState(if (isDragging) 56.dp else 44.dp, tween(140), label = "pillH")
    val gripWidth by animateDpAsState(if (isDragging) 4.dp else 3.dp, tween(140), label = "gripW")
    val gripHeight by animateDpAsState(if (isDragging) 30.dp else 22.dp, tween(140), label = "gripH")

    val primary = MiuixTheme.colorScheme.primary
    // Alignment.CenterStart 与 offset { } 均随布局方向镜像，所以这里无需按 RTL 翻转比例。
    val seamCenterXPx = usableWidthPx * leftRatio + dividerThicknessPx / 2f
    val density = androidx.compose.ui.platform.LocalDensity.current
    val hitWidthDp = 24.dp
    val hitWidthPx = with(density) { hitWidthDp.toPx() }
    val highlightHalfPx = with(density) { 1.dp.toPx() }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .width(2.dp)
                .offset { IntOffset((seamCenterXPx - highlightHalfPx).roundToInt(), 0) }
                .graphicsLayer { alpha = dragProgress }
                .background(primary.copy(alpha = 0.65f)),
        )

        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset { IntOffset((seamCenterXPx - hitWidthPx / 2f).roundToInt(), 0) }
                .width(hitWidthDp)
                .height(88.dp)
                .semantics { contentDescription = "调节左右分栏比例" }
                .onGloballyPositioned { handleCoordsHolder.value = it }
                .pointerInput(Unit) {
                    var lastTapUpTimeMs = 0L
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)

                        fun toContainerX(localPos: Offset): Float? {
                            val container = currentContainerCoordinates()
                            val handle = handleCoordsHolder.value
                            if (container == null || handle == null) return null
                            if (!container.isAttached || !handle.isAttached) return null
                            return container.localPositionOf(handle, localPos).x
                        }

                        val touchSlop = viewConfiguration.touchSlop
                        val startLocalPos = down.position
                        val startContainerX = toContainerX(down.position)
                        var prevContainerX = startContainerX
                        val downTime = down.uptimeMillis
                        var upTime = downTime
                        var dragging = false
                        var aborted = false
                        var released = false
                        var liveRatio = currentLeftRatio
                        var hitLimitEdge = 0

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    released = true
                                    upTime = change.uptimeMillis
                                    break
                                }
                                val currentContainerX = toContainerX(change.position)
                                if (!dragging) {
                                    val dx = if (currentContainerX != null && startContainerX != null) {
                                        currentContainerX - startContainerX
                                    } else {
                                        change.position.x - startLocalPos.x
                                    }
                                    val dy = change.position.y - startLocalPos.y
                                    if (abs(dy) > touchSlop && abs(dy) > abs(dx)) {
                                        aborted = true
                                        break
                                    }
                                    if (abs(dx) >= touchSlop) {
                                        dragging = true
                                        liveRatio = currentLeftRatio
                                        currentOnDragStart()
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val initialDelta = if (currentContainerX != null && prevContainerX != null) {
                                            currentContainerX - prevContainerX
                                        } else {
                                            dx
                                        }
                                        if (currentContainerX != null) prevContainerX = currentContainerX
                                        val next = applyTwoPaneDragDelta(
                                            liveRatio,
                                            initialDelta,
                                            currentUsableWidthPx,
                                            currentContainerWidthDp.value,
                                            currentIsRtl,
                                        )
                                        liveRatio = next
                                        currentOnRatioChange(next)
                                        change.consume()
                                    }
                                } else {
                                    val stepDeltaPx = if (currentContainerX != null && prevContainerX != null) {
                                        val d = currentContainerX - prevContainerX
                                        prevContainerX = currentContainerX
                                        d
                                    } else {
                                        change.position.x - change.previousPosition.x
                                    }
                                    val bounds = computeTwoPaneRatioBounds(currentContainerWidthDp.value)
                                    val nextRatio = applyTwoPaneDragDelta(
                                        liveRatio,
                                        stepDeltaPx,
                                        currentUsableWidthPx,
                                        currentContainerWidthDp.value,
                                        currentIsRtl,
                                    )
                                    val signedDelta = if (currentIsRtl) -stepDeltaPx else stepDeltaPx
                                    if (nextRatio <= bounds.start + 0.0005f && signedDelta < -0.1f && hitLimitEdge != -1) {
                                        hitLimitEdge = -1
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } else if (
                                        nextRatio >= bounds.endInclusive - 0.0005f &&
                                        signedDelta > 0.1f &&
                                        hitLimitEdge != 1
                                    ) {
                                        hitLimitEdge = 1
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } else if (
                                        nextRatio > bounds.start + 0.002f &&
                                        nextRatio < bounds.endInclusive - 0.002f
                                    ) {
                                        hitLimitEdge = 0
                                    }
                                    if (abs(nextRatio - liveRatio) > 0.0001f) {
                                        liveRatio = nextRatio
                                        currentOnRatioChange(nextRatio)
                                    }
                                    change.consume()
                                }
                            }
                        } finally {
                            if (dragging) {
                                currentOnDragEnd()
                            }
                        }

                        if (!dragging && !aborted && released && upTime - downTime <= viewConfiguration.longPressTimeoutMillis) {
                            if (lastTapUpTimeMs > 0L &&
                                upTime - lastTapUpTimeMs <= viewConfiguration.doubleTapTimeoutMillis
                            ) {
                                lastTapUpTimeMs = 0L
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                currentOnResetToDefault()
                            } else {
                                lastTapUpTimeMs = upTime
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val pillShape = RoundedCornerShape(50)
            Box(
                modifier = Modifier
                    .width(pillWidth)
                    .height(pillHeight)
                    .shadow(
                        elevation = if (isDragging) 4.dp else 1.5.dp,
                        shape = pillShape,
                        ambientColor = Color.Black.copy(alpha = 0.22f),
                        spotColor = Color.Black.copy(alpha = 0.22f),
                    )
                    .background(
                        MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isDragging) 0.96f else 0.88f),
                        pillShape,
                    )
                    .border(
                        0.75.dp,
                        if (isDragging) primary.copy(alpha = 0.65f) else MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.9f),
                        pillShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(gripWidth)
                        .height(gripHeight)
                        .background(
                            if (isDragging) primary else MiuixTheme.colorScheme.onSurfaceVariantActions.copy(alpha = 0.65f),
                            RoundedCornerShape(50),
                        ),
                )
            }
        }
    }
}
