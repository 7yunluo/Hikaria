// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Data
import org.jetbrains.skia.Rect
import org.jetbrains.skia.skottie.Animation
import top.yukonga.miuix.kmp.basic.Text
import java.util.zip.GZIPInputStream

private val desktopLottieJsonCache = ByteBudgetLruCache<String, ByteArray>(
    maxBytes = 16L * 1024L * 1024L,
    maxEntries = 48,
) { it.size.toLong() }

internal fun clearDesktopLottieCache() {
    desktopLottieJsonCache.clear()
    clearDesktopAnimatedEmojiCache()
}

internal fun loadBundledLottieJsonBytes(assetPath: String): ByteArray? {
    desktopLottieJsonCache.get(assetPath)?.let { return it }
    val stream = DesktopImageLoaderHolder::class.java.getResourceAsStream("/$assetPath") ?: return null
    val decoded = runCatching {
        stream.use { raw ->
            GZIPInputStream(raw).use { gz -> gz.readBytes() }
        }
    }.getOrNull() ?: return null
    desktopLottieJsonCache.put(assetPath, decoded)
    return decoded
}

internal fun parseSkottieAnimation(jsonBytes: ByteArray): Animation? = runCatching {
    Data.makeFromBytes(jsonBytes).use { data ->
        Animation.makeFromData(data)
    }
}.getOrNull()

internal fun computeAspectFitRect(
    srcWidth: Float,
    srcHeight: Float,
    dstWidth: Float,
    dstHeight: Float,
): Rect {
    if (srcWidth <= 0f || srcHeight <= 0f || dstWidth <= 0f || dstHeight <= 0f) {
        return Rect.makeWH(dstWidth.coerceAtLeast(1f), dstHeight.coerceAtLeast(1f))
    }
    val scale = minOf(dstWidth / srcWidth, dstHeight / srcHeight)
    val fittedW = srcWidth * scale
    val fittedH = srcHeight * scale
    val left = (dstWidth - fittedW) * 0.5f
    val top = (dstHeight - fittedH) * 0.5f
    return Rect.makeXYWH(left, top, fittedW, fittedH)
}

@Composable
fun DesktopSuperEmojiView(
    faceId: Int,
    resultId: Int?,
    label: String,
    modifier: Modifier = Modifier,
    replayEnabled: Boolean = true,
) {
    val paths = remember(faceId, resultId) {
        QqFaceCatalog.resolveSuperEmojiLottiePaths(faceId, resultId)
    }
    var primaryAnim by remember(faceId, resultId) { mutableStateOf<Animation?>(null) }
    var resultAnim by remember(faceId, resultId) { mutableStateOf<Animation?>(null) }
    var replayToken by remember(faceId, resultId) { mutableIntStateOf(0) }
    var stage by remember(faceId, resultId, replayToken) { mutableIntStateOf(0) }
    var currentTimeSec by remember(faceId, resultId, replayToken) { mutableFloatStateOf(0f) }

    DisposableEffect(primaryAnim) {
        val owned = primaryAnim
        onDispose { owned?.close() }
    }
    DisposableEffect(resultAnim) {
        val owned = resultAnim
        onDispose { owned?.close() }
    }

    LaunchedEffect(paths) {
        primaryAnim = null
        resultAnim = null
        if (paths == null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            val primaryBytes = loadBundledLottieJsonBytes(paths.primaryAssetPath)
                ?: QqFaceCatalog.resolveSuperEmojiLottiePaths(faceId, null)?.primaryAssetPath
                    ?.let(::loadBundledLottieJsonBytes)
            val resultBytes = paths.resultAssetPath?.let(::loadBundledLottieJsonBytes)
            primaryBytes to resultBytes
        }
        val builtPrimary = loaded.first?.let { bytes ->
            withContext(Dispatchers.Default) { parseSkottieAnimation(bytes) }
        }
        if (!isActive) {
            builtPrimary?.close()
            return@LaunchedEffect
        }
        val builtResult = loaded.second?.let { bytes ->
            withContext(Dispatchers.Default) { parseSkottieAnimation(bytes) }
        }
        if (!isActive) {
            builtPrimary?.close()
            builtResult?.close()
            return@LaunchedEffect
        }
        primaryAnim = builtPrimary
        resultAnim = builtResult
    }

    LaunchedEffect(primaryAnim, resultAnim, replayToken) {
        val first = primaryAnim ?: return@LaunchedEffect
        val second = resultAnim
        stage = 0
        currentTimeSec = 0f
        if (second == null) {
            val dur = first.duration.coerceAtLeast(0.016f)
            val startNs = withFrameNanos { it }
            while (isActive) {
                val frameNs = withFrameNanos { it }
                val elapsedSec = ((frameNs - startNs).coerceAtLeast(0L)) / 1_000_000_000f
                currentTimeSec = elapsedSec % dur
            }
        } else {
            val firstDur = first.duration.coerceAtLeast(0.016f)
            val startFirstNs = withFrameNanos { it }
            while (isActive) {
                val frameNs = withFrameNanos { it }
                val elapsedSec = ((frameNs - startFirstNs).coerceAtLeast(0L)) / 1_000_000_000f
                if (elapsedSec >= firstDur) {
                    currentTimeSec = firstDur
                    break
                }
                currentTimeSec = elapsedSec
            }
            if (!isActive) return@LaunchedEffect
            stage = 1
            currentTimeSec = 0f
            val secondDur = second.duration.coerceAtLeast(0.016f)
            val startSecondNs = withFrameNanos { it }
            while (isActive) {
                val frameNs = withFrameNanos { it }
                val elapsedSec = ((frameNs - startSecondNs).coerceAtLeast(0L)) / 1_000_000_000f
                if (elapsedSec >= secondDur) {
                    currentTimeSec = secondDur
                    break
                }
                currentTimeSec = elapsedSec
            }
        }
    }

    val activeAnim = if (stage == 1 && resultAnim != null) resultAnim else primaryAnim
    val resultLabel = remember(faceId, resultId) {
        QqFaceCatalog.formatSuperEmojiResultLabel(faceId, resultId)
    }

    Box(
        modifier = modifier.clickable(enabled = replayEnabled && primaryAnim != null) {
            replayToken += 1
        },
        contentAlignment = Alignment.Center,
    ) {
        if (activeAnim != null) {
            val t = currentTimeSec
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawIntoCanvas { composeCanvas ->
                    val skiaCanvas = composeCanvas.skiaCanvas
                    val dst = computeAspectFitRect(activeAnim.width, activeAnim.height, size.width, size.height)
                    skiaCanvas.save()
                    try {
                        activeAnim.seekFrameTime(t)
                        activeAnim.render(skiaCanvas, dst)
                    } finally {
                        skiaCanvas.restore()
                    }
                }
            }
        } else {
            BundledQqFace(
                faceId = faceId,
                contentDescription = label,
                animated = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (resultLabel != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 4.dp, bottom = 4.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.56f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    text = resultLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                )
            }
        }
    }
}
