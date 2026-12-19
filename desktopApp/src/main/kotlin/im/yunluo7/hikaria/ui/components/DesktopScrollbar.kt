// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import im.yunluo7.hikaria.ui.theme.LiuliPalette
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs

internal const val SCROLLBAR_FADE_IN_MILLIS = 120
internal const val SCROLLBAR_FADE_OUT_MILLIS = 320
internal const val SCROLLBAR_HIDE_DELAY_MILLIS = 900L
internal const val SCROLLBAR_OFFSET_WAKE_THRESHOLD = 0.5

internal fun shouldKeepDesktopScrollbarVisible(
    canScroll: Boolean,
    isScrollInProgress: Boolean,
    isHovered: Boolean,
    isDragged: Boolean,
): Boolean = canScroll && (isScrollInProgress || isHovered || isDragged)

internal fun shouldRevealScrollbarOnOffsetChange(
    canScroll: Boolean,
    previousOffset: Double,
    currentOffset: Double,
): Boolean = canScroll && abs(currentOffset - previousOffset) > SCROLLBAR_OFFSET_WAKE_THRESHOLD

@Composable
private fun rememberAutoHideScrollbarAlphaState(
    adapter: androidx.compose.foundation.v2.ScrollbarAdapter,
    scrollableState: ScrollableState,
    interactionSource: MutableInteractionSource,
): State<Float> {
    val canScrollState = remember(adapter) {
        derivedStateOf { adapter.contentSize > adapter.viewportSize + SCROLLBAR_OFFSET_WAKE_THRESHOLD }
    }
    var visible by remember(adapter, scrollableState) { mutableStateOf(false) }

    LaunchedEffect(adapter, scrollableState, interactionSource) {
        var hoverCount = 0
        var dragCount = 0
        var scrollInProgress = scrollableState.isScrollInProgress
        var canScrollNow = canScrollState.value
        var lastActivityNanos = 0L
        var hideJob: Job? = null

        fun ensureHideTimerRunning() {
            if (hideJob?.isActive == true) return
            hideJob = launch {
                while (true) {
                    if (!canScrollNow) {
                        if (visible) visible = false
                        break
                    }
                    val keep = shouldKeepDesktopScrollbarVisible(
                        canScroll = canScrollNow,
                        isScrollInProgress = scrollInProgress,
                        isHovered = hoverCount > 0,
                        isDragged = dragCount > 0,
                    )
                    if (keep) break
                    val elapsedMs = ((System.nanoTime() - lastActivityNanos).coerceAtLeast(0L)) / 1_000_000L
                    val remaining = SCROLLBAR_HIDE_DELAY_MILLIS - elapsedMs
                    if (remaining <= 0L) {
                        if (visible) visible = false
                        break
                    }
                    delay(remaining)
                }
                hideJob = null
            }
        }

        fun updateVisibilityState() {
            if (!canScrollNow) {
                hideJob?.cancel()
                hideJob = null
                if (visible) visible = false
                return
            }
            val keep = shouldKeepDesktopScrollbarVisible(
                canScroll = canScrollNow,
                isScrollInProgress = scrollInProgress,
                isHovered = hoverCount > 0,
                isDragged = dragCount > 0,
            )
            if (keep) {
                hideJob?.cancel()
                hideJob = null
                if (!visible) visible = true
            } else if (visible) {
                lastActivityNanos = System.nanoTime()
                ensureHideTimerRunning()
            }
        }

        launch {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is HoverInteraction.Enter -> hoverCount++
                    is HoverInteraction.Exit -> hoverCount = (hoverCount - 1).coerceAtLeast(0)
                    is DragInteraction.Start -> dragCount++
                    is DragInteraction.Stop, is DragInteraction.Cancel -> dragCount = (dragCount - 1).coerceAtLeast(0)
                    else -> return@collect
                }
                updateVisibilityState()
            }
        }

        launch {
            snapshotFlow { canScrollState.value to scrollableState.isScrollInProgress }
                .distinctUntilChanged()
                .collect { (can, scrolling) ->
                    canScrollNow = can
                    scrollInProgress = scrolling
                    updateVisibilityState()
                }
        }

        var lastOffset: Double? = null
        snapshotFlow { adapter.scrollOffset }.collect { offset ->
            val prev = lastOffset
            lastOffset = offset
            if (prev != null && shouldRevealScrollbarOnOffsetChange(canScrollNow, prev, offset)) {
                lastActivityNanos = System.nanoTime()
                if (!visible) visible = true
                if (!shouldKeepDesktopScrollbarVisible(canScrollNow, scrollInProgress, hoverCount > 0, dragCount > 0)) {
                    ensureHideTimerRunning()
                }
            }
        }
    }

    val targetVisible = visible && canScrollState.value
    return animateFloatAsState(
        targetValue = if (targetVisible) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (targetVisible) SCROLLBAR_FADE_IN_MILLIS else SCROLLBAR_FADE_OUT_MILLIS,
        ),
        label = "desktopScrollbarAlpha",
    )
}

internal fun resolveLiuliScrollbarStyle(
    liuli: LiuliPalette,
    compact: Boolean = false,
): ScrollbarStyle = if (compact) {
    ScrollbarStyle(
        minimalHeight = 18.dp,
        thickness = 4.dp,
        shape = CircleShape,
        hoverDurationMillis = 240,
        unhoverColor = liuli.onGlassSecondary.copy(alpha = if (liuli.isDark) 0.24f else 0.22f),
        hoverColor = liuli.onGlassSecondary.copy(alpha = if (liuli.isDark) 0.56f else 0.50f),
    )
} else {
    ScrollbarStyle(
        minimalHeight = 28.dp,
        thickness = 6.dp,
        shape = CircleShape,
        hoverDurationMillis = 240,
        unhoverColor = liuli.onGlassSecondary.copy(alpha = if (liuli.isDark) 0.28f else 0.26f),
        hoverColor = liuli.onGlassSecondary.copy(alpha = if (liuli.isDark) 0.62f else 0.56f),
    )
}

@Composable
private fun rememberLiuliScrollbarStyle(
    liuli: LiuliPalette,
    compact: Boolean,
): ScrollbarStyle = remember(liuli.onGlassSecondary, liuli.isDark, compact) {
    resolveLiuliScrollbarStyle(liuli, compact = compact)
}

@Composable
internal fun DesktopVerticalScrollbar(
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
    reverseLayout: Boolean = false,
    compact: Boolean = false,
) {
    val liuli = LocalLiuliPalette.current
    val adapter = rememberScrollbarAdapter(scrollState)
    val interactionSource = remember { MutableInteractionSource() }
    val alphaState = rememberAutoHideScrollbarAlphaState(adapter, scrollState, interactionSource)
    VerticalScrollbar(
        adapter = adapter,
        reverseLayout = reverseLayout,
        style = rememberLiuliScrollbarStyle(liuli, compact = compact),
        interactionSource = interactionSource,
        modifier = modifier.graphicsLayer { alpha = alphaState.value },
    )
}

@Composable
internal fun DesktopVerticalScrollbar(
    listState: LazyListState,
    modifier: Modifier = Modifier,
    reverseLayout: Boolean = false,
    compact: Boolean = false,
) {
    val liuli = LocalLiuliPalette.current
    val adapter = rememberScrollbarAdapter(listState)
    val interactionSource = remember { MutableInteractionSource() }
    val alphaState = rememberAutoHideScrollbarAlphaState(adapter, listState, interactionSource)
    VerticalScrollbar(
        adapter = adapter,
        reverseLayout = reverseLayout,
        style = rememberLiuliScrollbarStyle(liuli, compact = compact),
        interactionSource = interactionSource,
        modifier = modifier.graphicsLayer { alpha = alphaState.value },
    )
}

@Composable
internal fun DesktopVerticalScrollbar(
    gridState: LazyGridState,
    modifier: Modifier = Modifier,
    reverseLayout: Boolean = false,
    compact: Boolean = false,
) {
    val liuli = LocalLiuliPalette.current
    val adapter = rememberScrollbarAdapter(gridState)
    val interactionSource = remember { MutableInteractionSource() }
    val alphaState = rememberAutoHideScrollbarAlphaState(adapter, gridState, interactionSource)
    VerticalScrollbar(
        adapter = adapter,
        reverseLayout = reverseLayout,
        style = rememberLiuliScrollbarStyle(liuli, compact = compact),
        interactionSource = interactionSource,
        modifier = modifier.graphicsLayer { alpha = alphaState.value },
    )
}

@Composable
internal fun DesktopHorizontalScrollbar(
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
    reverseLayout: Boolean = false,
    compact: Boolean = true,
) {
    val liuli = LocalLiuliPalette.current
    val adapter = rememberScrollbarAdapter(scrollState)
    val interactionSource = remember { MutableInteractionSource() }
    val alphaState = rememberAutoHideScrollbarAlphaState(adapter, scrollState, interactionSource)
    HorizontalScrollbar(
        adapter = adapter,
        reverseLayout = reverseLayout,
        style = rememberLiuliScrollbarStyle(liuli, compact = compact),
        interactionSource = interactionSource,
        modifier = modifier.graphicsLayer { alpha = alphaState.value },
    )
}

@Composable
internal fun DesktopHorizontalScrollbar(
    listState: LazyListState,
    modifier: Modifier = Modifier,
    reverseLayout: Boolean = false,
    compact: Boolean = true,
) {
    val liuli = LocalLiuliPalette.current
    val adapter = rememberScrollbarAdapter(listState)
    val interactionSource = remember { MutableInteractionSource() }
    val alphaState = rememberAutoHideScrollbarAlphaState(adapter, listState, interactionSource)
    HorizontalScrollbar(
        adapter = adapter,
        reverseLayout = reverseLayout,
        style = rememberLiuliScrollbarStyle(liuli, compact = compact),
        interactionSource = interactionSource,
        modifier = modifier.graphicsLayer { alpha = alphaState.value },
    )
}

@Composable
internal fun BoxScope.DesktopVerticalScrollbarOverlay(
    scrollState: ScrollState,
    reverseLayout: Boolean = false,
    compact: Boolean = false,
    endPadding: Dp = 2.dp,
    verticalPadding: Dp = 2.dp,
) {
    Box(modifier = Modifier.matchParentSize()) {
        DesktopVerticalScrollbar(
            scrollState = scrollState,
            reverseLayout = reverseLayout,
            compact = compact,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(top = verticalPadding, bottom = verticalPadding, end = endPadding),
        )
    }
}

@Composable
internal fun BoxScope.DesktopVerticalScrollbarOverlay(
    listState: LazyListState,
    reverseLayout: Boolean = false,
    compact: Boolean = false,
    endPadding: Dp = 2.dp,
    verticalPadding: Dp = 2.dp,
) {
    Box(modifier = Modifier.matchParentSize()) {
        DesktopVerticalScrollbar(
            listState = listState,
            reverseLayout = reverseLayout,
            compact = compact,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(top = verticalPadding, bottom = verticalPadding, end = endPadding),
        )
    }
}

@Composable
internal fun BoxScope.DesktopVerticalScrollbarOverlay(
    gridState: LazyGridState,
    reverseLayout: Boolean = false,
    compact: Boolean = false,
    endPadding: Dp = 2.dp,
    verticalPadding: Dp = 2.dp,
) {
    Box(modifier = Modifier.matchParentSize()) {
        DesktopVerticalScrollbar(
            gridState = gridState,
            reverseLayout = reverseLayout,
            compact = compact,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(top = verticalPadding, bottom = verticalPadding, end = endPadding),
        )
    }
}

@Composable
internal fun BoxScope.DesktopHorizontalScrollbarOverlay(
    scrollState: ScrollState,
    reverseLayout: Boolean = false,
    compact: Boolean = true,
    bottomPadding: Dp = 1.dp,
    horizontalPadding: Dp = 2.dp,
) {
    Box(modifier = Modifier.matchParentSize()) {
        DesktopHorizontalScrollbar(
            scrollState = scrollState,
            reverseLayout = reverseLayout,
            compact = compact,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = horizontalPadding, end = horizontalPadding, bottom = bottomPadding),
        )
    }
}

@Composable
internal fun BoxScope.DesktopHorizontalScrollbarOverlay(
    listState: LazyListState,
    reverseLayout: Boolean = false,
    compact: Boolean = true,
    bottomPadding: Dp = 1.dp,
    horizontalPadding: Dp = 2.dp,
) {
    Box(modifier = Modifier.matchParentSize()) {
        DesktopHorizontalScrollbar(
            listState = listState,
            reverseLayout = reverseLayout,
            compact = compact,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = horizontalPadding, end = horizontalPadding, bottom = bottomPadding),
        )
    }
}
