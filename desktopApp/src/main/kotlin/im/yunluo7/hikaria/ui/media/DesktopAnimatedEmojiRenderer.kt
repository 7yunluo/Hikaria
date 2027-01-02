// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.layout.onLayoutRectChanged
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.platform.LocalWindowHibernating
import im.yunluo7.hikaria.protocol.AnimatedEmojiCatalog
import im.yunluo7.hikaria.ui.chat.LocalChatScrollMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import java.util.zip.GZIPInputStream
import kotlin.math.roundToLong

private val desktopAnimatedEmojiJsonCache = ByteBudgetLruCache<String, ByteArray>(
    maxBytes = 2L * 1024L * 1024L,
    maxEntries = 32,
) { it.size.toLong() }

internal fun clearDesktopAnimatedEmojiCache() {
    desktopAnimatedEmojiJsonCache.clear()
}

internal fun loadBundledAnimatedEmojiJsonBytes(codepoint: String): ByteArray? {
    desktopAnimatedEmojiJsonCache.get(codepoint)?.let { return it }
    val assetPath = AnimatedEmojiCatalog.assetPath(codepoint)
    val stream = DesktopImageLoaderHolder::class.java.getResourceAsStream("/$assetPath") ?: return null
    val decoded = runCatching {
        stream.use { raw ->
            GZIPInputStream(raw).use { gz -> gz.readBytes() }
        }
    }.getOrNull() ?: return null
    desktopAnimatedEmojiJsonCache.put(codepoint, decoded)
    return decoded
}

@Composable
fun DesktopAnimatedEmojiView(
    codepoint: String,
    fallbackEmoji: String,
    modifier: Modifier = Modifier,
    fallbackFontSizeSp: Float = 20f,
    replayToken: Int = 0,
    playing: Boolean = true,
) {
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val isHibernating = LocalWindowHibernating.current
    val scrollMotion = LocalChatScrollMotion.current
    var isVisibleOnScreen by remember { mutableStateOf(true) }
    var offscreenReleased by remember { mutableStateOf(false) }
    LaunchedEffect(isHibernating, isVisibleOnScreen) {
        if (isHibernating) {
            offscreenReleased = true
        } else if (isVisibleOnScreen) {
            offscreenReleased = false
        } else {
            delay(ANIMATION_IDLE_RELEASE_DEBOUNCE_MS)
            offscreenReleased = true
        }
    }
    val leaseEnabled = !isHibernating && !offscreenReleased
    val restingProgress = remember(codepoint) { AnimatedEmojiCatalog.restingProgress(codepoint) }
    val maxLoopProgress = remember(codepoint) { AnimatedEmojiCatalog.maxLoopProgress(codepoint) }
    val poolKey = remember(codepoint) { "aemoji:$codepoint" }
    val lease = remember(poolKey, leaseEnabled) {
        if (leaseEnabled) {
            SkottiePoolLease(poolKey, SkottieAnimationPool.tryAcquireCached(poolKey))
        } else {
            null
        }
    }
    var active by remember(poolKey, lease) { mutableStateOf(lease?.animation) }
    val currentTimeSec = remember(codepoint, replayToken) { mutableFloatStateOf(-1f) }

    LaunchedEffect(poolKey, lease, leaseEnabled, scrollMotion) {
        if (!leaseEnabled || lease == null || lease.animation != null) return@LaunchedEffect
        // Fast-path warm pool hit immediately without waiting for scroll settle!
        SkottieAnimationPool.tryAcquireCached(poolKey)?.let { cached ->
            if (lease.adopt(cached)) {
                active = cached
            }
            return@LaunchedEffect
        }
        scrollMotion?.awaitSettled()
        if (!isActive) return@LaunchedEffect
        val built = SkottieAnimationPool.acquire(poolKey) {
            loadBundledAnimatedEmojiJsonBytes(codepoint)
        }
        if (!isActive) {
            if (built != null) SkottieAnimationPool.release(poolKey, built)
            return@LaunchedEffect
        }
        if (built != null && lease.adopt(built)) {
            active = built
        }
    }

    val shouldPlay = leaseEnabled && playing && active != null && windowFocused && isVisibleOnScreen

    LaunchedEffect(active, replayToken, shouldPlay, scrollMotion, restingProgress, maxLoopProgress) {
        val animation = active ?: return@LaunchedEffect
        if (!shouldPlay) {
            if (!playing || !windowFocused) {
                currentTimeSec.floatValue = -1f
            }
            return@LaunchedEffect
        }
        val dur = (animation.duration * (maxLoopProgress ?: 1f)).coerceAtLeast(0.016f)
        val fps = animation.fPS
        val targetFps = fps.takeIf { it.isFinite() && it in 10f..60f } ?: 30f
        val frameIntervalMs = (1000f / targetFps).roundToLong().coerceAtLeast(16L)
        var resumeOffsetSec = currentTimeSec.floatValue.coerceAtLeast(0f)
        if (scrollMotion?.isScrollingNow == true) {
            scrollMotion.awaitSettled()
        }
        var startNs = System.nanoTime()
        while (isActive) {
            if (scrollMotion?.isScrollingNow == true) {
                scrollMotion.awaitSettled()
                resumeOffsetSec = currentTimeSec.floatValue.coerceAtLeast(0f)
                startNs = System.nanoTime()
            }
            val nowMs = System.nanoTime() / 1_000_000L
            delay(computeAlignedFrameDelayMs(frameIntervalMs, nowMs))
            if (scrollMotion?.isScrollingNow == true) {
                scrollMotion.awaitSettled()
                resumeOffsetSec = currentTimeSec.floatValue.coerceAtLeast(0f)
                startNs = System.nanoTime()
                continue
            }
            val frameNs = System.nanoTime()
            val elapsedSec = resumeOffsetSec + ((frameNs - startNs).coerceAtLeast(0L)) / 1_000_000_000f
            val quantized = quantizeSkottieTimeSec(elapsedSec, dur, fps)
            if (quantized != currentTimeSec.floatValue) {
                currentTimeSec.floatValue = quantized
            }
        }
    }

    val visibilityModifier = modifier.onLayoutRectChanged(
        throttleMillis = 120L,
        debounceMillis = 120L,
    ) { bounds ->
        val visible = bounds.fractionVisibleInWindow() > 0f
        if (isVisibleOnScreen != visible) {
            isVisibleOnScreen = visible
        }
    }
    val currentActive = active
    if (currentActive != null) {
        Canvas(modifier = visibilityModifier) {
            // Read currentTimeSec inside draw scope so animation frames skip recomposition.
            val rawT = currentTimeSec.floatValue
            val t = if (rawT >= 0f) {
                rawT
            } else {
                computeSkottieRestingTimeSec(currentActive, restingProgress)
            }
            drawIntoCanvas { composeCanvas ->
                renderSkottieAspectFit(
                    animation = currentActive,
                    skiaCanvas = composeCanvas.skiaCanvas,
                    dstWidth = size.width,
                    dstHeight = size.height,
                    timeSec = t,
                )
            }
        }
    } else {
        Box(
            modifier = visibilityModifier,
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = fallbackEmoji,
                fontSize = fallbackFontSizeSp.sp,
            )
        }
    }
}

@Composable
fun DesktopInteractiveAnimatedEmoji(
    codepoint: String,
    fallbackEmoji: String,
    sizeDp: Dp,
    interactive: Boolean,
    modifier: Modifier = Modifier,
) {
    var replayToken by remember(codepoint) { mutableIntStateOf(0) }
    val scale = remember(codepoint) { Animatable(1f) }
    val scope = rememberCoroutineScope()

    Box(
        modifier = modifier
            .size(sizeDp)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clickable(
                enabled = interactive,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                replayToken += 1
                scope.launch {
                    scale.snapTo(1.14f)
                    scale.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        DesktopAnimatedEmojiView(
            codepoint = codepoint,
            fallbackEmoji = fallbackEmoji,
            fallbackFontSizeSp = (sizeDp.value * 0.72f).coerceAtLeast(16f),
            replayToken = replayToken,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
