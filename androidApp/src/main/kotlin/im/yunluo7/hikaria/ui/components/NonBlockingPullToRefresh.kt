// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

internal enum class PullToRefreshPhase {
    Idle,
    Pulling,
    ThresholdReached,
    Refreshing,
    RefreshComplete,
}

internal data class PullReleaseResult(
    val shouldTriggerRefresh: Boolean,
    val targetOffsetPx: Float,
)

internal data class PreFlingResult(
    val consumedVelocityY: Float,
    val releaseResult: PullReleaseResult?,
    val settleOffsetPx: Float?,
)

internal enum class ExternalRefreshAction {
    None,
    AnimateToRefreshing,
    ShowCompleteAndRetract,
}

/**
 * Pure-Kotlin state machine for pull-to-refresh that never blocks scrolling or flinging
 * while a refresh is running or completing.
 */
internal class NonBlockingPullToRefreshController(
    val triggerThresholdPx: Float,
    val refreshingOffsetPx: Float,
    val maxPullOffsetPx: Float,
) {
    var phase: PullToRefreshPhase = PullToRefreshPhase.Idle
        private set

    var headerOffsetPx: Float = 0f
        private set

    var rawPullPx: Float = 0f
        private set

    var isPullGestureActive: Boolean = false
        private set

    var isExternalRefreshing: Boolean = false
        private set

    private fun dampedOffset(rawPx: Float): Float {
        if (rawPx <= 0f) return 0f
        val scaled = rawPx * DAMPING_SLOPE
        return maxPullOffsetPx * scaled / (scaled + maxPullOffsetPx)
    }

    private fun inverseDampedOffset(offsetPx: Float): Float {
        val clamped = offsetPx.coerceIn(0f, maxPullOffsetPx * 0.99f)
        if (clamped <= 0f) return 0f
        return (clamped * maxPullOffsetPx) / ((maxPullOffsetPx - clamped) * DAMPING_SLOPE)
    }

    fun setAnimatedOffset(offsetPx: Float) {
        headerOffsetPx = offsetPx.coerceAtLeast(0f).let { if (it < OFFSET_EPSILON_PX) 0f else it }
    }

    fun onPreScroll(availableY: Float): Float {
        if (availableY >= 0f || headerOffsetPx <= 0f) return 0f
        val consumedY = maxOf(availableY, -headerOffsetPx)
        headerOffsetPx = (headerOffsetPx + consumedY).let { if (it < OFFSET_EPSILON_PX) 0f else it }
        when (phase) {
            PullToRefreshPhase.Pulling,
            PullToRefreshPhase.ThresholdReached,
            -> {
                if (headerOffsetPx == 0f) {
                    rawPullPx = 0f
                    isPullGestureActive = false
                    phase = PullToRefreshPhase.Idle
                } else {
                    rawPullPx = inverseDampedOffset(headerOffsetPx)
                    phase = if (headerOffsetPx >= triggerThresholdPx) {
                        PullToRefreshPhase.ThresholdReached
                    } else {
                        PullToRefreshPhase.Pulling
                    }
                }
            }
            PullToRefreshPhase.Refreshing -> {
                // Keep Refreshing active in the background while collapsing the header out of view.
            }
            PullToRefreshPhase.RefreshComplete -> {
                if (headerOffsetPx == 0f) {
                    phase = PullToRefreshPhase.Idle
                }
            }
            PullToRefreshPhase.Idle -> Unit
        }
        return consumedY
    }

    fun onPostScroll(availableY: Float, isUserInput: Boolean): Float {
        if (!isUserInput || availableY <= 0f) return 0f
        return when (phase) {
            PullToRefreshPhase.Idle,
            PullToRefreshPhase.Pulling,
            PullToRefreshPhase.ThresholdReached,
            -> {
                if (isExternalRefreshing) {
                    phase = PullToRefreshPhase.Refreshing
                    revealRefreshingHeader(availableY)
                } else {
                    isPullGestureActive = true
                    rawPullPx += availableY
                    headerOffsetPx = dampedOffset(rawPullPx)
                    phase = if (headerOffsetPx >= triggerThresholdPx) {
                        PullToRefreshPhase.ThresholdReached
                    } else {
                        PullToRefreshPhase.Pulling
                    }
                    availableY
                }
            }
            PullToRefreshPhase.Refreshing -> revealRefreshingHeader(availableY)
            PullToRefreshPhase.RefreshComplete -> 0f
        }
    }

    private fun revealRefreshingHeader(availableY: Float): Float {
        if (headerOffsetPx >= refreshingOffsetPx) return 0f
        val delta = minOf(availableY, refreshingOffsetPx - headerOffsetPx)
        headerOffsetPx = (headerOffsetPx + delta).coerceAtMost(refreshingOffsetPx)
        return delta
    }

    fun onPreFling(availableVelocityY: Float): PreFlingResult {
        if (isPullGestureActive) {
            val release = finishPullGesture()
            val consumedVelocityY = if (availableVelocityY > 0f) availableVelocityY else 0f
            return PreFlingResult(
                consumedVelocityY = consumedVelocityY,
                releaseResult = release,
                settleOffsetPx = null,
            )
        }
        return when (phase) {
            PullToRefreshPhase.Refreshing -> {
                val settleOffsetPx = when {
                    headerOffsetPx > 0f && availableVelocityY < 0f -> 0f
                    headerOffsetPx > 0f && headerOffsetPx < refreshingOffsetPx && availableVelocityY >= 0f -> {
                        if (headerOffsetPx >= refreshingOffsetPx * 0.5f) refreshingOffsetPx else 0f
                    }
                    headerOffsetPx > refreshingOffsetPx -> refreshingOffsetPx
                    else -> null
                }
                PreFlingResult(
                    consumedVelocityY = 0f,
                    releaseResult = null,
                    settleOffsetPx = settleOffsetPx,
                )
            }
            PullToRefreshPhase.RefreshComplete -> {
                val settleOffsetPx = if (headerOffsetPx > 0f) 0f else null
                PreFlingResult(
                    consumedVelocityY = 0f,
                    releaseResult = null,
                    settleOffsetPx = settleOffsetPx,
                )
            }
            PullToRefreshPhase.Idle,
            PullToRefreshPhase.Pulling,
            PullToRefreshPhase.ThresholdReached,
            -> PreFlingResult(
                consumedVelocityY = 0f,
                releaseResult = null,
                settleOffsetPx = null,
            )
        }
    }

    fun finishPullGesture(): PullReleaseResult? {
        if (!isPullGestureActive) return null
        isPullGestureActive = false
        rawPullPx = 0f
        return if (phase == PullToRefreshPhase.ThresholdReached) {
            phase = PullToRefreshPhase.Refreshing
            PullReleaseResult(shouldTriggerRefresh = true, targetOffsetPx = refreshingOffsetPx)
        } else {
            phase = PullToRefreshPhase.Idle
            PullReleaseResult(shouldTriggerRefresh = false, targetOffsetPx = 0f)
        }
    }

    fun cancelOptimisticRefresh(): Float? {
        if (!isExternalRefreshing && phase == PullToRefreshPhase.Refreshing) {
            phase = PullToRefreshPhase.Idle
            return 0f
        }
        return null
    }

    fun onExternalRefreshingChanged(refreshing: Boolean): ExternalRefreshAction {
        val wasExternal = isExternalRefreshing
        isExternalRefreshing = refreshing
        if (refreshing) {
            return when (phase) {
                PullToRefreshPhase.Pulling,
                PullToRefreshPhase.ThresholdReached,
                -> {
                    isPullGestureActive = false
                    rawPullPx = 0f
                    phase = PullToRefreshPhase.Refreshing
                    ExternalRefreshAction.AnimateToRefreshing
                }
                PullToRefreshPhase.Idle,
                PullToRefreshPhase.RefreshComplete,
                -> {
                    phase = PullToRefreshPhase.Refreshing
                    if (headerOffsetPx > 0f) {
                        ExternalRefreshAction.AnimateToRefreshing
                    } else {
                        ExternalRefreshAction.None
                    }
                }
                PullToRefreshPhase.Refreshing -> ExternalRefreshAction.None
            }
        } else {
            if (phase == PullToRefreshPhase.Refreshing && (wasExternal || !isPullGestureActive)) {
                return if (headerOffsetPx > 0f) {
                    phase = PullToRefreshPhase.RefreshComplete
                    ExternalRefreshAction.ShowCompleteAndRetract
                } else {
                    phase = PullToRefreshPhase.Idle
                    ExternalRefreshAction.None
                }
            }
            return ExternalRefreshAction.None
        }
    }

    fun finishCompleteAnimation() {
        if (phase == PullToRefreshPhase.RefreshComplete && headerOffsetPx == 0f) {
            phase = PullToRefreshPhase.Idle
        }
    }

    private companion object {
        const val DAMPING_SLOPE = 0.85f
        const val OFFSET_EPSILON_PX = 0.5f
    }
}

@Stable
private class NonBlockingPullToRefreshState(
    val controller: NonBlockingPullToRefreshController,
    private val scope: CoroutineScope,
    private val haptics: HapticFeedback,
    private val getOnRefresh: () -> (() -> Unit),
    private val getIsRefreshing: () -> Boolean,
) {
    var headerOffsetPx by mutableFloatStateOf(controller.headerOffsetPx)
        private set

    var phase by mutableStateOf(controller.phase)
        private set

    private var animationJob: Job? = null
    private var completeJob: Job? = null
    private var optimisticCheckJob: Job? = null

    private fun syncState(previousPhase: PullToRefreshPhase) {
        headerOffsetPx = controller.headerOffsetPx
        val nextPhase = controller.phase
        phase = nextPhase
        if (previousPhase == PullToRefreshPhase.Pulling && nextPhase == PullToRefreshPhase.ThresholdReached) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    private fun cancelAnimations(cancelComplete: Boolean) {
        animationJob?.cancel()
        animationJob = null
        if (cancelComplete) {
            completeJob?.cancel()
            completeJob = null
        }
    }

    private fun animateHeaderTo(targetPx: Float, onFinished: (() -> Unit)? = null) {
        animationJob?.cancel()
        animationJob = scope.launch {
            val startPx = controller.headerOffsetPx
            animate(
                initialValue = startPx,
                targetValue = targetPx,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ) { value, _ ->
                controller.setAnimatedOffset(value)
                headerOffsetPx = controller.headerOffsetPx
            }
            controller.setAnimatedOffset(targetPx)
            headerOffsetPx = controller.headerOffsetPx
            onFinished?.invoke()
        }
    }

    fun handleReleaseResult(release: PullReleaseResult?) {
        if (release == null) return
        if (release.shouldTriggerRefresh) {
            completeJob?.cancel()
            completeJob = null
            getOnRefresh().invoke()
            animateHeaderTo(release.targetOffsetPx)
            optimisticCheckJob?.cancel()
            optimisticCheckJob = scope.launch {
                withFrameNanos { }
                if (!getIsRefreshing()) {
                    val prev = controller.phase
                    val cancelTarget = controller.cancelOptimisticRefresh()
                    syncState(prev)
                    if (cancelTarget != null) {
                        animateHeaderTo(cancelTarget)
                    }
                }
            }
        } else {
            animateHeaderTo(release.targetOffsetPx)
        }
    }

    fun onPointerReleasedFallback() {
        if (!controller.isPullGestureActive) return
        scope.launch {
            yield()
            if (!controller.isPullGestureActive) return@launch
            val prev = controller.phase
            val release = controller.finishPullGesture()
            syncState(prev)
            handleReleaseResult(release)
        }
    }

    fun onExternalRefreshingChanged(refreshing: Boolean) {
        if (refreshing) {
            optimisticCheckJob?.cancel()
            optimisticCheckJob = null
            completeJob?.cancel()
            completeJob = null
        }
        val prev = controller.phase
        val action = controller.onExternalRefreshingChanged(refreshing)
        syncState(prev)
        when (action) {
            ExternalRefreshAction.None -> Unit
            ExternalRefreshAction.AnimateToRefreshing -> {
                animateHeaderTo(controller.refreshingOffsetPx)
            }
            ExternalRefreshAction.ShowCompleteAndRetract -> {
                optimisticCheckJob?.cancel()
                optimisticCheckJob = null
                completeJob?.cancel()
                completeJob = scope.launch {
                    delay(REFRESH_COMPLETE_HOLD_MS)
                    animateHeaderTo(0f) {
                        val p = controller.phase
                        controller.finishCompleteAnimation()
                        syncState(p)
                    }
                }
            }
        }
    }

    val nestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (available.y >= 0f || controller.headerOffsetPx <= 0f) return Offset.Zero
            cancelAnimations(cancelComplete = true)
            val prev = controller.phase
            val consumedY = controller.onPreScroll(available.y)
            syncState(prev)
            return if (consumedY == 0f) Offset.Zero else Offset(0f, consumedY)
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            val isUserInput = source == NestedScrollSource.UserInput
            if (!isUserInput || available.y <= 0f) return Offset.Zero
            val canPullOrReveal = controller.phase == PullToRefreshPhase.Idle ||
                controller.phase == PullToRefreshPhase.Pulling ||
                controller.phase == PullToRefreshPhase.ThresholdReached ||
                (controller.phase == PullToRefreshPhase.Refreshing &&
                    controller.headerOffsetPx < controller.refreshingOffsetPx)
            if (canPullOrReveal) {
                cancelAnimations(cancelComplete = false)
            }
            val prev = controller.phase
            val consumedY = controller.onPostScroll(available.y, isUserInput = true)
            syncState(prev)
            return if (consumedY == 0f) Offset.Zero else Offset(0f, consumedY)
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            val prev = controller.phase
            val result = controller.onPreFling(available.y)
            syncState(prev)
            if (result.releaseResult != null) {
                handleReleaseResult(result.releaseResult)
            } else if (result.settleOffsetPx != null) {
                if (controller.phase == PullToRefreshPhase.RefreshComplete && result.settleOffsetPx == 0f) {
                    completeJob?.cancel()
                    completeJob = null
                    animateHeaderTo(0f) {
                        val p = controller.phase
                        controller.finishCompleteAnimation()
                        syncState(p)
                    }
                } else {
                    animateHeaderTo(result.settleOffsetPx)
                }
            }
            return if (result.consumedVelocityY == 0f) {
                Velocity.Zero
            } else {
                Velocity(0f, result.consumedVelocityY)
            }
        }
    }

    private companion object {
        const val REFRESH_COMPLETE_HOLD_MS = 400L
    }
}

/**
 * Pull-to-refresh container that allows the user to scroll and fling the child list freely
 * immediately after triggering a refresh, collapsing or re-revealing the refresh header seamlessly.
 */
private val DefaultPullRefreshTexts = listOf("下拉刷新", "松开刷新", "正在刷新…", "刷新完成")

@Composable
fun NonBlockingPullToRefresh(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    color: Color = MiuixTheme.colorScheme.onBackgroundVariant,
    refreshTexts: List<String> = DefaultPullRefreshTexts,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val currentOnRefresh by rememberUpdatedState(onRefresh)
    val currentIsRefreshing by rememberUpdatedState(isRefreshing)

    val triggerThresholdPx = with(density) { 60.dp.toPx() }
    val refreshingOffsetPx = with(density) { 52.dp.toPx() }
    val maxPullOffsetPx = with(density) { 132.dp.toPx() }

    val state = remember(triggerThresholdPx, refreshingOffsetPx, maxPullOffsetPx, scope, haptics) {
        NonBlockingPullToRefreshState(
            controller = NonBlockingPullToRefreshController(
                triggerThresholdPx = triggerThresholdPx,
                refreshingOffsetPx = refreshingOffsetPx,
                maxPullOffsetPx = maxPullOffsetPx,
            ),
            scope = scope,
            haptics = haptics,
            getOnRefresh = { currentOnRefresh },
            getIsRefreshing = { currentIsRefreshing },
        )
    }

    LaunchedEffect(isRefreshing, state) {
        state.onExternalRefreshingChanged(isRefreshing)
    }

    val pointerReleaseFallbackModifier = Modifier.pointerInput(state) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                if (state.controller.isPullGestureActive && event.changes.none { it.pressed }) {
                    state.onPointerReleasedFallback()
                }
            }
        }
    }

    val showHeader by remember(state) {
        derivedStateOf { state.phase != PullToRefreshPhase.Idle && state.headerOffsetPx > 0.5f }
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .nestedScroll(state.nestedScrollConnection)
            .then(pointerReleaseFallbackModifier),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(0, state.headerOffsetPx.roundToInt()) },
        ) {
            content()
        }

        if (showHeader) {
            PullRefreshHeaderOverlay(
                state = state,
                refreshingOffsetPx = refreshingOffsetPx,
                triggerThresholdPx = triggerThresholdPx,
                topPadding = contentPadding.calculateTopPadding(),
                color = color,
                refreshTexts = refreshTexts,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
    }
}

@Composable
private fun PullRefreshHeaderOverlay(
    state: NonBlockingPullToRefreshState,
    refreshingOffsetPx: Float,
    triggerThresholdPx: Float,
    topPadding: androidx.compose.ui.unit.Dp,
    color: Color,
    refreshTexts: List<String>,
    modifier: Modifier = Modifier,
) {
    val phase = state.phase
    val statusText = when (phase) {
        PullToRefreshPhase.Pulling -> refreshTexts.getOrElse(0) { "下拉刷新" }
        PullToRefreshPhase.ThresholdReached -> refreshTexts.getOrElse(1) { "松开刷新" }
        PullToRefreshPhase.Refreshing -> refreshTexts.getOrElse(2) { "正在刷新…" }
        PullToRefreshPhase.RefreshComplete -> refreshTexts.getOrElse(3) { "刷新完成" }
        PullToRefreshPhase.Idle -> ""
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = topPadding)
            .layout { measurable, constraints ->
                val h = state.headerOffsetPx.roundToInt().coerceAtLeast(0)
                val boundedConstraints = constraints.copy(minHeight = h, maxHeight = h)
                val placeable = measurable.measure(boundedConstraints)
                layout(placeable.width, h) {
                    placeable.placeRelative(0, 0)
                }
            }
            .clipToBounds()
            .graphicsLayer {
                alpha = (state.headerOffsetPx / (refreshingOffsetPx * 0.85f)).coerceIn(0f, 1f)
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PullRefreshPhaseIndicator(
                phase = phase,
                progressProvider = { (state.headerOffsetPx / triggerThresholdPx).coerceIn(0f, 1f) },
                color = color,
            )
            if (statusText.isNotEmpty()) {
                Text(
                    text = statusText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = color,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PullRefreshPhaseIndicator(
    phase: PullToRefreshPhase,
    progressProvider: () -> Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    when (phase) {
        PullToRefreshPhase.Refreshing -> {
            MediaLoadingSpinner(
                progress = null,
                size = 18.dp,
                strokeWidth = 2.dp,
                showBackdrop = false,
                ringColor = color,
                trackColor = color.copy(alpha = 0.2f),
                modifier = modifier,
            )
        }
        PullToRefreshPhase.Pulling,
        PullToRefreshPhase.ThresholdReached,
        -> {
            val density = LocalDensity.current
            val arcStroke = remember(density) {
                Stroke(width = with(density) { 2.dp.toPx() }, cap = StrokeCap.Round)
            }
            val trackColor = remember(color) { color.copy(alpha = 0.2f) }
            Canvas(modifier = modifier.size(18.dp)) {
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = arcStroke,
                )
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = (progressProvider() * 300f).coerceIn(24f, 300f),
                    useCenter = false,
                    style = arcStroke,
                )
            }
        }
        PullToRefreshPhase.RefreshComplete -> {
            val density = LocalDensity.current
            val checkPath = remember { Path() }
            val ringStroke = remember(density) {
                Stroke(width = with(density) { 2.dp.toPx() }, cap = StrokeCap.Round)
            }
            val checkStroke = remember(density) {
                Stroke(width = with(density) { 2.dp.toPx() }, cap = StrokeCap.Round, join = StrokeJoin.Round)
            }
            Canvas(modifier = modifier.size(18.dp)) {
                drawArc(
                    color = color,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = ringStroke,
                )
                checkPath.reset()
                checkPath.moveTo(size.width * 0.29f, size.height * 0.52f)
                checkPath.lineTo(size.width * 0.44f, size.height * 0.67f)
                checkPath.lineTo(size.width * 0.72f, size.height * 0.36f)
                drawPath(
                    path = checkPath,
                    color = color,
                    style = checkStroke,
                )
            }
        }
        PullToRefreshPhase.Idle -> Unit
    }
}
