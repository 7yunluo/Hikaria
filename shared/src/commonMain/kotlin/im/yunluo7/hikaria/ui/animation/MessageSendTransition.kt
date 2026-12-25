// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.animation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import im.yunluo7.hikaria.protocol.AnimatedEmojiCatalog
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.ui.components.CHAT_BUBBLE_TAIL_WIDTH_DP
import im.yunluo7.hikaria.ui.components.ChatBubbleShape
import im.yunluo7.hikaria.ui.components.MessageBubbleGrouping
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 消息发送入场动画的 Compose 实现（文字飞入气泡、语音按钮飞入播放键、底部滑入与列表顶推）。
 *
 * 曲线与时序参数：
 * - 列表顶推与文字主飞行时长 250ms，使用平滑减速 CubicBezier 曲线
 * - 水平位移领先垂直位移（EaseOut ∘ EaseOutQuint），形成自然的弧线入场轨迹
 * - 语音发送缩放移动时长 220ms，前 60% 进度完成声波扩散收尾
 */
object MessageSendTransitionSpec {
    const val TEXT_DURATION_MS = 250
    const val VOICE_DURATION_MS = 220
    const val LIST_PUSH_DURATION_MS = 250
    const val MAX_TEXT_TRANSITION_LINES = 10
    const val MAX_TEXT_TRANSITION_CHARS = 500
    const val BOTTOM_ENTER_DURATION_MS = 250
    const val TEXT_ALPHA_PHASE = 0.4f
    const val VOICE_WAVES_PHASE = 0.6f

    val DefaultInterpolator = CubicBezierEasing(0.19919473f, 0.010644531f, 0.27920938f, 0.9102539f)
    val EaseOutQuint = CubicBezierEasing(0.23f, 1.0f, 0.32f, 1.0f)
    val EaseOut = CubicBezierEasing(0.0f, 0.0f, 0.58f, 1.0f)
    val VoiceDefaultEasing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1.0f)

    fun computeTextFrame(rawProgress: Float): TextTransitionFrame {
        val t = rawProgress.coerceIn(0f, 1f)
        val progressY = DefaultInterpolator.transform(t)
        val progressX = EaseOut.transform(EaseOutQuint.transform(t))
        val alphaProgress = if (t > TEXT_ALPHA_PHASE) 1f else t / TEXT_ALPHA_PHASE
        return TextTransitionFrame(
            rawProgress = t,
            progressX = progressX,
            progressY = progressY,
            alphaProgress = alphaProgress,
            composerFieldAlpha = t,
            sendButtonFadeAlpha = 1f - alphaProgress,
        )
    }

    fun computeBubbleRect(
        fromTextRect: Rect,
        fromInputRect: Rect,
        toBubbleRect: Rect,
        toTextRect: Rect,
        frame: TextTransitionFrame,
        density: Float,
    ): Rect {
        val left = toBubbleRect.left + (fromTextRect.left - toTextRect.left) * (1f - frame.progressX)
        val right = toBubbleRect.right + (4f * density) * (1f - frame.progressX)
        val top = lerp(fromInputRect.top, toBubbleRect.top, frame.progressY)
        val bottom = lerp(fromInputRect.bottom, toBubbleRect.bottom, frame.progressY)
        val safeRight = maxOf(right, left + 16f * density)
        val safeBottom = maxOf(bottom, top + 16f * density)
        return Rect(left, top, safeRight, safeBottom)
    }

    fun resolveTargetTextRect(
        toBubble: Rect,
        reportedText: Rect?,
        replyRect: Rect?,
        density: Float,
    ): Rect {
        val validReported = reportedText?.takeIf { !it.isEmpty }?.let { tr ->
            if (replyRect != null && !replyRect.isEmpty) {
                val top = maxOf(tr.top, replyRect.bottom + 6f * density)
                Rect(tr.left, top, maxOf(tr.left, tr.right), maxOf(top, tr.bottom))
            } else {
                tr
            }
        }
        if (validReported != null) return validReported
        val left = toBubble.left + 11f * density
        val top = toBubble.top + 7f * density
        return Rect(
            left = left,
            top = top,
            right = maxOf(left, toBubble.right - 17f * density),
            bottom = maxOf(top, toBubble.bottom - 7f * density),
        )
    }

    fun computeVoiceFrame(rawProgress: Float): VoiceTransitionFrame {
        val t = rawProgress.coerceIn(0f, 1f)
        return VoiceTransitionFrame(
            rawProgress = t,
            progressX = EaseOutQuint.transform(t),
            progressY = VoiceDefaultEasing.transform(t),
            hideWavesProgress = if (t > VOICE_WAVES_PHASE) 1f else t / VOICE_WAVES_PHASE,
        )
    }

    fun shouldUseTextFlyTransition(
        displayBody: String,
        animatedEmojiEnabled: Boolean = false,
    ): Boolean {
        if (displayBody.isBlank()) return false
        if (displayBody.length > MAX_TEXT_TRANSITION_CHARS) return false
        var lines = 1
        for (i in displayBody.indices) {
            if (displayBody[i] == '\n') {
                lines++
                if (lines > MAX_TEXT_TRANSITION_LINES) return false
            }
        }
        if (MessageFormatter.parseStandaloneFaceContent(displayBody, allowUnicodeEmoji = animatedEmojiEnabled) != null) {
            return false
        }
        return true
    }
}

@Immutable
data class TextTransitionFrame(
    val rawProgress: Float,
    val progressX: Float,
    val progressY: Float,
    val alphaProgress: Float,
    val composerFieldAlpha: Float,
    val sendButtonFadeAlpha: Float,
)

@Immutable
data class VoiceTransitionFrame(
    val rawProgress: Float,
    val progressX: Float,
    val progressY: Float,
    val hideWavesProgress: Float,
)

@Immutable
data class ReplyTransitionSnapshot(
    val senderName: String,
    val previewText: String,
    val fromRect: Rect,
    val fromBgColor: Color,
    val fromAccentColor: Color,
    val fromNameColor: Color,
    val fromTextColor: Color,
    val toBgColor: Color,
    val toAccentColor: Color,
    val toNameColor: Color,
    val toTextColor: Color,
)

@Immutable
data class TargetMessageGeometry(
    val bubbleRect: Rect,
    val textRect: Rect? = null,
    val replyRect: Rect? = null,
    val voicePlayCircleRect: Rect? = null,
    val grouping: MessageBubbleGrouping = MessageBubbleGrouping(),
)

@Stable
sealed class ActiveMessageTransition(val stableKey: String) {
    val progress = Animatable(0f)
    var lastTargetGeometry: TargetMessageGeometry? = null

    @Stable
    class Text(
        stableKey: String,
        val rawInputText: String,
        val displayBody: String,
        val timestamp: String,
        val fromTextRect: Rect,
        val fromInputRect: Rect,
        val fromBubbleColor: Color,
        val toBubbleColor: Color,
        val fromTextColor: Color,
        val toTextColor: Color,
        val isLightTheme: Boolean,
        val fontSizeSp: Float,
        val lineHeightSp: Float,
        val crossfade: Boolean,
        val replySnapshot: ReplyTransitionSnapshot?,
        val sendButtonRect: Rect?,
        val sendButtonColor: Color,
        val sendButtonIconTint: Color,
    ) : ActiveMessageTransition(stableKey)

    @Stable
    class Voice(
        stableKey: String,
        val fromCircleCenter: Offset,
        val fromCircleRadius: Float,
        val fromCircleColor: Color,
        val toCircleColor: Color,
        val toBubbleColor: Color,
        val toBubbleFgColor: Color,
        val toIconTint: Color,
        val fromIconTint: Color,
        val durationText: String,
        val timestamp: String,
        val waveform: List<Int>,
        val isLightTheme: Boolean,
    ) : ActiveMessageTransition(stableKey)
}

@Stable
class MessageEnterTransitionController {
    var containerCoords: LayoutCoordinates? = null
    var listTopY: Float by mutableFloatStateOf(0f)

    var inputFieldRect: Rect? by mutableStateOf(null)
    var inputPillRect: Rect? by mutableStateOf(null)
    var replyBannerRect: Rect? by mutableStateOf(null)
    var sendButtonRect: Rect? by mutableStateOf(null)

    val activeTransitions = mutableStateListOf<ActiveMessageTransition>()
    private val activeByKey = HashMap<String, ActiveMessageTransition>()
    private val trackingStates = HashMap<String, MutableState<Boolean>>()
    private val targetGeometries = mutableStateMapOf<String, TargetMessageGeometry>()

    private val pendingBottomEnter = HashSet<String>()
    private val animatedKeys = LinkedHashSet<String>()

    val containerHeight: Int get() = containerCoords?.takeIf { it.isAttached }?.size?.height ?: 0

    fun relativeRectOf(coords: LayoutCoordinates): Rect? {
        val container = containerCoords ?: return null
        if (!container.isAttached || !coords.isAttached) return null
        return container.localBoundingBoxOf(coords, clipBounds = false)
    }

    fun updateInputFieldRect(coords: LayoutCoordinates) {
        relativeRectOf(coords)?.let { inputFieldRect = it }
    }

    fun updateInputPillRect(coords: LayoutCoordinates) {
        relativeRectOf(coords)?.let { inputPillRect = it }
    }

    fun updateReplyBannerRect(coords: LayoutCoordinates) {
        relativeRectOf(coords)?.let { replyBannerRect = it }
    }

    fun clearReplyBannerRect() {
        replyBannerRect = null
    }

    fun updateSendButtonRect(coords: LayoutCoordinates) {
        relativeRectOf(coords)?.let { sendButtonRect = it }
    }

    fun updateListTop(coords: LayoutCoordinates, extraTopPx: Float = 0f) {
        relativeRectOf(coords)?.let { listTopY = it.top + extraTopPx }
    }

    /**
     * Reads only a per-key [MutableState] when [stableKey] is actively tracked so that
     * enqueueing or finishing a transition never recomposes unrelated message rows.
     */
    fun isTracking(stableKey: String): Boolean {
        val state = trackingStates[stableKey] ?: return false
        return state.value
    }

    fun isBubbleHidden(stableKey: String): Boolean {
        val active = activeByKey[stableKey] ?: return false
        return active.progress.value < 1f
    }

    val hasActiveReplyTransition: Boolean
        get() = activeTransitions.any { it is ActiveMessageTransition.Text && it.replySnapshot != null }

    val composerFieldAlpha: Float
        get() {
            for (i in activeTransitions.lastIndex downTo 0) {
                val t = activeTransitions[i]
                if (t is ActiveMessageTransition.Text) {
                    return t.progress.value.coerceIn(0f, 1f)
                }
            }
            return 1f
        }

    fun targetGeometryFor(stableKey: String): TargetMessageGeometry? = targetGeometries[stableKey]

    fun reportTargetBubble(stableKey: String, bubbleRect: Rect, grouping: MessageBubbleGrouping) {
        if (!activeByKey.containsKey(stableKey)) return
        val old = targetGeometries[stableKey]
        val updated = (old ?: TargetMessageGeometry(bubbleRect)).copy(
            bubbleRect = bubbleRect,
            grouping = grouping,
        )
        if (updated != old) {
            targetGeometries[stableKey] = updated
        }
    }

    fun reportTargetText(stableKey: String, textRect: Rect) {
        if (!activeByKey.containsKey(stableKey)) return
        val old = targetGeometries[stableKey] ?: TargetMessageGeometry(Rect.Zero)
        if (old.textRect != textRect) {
            targetGeometries[stableKey] = old.copy(textRect = textRect)
        }
    }

    fun reportTargetReply(stableKey: String, replyRect: Rect) {
        if (!activeByKey.containsKey(stableKey)) return
        val old = targetGeometries[stableKey] ?: TargetMessageGeometry(Rect.Zero)
        if (old.replyRect != replyRect) {
            targetGeometries[stableKey] = old.copy(replyRect = replyRect)
        }
    }

    fun reportTargetVoicePlayCircle(stableKey: String, circleRect: Rect) {
        if (!activeByKey.containsKey(stableKey)) return
        val old = targetGeometries[stableKey] ?: TargetMessageGeometry(Rect.Zero)
        if (old.voicePlayCircleRect != circleRect) {
            targetGeometries[stableKey] = old.copy(voicePlayCircleRect = circleRect)
        }
    }

    private fun registerActiveTransition(transition: ActiveMessageTransition) {
        val key = transition.stableKey
        activeByKey[key] = transition
        val existingState = trackingStates[key]
        if (existingState != null) {
            existingState.value = true
        } else {
            trackingStates[key] = mutableStateOf(true)
        }
        activeTransitions.add(transition)
    }

    fun enqueueTextTransition(
        stableKey: String,
        rawInputText: String,
        displayBody: String,
        timestamp: String,
        fromBubbleColor: Color,
        toBubbleColor: Color,
        fromTextColor: Color,
        toTextColor: Color,
        isLightTheme: Boolean,
        fontSizeSp: Float,
        lineHeightSp: Float,
        sendButtonColor: Color,
        sendButtonIconTint: Color,
        reply: ReplyTransitionSnapshot? = null,
        animatedEmojiEnabled: Boolean = false,
    ) {
        if (stableKey.isBlank() || activeByKey.containsKey(stableKey)) return
        val fromText = inputFieldRect
        val fromInput = inputPillRect
        if (!MessageSendTransitionSpec.shouldUseTextFlyTransition(displayBody, animatedEmojiEnabled) ||
            fromText == null || fromText.isEmpty ||
            fromInput == null || fromInput.isEmpty
        ) {
            enqueueBottomEnter(stableKey)
            return
        }
        val replySnapshot = reply
            ?.copy(fromRect = replyBannerRect ?: reply.fromRect)
            ?.takeIf { !it.fromRect.isEmpty }
        val expandedInput = if (replySnapshot != null) {
            Rect(
                fromInput.left,
                minOf(fromInput.top, replySnapshot.fromRect.top),
                fromInput.right,
                fromInput.bottom,
            )
        } else {
            fromInput
        }
        val crossfade = rawInputText != displayBody ||
            displayBody.contains('\n') ||
            displayBody.contains("[Face:") ||
            displayBody.contains("http") ||
            (animatedEmojiEnabled && AnimatedEmojiCatalog.containsAnimatedEmoji(displayBody)) ||
            abs(fromTextColor.luminance() - toTextColor.luminance()) > 0.2f
        rememberAnimated(stableKey)
        registerActiveTransition(
            ActiveMessageTransition.Text(
                stableKey = stableKey,
                rawInputText = rawInputText,
                displayBody = displayBody,
                timestamp = timestamp,
                fromTextRect = fromText,
                fromInputRect = expandedInput,
                fromBubbleColor = fromBubbleColor,
                toBubbleColor = toBubbleColor,
                fromTextColor = fromTextColor,
                toTextColor = toTextColor,
                isLightTheme = isLightTheme,
                fontSizeSp = fontSizeSp,
                lineHeightSp = lineHeightSp,
                crossfade = crossfade,
                replySnapshot = replySnapshot,
                sendButtonRect = sendButtonRect?.takeIf { !it.isEmpty },
                sendButtonColor = sendButtonColor,
                sendButtonIconTint = sendButtonIconTint,
            ),
        )
    }

    fun enqueueVoiceTransition(
        stableKey: String,
        fromCircleColor: Color,
        toCircleColor: Color,
        toBubbleColor: Color,
        toBubbleFgColor: Color,
        toIconTint: Color,
        fromIconTint: Color,
        durationText: String,
        timestamp: String,
        waveform: List<Int>,
        isLightTheme: Boolean,
    ) {
        if (stableKey.isBlank() || activeByKey.containsKey(stableKey)) return
        val button = sendButtonRect
        if (button == null || button.isEmpty) {
            enqueueBottomEnter(stableKey)
            return
        }
        rememberAnimated(stableKey)
        registerActiveTransition(
            ActiveMessageTransition.Voice(
                stableKey = stableKey,
                fromCircleCenter = button.center,
                fromCircleRadius = button.height / 2f,
                fromCircleColor = fromCircleColor,
                toCircleColor = toCircleColor,
                toBubbleColor = toBubbleColor,
                toBubbleFgColor = toBubbleFgColor,
                toIconTint = toIconTint,
                fromIconTint = fromIconTint,
                durationText = durationText,
                timestamp = timestamp,
                waveform = waveform,
                isLightTheme = isLightTheme,
            ),
        )
    }

    fun enqueueBottomEnter(stableKey: String) {
        if (stableKey.isBlank() || stableKey in animatedKeys || activeByKey.containsKey(stableKey)) return
        pendingBottomEnter.add(stableKey)
    }

    /**
     * 在消息行首次组合时调用（remember 内）。只有刚发出的自发消息（或已显式排队的 key）才会触发底部入场。
     */
    fun claimBottomEnter(stableKey: String, eligibleByAge: Boolean): Boolean {
        if (stableKey.isBlank() || stableKey in animatedKeys) return false
        if (activeByKey.containsKey(stableKey)) return false
        val queued = pendingBottomEnter.remove(stableKey)
        if (queued || eligibleByAge) {
            rememberAnimated(stableKey)
            return true
        }
        return false
    }

    fun finishBottomEnter(stableKey: String) {
        pendingBottomEnter.remove(stableKey)
    }

    fun finishTransition(transition: ActiveMessageTransition) {
        activeTransitions.remove(transition)
        val key = transition.stableKey
        if (activeByKey[key] === transition) {
            var replacement: ActiveMessageTransition? = null
            for (i in activeTransitions.indices) {
                if (activeTransitions[i].stableKey == key) {
                    replacement = activeTransitions[i]
                    break
                }
            }
            if (replacement != null) {
                activeByKey[key] = replacement
            } else {
                activeByKey.remove(key)
                trackingStates.remove(key)?.value = false
                targetGeometries.remove(key)
            }
        }
    }

    fun clearAll() {
        activeTransitions.clear()
        activeByKey.clear()
        if (trackingStates.isNotEmpty()) {
            for (state in trackingStates.values) {
                state.value = false
            }
            trackingStates.clear()
        }
        targetGeometries.clear()
        pendingBottomEnter.clear()
        animatedKeys.clear()
        inputFieldRect = null
        inputPillRect = null
        replyBannerRect = null
        sendButtonRect = null
    }

    private fun rememberAnimated(stableKey: String) {
        animatedKeys.add(stableKey)
        while (animatedKeys.size > 256) {
            val first = animatedKeys.firstOrNull() ?: break
            animatedKeys.remove(first)
        }
    }
}

/** 新发出的自发 pending 消息在 2 秒内视为“刚发送”。 */
fun isFreshOutgoingMessage(messageId: String, isSelf: Boolean, messageTimeMs: Long, nowMs: Long): Boolean =
    isSelf && messageId.startsWith("pending-") && nowMs - messageTimeMs in -2_000L..2_000L

/**
 * 非文字 / 非语音消息（图片、贴纸、视频、文件…）从底部滑入 + 淡入。
 */
@Composable
fun rememberMessageBottomEnterModifier(
    controller: MessageEnterTransitionController?,
    stableKey: String,
    eligibleByAge: Boolean,
): Modifier {
    val enter = remember(controller, stableKey) {
        controller?.claimBottomEnter(stableKey, eligibleByAge) == true
    }
    if (!enter) return Modifier
    val progress = remember(controller, stableKey) { Animatable(0f) }
    var done by remember(controller, stableKey) { mutableStateOf(false) }
    LaunchedEffect(controller, stableKey) {
        try {
            progress.animateTo(
                1f,
                tween(durationMillis = MessageSendTransitionSpec.BOTTOM_ENTER_DURATION_MS, easing = LinearEasing),
            )
        } finally {
            done = true
            controller?.finishBottomEnter(stableKey)
        }
    }
    if (done) return Modifier
    return Modifier.graphicsLayer {
        val t = progress.value
        val py = MessageSendTransitionSpec.DefaultInterpolator.transform(t)
        val distance = size.height.coerceIn(24.dp.toPx(), 120.dp.toPx())
        translationY = distance * (1f - py)
        alpha = (t / MessageSendTransitionSpec.TEXT_ALPHA_PHASE).coerceIn(0f, 1f)
    }
}

private data class TopInsetClipShape(private val top: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val t = top.coerceIn(0f, size.height)
        return Outline.Rectangle(Rect(0f, t, size.width, size.height))
    }
}

private val ReplyTransitionClipShape = RoundedCornerShape(8.dp)

@Composable
fun MessageEnterTransitionOverlay(
    controller: MessageEnterTransitionController,
    modifier: Modifier = Modifier,
    fontFamily: FontFamily? = null,
    targetTextContent: @Composable (displayBody: String, textColor: Color) -> Unit,
    sendIconContent: @Composable (tint: Color) -> Unit = {},
) {
    if (controller.activeTransitions.isEmpty()) return
    val effectiveFontFamily = fontFamily ?: im.yunluo7.hikaria.ui.theme.LocalAppFontFamily.current
    val transitions = controller.activeTransitions.toList()
    val listTopY = controller.listTopY
    val clipShape = remember(listTopY) {
        if (listTopY > 0f) TopInsetClipShape(listTopY) else null
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .then(if (clipShape != null) Modifier.clip(clipShape) else Modifier),
    ) {
        transitions.forEach { transition ->
            key(transition) {
                LaunchedEffect(transition) {
                    try {
                        var target = controller.targetGeometryFor(transition.stableKey)
                        var frames = 0
                        while ((target == null || target.bubbleRect.isEmpty) && frames < 8) {
                            withFrameNanos { }
                            frames++
                            target = controller.targetGeometryFor(transition.stableKey)
                        }
                        if (target == null || target.bubbleRect.isEmpty) return@LaunchedEffect
                        val containerH = controller.containerHeight
                        if (transition is ActiveMessageTransition.Text &&
                            containerH > 0 &&
                            target.bubbleRect.height > containerH * 0.85f
                        ) {
                            return@LaunchedEffect
                        }
                        val duration = if (transition is ActiveMessageTransition.Text) {
                            MessageSendTransitionSpec.TEXT_DURATION_MS
                        } else {
                            MessageSendTransitionSpec.VOICE_DURATION_MS
                        }
                        transition.progress.animateTo(1f, tween(durationMillis = duration, easing = LinearEasing))
                    } finally {
                        controller.finishTransition(transition)
                    }
                }
                when (transition) {
                    is ActiveMessageTransition.Text -> TextTransitionLayer(
                        controller = controller,
                        transition = transition,
                        fontFamily = effectiveFontFamily,
                        targetTextContent = targetTextContent,
                        sendIconContent = sendIconContent,
                    )
                    is ActiveMessageTransition.Voice -> VoiceTransitionLayer(
                        controller = controller,
                        transition = transition,
                        fontFamily = effectiveFontFamily,
                    )
                }
            }
        }
    }
}

@Composable
private fun TextTransitionLayer(
    controller: MessageEnterTransitionController,
    transition: ActiveMessageTransition.Text,
    fontFamily: FontFamily?,
    targetTextContent: @Composable (displayBody: String, textColor: Color) -> Unit,
    sendIconContent: @Composable (tint: Color) -> Unit,
) {
    val density = LocalDensity.current
    val d = density.density
    val target = controller.targetGeometryFor(transition.stableKey)?.takeIf { !it.bubbleRect.isEmpty }
        ?: transition.lastTargetGeometry?.takeIf { !it.bubbleRect.isEmpty }
    if (target != null) {
        transition.lastTargetGeometry = target
        val frame = MessageSendTransitionSpec.computeTextFrame(transition.progress.value)
        val toBubble = target.bubbleRect
        val toText = MessageSendTransitionSpec.resolveTargetTextRect(
            toBubble = toBubble,
            reportedText = target.textRect,
            replyRect = target.replyRect,
            density = d,
        )
        val bubbleRect = MessageSendTransitionSpec.computeBubbleRect(
            fromTextRect = transition.fromTextRect,
            fromInputRect = transition.fromInputRect,
            toBubbleRect = toBubble,
            toTextRect = toText,
            frame = frame,
            density = d,
        )
        val bubbleShape = remember(target.grouping) {
            ChatBubbleShape(
                isSelf = true,
                isTopNear = target.grouping.isTopNear,
                isBottomNear = target.grouping.isBottomNear,
            )
        }
        val curTextX = lerp(transition.fromTextRect.left, toText.left, frame.progressX)
        val curTextY = lerp(transition.fromTextRect.top, toText.top, frame.progressY)
        val localTextOffset = IntOffset(
            (curTextX - bubbleRect.left).roundToInt(),
            (curTextY - bubbleRect.top).roundToInt(),
        )
        val fontSize = transition.fontSizeSp.sp
        val lineHeight = transition.lineHeightSp.sp
        val borderStroke = remember(d) { Stroke(width = 0.6f * d) }
        val rawInputTextStyle = remember(transition.fromTextColor, fontSize, lineHeight, fontFamily) {
            TextStyle(
                color = transition.fromTextColor,
                fontSize = fontSize,
                lineHeight = lineHeight,
                fontFamily = fontFamily,
            )
        }
        val timestampTextStyle = remember(transition.toTextColor, fontFamily) {
            TextStyle(
                color = transition.toTextColor.copy(alpha = 0.65f),
                fontSize = 10.sp,
                fontFamily = fontFamily,
            )
        }

        Box(
            modifier = Modifier
                .offset { IntOffset(bubbleRect.left.roundToInt(), bubbleRect.top.roundToInt()) }
                .requiredSize(
                    with(density) { bubbleRect.width.coerceAtLeast(0f).toDp() },
                    with(density) { bubbleRect.height.coerceAtLeast(0f).toDp() },
                )
                .clip(bubbleShape)
                .drawBehind {
                    if (frame.alphaProgress < 1f) drawRect(transition.fromBubbleColor)
                    drawRect(transition.toBubbleColor.copy(alpha = frame.alphaProgress))
                    if (transition.isLightTheme && frame.alphaProgress > 0f) {
                        val outline = bubbleShape.createOutline(size, layoutDirection, this)
                        drawOutline(
                            outline = outline,
                            color = Color.Black.copy(alpha = 0.06f * frame.alphaProgress),
                            style = borderStroke,
                        )
                    }
                },
        ) {
            transition.replySnapshot?.let { reply ->
                val toReply = target.replyRect ?: Rect(
                    toBubble.left + 11f * d,
                    toBubble.top + 7f * d,
                    toBubble.right - 17f * d,
                    toBubble.top + 45f * d,
                )
                val rl = lerp(reply.fromRect.left, toReply.left, frame.progressX)
                val rt = lerp(reply.fromRect.top, toReply.top, frame.progressY)
                val rw = lerp(reply.fromRect.width, toReply.width, frame.progressX)
                val rh = lerp(reply.fromRect.height, toReply.height, frame.progressY)
                Box(
                    modifier = Modifier
                        .wrapContentSize(Alignment.TopStart, unbounded = true)
                        .offset {
                            IntOffset(
                                (rl - bubbleRect.left).roundToInt(),
                                (rt - bubbleRect.top).roundToInt(),
                            )
                        }
                        .requiredSize(
                            with(density) { rw.coerceAtLeast(1f).toDp() },
                            with(density) { rh.coerceAtLeast(1f).toDp() },
                        )
                        .clip(ReplyTransitionClipShape)
                        .background(lerp(reply.fromBgColor, reply.toBgColor, frame.progressY)),
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .background(lerp(reply.fromAccentColor, reply.toAccentColor, frame.progressY)),
                    )
                    Column(
                        modifier = Modifier
                            .padding(start = 9.dp, top = 4.dp, end = 6.dp)
                            .wrapContentSize(Alignment.TopStart, unbounded = true),
                    ) {
                        BasicText(
                            text = reply.senderName,
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                            style = TextStyle(
                                color = lerp(reply.fromNameColor, reply.toNameColor, frame.progressY),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = fontFamily,
                            ),
                        )
                        BasicText(
                            text = reply.previewText,
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                            style = TextStyle(
                                color = lerp(reply.fromTextColor, reply.toTextColor, frame.progressY),
                                fontSize = 12.sp,
                                fontFamily = fontFamily,
                            ),
                        )
                    }
                }
            }

            if (!transition.crossfade) {
                Box(
                    modifier = Modifier
                        .wrapContentSize(Alignment.TopStart, unbounded = true)
                        .offset { localTextOffset }
                        .width(with(density) { maxOf(toText.width, transition.fromTextRect.width, 0f).toDp() }),
                ) {
                    BasicText(
                        text = transition.displayBody,
                        style = TextStyle(
                            color = lerp(transition.fromTextColor, transition.toTextColor, frame.alphaProgress),
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            fontFamily = fontFamily,
                        ),
                    )
                }
            } else {
                if (frame.alphaProgress < 1f) {
                    Box(
                        modifier = Modifier
                            .wrapContentSize(Alignment.TopStart, unbounded = true)
                            .offset { localTextOffset }
                            .width(with(density) { transition.fromTextRect.width.coerceAtLeast(0f).toDp() })
                            .graphicsLayer { alpha = 1f - frame.alphaProgress },
                    ) {
                        BasicText(
                            text = transition.rawInputText,
                            style = rawInputTextStyle,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .wrapContentSize(Alignment.TopStart, unbounded = true)
                        .offset { localTextOffset }
                        .width(with(density) { toText.width.coerceAtLeast(0f).toDp() })
                        .graphicsLayer { alpha = frame.alphaProgress },
                ) {
                    targetTextContent(transition.displayBody, transition.toTextColor)
                }
            }

            BasicText(
                text = transition.timestamp,
                maxLines = 1,
                style = timestampTextStyle,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = (CHAT_BUBBLE_TAIL_WIDTH_DP + 11f).dp, bottom = 7.dp)
                    .graphicsLayer { alpha = frame.alphaProgress },
            )
        }

        val sendRect = transition.sendButtonRect
        if (sendRect != null && frame.sendButtonFadeAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(sendRect.left.roundToInt(), sendRect.top.roundToInt()) }
                    .requiredSize(
                        with(density) { sendRect.width.toDp() },
                        with(density) { sendRect.height.toDp() },
                    )
                    .graphicsLayer { alpha = frame.sendButtonFadeAlpha }
                    .clip(CircleShape)
                    .background(transition.sendButtonColor),
                contentAlignment = Alignment.Center,
            ) {
                sendIconContent(transition.sendButtonIconTint)
            }
        }
    }
}

@Composable
private fun VoiceTransitionLayer(
    controller: MessageEnterTransitionController,
    transition: ActiveMessageTransition.Voice,
    fontFamily: FontFamily?,
) {
    val density = LocalDensity.current
    val d = density.density
    val target = controller.targetGeometryFor(transition.stableKey)?.takeIf { !it.bubbleRect.isEmpty }
        ?: transition.lastTargetGeometry?.takeIf { !it.bubbleRect.isEmpty }
        ?: return
    transition.lastTargetGeometry = target
    val frame = MessageSendTransitionSpec.computeVoiceFrame(transition.progress.value)
    val toBubble = target.bubbleRect
    val toPlay = target.voicePlayCircleRect ?: Rect(
        toBubble.left + 11f * d,
        toBubble.top + 9f * d,
        toBubble.left + 53f * d,
        toBubble.top + 51f * d,
    )
    val cx = lerp(transition.fromCircleCenter.x, toPlay.center.x, frame.progressX)
    val cy = lerp(transition.fromCircleCenter.y, toPlay.center.y, frame.progressY)
    val toRadius = toPlay.height * 0.5f
    val radius = lerp(transition.fromCircleRadius, toRadius, frame.progressY)
    val shiftY = (transition.fromCircleCenter.y - toPlay.center.y) * (1f - frame.progressY)
    val bubbleShape = remember(target.grouping) {
        ChatBubbleShape(
            isSelf = true,
            isTopNear = target.grouping.isTopNear,
            isBottomNear = target.grouping.isBottomNear,
        )
    }
    val waveform = transition.waveform
    val waveformMax = remember(waveform) { waveform.maxOrNull()?.coerceAtLeast(1) ?: 1 }
    val trianglePath = remember { Path() }
    val durationTextStyle = remember(transition.toBubbleFgColor, fontFamily) {
        TextStyle(
            color = transition.toBubbleFgColor.copy(alpha = 0.85f),
            fontSize = 11.5.sp,
            fontFamily = fontFamily,
        )
    }
    val durationOffset = IntOffset(
        (toPlay.right + 10f * d).roundToInt(),
        (toPlay.center.y + shiftY + 6f * d).roundToInt(),
    )

    Box(
        modifier = Modifier
            .offset { IntOffset(toBubble.left.roundToInt(), (toBubble.top + shiftY).roundToInt()) }
            .requiredSize(
                with(density) { toBubble.width.coerceAtLeast(0f).toDp() },
                with(density) { toBubble.height.coerceAtLeast(0f).toDp() },
            )
            .graphicsLayer { alpha = frame.progressY }
            .clip(bubbleShape)
            .background(transition.toBubbleColor),
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val rippleAlpha = 0.28f * (1f - frame.hideWavesProgress)
                if (rippleAlpha > 0.005f) {
                    drawCircle(
                        color = transition.fromCircleColor.copy(alpha = rippleAlpha),
                        radius = radius * (1f + 0.35f * frame.hideWavesProgress),
                        center = Offset(cx, cy),
                    )
                }
                drawCircle(
                    color = lerp(transition.fromCircleColor, transition.toCircleColor, frame.progressY),
                    radius = radius,
                    center = Offset(cx, cy),
                )
                val iconSize = radius * 0.5f
                if (frame.progressY > 0.01f) {
                    trianglePath.rewind()
                    trianglePath.moveTo(cx - iconSize * 0.45f, cy - iconSize)
                    trianglePath.lineTo(cx - iconSize * 0.45f, cy + iconSize)
                    trianglePath.lineTo(cx + iconSize * 0.95f, cy)
                    trianglePath.close()
                    drawPath(trianglePath, transition.toIconTint.copy(alpha = frame.progressY))
                }
                if (waveform.isNotEmpty() && frame.progressY > 0.01f) {
                    val left = toPlay.right + 10f * d
                    val right = toBubble.right - 17f * d
                    val avail = right - left
                    if (avail > 12f * d) {
                        val step = 3.5f * d
                        val n = (avail / step).toInt().coerceIn(8, 48)
                        val midY = toPlay.center.y + shiftY - 5f * d
                        val barColor = transition.toBubbleFgColor.copy(alpha = 0.55f * frame.progressY)
                        val barWidth = 2f * d
                        val minBarH = 4f * d
                        val maxBarH = 20f * d
                        val scaleH = 14f * d / waveformMax.toFloat()
                        val wSize = waveform.size
                        val wLast = waveform.lastIndex
                        for (i in 0 until n) {
                            val sample = waveform[(i * wSize / n).coerceIn(0, wLast)]
                            val h = (minBarH + sample * scaleH).coerceAtMost(maxBarH)
                            val x = left + i * step
                            drawRect(
                                color = barColor,
                                topLeft = Offset(x, midY - h * 0.5f),
                                size = Size(barWidth, h),
                            )
                        }
                    }
                }
            },
    )

    if (transition.durationText.isNotBlank()) {
        BasicText(
            text = transition.durationText,
            maxLines = 1,
            style = durationTextStyle,
            modifier = Modifier
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .offset { durationOffset }
                .graphicsLayer { alpha = frame.progressY },
        )
    }
}
