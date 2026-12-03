// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.ceil

internal const val ANDROID_SCROLLBAR_FADE_IN_MILLIS = 100
internal const val ANDROID_SCROLLBAR_FADE_OUT_MILLIS = 320
internal const val ANDROID_SCROLLBAR_HIDE_DELAY_MILLIS = 850L

internal data class AndroidScrollbarThumbGeometry(
    val offsetPx: Float,
    val lengthPx: Float,
)

internal data class AndroidLazyScrollMetrics(
    val viewportSizePx: Float,
    val contentSizePx: Float,
    val scrollOffsetPx: Float,
)

internal fun computeAndroidScrollbarThumbGeometry(
    viewportSizePx: Float,
    contentSizePx: Float,
    scrollOffsetPx: Float,
    trackStartPx: Float,
    trackEndPx: Float,
    minThumbLengthPx: Float,
    reverseLayout: Boolean = false,
): AndroidScrollbarThumbGeometry? {
    val trackLength = (trackEndPx - trackStartPx).coerceAtLeast(0f)
    if (trackLength <= 0f || viewportSizePx <= 0f || contentSizePx <= viewportSizePx + 0.5f) {
        return null
    }
    val maxScroll = (contentSizePx - viewportSizePx).coerceAtLeast(1f)
    val progress = (scrollOffsetPx / maxScroll).coerceIn(0f, 1f)
    val rawThumbLength = trackLength * (viewportSizePx / contentSizePx)
    val thumbLength = rawThumbLength.coerceIn(minThumbLengthPx.coerceAtMost(trackLength), trackLength)
    val availableTravel = (trackLength - thumbLength).coerceAtLeast(0f)
    val effectiveProgress = if (reverseLayout) 1f - progress else progress
    val offset = trackStartPx + availableTravel * effectiveProgress
    return AndroidScrollbarThumbGeometry(offsetPx = offset, lengthPx = thumbLength)
}

internal fun estimateAndroidLazyListMetrics(
    totalItemsCount: Int,
    visibleItemsCount: Int,
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
    sumOfVisibleItemSizes: Int,
    mainAxisItemSpacing: Int,
    viewportSize: Int,
    beforeContentPadding: Int,
    afterContentPadding: Int,
    canScrollForward: Boolean,
    canScrollBackward: Boolean,
): AndroidLazyScrollMetrics? {
    if ((!canScrollForward && !canScrollBackward) ||
        totalItemsCount <= 0 ||
        visibleItemsCount <= 0 ||
        viewportSize <= 0
    ) {
        return null
    }
    val avgItemSize = (sumOfVisibleItemSizes.toFloat() / visibleItemsCount) + mainAxisItemSpacing
    if (avgItemSize <= 0f) return null
    val contentSize = (avgItemSize * totalItemsCount - mainAxisItemSpacing + beforeContentPadding + afterContentPadding)
        .coerceAtLeast(viewportSize.toFloat() + 1f)
    val maxScroll = (contentSize - viewportSize).coerceAtLeast(0f)
    val scrollOffset = (firstVisibleItemIndex * avgItemSize + firstVisibleItemScrollOffset)
        .coerceIn(0f, maxScroll)
    return AndroidLazyScrollMetrics(
        viewportSizePx = viewportSize.toFloat(),
        contentSizePx = contentSize,
        scrollOffsetPx = scrollOffset,
    )
}

internal fun estimateAndroidLazyGridMetrics(
    totalItemsCount: Int,
    visibleItemsCount: Int,
    distinctLinesCount: Int,
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
    sumOfLineSizes: Int,
    mainAxisItemSpacing: Int,
    viewportSize: Int,
    beforeContentPadding: Int,
    afterContentPadding: Int,
    canScrollForward: Boolean,
    canScrollBackward: Boolean,
): AndroidLazyScrollMetrics? {
    if ((!canScrollForward && !canScrollBackward) ||
        totalItemsCount <= 0 ||
        visibleItemsCount <= 0 ||
        distinctLinesCount <= 0 ||
        viewportSize <= 0
    ) {
        return null
    }
    val avgItemsPerLine = (visibleItemsCount.toFloat() / distinctLinesCount).coerceAtLeast(1f)
    val avgLineSize = (sumOfLineSizes.toFloat() / distinctLinesCount) + mainAxisItemSpacing
    if (avgLineSize <= 0f) return null
    val totalLines = ceil(totalItemsCount / avgItemsPerLine)
    val firstVisibleLine = firstVisibleItemIndex / avgItemsPerLine
    val contentSize = (totalLines * avgLineSize - mainAxisItemSpacing + beforeContentPadding + afterContentPadding)
        .coerceAtLeast(viewportSize.toFloat() + 1f)
    val maxScroll = (contentSize - viewportSize).coerceAtLeast(0f)
    val scrollOffset = (firstVisibleLine * avgLineSize + firstVisibleItemScrollOffset)
        .coerceIn(0f, maxScroll)
    return AndroidLazyScrollMetrics(
        viewportSizePx = viewportSize.toFloat(),
        contentSizePx = contentSize,
        scrollOffsetPx = scrollOffset,
    )
}

internal fun shouldWakeAndroidScrollbarOnPositionChange(
    canScroll: Boolean,
    previousKey: Long,
    currentKey: Long,
): Boolean = canScroll && previousKey != currentKey

@Composable
internal fun defaultAndroidScrollbarColor(): Color {
    val isDark = LocalChatColors.current.isDark
    return MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = if (isDark) 0.48f else 0.38f)
}

@Composable
private fun rememberAndroidScrollbarAlphaState(
    scrollableState: ScrollableState,
    canScrollProvider: () -> Boolean,
    positionKeyProvider: () -> Long,
): State<Float> {
    val alphaAnim = remember(scrollableState) { Animatable(0f) }
    val currentCanScrollProvider by rememberUpdatedState(canScrollProvider)
    val currentPositionKeyProvider by rememberUpdatedState(positionKeyProvider)

    LaunchedEffect(scrollableState) {
        var lastKey: Long? = null
        var hideJob: Job? = null
        snapshotFlow {
            Triple(
                currentCanScrollProvider(),
                scrollableState.isScrollInProgress,
                currentPositionKeyProvider(),
            )
        }.collect { (canScroll, isScrolling, key) ->
            val prev = lastKey
            lastKey = key
            if (!canScroll) {
                hideJob?.cancel()
                hideJob = null
                if (alphaAnim.targetValue != 0f) {
                    launch {
                        alphaAnim.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = ANDROID_SCROLLBAR_FADE_OUT_MILLIS),
                        )
                    }
                }
            } else if (isScrolling) {
                hideJob?.cancel()
                hideJob = null
                if (alphaAnim.targetValue != 1f) {
                    launch {
                        alphaAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = ANDROID_SCROLLBAR_FADE_IN_MILLIS),
                        )
                    }
                }
            } else {
                val woke = prev != null && shouldWakeAndroidScrollbarOnPositionChange(canScroll, prev, key)
                if (woke && alphaAnim.targetValue != 1f) {
                    launch {
                        alphaAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = ANDROID_SCROLLBAR_FADE_IN_MILLIS),
                        )
                    }
                }
                if (woke || alphaAnim.value > 0.005f || alphaAnim.targetValue > 0.005f) {
                    hideJob?.cancel()
                    hideJob = launch {
                        delay(ANDROID_SCROLLBAR_HIDE_DELAY_MILLIS)
                        alphaAnim.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = ANDROID_SCROLLBAR_FADE_OUT_MILLIS),
                        )
                    }
                }
            }
        }
    }

    return alphaAnim.asState()
}

private fun packLazyPositionKey(index: Int, offset: Int): Long =
    (index.toLong() shl 32) xor (offset.toLong() and 0xffffffffL)

fun Modifier.verticalScrollbar(
    state: LazyListState,
    reverseLayout: Boolean = false,
    compact: Boolean = false,
    thickness: Dp = if (compact) 3.dp else 3.5.dp,
    endPadding: Dp = 3.dp,
    verticalPadding: Dp = 4.dp,
    minThumbLength: Dp = if (compact) 24.dp else 36.dp,
    color: Color = Color.Unspecified,
): Modifier = composed {
    val resolvedColor = if (color == Color.Unspecified) defaultAndroidScrollbarColor() else color
    val alphaState = rememberAndroidScrollbarAlphaState(
        scrollableState = state,
        canScrollProvider = { state.canScrollForward || state.canScrollBackward },
        positionKeyProvider = { packLazyPositionKey(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) },
    )
    drawWithContent {
        drawContent()
        val currentAlpha = alphaState.value
        if (currentAlpha <= 0.005f) return@drawWithContent
        val info = state.layoutInfo
        val visibleItems = info.visibleItemsInfo
        val metrics = estimateAndroidLazyListMetrics(
            totalItemsCount = info.totalItemsCount,
            visibleItemsCount = visibleItems.size,
            firstVisibleItemIndex = state.firstVisibleItemIndex,
            firstVisibleItemScrollOffset = state.firstVisibleItemScrollOffset,
            sumOfVisibleItemSizes = visibleItems.sumOf { it.size },
            mainAxisItemSpacing = info.mainAxisItemSpacing,
            viewportSize = info.viewportSize.height,
            beforeContentPadding = info.beforeContentPadding,
            afterContentPadding = info.afterContentPadding,
            canScrollForward = state.canScrollForward,
            canScrollBackward = state.canScrollBackward,
        ) ?: return@drawWithContent
        val thicknessPx = thickness.toPx()
        val endPaddingPx = endPadding.toPx()
        val vPadPx = verticalPadding.toPx()
        val topInset = (if (reverseLayout) info.afterContentPadding else info.beforeContentPadding).toFloat() + vPadPx
        val bottomInset = (if (reverseLayout) info.beforeContentPadding else info.afterContentPadding).toFloat() + vPadPx
        val (trackStart, trackEnd) = if (size.height - bottomInset > topInset + thicknessPx) {
            topInset to (size.height - bottomInset)
        } else {
            vPadPx to (size.height - vPadPx)
        }
        val thumb = computeAndroidScrollbarThumbGeometry(
            viewportSizePx = metrics.viewportSizePx,
            contentSizePx = metrics.contentSizePx,
            scrollOffsetPx = metrics.scrollOffsetPx,
            trackStartPx = trackStart,
            trackEndPx = trackEnd,
            minThumbLengthPx = minThumbLength.toPx(),
            reverseLayout = reverseLayout,
        ) ?: return@drawWithContent
        val radius = thicknessPx / 2f
        drawRoundRect(
            color = resolvedColor.copy(alpha = resolvedColor.alpha * currentAlpha),
            topLeft = Offset(x = size.width - endPaddingPx - thicknessPx, y = thumb.offsetPx),
            size = Size(width = thicknessPx, height = thumb.lengthPx),
            cornerRadius = CornerRadius(radius, radius),
        )
    }
}

fun Modifier.horizontalScrollbar(
    state: LazyListState,
    reverseLayout: Boolean = false,
    compact: Boolean = true,
    thickness: Dp = if (compact) 3.dp else 3.5.dp,
    bottomPadding: Dp = 2.dp,
    horizontalPadding: Dp = 4.dp,
    minThumbLength: Dp = 24.dp,
    color: Color = Color.Unspecified,
): Modifier = composed {
    val resolvedColor = if (color == Color.Unspecified) defaultAndroidScrollbarColor() else color
    val alphaState = rememberAndroidScrollbarAlphaState(
        scrollableState = state,
        canScrollProvider = { state.canScrollForward || state.canScrollBackward },
        positionKeyProvider = { packLazyPositionKey(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) },
    )
    drawWithContent {
        drawContent()
        val currentAlpha = alphaState.value
        if (currentAlpha <= 0.005f) return@drawWithContent
        val info = state.layoutInfo
        val visibleItems = info.visibleItemsInfo
        val metrics = estimateAndroidLazyListMetrics(
            totalItemsCount = info.totalItemsCount,
            visibleItemsCount = visibleItems.size,
            firstVisibleItemIndex = state.firstVisibleItemIndex,
            firstVisibleItemScrollOffset = state.firstVisibleItemScrollOffset,
            sumOfVisibleItemSizes = visibleItems.sumOf { it.size },
            mainAxisItemSpacing = info.mainAxisItemSpacing,
            viewportSize = info.viewportSize.width,
            beforeContentPadding = info.beforeContentPadding,
            afterContentPadding = info.afterContentPadding,
            canScrollForward = state.canScrollForward,
            canScrollBackward = state.canScrollBackward,
        ) ?: return@drawWithContent
        val thicknessPx = thickness.toPx()
        val bottomPaddingPx = bottomPadding.toPx()
        val hPadPx = horizontalPadding.toPx()
        val startInset = (if (reverseLayout) info.afterContentPadding else info.beforeContentPadding).toFloat() + hPadPx
        val endInset = (if (reverseLayout) info.beforeContentPadding else info.afterContentPadding).toFloat() + hPadPx
        val (trackStart, trackEnd) = if (size.width - endInset > startInset + thicknessPx) {
            startInset to (size.width - endInset)
        } else {
            hPadPx to (size.width - hPadPx)
        }
        val thumb = computeAndroidScrollbarThumbGeometry(
            viewportSizePx = metrics.viewportSizePx,
            contentSizePx = metrics.contentSizePx,
            scrollOffsetPx = metrics.scrollOffsetPx,
            trackStartPx = trackStart,
            trackEndPx = trackEnd,
            minThumbLengthPx = minThumbLength.toPx(),
            reverseLayout = reverseLayout,
        ) ?: return@drawWithContent
        val radius = thicknessPx / 2f
        drawRoundRect(
            color = resolvedColor.copy(alpha = resolvedColor.alpha * currentAlpha),
            topLeft = Offset(x = thumb.offsetPx, y = size.height - bottomPaddingPx - thicknessPx),
            size = Size(width = thumb.lengthPx, height = thicknessPx),
            cornerRadius = CornerRadius(radius, radius),
        )
    }
}

fun Modifier.verticalScrollbar(
    state: LazyGridState,
    reverseLayout: Boolean = false,
    compact: Boolean = false,
    thickness: Dp = if (compact) 3.dp else 3.5.dp,
    endPadding: Dp = 3.dp,
    verticalPadding: Dp = 4.dp,
    minThumbLength: Dp = if (compact) 24.dp else 36.dp,
    color: Color = Color.Unspecified,
): Modifier = composed {
    val resolvedColor = if (color == Color.Unspecified) defaultAndroidScrollbarColor() else color
    val alphaState = rememberAndroidScrollbarAlphaState(
        scrollableState = state,
        canScrollProvider = { state.canScrollForward || state.canScrollBackward },
        positionKeyProvider = { packLazyPositionKey(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) },
    )
    drawWithContent {
        drawContent()
        val currentAlpha = alphaState.value
        if (currentAlpha <= 0.005f) return@drawWithContent
        val info = state.layoutInfo
        val visibleItems = info.visibleItemsInfo
        if (visibleItems.isEmpty()) return@drawWithContent
        val rowMaxSizes = HashMap<Int, Int>()
        for (item in visibleItems) {
            val row = item.row
            val h = item.size.height
            val cur = rowMaxSizes[row]
            if (cur == null || h > cur) rowMaxSizes[row] = h
        }
        val metrics = estimateAndroidLazyGridMetrics(
            totalItemsCount = info.totalItemsCount,
            visibleItemsCount = visibleItems.size,
            distinctLinesCount = rowMaxSizes.size,
            firstVisibleItemIndex = state.firstVisibleItemIndex,
            firstVisibleItemScrollOffset = state.firstVisibleItemScrollOffset,
            sumOfLineSizes = rowMaxSizes.values.sum(),
            mainAxisItemSpacing = info.mainAxisItemSpacing,
            viewportSize = info.viewportSize.height,
            beforeContentPadding = info.beforeContentPadding,
            afterContentPadding = info.afterContentPadding,
            canScrollForward = state.canScrollForward,
            canScrollBackward = state.canScrollBackward,
        ) ?: return@drawWithContent
        val thicknessPx = thickness.toPx()
        val endPaddingPx = endPadding.toPx()
        val vPadPx = verticalPadding.toPx()
        val topInset = (if (reverseLayout) info.afterContentPadding else info.beforeContentPadding).toFloat() + vPadPx
        val bottomInset = (if (reverseLayout) info.beforeContentPadding else info.afterContentPadding).toFloat() + vPadPx
        val (trackStart, trackEnd) = if (size.height - bottomInset > topInset + thicknessPx) {
            topInset to (size.height - bottomInset)
        } else {
            vPadPx to (size.height - vPadPx)
        }
        val thumb = computeAndroidScrollbarThumbGeometry(
            viewportSizePx = metrics.viewportSizePx,
            contentSizePx = metrics.contentSizePx,
            scrollOffsetPx = metrics.scrollOffsetPx,
            trackStartPx = trackStart,
            trackEndPx = trackEnd,
            minThumbLengthPx = minThumbLength.toPx(),
            reverseLayout = reverseLayout,
        ) ?: return@drawWithContent
        val radius = thicknessPx / 2f
        drawRoundRect(
            color = resolvedColor.copy(alpha = resolvedColor.alpha * currentAlpha),
            topLeft = Offset(x = size.width - endPaddingPx - thicknessPx, y = thumb.offsetPx),
            size = Size(width = thicknessPx, height = thumb.lengthPx),
            cornerRadius = CornerRadius(radius, radius),
        )
    }
}

fun Modifier.horizontalScrollbar(
    state: LazyGridState,
    reverseLayout: Boolean = false,
    compact: Boolean = true,
    thickness: Dp = if (compact) 3.dp else 3.5.dp,
    bottomPadding: Dp = 2.dp,
    horizontalPadding: Dp = 4.dp,
    minThumbLength: Dp = 24.dp,
    color: Color = Color.Unspecified,
): Modifier = composed {
    val resolvedColor = if (color == Color.Unspecified) defaultAndroidScrollbarColor() else color
    val alphaState = rememberAndroidScrollbarAlphaState(
        scrollableState = state,
        canScrollProvider = { state.canScrollForward || state.canScrollBackward },
        positionKeyProvider = { packLazyPositionKey(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) },
    )
    drawWithContent {
        drawContent()
        val currentAlpha = alphaState.value
        if (currentAlpha <= 0.005f) return@drawWithContent
        val info = state.layoutInfo
        val visibleItems = info.visibleItemsInfo
        if (visibleItems.isEmpty()) return@drawWithContent
        val colMaxSizes = HashMap<Int, Int>()
        for (item in visibleItems) {
            val col = item.column
            val w = item.size.width
            val cur = colMaxSizes[col]
            if (cur == null || w > cur) colMaxSizes[col] = w
        }
        val metrics = estimateAndroidLazyGridMetrics(
            totalItemsCount = info.totalItemsCount,
            visibleItemsCount = visibleItems.size,
            distinctLinesCount = colMaxSizes.size,
            firstVisibleItemIndex = state.firstVisibleItemIndex,
            firstVisibleItemScrollOffset = state.firstVisibleItemScrollOffset,
            sumOfLineSizes = colMaxSizes.values.sum(),
            mainAxisItemSpacing = info.mainAxisItemSpacing,
            viewportSize = info.viewportSize.width,
            beforeContentPadding = info.beforeContentPadding,
            afterContentPadding = info.afterContentPadding,
            canScrollForward = state.canScrollForward,
            canScrollBackward = state.canScrollBackward,
        ) ?: return@drawWithContent
        val thicknessPx = thickness.toPx()
        val bottomPaddingPx = bottomPadding.toPx()
        val hPadPx = horizontalPadding.toPx()
        val startInset = (if (reverseLayout) info.afterContentPadding else info.beforeContentPadding).toFloat() + hPadPx
        val endInset = (if (reverseLayout) info.beforeContentPadding else info.afterContentPadding).toFloat() + hPadPx
        val (trackStart, trackEnd) = if (size.width - endInset > startInset + thicknessPx) {
            startInset to (size.width - endInset)
        } else {
            hPadPx to (size.width - hPadPx)
        }
        val thumb = computeAndroidScrollbarThumbGeometry(
            viewportSizePx = metrics.viewportSizePx,
            contentSizePx = metrics.contentSizePx,
            scrollOffsetPx = metrics.scrollOffsetPx,
            trackStartPx = trackStart,
            trackEndPx = trackEnd,
            minThumbLengthPx = minThumbLength.toPx(),
            reverseLayout = reverseLayout,
        ) ?: return@drawWithContent
        val radius = thicknessPx / 2f
        drawRoundRect(
            color = resolvedColor.copy(alpha = resolvedColor.alpha * currentAlpha),
            topLeft = Offset(x = thumb.offsetPx, y = size.height - bottomPaddingPx - thicknessPx),
            size = Size(width = thumb.lengthPx, height = thicknessPx),
            cornerRadius = CornerRadius(radius, radius),
        )
    }
}

fun Modifier.verticalScrollbar(
    state: ScrollState,
    reverseLayout: Boolean = false,
    compact: Boolean = false,
    thickness: Dp = if (compact) 3.dp else 3.5.dp,
    endPadding: Dp = 3.dp,
    verticalPadding: Dp = 4.dp,
    minThumbLength: Dp = if (compact) 24.dp else 36.dp,
    color: Color = Color.Unspecified,
): Modifier = composed {
    val resolvedColor = if (color == Color.Unspecified) defaultAndroidScrollbarColor() else color
    val alphaState = rememberAndroidScrollbarAlphaState(
        scrollableState = state,
        canScrollProvider = { state.maxValue in 1 until Int.MAX_VALUE },
        positionKeyProvider = { state.value.toLong() },
    )
    drawWithContent {
        drawContent()
        val currentAlpha = alphaState.value
        if (currentAlpha <= 0.005f) return@drawWithContent
        val maxVal = state.maxValue
        if (maxVal <= 0 || maxVal == Int.MAX_VALUE) return@drawWithContent
        val viewportPx = if (state.viewportSize > 0) state.viewportSize.toFloat() else size.height
        val contentPx = viewportPx + maxVal.toFloat()
        val vPadPx = verticalPadding.toPx()
        val thumb = computeAndroidScrollbarThumbGeometry(
            viewportSizePx = viewportPx,
            contentSizePx = contentPx,
            scrollOffsetPx = state.value.toFloat(),
            trackStartPx = vPadPx,
            trackEndPx = size.height - vPadPx,
            minThumbLengthPx = minThumbLength.toPx(),
            reverseLayout = reverseLayout,
        ) ?: return@drawWithContent
        val thicknessPx = thickness.toPx()
        val endPaddingPx = endPadding.toPx()
        val radius = thicknessPx / 2f
        drawRoundRect(
            color = resolvedColor.copy(alpha = resolvedColor.alpha * currentAlpha),
            topLeft = Offset(x = size.width - endPaddingPx - thicknessPx, y = thumb.offsetPx),
            size = Size(width = thicknessPx, height = thumb.lengthPx),
            cornerRadius = CornerRadius(radius, radius),
        )
    }
}

fun Modifier.horizontalScrollbar(
    state: ScrollState,
    reverseLayout: Boolean = false,
    compact: Boolean = true,
    thickness: Dp = if (compact) 3.dp else 3.5.dp,
    bottomPadding: Dp = 2.dp,
    horizontalPadding: Dp = 4.dp,
    minThumbLength: Dp = 24.dp,
    color: Color = Color.Unspecified,
): Modifier = composed {
    val resolvedColor = if (color == Color.Unspecified) defaultAndroidScrollbarColor() else color
    val alphaState = rememberAndroidScrollbarAlphaState(
        scrollableState = state,
        canScrollProvider = { state.maxValue in 1 until Int.MAX_VALUE },
        positionKeyProvider = { state.value.toLong() },
    )
    drawWithContent {
        drawContent()
        val currentAlpha = alphaState.value
        if (currentAlpha <= 0.005f) return@drawWithContent
        val maxVal = state.maxValue
        if (maxVal <= 0 || maxVal == Int.MAX_VALUE) return@drawWithContent
        val viewportPx = if (state.viewportSize > 0) state.viewportSize.toFloat() else size.width
        val contentPx = viewportPx + maxVal.toFloat()
        val hPadPx = horizontalPadding.toPx()
        val thumb = computeAndroidScrollbarThumbGeometry(
            viewportSizePx = viewportPx,
            contentSizePx = contentPx,
            scrollOffsetPx = state.value.toFloat(),
            trackStartPx = hPadPx,
            trackEndPx = size.width - hPadPx,
            minThumbLengthPx = minThumbLength.toPx(),
            reverseLayout = reverseLayout,
        ) ?: return@drawWithContent
        val thicknessPx = thickness.toPx()
        val bottomPaddingPx = bottomPadding.toPx()
        val radius = thicknessPx / 2f
        drawRoundRect(
            color = resolvedColor.copy(alpha = resolvedColor.alpha * currentAlpha),
            topLeft = Offset(x = thumb.offsetPx, y = size.height - bottomPaddingPx - thicknessPx),
            size = Size(width = thumb.lengthPx, height = thicknessPx),
            cornerRadius = CornerRadius(radius, radius),
        )
    }
}
