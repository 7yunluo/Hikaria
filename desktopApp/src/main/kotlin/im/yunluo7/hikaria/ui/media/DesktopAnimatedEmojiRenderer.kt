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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.protocol.AnimatedEmojiCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.skottie.Animation
import top.yukonga.miuix.kmp.basic.Text
import java.util.zip.GZIPInputStream

private val desktopAnimatedEmojiJsonCache = ByteBudgetLruCache<String, ByteArray>(
    maxBytes = 16L * 1024L * 1024L,
    maxEntries = 128,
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
) {
    var anim by remember(codepoint) { mutableStateOf<Animation?>(null) }
    val currentTimeSec = remember(codepoint, replayToken) { mutableFloatStateOf(0f) }

    DisposableEffect(anim) {
        val owned = anim
        onDispose { owned?.close() }
    }

    LaunchedEffect(codepoint) {
        anim = null
        val bytes = withContext(Dispatchers.IO) {
            loadBundledAnimatedEmojiJsonBytes(codepoint)
        } ?: return@LaunchedEffect
        val built = withContext(Dispatchers.Default) {
            parseSkottieAnimation(bytes)
        }
        if (!isActive) {
            built?.close()
            return@LaunchedEffect
        }
        anim = built
    }

    LaunchedEffect(anim, replayToken) {
        val active = anim ?: return@LaunchedEffect
        currentTimeSec.floatValue = 0f
        val dur = active.duration.coerceAtLeast(0.016f)
        val startNs = withFrameNanos { it }
        while (isActive) {
            val frameNs = withFrameNanos { it }
            val elapsedSec = ((frameNs - startNs).coerceAtLeast(0L)) / 1_000_000_000f
            currentTimeSec.floatValue = elapsedSec % dur
        }
    }

    val active = anim
    if (active != null) {
        Canvas(modifier = modifier) {
            // Read currentTimeSec inside draw scope so animation frames skip recomposition.
            val t = currentTimeSec.floatValue
            drawIntoCanvas { composeCanvas ->
                val skiaCanvas = composeCanvas.skiaCanvas
                val dst = computeAspectFitRect(active.width, active.height, size.width, size.height)
                skiaCanvas.save()
                try {
                    active.seekFrameTime(t)
                    active.render(skiaCanvas, dst)
                } finally {
                    skiaCanvas.restore()
                }
            }
        }
    } else {
        Box(
            modifier = modifier,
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
