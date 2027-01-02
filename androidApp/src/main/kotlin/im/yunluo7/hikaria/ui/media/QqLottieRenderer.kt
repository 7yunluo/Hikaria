// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import android.content.Context
import android.util.LruCache
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Scale
import com.airbnb.lottie.LottieComposition
import com.airbnb.lottie.LottieCompositionFactory
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieClipSpec
import com.airbnb.lottie.compose.rememberLottieAnimatable
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.ui.theme.LocalAnimationsActive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

private sealed interface SuperEmojiLottieLoadOutcome {
    data class Done(val composition: LottieComposition?) : SuperEmojiLottieLoadOutcome
    data object Cancelled : SuperEmojiLottieLoadOutcome
}

private val superEmojiLottieCache = LruCache<String, LottieComposition>(16)
private val missingSuperEmojiPaths = ConcurrentHashMap.newKeySet<String>()
private val inFlightSuperEmojiLoads = ConcurrentHashMap<String, CompletableDeferred<SuperEmojiLottieLoadOutcome>>()

internal fun clearQqLottieCache() {
    superEmojiLottieCache.evictAll()
    missingSuperEmojiPaths.clear()
}

internal fun trimQqLottieCache(aggressive: Boolean) {
    if (aggressive) {
        clearQqLottieCache()
    } else {
        superEmojiLottieCache.trimToSize(8)
    }
}

internal fun loadAndroidLottieComposition(
    context: Context,
    assetPath: String,
): LottieComposition? {
    superEmojiLottieCache.get(assetPath)?.let { return it }
    if (missingSuperEmojiPaths.contains(assetPath)) return null
    val comp = runCatching {
        val json = context.assets.open(assetPath).use { raw ->
            GZIPInputStream(raw).use { gz ->
                gz.bufferedReader(Charsets.UTF_8).readText()
            }
        }
        // Pass null cacheKey so Lottie does not double-cache in its internal static LottieCompositionCache.
        LottieCompositionFactory.fromJsonStringSync(json, null).value
    }.getOrNull()
    if (comp != null) {
        superEmojiLottieCache.put(assetPath, comp)
    } else if (missingSuperEmojiPaths.size < 256) {
        missingSuperEmojiPaths.add(assetPath)
    }
    return comp
}

private suspend fun loadAndroidLottieCompositionDedup(
    context: Context,
    assetPath: String,
): LottieComposition? {
    while (true) {
        superEmojiLottieCache.get(assetPath)?.let { return it }
        if (missingSuperEmojiPaths.contains(assetPath)) return null
        val created = CompletableDeferred<SuperEmojiLottieLoadOutcome>()
        val existing = inFlightSuperEmojiLoads.putIfAbsent(assetPath, created)
        if (existing != null) {
            when (val outcome = existing.await()) {
                is SuperEmojiLottieLoadOutcome.Done -> return outcome.composition
                SuperEmojiLottieLoadOutcome.Cancelled -> continue
            }
        }
        return try {
            val loaded = withContext(Dispatchers.IO) {
                loadAndroidLottieComposition(context.applicationContext, assetPath)
            }
            created.complete(SuperEmojiLottieLoadOutcome.Done(loaded))
            loaded
        } catch (ce: CancellationException) {
            inFlightSuperEmojiLoads.remove(assetPath, created)
            created.complete(SuperEmojiLottieLoadOutcome.Cancelled)
            throw ce
        } catch (_: Throwable) {
            created.complete(SuperEmojiLottieLoadOutcome.Done(null))
            null
        } finally {
            inFlightSuperEmojiLoads.remove(assetPath, created)
        }
    }
}

@Composable
internal fun QqSuperEmojiLottie(
    faceId: Int,
    resultId: Int?,
    label: String,
    replayToken: Int,
    modifier: Modifier = Modifier,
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
    val paths = remember(faceId, resultId) {
        QqFaceCatalog.resolveSuperEmojiLottiePaths(faceId, resultId)
    }
    var primaryComp by remember(faceId, resultId) {
        mutableStateOf(paths?.primaryAssetPath?.let { superEmojiLottieCache.get(it) })
    }
    var resultComp by remember(faceId, resultId) {
        mutableStateOf(paths?.resultAssetPath?.let { superEmojiLottieCache.get(it) })
    }

    LaunchedEffect(context, paths) {
        if (paths == null) {
            primaryComp = null
            resultComp = null
            return@LaunchedEffect
        }
        if (primaryComp != null && (paths.resultAssetPath == null || resultComp != null)) {
            return@LaunchedEffect
        }
        val loadedPrimary = loadAndroidLottieCompositionDedup(context, paths.primaryAssetPath)
            ?: QqFaceCatalog.resolveSuperEmojiLottiePaths(faceId, null)?.primaryAssetPath
                ?.let { fallbackPath -> loadAndroidLottieCompositionDedup(context, fallbackPath) }
        val loadedResult = paths.resultAssetPath?.let { path ->
            loadAndroidLottieCompositionDedup(context, path)
        }
        primaryComp = loadedPrimary
        resultComp = loadedResult
    }

    val primaryRestingProgress = remember(paths) {
        paths?.primaryAssetPath?.let { QqFaceCatalog.superEmojiRestingProgress(it) }
    }

    val first = primaryComp
    if (first != null) {
        val second = resultComp
        val animatable = rememberLottieAnimatable()
        var activeComp by remember(first, second, replayToken) { mutableStateOf(first) }
        var settledReplayToken by remember(first, second) { mutableIntStateOf(-1) }
        val fallbackInitialProgress = if (second == null) primaryRestingProgress ?: 0f else 0f
        val shouldPlay = animationsActive && lifecycleStarted && settledReplayToken != replayToken

        LaunchedEffect(first, second, replayToken, shouldPlay, primaryRestingProgress) {
            if (!shouldPlay) {
                if (settledReplayToken != replayToken && second == null && primaryRestingProgress != null) {
                    activeComp = first
                    animatable.snapTo(
                        composition = first,
                        progress = primaryRestingProgress,
                        resetLastFrameNanos = true,
                    )
                }
                return@LaunchedEffect
            }
            if (second == null) {
                activeComp = first
                if (primaryRestingProgress != null) {
                    animatable.animate(
                        composition = first,
                        iterations = 1,
                        initialProgress = 0f,
                        clipSpec = null,
                    )
                    animatable.animate(
                        composition = first,
                        iterations = 1,
                        initialProgress = 0f,
                        clipSpec = LottieClipSpec.Progress(min = 0f, max = primaryRestingProgress),
                    )
                    if (animatable.composition !== first || animatable.progress != primaryRestingProgress) {
                        animatable.snapTo(
                            composition = first,
                            progress = primaryRestingProgress,
                            resetLastFrameNanos = true,
                        )
                    }
                } else {
                    animatable.animate(
                        composition = first,
                        iterations = 2,
                        initialProgress = 0f,
                        clipSpec = null,
                    )
                }
            } else {
                activeComp = first
                animatable.animate(
                    composition = first,
                    iterations = 1,
                    initialProgress = 0f,
                    clipSpec = null,
                )
                activeComp = second
                animatable.animate(
                    composition = second,
                    iterations = 1,
                    initialProgress = 0f,
                    clipSpec = null,
                )
            }
            settledReplayToken = replayToken
        }

        LottieAnimation(
            composition = activeComp,
            progress = {
                if (animatable.composition === activeComp) {
                    animatable.progress
                } else {
                    fallbackInitialProgress
                }
            },
            contentScale = ContentScale.Fit,
            modifier = modifier.fillMaxSize(),
        )
    } else {
        val uri = QqFaceCatalog.assetUri(faceId)
        if (uri != null) {
            val fallbackPx = with(LocalDensity.current) { 132.dp.roundToPx().coerceAtLeast(1) }
            val fallbackReq = remember(context, uri, fallbackPx) {
                ImageRequest.Builder(context)
                    .data(uri)
                    .size(fallbackPx, fallbackPx)
                    .scale(Scale.FIT)
                    .precision(Precision.INEXACT)
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = fallbackReq,
                contentDescription = label,
                contentScale = ContentScale.Fit,
                modifier = modifier.fillMaxSize(),
            )
        }
    }
}
