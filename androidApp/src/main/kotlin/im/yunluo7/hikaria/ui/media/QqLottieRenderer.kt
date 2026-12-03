// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import android.content.Context
import android.util.LruCache
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.airbnb.lottie.LottieComposition
import com.airbnb.lottie.LottieCompositionFactory
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.rememberLottieAnimatable
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.ui.theme.LocalAnimationsActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.zip.GZIPInputStream

private val superEmojiLottieCache = LruCache<String, LottieComposition>(32)

internal fun clearQqLottieCache() {
    superEmojiLottieCache.evictAll()
}

internal fun loadAndroidLottieComposition(
    context: Context,
    assetPath: String,
): LottieComposition? {
    superEmojiLottieCache.get(assetPath)?.let { return it }
    return runCatching {
        val json = context.assets.open(assetPath).use { raw ->
            GZIPInputStream(raw).use { gz ->
                gz.bufferedReader(Charsets.UTF_8).readText()
            }
        }
        val comp = LottieCompositionFactory.fromJsonStringSync(json, "asset_$assetPath").value
        if (comp != null) {
            superEmojiLottieCache.put(assetPath, comp)
        }
        comp
    }.getOrNull()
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
    val animationsActive = LocalAnimationsActive.current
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
        val (first, second) = withContext(Dispatchers.IO) {
            val loadedPrimary = loadAndroidLottieComposition(context, paths.primaryAssetPath)
                ?: QqFaceCatalog.resolveSuperEmojiLottiePaths(faceId, null)?.primaryAssetPath
                    ?.let { fallbackPath -> loadAndroidLottieComposition(context, fallbackPath) }
            val loadedResult = paths.resultAssetPath?.let { path ->
                loadAndroidLottieComposition(context, path)
            }
            loadedPrimary to loadedResult
        }
        primaryComp = first
        resultComp = second
    }

    val first = primaryComp
    if (first != null) {
        val second = resultComp
        val animatable = rememberLottieAnimatable()
        var activeComp by remember(first, second, replayToken) { mutableStateOf(first) }
        var settledReplayToken by remember(first, second) { mutableIntStateOf(-1) }
        val shouldPlay = animationsActive && settledReplayToken != replayToken

        LaunchedEffect(first, second, replayToken, shouldPlay) {
            if (!shouldPlay) return@LaunchedEffect
            if (second == null) {
                activeComp = first
                animatable.animate(
                    composition = first,
                    iterations = 2,
                    initialProgress = 0f,
                )
            } else {
                activeComp = first
                animatable.animate(
                    composition = first,
                    iterations = 1,
                    initialProgress = 0f,
                )
                activeComp = second
                animatable.animate(
                    composition = second,
                    iterations = 1,
                    initialProgress = 0f,
                )
            }
            settledReplayToken = replayToken
        }

        LottieAnimation(
            composition = activeComp,
            progress = { animatable.progress },
            contentScale = ContentScale.Fit,
            modifier = modifier.fillMaxSize(),
        )
    } else {
        val uri = QqFaceCatalog.assetUri(faceId)
        if (uri != null) {
            val fallbackReq = remember(context, uri) {
                ImageRequest.Builder(context)
                    .data(uri)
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
