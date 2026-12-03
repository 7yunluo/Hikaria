// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import android.content.Context
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.airbnb.lottie.LottieComposition
import com.airbnb.lottie.LottieCompositionFactory
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.rememberLottieAnimatable
import im.yunluo7.hikaria.protocol.AnimatedEmojiCatalog
import im.yunluo7.hikaria.ui.theme.LocalAnimationsActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import java.util.zip.GZIPInputStream

private val androidAnimatedEmojiCache = LruCache<String, LottieComposition>(96)

internal fun clearAnimatedEmojiCache() {
    androidAnimatedEmojiCache.evictAll()
}

private fun readAndroidAnimatedEmojiJson(
    context: Context,
    codepoint: String,
): String? {
    // Android AAPT2 strips ".gz" and decompresses .json.gz assets into .json at APK packaging time.
    val plainPath = "animated_emoji/$codepoint.json"
    val gzPath = AnimatedEmojiCatalog.assetPath(codepoint)
    val bytes = runCatching { context.assets.open(plainPath).use { it.readBytes() } }.getOrNull()
        ?: runCatching { context.assets.open(gzPath).use { it.readBytes() } }.getOrNull()
        ?: return null
    return if (bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) {
        GZIPInputStream(bytes.inputStream()).use { gz ->
            gz.bufferedReader(Charsets.UTF_8).readText()
        }
    } else {
        bytes.toString(Charsets.UTF_8)
    }
}

internal fun loadAndroidAnimatedEmojiComposition(
    context: Context,
    codepoint: String,
): LottieComposition? {
    androidAnimatedEmojiCache.get(codepoint)?.let { return it }
    val json = readAndroidAnimatedEmojiJson(context, codepoint) ?: return null
    val composition = runCatching {
        LottieCompositionFactory.fromJsonStringSync(json, "uemoji_$codepoint").value
    }.getOrNull() ?: return null
    androidAnimatedEmojiCache.put(codepoint, composition)
    return composition
}

@Composable
internal fun AnimatedEmojiLottie(
    codepoint: String,
    fallbackEmoji: String,
    modifier: Modifier = Modifier,
    fallbackFontSizeSp: Float = 20f,
    replayToken: Int = 0,
    maxIterations: Int = 2,
) {
    val context = LocalContext.current
    val animationsActive = LocalAnimationsActive.current
    var composition by remember(codepoint) {
        mutableStateOf(androidAnimatedEmojiCache.get(codepoint))
    }

    LaunchedEffect(context, codepoint) {
        if (composition == null) {
            composition = withContext(Dispatchers.IO) {
                loadAndroidAnimatedEmojiComposition(context, codepoint)
            }
        }
    }

    val comp = composition
    if (comp != null) {
        val animatable = rememberLottieAnimatable()
        var settledReplayToken by remember(comp) { mutableIntStateOf(-1) }
        val shouldPlay = animationsActive && settledReplayToken != replayToken
        LaunchedEffect(comp, replayToken, shouldPlay) {
            if (!shouldPlay) return@LaunchedEffect
            try {
                animatable.animate(
                    composition = comp,
                    iterations = maxIterations.coerceAtLeast(1),
                    initialProgress = 0f,
                )
                settledReplayToken = replayToken
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            }
        }
        LottieAnimation(
            composition = comp,
            progress = { animatable.progress },
            contentScale = ContentScale.Fit,
            modifier = modifier,
        )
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun InteractiveAnimatedEmoji(
    codepoint: String,
    fallbackEmoji: String,
    sizeDp: Dp,
    interactive: Boolean,
    onLongClick: () -> Unit,
    onPassiveClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var replayToken by remember(codepoint) { mutableIntStateOf(0) }
    val scale = remember(codepoint) { Animatable(1f) }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    Box(
        modifier = modifier
            .size(sizeDp)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    if (interactive) {
                        replayToken += 1
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        scope.launch {
                            scale.snapTo(1.15f)
                            scale.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                            )
                        }
                    } else {
                        onPassiveClick()
                    }
                },
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedEmojiLottie(
            codepoint = codepoint,
            fallbackEmoji = fallbackEmoji,
            fallbackFontSizeSp = (sizeDp.value * 0.72f).coerceAtLeast(16f),
            replayToken = replayToken,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
