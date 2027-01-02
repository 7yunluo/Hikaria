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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.airbnb.lottie.LottieComposition
import com.airbnb.lottie.LottieCompositionFactory
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieClipSpec
import com.airbnb.lottie.compose.rememberLottieAnimatable
import im.yunluo7.hikaria.protocol.AnimatedEmojiCatalog
import im.yunluo7.hikaria.ui.theme.LocalAnimationsActive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

private sealed interface AnimatedEmojiLoadOutcome {
    data class Done(val composition: LottieComposition?) : AnimatedEmojiLoadOutcome
    data object Cancelled : AnimatedEmojiLoadOutcome
}

private val androidAnimatedEmojiCache = LruCache<String, LottieComposition>(36)
private val missingAnimatedEmojiCodepoints = ConcurrentHashMap.newKeySet<String>()
private val inFlightAnimatedEmojiLoads = ConcurrentHashMap<String, CompletableDeferred<AnimatedEmojiLoadOutcome>>()
private val EmojiBounceSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioMediumBouncy,
    stiffness = Spring.StiffnessMedium,
)

internal fun clearAnimatedEmojiCache() {
    androidAnimatedEmojiCache.evictAll()
    missingAnimatedEmojiCodepoints.clear()
}

internal fun trimAnimatedEmojiCache(aggressive: Boolean) {
    if (aggressive) {
        clearAnimatedEmojiCache()
    } else {
        androidAnimatedEmojiCache.trimToSize(12)
    }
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
    if (missingAnimatedEmojiCodepoints.contains(codepoint)) return null
    val json = readAndroidAnimatedEmojiJson(context, codepoint)
    if (json == null) {
        if (missingAnimatedEmojiCodepoints.size < 512) {
            missingAnimatedEmojiCodepoints.add(codepoint)
        }
        return null
    }
    val composition = runCatching {
        // Pass null cacheKey so Lottie does not double-cache in its internal static LottieCompositionCache.
        LottieCompositionFactory.fromJsonStringSync(json, null).value
    }.getOrNull()
    if (composition == null) {
        if (missingAnimatedEmojiCodepoints.size < 512) {
            missingAnimatedEmojiCodepoints.add(codepoint)
        }
        return null
    }
    androidAnimatedEmojiCache.put(codepoint, composition)
    return composition
}

private suspend fun loadAndroidAnimatedEmojiCompositionDedup(
    context: Context,
    codepoint: String,
): LottieComposition? {
    while (true) {
        androidAnimatedEmojiCache.get(codepoint)?.let { return it }
        if (missingAnimatedEmojiCodepoints.contains(codepoint)) return null
        val created = CompletableDeferred<AnimatedEmojiLoadOutcome>()
        val existing = inFlightAnimatedEmojiLoads.putIfAbsent(codepoint, created)
        if (existing != null) {
            when (val outcome = existing.await()) {
                is AnimatedEmojiLoadOutcome.Done -> return outcome.composition
                AnimatedEmojiLoadOutcome.Cancelled -> continue
            }
        }
        return try {
            val loaded = withContext(Dispatchers.IO) {
                loadAndroidAnimatedEmojiComposition(context.applicationContext, codepoint)
            }
            created.complete(AnimatedEmojiLoadOutcome.Done(loaded))
            loaded
        } catch (ce: CancellationException) {
            inFlightAnimatedEmojiLoads.remove(codepoint, created)
            created.complete(AnimatedEmojiLoadOutcome.Cancelled)
            throw ce
        } catch (_: Throwable) {
            created.complete(AnimatedEmojiLoadOutcome.Done(null))
            null
        } finally {
            inFlightAnimatedEmojiLoads.remove(codepoint, created)
        }
    }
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
    val lifecycleOwner = LocalLifecycleOwner.current
    val animationsActive = LocalAnimationsActive.current
    var lifecycleStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> lifecycleStarted = true
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> lifecycleStarted = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var composition by remember(codepoint) {
        mutableStateOf(androidAnimatedEmojiCache.get(codepoint))
    }

    LaunchedEffect(context, codepoint) {
        if (composition == null) {
            composition = loadAndroidAnimatedEmojiCompositionDedup(context, codepoint)
        }
    }

    val playbackPlan = remember(codepoint, maxIterations) {
        AnimatedEmojiCatalog.playbackPlan(codepoint, maxIterations)
    }

    val comp = composition
    if (comp != null) {
        val animatable = rememberLottieAnimatable()
        var settledReplayToken by remember(comp) { mutableIntStateOf(-1) }
        val shouldPlay = animationsActive && lifecycleStarted && settledReplayToken != replayToken
        LaunchedEffect(comp, replayToken, shouldPlay, playbackPlan) {
            if (!shouldPlay) {
                if (settledReplayToken != replayToken) {
                    animatable.snapTo(
                        composition = comp,
                        progress = playbackPlan.restingProgress,
                        resetLastFrameNanos = true,
                    )
                }
                return@LaunchedEffect
            }
            val loopClipSpec = playbackPlan.fullLoopMaxProgress?.let { maxProgress ->
                LottieClipSpec.Progress(min = 0f, max = maxProgress)
            }
            if (playbackPlan.fullLoopIterations > 0) {
                animatable.animate(
                    composition = comp,
                    iterations = playbackPlan.fullLoopIterations,
                    initialProgress = 0f,
                    clipSpec = loopClipSpec,
                )
            }
            val settleEnd = playbackPlan.settlePassEndProgress
            if (settleEnd != null) {
                animatable.animate(
                    composition = comp,
                    iterations = 1,
                    initialProgress = 0f,
                    clipSpec = LottieClipSpec.Progress(min = 0f, max = settleEnd),
                )
            }
            if (animatable.composition !== comp || animatable.progress != playbackPlan.restingProgress) {
                animatable.snapTo(
                    composition = comp,
                    progress = playbackPlan.restingProgress,
                    resetLastFrameNanos = true,
                )
            }
            settledReplayToken = replayToken
        }
        LottieAnimation(
            composition = comp,
            progress = {
                if (animatable.composition === comp) {
                    animatable.progress
                } else {
                    playbackPlan.restingProgress
                }
            },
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
    val interactionSource = remember { MutableInteractionSource() }
    val currentInteractive by rememberUpdatedState(interactive)
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    val currentOnPassiveClick by rememberUpdatedState(onPassiveClick)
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
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    if (currentInteractive) {
                        replayToken += 1
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        scope.launch {
                            scale.snapTo(1.15f)
                            scale.animateTo(
                                targetValue = 1f,
                                animationSpec = EmojiBounceSpring,
                            )
                        }
                    } else {
                        currentOnPassiveClick()
                    }
                },
                onLongClick = { currentOnLongClick() },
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
