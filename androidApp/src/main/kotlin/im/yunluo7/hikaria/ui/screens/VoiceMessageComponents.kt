// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.protocol.VoicePlaybackSpeed
import im.yunluo7.hikaria.protocol.VoiceWaveformCodec
import im.yunluo7.hikaria.ui.components.glassPillSurface
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

@Composable
fun VoiceWaveformSeekBar(
    waveform: List<Int>,
    progress: Float,
    playedColor: Color,
    unplayedColor: Color,
    isLoading: Boolean = false,
    enabled: Boolean = true,
    onScrubbingProgress: ((Float?) -> Unit)? = null,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var draggingFraction by remember { mutableStateOf<Float?>(null) }
    var currentFraction by remember { mutableFloatStateOf(0f) }

    val shimmerOffset = if (isLoading) {
        val transition = rememberInfiniteTransition(label = "android_voice_shimmer")
        val value by transition.animateFloat(
            initialValue = -0.35f,
            targetValue = 1.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1050, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "android_voice_shimmer_x",
        )
        value
    } else {
        -1f
    }

    val effectiveProgress = (draggingFraction ?: progress).coerceIn(0f, 1f)
    val currentOnSeek by rememberUpdatedState(onSeek)
    val currentOnScrubbingProgress by rememberUpdatedState(onScrubbingProgress)

    Canvas(
        modifier = modifier
            .height(22.dp)
            .then(
                if (enabled) {
                    Modifier
                        .pointerInput(waveform, enabled) {
                            detectTapGestures { offset ->
                                val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                                currentOnSeek(frac)
                            }
                        }
                        .pointerInput(waveform, enabled) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                                    currentFraction = frac
                                    draggingFraction = frac
                                    currentOnScrubbingProgress?.invoke(frac)
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    val frac = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                                    currentFraction = frac
                                    draggingFraction = frac
                                    currentOnScrubbingProgress?.invoke(frac)
                                },
                                onDragEnd = {
                                    val committed = currentFraction
                                    draggingFraction = null
                                    currentOnScrubbingProgress?.invoke(null)
                                    currentOnSeek(committed)
                                },
                                onDragCancel = {
                                    draggingFraction = null
                                    currentOnScrubbingProgress?.invoke(null)
                                },
                            )
                        }
                } else {
                    Modifier
                },
            ),
    ) {
        val barWidthPx = 2.dp.toPx()
        val pitchPx = 3.dp.toPx()
        val barCount = (size.width / pitchPx).toInt().coerceAtLeast(1)
        val normalizedBars = VoiceWaveformCodec.resampleWaveform(waveform, barCount)
        val centerY = size.height / 2f
        val maxHalfSpan = (size.height * 0.42f).coerceAtLeast(barWidthPx)

        fun drawAllBars(color: Color, brush: Brush? = null) {
            for (i in 0 until barCount) {
                val amp = normalizedBars[i]
                val x = i * pitchPx
                if (amp <= 0.001f) {
                    val r = barWidthPx / 2f
                    if (brush != null) {
                        drawCircle(brush = brush, radius = r, center = Offset(x + r, centerY))
                    } else {
                        drawCircle(color = color, radius = r, center = Offset(x + r, centerY))
                    }
                } else {
                    val barHeight = (barWidthPx + amp * (maxHalfSpan * 2f - barWidthPx)).coerceAtMost(size.height)
                    val top = centerY - barHeight / 2f
                    val radius = CornerRadius(barWidthPx / 2f, barWidthPx / 2f)
                    if (brush != null) {
                        drawRoundRect(
                            brush = brush,
                            topLeft = Offset(x, top),
                            size = Size(barWidthPx, barHeight),
                            cornerRadius = radius,
                        )
                    } else {
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(x, top),
                            size = Size(barWidthPx, barHeight),
                            cornerRadius = radius,
                        )
                    }
                }
            }
        }

        drawAllBars(unplayedColor)

        if (isLoading && shimmerOffset >= -0.35f) {
            val bandW = (size.width * 0.42f).coerceAtLeast(24f)
            val startX = shimmerOffset * size.width - bandW / 2f
            val shimmerBrush = Brush.horizontalGradient(
                colors = listOf(unplayedColor, playedColor, unplayedColor),
                startX = startX,
                endX = startX + bandW,
            )
            drawAllBars(playedColor, brush = shimmerBrush)
        } else if (effectiveProgress > 0f) {
            val clipRight = (effectiveProgress * size.width).coerceIn(0f, size.width)
            clipRect(left = 0f, top = 0f, right = clipRight, bottom = size.height) {
                drawAllBars(playedColor)
            }
        }
    }
}

@Composable
fun VoiceMessageContent(
    message: Message,
    file: MessageFile,
    waveform: List<Int>,
    durationMs: Long,
    isPreparing: Boolean,
    isPlaying: Boolean,
    isPaused: Boolean,
    progress: Float,
    currentPositionMs: Long,
    isPlayed: Boolean,
    bubbleBg: Color,
    fgColor: Color,
    accentColor: Color,
    downloadProgress: Float? = null,
    showInlineTimestamp: Boolean = false,
    inlineTimestampContent: (@Composable () -> Unit)? = null,
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onPlayButtonPositioned: ((LayoutCoordinates) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val isDarkOrSaturatedBubble = bubbleBg.luminance() < 0.45f
    val buttonBg = if (isDarkOrSaturatedBubble) Color.White else accentColor
    val buttonIconTint = if (isDarkOrSaturatedBubble) bubbleBg.copy(alpha = 1f) else Color.White
    val playedColor = if (isDarkOrSaturatedBubble) Color.White else accentColor
    val unplayedColor = if (isDarkOrSaturatedBubble) {
        Color.White.copy(alpha = 0.42f)
    } else {
        fgColor.copy(alpha = 0.30f)
    }

    val isDecoding = file.url.trim().equals("decoding", ignoreCase = true)
    val effectiveDurationMs = when {
        durationMs > 0L -> durationMs
        (file.durationSec ?: 0) > 0 -> file.durationSec!!.toLong() * 1000L
        else -> 0L
    }
    val effectiveWaveform = remember(message.id, file.fid, file.url, waveform, file.waveform) {
        when {
            waveform.isNotEmpty() -> waveform
            file.waveform.isNotEmpty() -> file.waveform
            else -> VoiceWaveformCodec.fallbackWaveformForSeed("${message.id}:${file.fid.orEmpty()}")
        }
    }
    val waveformWidthDp = remember(effectiveDurationMs) {
        VoiceWaveformCodec.computeVoiceWaveformWidthDp(effectiveDurationMs).dp
    }

    var scrubFraction by remember(message.id) { mutableStateOf<Float?>(null) }
    val activeDisplayMs = when {
        scrubFraction != null && effectiveDurationMs > 0L ->
            (scrubFraction!! * effectiveDurationMs).roundToInt().toLong()
        (isPlaying || isPaused) && effectiveDurationMs > 0L ->
            currentPositionMs.coerceIn(0L, effectiveDurationMs)
        else -> effectiveDurationMs
    }

    val durationText = when {
        isDecoding -> "解码中…"
        downloadProgress != null -> "下载 ${(downloadProgress * 100).toInt()}%"
        isPreparing -> "加载中…"
        activeDisplayMs > 0L -> VoiceWaveformCodec.formatVoiceDuration(activeDisplayMs)
        else -> "00:00"
    }

    val showUnplayedDot = !message.isSelf && !isPlayed && !isPlaying && !isPaused && !message.deleted && !isDecoding
    val displayedProgress = when {
        scrubFraction != null -> scrubFraction!!
        isPlaying || isPaused -> progress
        else -> 0f
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .then(
                    if (onPlayButtonPositioned != null) Modifier.onGloballyPositioned(onPlayButtonPositioned) else Modifier,
                )
                .clip(CircleShape)
                .background(buttonBg)
                .clickable(enabled = !isDecoding, onClick = onTogglePlay),
            contentAlignment = Alignment.Center,
        ) {
            when {
                isPreparing || downloadProgress != null || isDecoding -> {
                    VoiceLoadingRing(
                        tint = buttonIconTint,
                        modifier = Modifier.size(20.dp),
                    )
                }
                isPlaying -> {
                    VoicePauseBarsIcon(
                        tint = buttonIconTint,
                        modifier = Modifier.size(16.dp),
                    )
                }
                else -> {
                    VoicePlayTriangleIcon(
                        tint = buttonIconTint,
                        modifier = Modifier
                            .padding(start = 2.dp)
                            .size(16.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(
            modifier = Modifier.width(waveformWidthDp),
        ) {
            VoiceWaveformSeekBar(
                waveform = effectiveWaveform,
                progress = displayedProgress,
                playedColor = playedColor,
                unplayedColor = unplayedColor,
                isLoading = isDecoding || isPreparing || downloadProgress != null,
                enabled = !isDecoding,
                onScrubbingProgress = { scrubFraction = it },
                onSeek = onSeek,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(3.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = durationText,
                    fontSize = 11.5.sp,
                    color = fgColor.copy(alpha = 0.85f),
                    maxLines = 1,
                )
                if (showUnplayedDot) {
                    Spacer(modifier = Modifier.width(5.dp))
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(playedColor),
                    )
                }
                if (showInlineTimestamp && inlineTimestampContent != null) {
                    Spacer(modifier = Modifier.weight(1f))
                    inlineTimestampContent()
                }
            }
        }
    }
}

@Composable
fun VoicePlaybackTopBar(
    senderName: String,
    isPlaying: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    progress: Float,
    playbackSpeed: Float,
    isEarpieceMode: Boolean,
    backdrop: LayerBackdrop? = null,
    onTogglePlayPause: () -> Unit,
    onCycleSpeed: () -> Unit,
    onJumpToMessage: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val speedObj = VoicePlaybackSpeed.fromRate(playbackSpeed)
    val posText = VoiceWaveformCodec.formatVoiceDuration(currentPositionMs)
    val durText = VoiceWaveformCodec.formatVoiceDuration(durationMs)
    val pillShape = RoundedCornerShape(18.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .glassPillSurface(
                shape = pillShape,
                backdrop = backdrop,
            )
            .clip(pillShape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clickable(onClick = onJumpToMessage)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f))
                    .clickable(onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center,
            ) {
                if (isPlaying) {
                    VoicePauseBarsIcon(tint = MiuixTheme.colorScheme.primary, modifier = Modifier.size(12.dp))
                } else {
                    VoicePlayTriangleIcon(
                        tint = MiuixTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(start = 1.5.dp)
                            .size(12.dp),
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = senderName.ifBlank { "语音消息" },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append("语音消息 · ")
                        append(posText)
                        append(" / ")
                        append(durText)
                        if (isEarpieceMode) append(" · 听筒")
                    },
                    fontSize = 10.5.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    maxLines = 1,
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (speedObj != VoicePlaybackSpeed.X1) MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)
                        else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                    )
                    .border(
                        0.6.dp,
                        if (speedObj != VoicePlaybackSpeed.X1) MiuixTheme.colorScheme.primary.copy(alpha = 0.45f)
                        else MiuixTheme.colorScheme.outline.copy(alpha = 0.25f),
                        RoundedCornerShape(8.dp),
                    )
                    .clickable(onClick = onCycleSpeed)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = speedObj.label,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (speedObj != VoicePlaybackSpeed.X1) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                )
            }

            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.Close,
                    contentDescription = "关闭语音播放",
                    tint = MiuixTheme.colorScheme.onBackgroundVariant,
                    modifier = Modifier.size(15.dp),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        ) {
            Box(
                modifier = Modifier
                    .height(2.dp)
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .background(MiuixTheme.colorScheme.primary),
            )
        }
    }
}

@Composable
fun VoiceRecordingLiveWaveform(
    amplitudes: List<Float>,
    barColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.height(22.dp)) {
        val barWidthPx = 2.dp.toPx()
        val pitchPx = 3.5.dp.toPx()
        val maxBars = (size.width / pitchPx).toInt().coerceAtLeast(1)
        val centerY = size.height / 2f
        val maxHalfSpan = (size.height * 0.44f).coerceAtLeast(barWidthPx)
        val slice = if (amplitudes.size > maxBars) amplitudes.takeLast(maxBars) else amplitudes
        val offsetBars = maxBars - slice.size
        for (i in 0 until maxBars) {
            val x = i * pitchPx
            val amp = if (i < offsetBars) 0f else slice[i - offsetBars].coerceIn(0f, 1f)
            if (amp <= 0.02f) {
                val r = barWidthPx / 2f
                drawCircle(
                    color = barColor.copy(alpha = 0.45f),
                    radius = r,
                    center = Offset(x + r, centerY),
                )
            } else {
                val h = (barWidthPx + amp * (maxHalfSpan * 2f - barWidthPx)).coerceAtMost(size.height)
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, centerY - h / 2f),
                    size = Size(barWidthPx, h),
                    cornerRadius = CornerRadius(barWidthPx / 2f, barWidthPx / 2f),
                )
            }
        }
    }
}

@Composable
fun VoiceMicHoldOverlay(
    amplitude: Float,
    dragUpFraction: Float,
    backdrop: LayerBackdrop?,
    cancelHighlight: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val primary = MiuixTheme.colorScheme.primary
    val onPrimary = MiuixTheme.colorScheme.onPrimary
    val cancelRed = Color(0xFFEF4444)
    val lockOffsetDp = (-68f + (dragUpFraction.coerceIn(0f, 1f) * 14f)).dp

    Box(
        modifier = modifier.size(46.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (!cancelHighlight) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(0, lockOffsetDp.roundToPx()) }
                    .size(width = 36.dp, height = 46.dp)
                    .glassPillSurface(
                        shape = RoundedCornerShape(18.dp),
                        backdrop = backdrop,
                    )
                    .clip(RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    VoiceLockIcon(
                        tint = primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "↑",
                        fontSize = 10.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                }
            }
        }

        val haloSize = 46.dp + (amplitude.coerceIn(0f, 1f) * 26f).dp
        val activeCircleColor = if (cancelHighlight) cancelRed else primary
        Box(
            modifier = Modifier
                .size(haloSize)
                .clip(CircleShape)
                .background(activeCircleColor.copy(alpha = 0.24f)),
        )
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(activeCircleColor),
            contentAlignment = Alignment.Center,
        ) {
            if (cancelHighlight) {
                VoiceTrashIcon(tint = Color.White, modifier = Modifier.size(22.dp))
            } else {
                VoiceMicIcon(tint = onPrimary, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
fun VoiceLoadingRing(
    tint: Color,
    modifier: Modifier = Modifier.size(20.dp),
) {
    val transition = rememberInfiniteTransition(label = "android_voice_ring")
    val startAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "android_voice_ring_angle",
    )
    Canvas(modifier = modifier) {
        drawArc(
            color = tint,
            startAngle = startAngle,
            sweepAngle = 260f,
            useCenter = false,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

@Composable
fun VoicePlayTriangleIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(16.dp),
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.16f, h * 0.10f)
            lineTo(w * 0.90f, h * 0.50f)
            lineTo(w * 0.16f, h * 0.90f)
            close()
        }
        drawPath(path = path, color = tint)
    }
}

@Composable
fun VoicePauseBarsIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(16.dp),
) {
    Canvas(modifier = modifier) {
        val barW = (size.width * 0.25f).coerceAtLeast(2.dp.toPx())
        val barH = size.height * 0.78f
        val top = (size.height - barH) / 2f
        val leftX = size.width * 0.20f
        val rightX = size.width * 0.55f
        val radius = CornerRadius(barW / 2f, barW / 2f)
        drawRoundRect(
            color = tint,
            topLeft = Offset(leftX, top),
            size = Size(barW, barH),
            cornerRadius = radius,
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(rightX, top),
            size = Size(barW, barH),
            cornerRadius = radius,
        )
    }
}

@Composable
fun VoiceMicIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(20.dp),
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = (w * 0.095f).coerceAtLeast(1.5.dp.toPx())
        val capW = w * 0.34f
        val capH = h * 0.48f
        val capLeft = (w - capW) / 2f
        val capTop = h * 0.10f
        drawRoundRect(
            color = tint,
            topLeft = Offset(capLeft, capTop),
            size = Size(capW, capH),
            cornerRadius = CornerRadius(capW / 2f, capW / 2f),
            style = Stroke(width = stroke),
        )
        val arcW = w * 0.58f
        val arcH = h * 0.44f
        drawArc(
            color = tint,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset((w - arcW) / 2f, h * 0.28f),
            size = Size(arcW, arcH),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawLine(
            color = tint,
            start = Offset(w / 2f, h * 0.72f),
            end = Offset(w / 2f, h * 0.88f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.32f, h * 0.88f),
            end = Offset(w * 0.68f, h * 0.88f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun VoiceLockIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(16.dp),
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = (w * 0.10f).coerceAtLeast(1.4.dp.toPx())
        val shackleW = w * 0.46f
        val shackleH = h * 0.38f
        drawArc(
            color = tint,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset((w - shackleW) / 2f, h * 0.12f),
            size = Size(shackleW, shackleH),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        val bodyW = w * 0.66f
        val bodyH = h * 0.44f
        drawRoundRect(
            color = tint,
            topLeft = Offset((w - bodyW) / 2f, h * 0.44f),
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
            style = Stroke(width = stroke, join = StrokeJoin.Round),
        )
    }
}

@Composable
fun VoiceTrashIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(18.dp),
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = (w * 0.095f).coerceAtLeast(1.4.dp.toPx())
        drawLine(
            color = tint,
            start = Offset(w * 0.18f, h * 0.28f),
            end = Offset(w * 0.82f, h * 0.28f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.38f, h * 0.16f),
            end = Offset(w * 0.62f, h * 0.16f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        val bodyPath = Path().apply {
            moveTo(w * 0.26f, h * 0.30f)
            lineTo(w * 0.32f, h * 0.84f)
            lineTo(w * 0.68f, h * 0.84f)
            lineTo(w * 0.74f, h * 0.30f)
        }
        drawPath(
            path = bodyPath,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}
