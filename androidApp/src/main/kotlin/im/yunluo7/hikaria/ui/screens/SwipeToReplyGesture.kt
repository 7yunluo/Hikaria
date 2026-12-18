// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.dp
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.SendStatus
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs

internal object SwipeToReplyDefaults {
    val AppearThresholdDp = 20.dp
    val TriggerThresholdDp = 50.dp
    val MaxSwipeOffsetDp = 80.dp
    val MinLockSlopDp = 10.dp
    const val HorizontalBiasRatio = 1.8f
    const val SnapBackDurationMs = 180
}

internal data class ReplyIndicatorMetrics(
    val isVisible: Boolean,
    val arcProgress: Float,
    val isTriggered: Boolean,
)

internal fun canSwipeToReply(
    message: Message,
    multiSelectMode: Boolean,
    isMenuOpen: Boolean,
): Boolean {
    if (multiSelectMode || isMenuOpen) return false
    if (message.system || message.deleted) return false
    if (message.id.isBlank() || message.id.startsWith("pending-")) return false
    if (message.sendStatus != SendStatus.SENT) return false
    return true
}

internal fun shouldLockHorizontalSwipe(
    totalDx: Float,
    totalDy: Float,
    lockSlopPx: Float,
    isListScrolling: Boolean,
): Boolean {
    if (isListScrolling || totalDx > -lockSlopPx) return false
    return abs(totalDx) > abs(totalDy) * SwipeToReplyDefaults.HorizontalBiasRatio
}

internal fun shouldAbortBeforeLock(
    totalDx: Float,
    totalDy: Float,
    touchSlopPx: Float,
): Boolean {
    if (totalDx > touchSlopPx) return true
    return abs(totalDy) > touchSlopPx && abs(totalDy) >= abs(totalDx) * 0.6f
}

internal fun computeSwipeOffsetPx(
    rawDeltaX: Float,
    maxSwipePx: Float,
): Float = rawDeltaX.coerceIn(-maxSwipePx, 0f)

internal fun computeReplyIndicatorMetrics(
    offsetPx: Float,
    appearThresholdPx: Float,
    triggerThresholdPx: Float,
): ReplyIndicatorMetrics {
    val absOffset = (-offsetPx).coerceAtLeast(0f)
    val isVisible = absOffset >= appearThresholdPx
    val denom = (triggerThresholdPx - appearThresholdPx).coerceAtLeast(1f)
    val arcProgress = ((absOffset - appearThresholdPx) / denom).coerceIn(0f, 1f)
    val isTriggered = absOffset >= triggerThresholdPx
    return ReplyIndicatorMetrics(
        isVisible = isVisible,
        arcProgress = arcProgress,
        isTriggered = isTriggered,
    )
}

internal fun formatReplyPreviewSummary(message: Message): String {
    if (message.deleted) return "原消息已撤回"
    val plain = MessageFormatter.toPlainPreviewText(message.content, message.code, isMarkdown = message.isMarkdown).trim()
    if (plain.isNotEmpty()) return plain
    val files = message.files
    if (files.isEmpty()) return "[消息]"
    val allImages = files.all { it.isImage }
    if (allImages && files.all { MessageVisualClassifier.isDeclaredSticker(it) }) {
        return "[表情]"
    }
    val imageCount = files.count { it.isImage }
    if (imageCount > 0) {
        return if (imageCount > 1) "[图片] x$imageCount" else "[图片]"
    }
    if (files.any { it.isVideo }) return "[视频]"
    if (files.any { it.isAudio }) return "[语音]"
    val firstNamed = files.firstNotNullOfOrNull { it.name?.takeIf { name -> name.isNotBlank() } }
    return if (firstNamed != null) "[文件] $firstNamed" else "[文件]"
}

private val ReplyDecelerateEasing = CubicBezierEasing(0f, 0f, 0.2f, 1f)

private class SwipeAnimHolder {
    val visibility = Animatable(0f)
    val fill = Animatable(0f)
    val outerRing = Animatable(0f)
}

private class ReplyArrowRenderCache {
    var cachedIconSizePx: Float = -1f
    var cachedStrokePx: Float = -1f
    var cachedArcStrokePx: Float = -1f
    val headPath = Path()
    val tailPath = Path()
    var strokeStyle = Stroke(width = 1f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    var arcStrokeStyle = Stroke(width = 1f, cap = StrokeCap.Round)
}

@Stable
private class SwipeToReplyRowState {
    var swipeActive by mutableStateOf(false)
    var currentOffsetPx by mutableFloatStateOf(0f)
    var isDragging by mutableStateOf(false)
    var triggeredLatched by mutableStateOf(false)
    var beyondMax: Boolean = false
    var snapBackJob: Job? = null
    var anims by mutableStateOf<SwipeAnimHolder?>(null)

    var appearPx: Float = 0f
    var triggerPx: Float = 0f
    var maxSwipePx: Float = 0f
    var lockSlopPx: Float = 0f
    var touchSlopPx: Float = 0f
    var onReply: () -> Unit = {}
    var isListScrolling: () -> Boolean = { false }
    var isMenuOpen: () -> Boolean = { false }
}

@Composable
private fun SwipeToReplyActiveEffects(
    state: SwipeToReplyRowState,
    activeAnims: SwipeAnimHolder,
    enabled: Boolean,
    appearPx: Float,
) {
    val isIndicatorVisible by remember(state, appearPx) {
        derivedStateOf { state.swipeActive && (-state.currentOffsetPx) >= appearPx }
    }

    LaunchedEffect(enabled) {
        if (!enabled) {
            state.snapBackJob?.cancel()
            state.snapBackJob = null
            state.currentOffsetPx = 0f
            state.isDragging = false
            state.triggeredLatched = false
            state.beyondMax = false
            activeAnims.visibility.snapTo(0f)
            activeAnims.fill.snapTo(0f)
            activeAnims.outerRing.snapTo(0f)
            state.swipeActive = false
            state.anims = null
        }
    }

    LaunchedEffect(isIndicatorVisible) {
        activeAnims.visibility.animateTo(
            targetValue = if (isIndicatorVisible) 1f else 0f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
        )
        if (!isIndicatorVisible) {
            state.triggeredLatched = false
            state.beyondMax = false
            activeAnims.fill.snapTo(0f)
            activeAnims.outerRing.snapTo(0f)
            if (!state.isDragging && state.currentOffsetPx == 0f) {
                state.swipeActive = false
                state.anims = null
            }
        }
    }

    LaunchedEffect(state.triggeredLatched) {
        if (state.triggeredLatched) {
            launch {
                activeAnims.fill.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = 400f,
                    ),
                )
            }
            launch {
                activeAnims.outerRing.snapTo(0f)
                activeAnims.outerRing.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = 200f,
                    ),
                )
            }
        } else if (state.isDragging) {
            state.beyondMax = false
            launch { activeAnims.fill.animateTo(0f, tween(durationMillis = 120)) }
            launch { activeAnims.outerRing.snapTo(0f) }
        }
    }
}

/**
 * Wraps a message row with fluid left-swipe-to-reply physics, haptic feedback,
 * and a spring-animated circular reply indicator drawn at the trailing edge.
 */
@Composable
internal fun SwipeToReplyRow(
    messageId: String,
    enabled: Boolean,
    isListScrolling: () -> Boolean,
    isMenuOpen: () -> Boolean = { false },
    onReply: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val viewConfig = LocalViewConfiguration.current

    val appearPx = with(density) { SwipeToReplyDefaults.AppearThresholdDp.toPx() }
    val triggerPx = with(density) { SwipeToReplyDefaults.TriggerThresholdDp.toPx() }
    val maxSwipePx = with(density) { SwipeToReplyDefaults.MaxSwipeOffsetDp.toPx() }
    val lockSlopPx = with(density) {
        maxOf(SwipeToReplyDefaults.MinLockSlopDp.toPx(), viewConfig.touchSlop * 0.9f)
    }
    val touchSlopPx = viewConfig.touchSlop

    val state = remember(messageId) { SwipeToReplyRowState() }
    state.appearPx = appearPx
    state.triggerPx = triggerPx
    state.maxSwipePx = maxSwipePx
    state.lockSlopPx = lockSlopPx
    state.touchSlopPx = touchSlopPx
    state.onReply = onReply
    state.isListScrolling = isListScrolling
    state.isMenuOpen = isMenuOpen

    val swipeActive = state.swipeActive
    val activeAnims = state.anims
    if (swipeActive && activeAnims != null) {
        SwipeToReplyActiveEffects(
            state = state,
            activeAnims = activeAnims,
            enabled = enabled,
            appearPx = appearPx,
        )
    }

    val gestureModifier = if (enabled) {
        Modifier.pointerInput(state) {
            coroutineScope {
                val gestureScope = this
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (state.isListScrolling() || state.isMenuOpen()) return@awaitEachGesture

                    val pointerId = down.id
                    val startPos = down.position
                    var locked = false
                    var dragOriginX = 0f
                    var wasVibrated = false
                    var completedByRelease = false

                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break

                            if (!change.pressed) {
                                if (locked && event.type == PointerEventType.Release && !change.isConsumed) {
                                    change.consume()
                                    completedByRelease = true
                                }
                                break
                            }

                            if (!locked) {
                                if (change.isConsumed || state.isListScrolling()) break
                                val totalDx = change.position.x - startPos.x
                                val totalDy = change.position.y - startPos.y
                                if (shouldAbortBeforeLock(totalDx, totalDy, state.touchSlopPx)) break
                                if (shouldLockHorizontalSwipe(totalDx, totalDy, state.lockSlopPx, state.isListScrolling())) {
                                    state.snapBackJob?.cancel()
                                    state.snapBackJob = null
                                    if (state.anims == null) {
                                        state.anims = SwipeAnimHolder()
                                    }
                                    state.swipeActive = true
                                    locked = true
                                    state.isDragging = true
                                    dragOriginX = change.position.x - state.currentOffsetPx
                                    wasVibrated = -state.currentOffsetPx >= state.triggerPx
                                    change.consume()
                                }
                            } else {
                                change.consume()
                                val nextOffset = computeSwipeOffsetPx(change.position.x - dragOriginX, state.maxSwipePx)
                                state.currentOffsetPx = nextOffset
                                val nowTriggered = -nextOffset >= state.triggerPx
                                if (nowTriggered && !wasVibrated) {
                                    wasVibrated = true
                                    state.triggeredLatched = true
                                    runCatching { view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
                                } else if (!nowTriggered && wasVibrated) {
                                    wasVibrated = false
                                    state.triggeredLatched = false
                                }
                            }
                        }
                    } finally {
                        if (locked) {
                            val shouldFireReply = completedByRelease && (-state.currentOffsetPx >= state.triggerPx)
                            state.isDragging = false
                            if (shouldFireReply) {
                                state.onReply()
                            }
                            val startOffset = state.currentOffsetPx
                            if (startOffset != 0f) {
                                state.snapBackJob?.cancel()
                                state.snapBackJob = gestureScope.launch {
                                    animate(
                                        initialValue = startOffset,
                                        targetValue = 0f,
                                        animationSpec = tween(
                                            durationMillis = SwipeToReplyDefaults.SnapBackDurationMs,
                                            easing = ReplyDecelerateEasing,
                                        ),
                                    ) { value, _ ->
                                        state.currentOffsetPx = value
                                    }
                                    state.currentOffsetPx = 0f
                                    val holder = state.anims
                                    if (!state.isDragging && (holder == null || holder.visibility.value <= 0.001f)) {
                                        state.swipeActive = false
                                        state.anims = null
                                    }
                                }
                            } else {
                                val holder = state.anims
                                if (holder == null || holder.visibility.value <= 0.001f) {
                                    state.swipeActive = false
                                    state.anims = null
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        Modifier
    }

    val drawModifier = if (swipeActive && activeAnims != null) {
        val accentColor = MiuixTheme.colorScheme.primary
        val onAccentColor = MiuixTheme.colorScheme.onPrimary
        val baseTint = MiuixTheme.colorScheme.surfaceContainerHighest
        val arrowCache = remember { ReplyArrowRenderCache() }
        Modifier.drawWithContent {
            drawContent()
            val offset = state.currentOffsetPx
            val iconProgress = activeAnims.visibility.value.coerceIn(0f, 1f)
            if (iconProgress <= 0.001f && offset == 0f) return@drawWithContent

            val metrics = computeReplyIndicatorMetrics(offset, state.appearPx, state.triggerPx)
            val fillProgress = activeAnims.fill.value.coerceAtLeast(0f)
            if (fillProgress > 1f) {
                state.beyondMax = true
            }
            val scale = if (state.beyondMax) fillProgress else iconProgress
            val clearScale = if (state.beyondMax) 0f else (1f - fillProgress).coerceIn(0f, 1f)

            val radius = 16.dp.toPx()
            val strokeWidth = 2.dp.toPx()
            if (arrowCache.cachedArcStrokePx != strokeWidth) {
                arrowCache.cachedArcStrokePx = strokeWidth
                arrowCache.arcStrokeStyle = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            }
            val cx = size.width + offset * 0.5f
            val cy = size.height * 0.5f
            val center = Offset(cx, cy)

            if (scale > 0.01f) {
                drawCircle(
                    color = baseTint.copy(alpha = iconProgress * (0.35f + 0.35f * metrics.arcProgress)),
                    radius = radius * scale,
                    center = center,
                )
            }

            if (fillProgress == 0f && metrics.arcProgress > 0f && scale > 0.01f) {
                val arcRadius = (radius * scale - strokeWidth * 0.5f).coerceAtLeast(1f)
                drawArc(
                    color = accentColor.copy(alpha = iconProgress),
                    startAngle = -90f,
                    sweepAngle = 360f * metrics.arcProgress,
                    useCenter = false,
                    topLeft = Offset(cx - arcRadius, cy - arcRadius),
                    size = Size(arcRadius * 2f, arcRadius * 2f),
                    style = arrowCache.arcStrokeStyle,
                )
            }

            if (fillProgress > 0f && scale > 0.01f) {
                val rOuter = radius * scale
                val rInner = (radius * clearScale).coerceAtMost(rOuter)
                if (rInner <= 0.5f) {
                    drawCircle(
                        color = accentColor.copy(alpha = iconProgress),
                        radius = rOuter,
                        center = center,
                    )
                } else {
                    val ringStroke = (rOuter - rInner).coerceAtLeast(0.5f)
                    drawCircle(
                        color = accentColor.copy(alpha = iconProgress),
                        radius = (rOuter + rInner) * 0.5f,
                        center = center,
                        style = Stroke(width = ringStroke),
                    )
                }
            }

            val outerProgress = activeAnims.outerRing.value.coerceIn(0f, 1f)
            if (outerProgress > 0f && outerProgress < 1f) {
                val outScale = 1f + outerProgress
                val ringWidth = (1f - outerProgress) * strokeWidth
                if (ringWidth > 0.1f) {
                    drawCircle(
                        color = accentColor.copy(alpha = iconProgress * (1f - outerProgress) * 0.85f),
                        radius = (radius * outScale - ringWidth * 0.5f).coerceAtLeast(1f),
                        center = center,
                        style = Stroke(width = ringWidth),
                    )
                }
            }

            if (scale > 0.01f && iconProgress > 0.01f) {
                val iconTint = lerp(
                    accentColor,
                    onAccentColor,
                    (fillProgress * 2f).coerceIn(0f, 1f),
                ).copy(alpha = iconProgress)
                withTransform({
                    translate(left = cx, top = cy)
                    scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
                }) {
                    drawReplyArrow(color = iconTint, cache = arrowCache)
                }
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(gestureModifier)
            .then(drawModifier),
    ) {
        Box(
            modifier = if (swipeActive) {
                Modifier.graphicsLayer {
                    translationX = state.currentOffsetPx
                }
            } else {
                Modifier
            },
        ) {
            content()
        }
    }
}

private fun DrawScope.drawReplyArrow(
    color: Color,
    cache: ReplyArrowRenderCache,
) {
    val iconSize = 15.dp.toPx()
    val stroke = 1.9.dp.toPx()
    if (cache.cachedIconSizePx != iconSize || cache.cachedStrokePx != stroke) {
        val half = iconSize * 0.5f
        cache.cachedIconSizePx = iconSize
        cache.cachedStrokePx = stroke
        cache.headPath.reset()
        cache.headPath.apply {
            moveTo(-half * 0.18f, -half * 0.62f)
            lineTo(-half * 0.78f, -half * 0.08f)
            lineTo(-half * 0.18f, half * 0.46f)
        }
        cache.tailPath.reset()
        cache.tailPath.apply {
            moveTo(-half * 0.72f, -half * 0.08f)
            lineTo(half * 0.10f, -half * 0.08f)
            cubicTo(
                half * 0.62f,
                -half * 0.08f,
                half * 0.82f,
                half * 0.24f,
                half * 0.82f,
                half * 0.66f,
            )
        }
        cache.strokeStyle = Stroke(
            width = stroke,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        )
    }

    drawPath(path = cache.headPath, color = color, style = cache.strokeStyle)
    drawPath(path = cache.tailPath, color = color, style = cache.strokeStyle)
}
