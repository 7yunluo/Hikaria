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
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import kotlinx.coroutines.isActive
import org.jetbrains.skia.Data
import org.jetbrains.skia.Rect
import org.jetbrains.skia.skottie.Animation
import top.yukonga.miuix.kmp.basic.Text
import java.util.zip.GZIPInputStream
import kotlin.math.floor

private val desktopLottieJsonCache = ByteBudgetLruCache<String, ByteArray>(
    maxBytes = 16L * 1024L * 1024L,
    maxEntries = 48,
) { it.size.toLong() }

private const val MAX_IDLE_SKOTTIE_ANIMATIONS = 32

/**
 * Ref-counted LRU pool for parsed Skottie [Animation] instances.
 *
 * Multiple visible composables showing the same animated emoji or super-emoji share a single
 * native Skottie scene graph (all Compose/Skiko Canvas draws run sequentially on the UI render
 * thread). Released animations stay in a small bounded idle LRU for instant reuse during
 * scrolling, and are closed cleanly on eviction or cache clear.
 */
internal object SkottieAnimationPool {
    private class Entry(
        val key: String,
        val animation: Animation,
        var refCount: Int = 0,
        var invalidated: Boolean = false,
    )

    private val lock = Any()
    private val active = HashMap<String, Entry>()
    private val idleLru = LinkedHashMap<String, Entry>(32, 0.75f, true)
    private val pendingAcquirers = HashMap<String, Int>()
    private val parseFlights = SingleFlightGroup<String, Boolean>(mediaDecodeScope)

    fun tryAcquireCached(key: String): Animation? = synchronized(lock) {
        tryAcquireLocked(key)
    }

    private fun tryAcquireLocked(key: String): Animation? {
        active[key]?.let { entry ->
            entry.invalidated = false
            entry.refCount += 1
            return entry.animation
        }
        idleLru.remove(key)?.let { entry ->
            entry.invalidated = false
            entry.refCount = 1
            active[key] = entry
            return entry.animation
        }
        return null
    }

    private fun evictIdleLocked(toClose: MutableList<Animation>) {
        if (idleLru.size <= MAX_IDLE_SKOTTIE_ANIMATIONS) return
        val it = idleLru.entries.iterator()
        while (idleLru.size > MAX_IDLE_SKOTTIE_ANIMATIONS && it.hasNext()) {
            val candidate = it.next()
            if ((pendingAcquirers[candidate.key] ?: 0) > 0) {
                continue
            }
            it.remove()
            toClose.add(candidate.value.animation)
        }
    }

    private fun decrementPendingLocked(key: String, toClose: MutableList<Animation>) {
        val remaining = (pendingAcquirers[key] ?: 0) - 1
        if (remaining > 0) {
            pendingAcquirers[key] = remaining
        } else {
            pendingAcquirers.remove(key)
            evictIdleLocked(toClose)
        }
    }

    suspend fun acquire(key: String, loadJsonBytes: () -> ByteArray?): Animation? {
        for (attempt in 0 until 2) {
            tryAcquireCached(key)?.let { return it }
            synchronized(lock) {
                pendingAcquirers[key] = (pendingAcquirers[key] ?: 0) + 1
            }
            var claimed: Animation? = null
            var loaded = false
            var decremented = false
            val toClose = ArrayList<Animation>(2)
            try {
                loaded = parseFlights.execute(key) {
                    synchronized(lock) {
                        if (active.containsKey(key) || idleLru.containsKey(key)) return@execute true
                    }
                    val bytes = loadJsonBytes() ?: return@execute false
                    val built = parseSkottieAnimation(bytes) ?: return@execute false
                    val parseClose = ArrayList<Animation>(2)
                    synchronized(lock) {
                        if (active.containsKey(key) || idleLru.containsKey(key)) {
                            parseClose.add(built)
                        } else {
                            idleLru[key] = Entry(key = key, animation = built, refCount = 0)
                            evictIdleLocked(parseClose)
                        }
                    }
                    parseClose.forEach { runCatching { it.close() } }
                    true
                }
                synchronized(lock) {
                    if (loaded) {
                        claimed = tryAcquireLocked(key)
                    }
                    decrementPendingLocked(key, toClose)
                    decremented = true
                }
            } finally {
                if (!decremented) {
                    synchronized(lock) {
                        decrementPendingLocked(key, toClose)
                    }
                }
                toClose.forEach { runCatching { it.close() } }
            }
            if (claimed != null) return claimed
            if (!loaded) return null
            // loaded == true with claimed == null means clear() raced before we claimed; retry once.
        }
        return tryAcquireCached(key)
    }

    fun release(key: String, animation: Animation) {
        val toClose = ArrayList<Animation>(2)
        synchronized(lock) {
            val entry = active[key]
            if (entry != null && entry.animation === animation) {
                entry.refCount -= 1
                if (entry.refCount <= 0) {
                    active.remove(key)
                    if (entry.invalidated) {
                        toClose.add(entry.animation)
                    } else {
                        idleLru[key] = entry
                        evictIdleLocked(toClose)
                    }
                }
            }
        }
        toClose.forEach { runCatching { it.close() } }
    }

    fun clear() {
        val toClose = ArrayList<Animation>()
        synchronized(lock) {
            idleLru.values.forEach { toClose.add(it.animation) }
            idleLru.clear()
            active.values.forEach { it.invalidated = true }
        }
        toClose.forEach { runCatching { it.close() } }
    }
}

internal fun quantizeSkottieTimeSec(elapsedSec: Float, durationSec: Float, fps: Float): Float {
    val safeDur = durationSec.coerceAtLeast(0.016f)
    val wrapped = elapsedSec.coerceAtLeast(0f) % safeDur
    val targetFps = fps.takeIf { it.isFinite() && it in 10f..60f } ?: 60f
    return floor(wrapped * targetFps) / targetFps
}

internal fun quantizeSkottieClampedTimeSec(elapsedSec: Float, durationSec: Float, fps: Float): Float {
    val safeDur = durationSec.coerceAtLeast(0.016f)
    if (elapsedSec >= safeDur) return safeDur
    val clamped = elapsedSec.coerceAtLeast(0f)
    val targetFps = fps.takeIf { it.isFinite() && it in 10f..60f } ?: 60f
    return (floor(clamped * targetFps) / targetFps).coerceAtMost(safeDur)
}

internal fun clearDesktopLottieCache() {
    desktopLottieJsonCache.clear()
    SkottieAnimationPool.clear()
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

internal fun renderSkottieAspectFit(
    animation: Animation,
    skiaCanvas: org.jetbrains.skia.Canvas,
    dstWidth: Float,
    dstHeight: Float,
    timeSec: Float,
) {
    val srcW = animation.width
    val srcH = animation.height
    val left: Float
    val top: Float
    val right: Float
    val bottom: Float
    if (srcW <= 0f || srcH <= 0f || dstWidth <= 0f || dstHeight <= 0f) {
        left = 0f
        top = 0f
        right = dstWidth.coerceAtLeast(1f)
        bottom = dstHeight.coerceAtLeast(1f)
    } else {
        val scale = minOf(dstWidth / srcW, dstHeight / srcH)
        val fittedW = srcW * scale
        val fittedH = srcH * scale
        left = (dstWidth - fittedW) * 0.5f
        top = (dstHeight - fittedH) * 0.5f
        right = left + fittedW
        bottom = top + fittedH
    }
    skiaCanvas.save()
    try {
        animation.seekFrameTime(timeSec)
        animation.render(skiaCanvas, left, top, right, bottom)
    } finally {
        skiaCanvas.restore()
    }
}

@Composable
fun DesktopSuperEmojiView(
    faceId: Int,
    resultId: Int?,
    label: String,
    modifier: Modifier = Modifier,
    replayEnabled: Boolean = true,
) {
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    var isVisibleOnScreen by remember { mutableStateOf(true) }
    val paths = remember(faceId, resultId) {
        QqFaceCatalog.resolveSuperEmojiLottiePaths(faceId, resultId)
    }
    var primaryEntry by remember(faceId, resultId) { mutableStateOf<Pair<String, Animation>?>(null) }
    var resultEntry by remember(faceId, resultId) { mutableStateOf<Pair<String, Animation>?>(null) }
    val ownedEntries = remember(faceId, resultId) { arrayOfNulls<Pair<String, Animation>>(2) }
    var replayToken by remember(faceId, resultId) { mutableIntStateOf(0) }
    var stage by remember(faceId, resultId, replayToken) { mutableIntStateOf(0) }
    val currentTimeSec = remember(faceId, resultId, replayToken) { mutableFloatStateOf(0f) }
    var finishedTwoStage by remember(faceId, resultId, replayToken) { mutableStateOf(false) }

    DisposableEffect(faceId, resultId) {
        onDispose {
            ownedEntries[0]?.let {
                ownedEntries[0] = null
                SkottieAnimationPool.release(it.first, it.second)
            }
            ownedEntries[1]?.let {
                ownedEntries[1] = null
                SkottieAnimationPool.release(it.first, it.second)
            }
        }
    }

    LaunchedEffect(faceId, resultId, paths) {
        primaryEntry = null
        resultEntry = null
        if (paths == null) return@LaunchedEffect
        val primaryKey = "super:${paths.primaryAssetPath}"
        val fallbackPrimaryPath = QqFaceCatalog.resolveSuperEmojiLottiePaths(faceId, null)?.primaryAssetPath
        val builtPrimary = SkottieAnimationPool.acquire(primaryKey) {
            loadBundledLottieJsonBytes(paths.primaryAssetPath)
                ?: fallbackPrimaryPath?.let(::loadBundledLottieJsonBytes)
        }
        if (!isActive) {
            if (builtPrimary != null) SkottieAnimationPool.release(primaryKey, builtPrimary)
            return@LaunchedEffect
        }
        val primaryPair = builtPrimary?.let { primaryKey to it }
        ownedEntries[0] = primaryPair
        val resultAssetPath = paths.resultAssetPath
        val resultKey = resultAssetPath?.let { "super:$it" }
        val builtResult = if (resultAssetPath != null && resultKey != null) {
            SkottieAnimationPool.acquire(resultKey) {
                loadBundledLottieJsonBytes(resultAssetPath)
            }
        } else {
            null
        }
        if (!isActive) {
            if (builtResult != null && resultKey != null) SkottieAnimationPool.release(resultKey, builtResult)
            ownedEntries[0]?.let {
                ownedEntries[0] = null
                SkottieAnimationPool.release(it.first, it.second)
            }
            return@LaunchedEffect
        }
        val resultPair = if (builtResult != null && resultKey != null) resultKey to builtResult else null
        ownedEntries[1] = resultPair
        primaryEntry = primaryPair
        resultEntry = resultPair
    }

    val primaryAnim = primaryEntry?.second
    val resultAnim = resultEntry?.second
    val shouldPlay = windowFocused && isVisibleOnScreen && !finishedTwoStage

    LaunchedEffect(primaryAnim, resultAnim, replayToken, shouldPlay) {
        val first = primaryAnim ?: return@LaunchedEffect
        if (!shouldPlay) return@LaunchedEffect
        val second = resultAnim
        if (second == null) {
            val dur = first.duration.coerceAtLeast(0.016f)
            val fps = first.fPS
            val resumeOffsetSec = currentTimeSec.floatValue
            val startNs = withFrameNanos { it }
            while (isActive) {
                val frameNs = withFrameNanos { it }
                val elapsedSec = resumeOffsetSec + ((frameNs - startNs).coerceAtLeast(0L)) / 1_000_000_000f
                val quantized = quantizeSkottieTimeSec(elapsedSec, dur, fps)
                if (quantized != currentTimeSec.floatValue) {
                    currentTimeSec.floatValue = quantized
                }
            }
        } else {
            if (stage == 0) {
                val firstDur = first.duration.coerceAtLeast(0.016f)
                val firstFps = first.fPS
                val resumeFirstSec = currentTimeSec.floatValue
                val startFirstNs = withFrameNanos { it }
                while (isActive) {
                    val frameNs = withFrameNanos { it }
                    val elapsedSec = resumeFirstSec + ((frameNs - startFirstNs).coerceAtLeast(0L)) / 1_000_000_000f
                    val quantized = quantizeSkottieClampedTimeSec(elapsedSec, firstDur, firstFps)
                    if (quantized != currentTimeSec.floatValue) {
                        currentTimeSec.floatValue = quantized
                    }
                    if (elapsedSec >= firstDur) {
                        currentTimeSec.floatValue = firstDur
                        break
                    }
                }
                if (!isActive) return@LaunchedEffect
                stage = 1
                currentTimeSec.floatValue = 0f
            }
            val secondDur = second.duration.coerceAtLeast(0.016f)
            val secondFps = second.fPS
            val resumeSecondSec = currentTimeSec.floatValue
            val startSecondNs = withFrameNanos { it }
            while (isActive) {
                val frameNs = withFrameNanos { it }
                val elapsedSec = resumeSecondSec + ((frameNs - startSecondNs).coerceAtLeast(0L)) / 1_000_000_000f
                val quantized = quantizeSkottieClampedTimeSec(elapsedSec, secondDur, secondFps)
                if (quantized != currentTimeSec.floatValue) {
                    currentTimeSec.floatValue = quantized
                }
                if (elapsedSec >= secondDur) {
                    currentTimeSec.floatValue = secondDur
                    finishedTwoStage = true
                    break
                }
            }
        }
    }

    val activeAnim = if (stage == 1 && resultAnim != null) resultAnim else primaryAnim
    val resultLabel = remember(faceId, resultId) {
        QqFaceCatalog.formatSuperEmojiResultLabel(faceId, resultId)
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    val b = coords.boundsInWindow()
                    val visible = b.width > 0.5f && b.height > 0.5f
                    if (isVisibleOnScreen != visible) {
                        isVisibleOnScreen = visible
                    }
                }
            }
            .clickable(enabled = replayEnabled && primaryAnim != null) {
                replayToken += 1
            },
        contentAlignment = Alignment.Center,
    ) {
        if (activeAnim != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Read currentTimeSec inside draw scope so animation frames skip recomposition.
                val t = currentTimeSec.floatValue
                drawIntoCanvas { composeCanvas ->
                    renderSkottieAspectFit(
                        animation = activeAnim,
                        skiaCanvas = composeCanvas.skiaCanvas,
                        dstWidth = size.width,
                        dstHeight = size.height,
                        timeSec = t,
                    )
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
