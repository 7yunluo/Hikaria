// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.ContactAlphabetIndex
import kotlin.math.roundToInt

fun resolveIndexSlotFromOffset(
    offsetY: Float,
    containerHeight: Float,
    slotCount: Int,
): Int {
    if (slotCount <= 0 || containerHeight <= 0f) return -1
    return ((offsetY / containerHeight) * slotCount).toInt().coerceIn(0, slotCount - 1)
}

fun resolveVisibleIndexLetters(
    allLetters: List<String>,
    availableLetters: Set<String>,
    maxHeightPx: Float,
    minSlotHeightPx: Float,
): List<String> {
    if (allLetters.isEmpty()) return emptyList()
    if (minSlotHeightPx <= 0f || maxHeightPx >= allLetters.size * minSlotHeightPx) {
        return allLetters
    }
    return allLetters.filter { it in availableLetters }.ifEmpty { allLetters }
}

@Immutable
data class AlphabetIndexBarColors(
    val activeTextColor: Color,
    val activeBackgroundColor: Color,
    val availableTextColor: Color,
    val unavailableTextColor: Color,
    val hoveredBackgroundColor: Color,
    val trackBackgroundColor: Color,
    val trackBorderColor: Color,
    val previewBackgroundColor: Color,
    val previewBorderColor: Color,
    val previewTextColor: Color,
)

@Composable
fun AlphabetIndexBar(
    availableLetters: Set<String>,
    activeLetter: String?,
    colors: AlphabetIndexBarColors,
    onSelectLetter: (String) -> Unit,
    modifier: Modifier = Modifier,
    allLetters: List<String> = ContactAlphabetIndex.ALL_LETTERS,
    barWidth: Dp = 20.dp,
    touchWidth: Dp = 26.dp,
    showPreviewBubble: Boolean = true,
    enableHaptics: Boolean = true,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val railVerticalPadDp = 4.dp
    val railVerticalPadPx = with(density) { railVerticalPadDp.toPx() }
    val minSlotHeightPx = with(density) { 11.dp.toPx() }
    val previewSizeDp = 46.dp
    val previewSizePx = with(density) { previewSizeDp.toPx() }
    val previewGapPx = with(density) { 10.dp.toPx() }
    val touchWidthPx = with(density) { touchWidth.toPx() }

    BoxWithConstraints(
        modifier = modifier.width(touchWidth),
        contentAlignment = Alignment.CenterEnd,
    ) {
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val displayedLetters = remember(allLetters, availableLetters, maxHeightPx, minSlotHeightPx, railVerticalPadPx) {
            resolveVisibleIndexLetters(
                allLetters = allLetters,
                availableLetters = availableLetters,
                maxHeightPx = (maxHeightPx - railVerticalPadPx * 2f).coerceAtLeast(0f),
                minSlotHeightPx = minSlotHeightPx,
            )
        }
        val availableHeightDp = (maxHeight - railVerticalPadDp * 2).coerceAtLeast(16.dp)
        val slotHeightDp = if (displayedLetters.isEmpty()) {
            14.dp
        } else {
            (availableHeightDp / displayedLetters.size).coerceIn(11.dp, 17.dp)
        }
        val letterFontSize = if (slotHeightDp < 13.dp) 9.sp else 10.sp

        val currentDisplayedLetters by rememberUpdatedState(displayedLetters)
        val currentOnSelectLetter by rememberUpdatedState(onSelectLetter)
        val currentEnableHaptics by rememberUpdatedState(enableHaptics)

        var railHeightPx by remember { mutableFloatStateOf(0f) }
        var isScrubbing by remember { mutableStateOf(false) }
        var scrubbedLetter by remember { mutableStateOf<String?>(null) }
        var scrubbedSlotIndex by remember { mutableIntStateOf(-1) }
        var hoveredSlotIndex by remember { mutableIntStateOf(-1) }
        var lastPreviewLetter by remember { mutableStateOf("A") }

        fun slotForY(y: Float): Int {
            val contentHeight = (railHeightPx - railVerticalPadPx * 2f).coerceAtLeast(1f)
            return resolveIndexSlotFromOffset(
                offsetY = y - railVerticalPadPx,
                containerHeight = contentHeight,
                slotCount = currentDisplayedLetters.size,
            )
        }

        val previewAlpha by animateFloatAsState(
            targetValue = if (showPreviewBubble && isScrubbing && scrubbedLetter != null) 1f else 0f,
            animationSpec = tween(durationMillis = if (isScrubbing) 80 else 150),
            label = "alphabetPreviewAlpha",
        )
        val previewScale by animateFloatAsState(
            targetValue = if (showPreviewBubble && isScrubbing && scrubbedLetter != null) 1f else 0.85f,
            animationSpec = tween(durationMillis = if (isScrubbing) 100 else 150),
            label = "alphabetPreviewScale",
        )

        val effectiveActiveLetter = if (isScrubbing && scrubbedLetter != null) {
            scrubbedLetter
        } else {
            activeLetter
        }

        Box(
            modifier = Modifier.width(touchWidth),
            contentAlignment = Alignment.CenterEnd,
        ) {
            val railShape = RoundedCornerShape(percent = 50)
            Box(
                modifier = Modifier
                    .width(touchWidth)
                    .onSizeChanged { railHeightPx = it.height.toFloat() }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            isScrubbing = true
                            var lastDispatched: String? = null

                            fun dispatchAtY(y: Float) {
                                val letters = currentDisplayedLetters
                                val slot = slotForY(y)
                                if (slot in letters.indices) {
                                    scrubbedSlotIndex = slot
                                    val letter = letters[slot]
                                    scrubbedLetter = letter
                                    lastPreviewLetter = letter
                                    if (letter != lastDispatched) {
                                        lastDispatched = letter
                                        currentOnSelectLetter(letter)
                                        if (currentEnableHaptics) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                }
                            }

                            dispatchAtY(down.position.y)
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                    if (change == null || !change.pressed) {
                                        change?.consume()
                                        break
                                    }
                                    change.consume()
                                    dispatchAtY(change.position.y)
                                }
                            } finally {
                                isScrubbing = false
                                scrubbedLetter = null
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                when (event.type) {
                                    PointerEventType.Move, PointerEventType.Enter -> {
                                        val pos = event.changes.firstOrNull()?.position
                                        hoveredSlotIndex = if (pos != null) slotForY(pos.y) else -1
                                    }
                                    PointerEventType.Exit -> {
                                        hoveredSlotIndex = -1
                                    }
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.CenterEnd,
            ) {
                Column(
                    modifier = Modifier
                        .width(barWidth)
                        .clip(railShape)
                        .background(colors.trackBackgroundColor, railShape)
                        .then(
                            if (colors.trackBorderColor.alpha > 0.005f) {
                                Modifier.border(0.75.dp, colors.trackBorderColor, railShape)
                            } else {
                                Modifier
                            },
                        )
                        .padding(vertical = railVerticalPadDp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    displayedLetters.forEachIndexed { index, letter ->
                        val isAvailable = letter in availableLetters
                        val isActive = letter == effectiveActiveLetter
                        val isHovered = !isScrubbing && index == hoveredSlotIndex && isAvailable
                        val pillSize = (barWidth - 4.dp).coerceAtMost(slotHeightDp).coerceAtLeast(11.dp)

                        val slotTextColor = when {
                            isActive -> colors.activeTextColor
                            isAvailable -> colors.availableTextColor
                            else -> colors.unavailableTextColor
                        }
                        val slotBgColor = when {
                            isActive -> colors.activeBackgroundColor
                            isHovered -> colors.hoveredBackgroundColor
                            else -> Color.Transparent
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(slotHeightDp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(pillSize)
                                    .clip(CircleShape)
                                    .background(slotBgColor, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                BasicText(
                                    text = letter,
                                    style = TextStyle(
                                        color = slotTextColor,
                                        fontSize = letterFontSize,
                                        fontWeight = if (isActive || isAvailable) FontWeight.SemiBold else FontWeight.Normal,
                                        textAlign = TextAlign.Center,
                                    ),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            if (showPreviewBubble && previewAlpha > 0.005f && displayedLetters.isNotEmpty()) {
                val count = displayedLetters.size.coerceAtLeast(1)
                val slotCenterY = if (scrubbedSlotIndex in displayedLetters.indices && railHeightPx > 0f) {
                    val contentHeight = (railHeightPx - railVerticalPadPx * 2f).coerceAtLeast(1f)
                    val slotPx = contentHeight / count
                    railVerticalPadPx + (scrubbedSlotIndex + 0.5f) * slotPx
                } else {
                    railHeightPx * 0.5f
                }
                val maxTop = (railHeightPx - previewSizePx).coerceAtLeast(0f)
                val bubbleTopPx = (slotCenterY - previewSizePx * 0.5f).coerceIn(0f, maxTop).roundToInt()

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .wrapContentSize(align = Alignment.TopEnd, unbounded = true)
                        .offset {
                            IntOffset(
                                x = -(touchWidthPx + previewGapPx).roundToInt(),
                                y = bubbleTopPx,
                            )
                        }
                        .requiredSize(previewSizeDp)
                        .graphicsLayer {
                            alpha = previewAlpha
                            scaleX = previewScale
                            scaleY = previewScale
                        }
                        .shadow(elevation = 6.dp, shape = CircleShape)
                        .clip(CircleShape)
                        .background(colors.previewBackgroundColor, CircleShape)
                        .then(
                            if (colors.previewBorderColor.alpha > 0.005f) {
                                Modifier.border(1.dp, colors.previewBorderColor, CircleShape)
                            } else {
                                Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = scrubbedLetter ?: lastPreviewLetter,
                        style = TextStyle(
                            color = colors.previewTextColor,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
