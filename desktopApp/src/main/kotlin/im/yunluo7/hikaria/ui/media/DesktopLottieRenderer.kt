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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.layout.onLayoutRectChanged
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.platform.LocalWindowHibernating
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.ui.chat.LocalChatScrollMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.jetbrains.skia.Data
import org.jetbrains.skia.Rect
import org.jetbrains.skia.skottie.Animation
import top.yukonga.miuix.kmp.basic.Text
import java.util.zip.GZIPInputStream
import kotlin.math.floor
import kotlin.math.roundToLong

private val desktopLottieJsonCache = ByteBudgetLruCache<String, ByteArray>(
    maxBytes = 2L * 1024L * 1024L,
    maxEntries = 16,
) { it.size.toLong() }

internal const val MAX_IDLE_SKOTTIE_ANIMATIONS = 24
internal const val MODERATE_TRIM_IDLE_SKOTTIE_ANIMATIONS = 12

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

    private fun evictIdleLocked(
        toClose: MutableList<Animation>,
        maxIdle: Int = MAX_IDLE_SKOTTIE_ANIMATIONS,
    ) {
        if (idleLru.size <= maxIdle) return
        val it = idleLru.entries.iterator()
        while (idleLru.size > maxIdle && it.hasNext()) {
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

    fun trimIdle(maxIdle: Int = MODERATE_TRIM_IDLE_SKOTTIE_ANIMATIONS) {
        val toClose = ArrayList<Animation>()
        synchronized(lock) {
            evictIdleLocked(toClose, maxIdle = maxIdle.coerceAtLeast(0))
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

    internal fun activeCount(): Int = synchronized(lock) { active.size }

    internal fun idleCount(): Int = synchronized(lock) { idleLru.size }
}

/**
 * 绑定 Compose 组合生命周期（含被丢弃的预取组合）的 Skottie 引用租约：
 * 允许在 `remember` 中同步命中池内已解析的 [Animation] 消除首帧闪烁，同时保证无论离开组合还是组合被取消都能严格归还引用计数。
 */
internal class SkottiePoolLease(
    val key: String,
    initialAnimation: Animation? = null,
) : RememberObserver {
    var animation: Animation? = initialAnimation
        private set
    private var released = false

    fun adopt(anim: Animation): Boolean {
        if (released) {
            SkottieAnimationPool.release(key, anim)
            return false
        }
        val prev = animation
        if (prev != null && prev !== anim) {
            SkottieAnimationPool.release(key, prev)
        }
        animation = anim
        return true
    }

    override fun onRemembered() = Unit

    override fun onForgotten() = releaseNow()

    override fun onAbandoned() = releaseNow()

    private fun releaseNow() {
        if (released) return
        released = true
        val anim = animation
        animation = null
        if (anim != null) {
            SkottieAnimationPool.release(key, anim)
        }
    }
}

internal fun quantizeSkottieTimeSec(elapsedSec: Float, durationSec: Float, fps: Float): Float {
    val safeDur = durationSec.coerceAtLeast(0.016f)
    val wrapped = elapsedSec.coerceAtLeast(0f) % safeDur
    val targetFps = fps.takeIf { it.isFinite() && it in 10f..60f } ?: 60f
    return floor(wrapped * targetFps) / targetFps
}

internal fun safeSkottieEndTimeSec(durationSec: Float, fps: Float): Float {
    val safeDur = durationSec.coerceAtLeast(0.016f)
    val targetFps = fps.takeIf { it.isFinite() && it in 10f..60f } ?: 60f
    // Lottie 帧区间为左闭右开 [ip, op)，末帧为 op - 1；且含时间重映射（tm）的合成在逼近 op 时，
    // Skottie 的 SkCubicMap 求解在不同架构（如 ARM64 FMA 与 x86_64）舍入下会越界导致空白帧，
    // 退回一整帧可稳定落在有效末帧内。
    return (safeDur - 1f / targetFps).coerceAtLeast(0f)
}

internal fun computeSkottieRestingTimeSec(animation: Animation, restingProgress: Float): Float {
    val safeDur = animation.duration.coerceAtLeast(0.016f)
    val safeEnd = safeSkottieEndTimeSec(safeDur, animation.fPS)
    val clamped = restingProgress.coerceIn(0f, 1f)
    return (safeDur * clamped).coerceIn(0f, safeEnd)
}

internal fun quantizeSkottieClampedTimeSec(elapsedSec: Float, durationSec: Float, fps: Float): Float {
    val safeDur = durationSec.coerceAtLeast(0.016f)
    val safeEnd = safeSkottieEndTimeSec(safeDur, fps)
    if (elapsedSec >= safeDur) return safeEnd
    val clamped = elapsedSec.coerceAtLeast(0f)
    val targetFps = fps.takeIf { it.isFinite() && it in 10f..60f } ?: 60f
    return (floor(clamped * targetFps) / targetFps).coerceAtMost(safeEnd)
}

internal fun trimDesktopLottieCache(aggressive: Boolean = false) {
    desktopLottieJsonCache.clear()
    clearDesktopAnimatedEmojiCache()
    if (aggressive) {
        SkottieAnimationPool.clear()
    } else {
        SkottieAnimationPool.trimIdle(MODERATE_TRIM_IDLE_SKOTTIE_ANIMATIONS)
    }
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
    val paths = remember(faceId, resultId) {
        QqFaceCatalog.resolveSuperEmojiLottiePaths(faceId, resultId)
    }
    val primaryKey = remember(paths) { paths?.let { "super:${it.primaryAssetPath}" } }
    val resultKey = remember(paths) { paths?.resultAssetPath?.let { "super:$it" } }
    val primaryLease = remember(primaryKey, leaseEnabled) {
        if (leaseEnabled) {
            primaryKey?.let { key -> SkottiePoolLease(key, SkottieAnimationPool.tryAcquireCached(key)) }
        } else {
            null
        }
    }
    val resultLease = remember(resultKey, leaseEnabled) {
        if (leaseEnabled) {
            resultKey?.let { key -> SkottiePoolLease(key, SkottieAnimationPool.tryAcquireCached(key)) }
        } else {
            null
        }
    }
    var primaryAnim by remember(primaryKey, primaryLease) { mutableStateOf(primaryLease?.animation) }
    var resultAnim by remember(resultKey, resultLease) { mutableStateOf(resultLease?.animation) }
    val primaryRestingProgress = remember(paths) {
        paths?.primaryAssetPath?.let { QqFaceCatalog.superEmojiRestingProgress(it) }
    }
    var replayToken by remember(faceId, resultId) { mutableIntStateOf(0) }
    var stage by remember(faceId, resultId, replayToken) { mutableIntStateOf(0) }
    val currentTimeSec = remember(faceId, resultId, replayToken) { mutableFloatStateOf(-1f) }
    var finishedTwoStage by remember(faceId, resultId, replayToken) { mutableStateOf(false) }

    LaunchedEffect(faceId, resultId, paths, primaryLease, resultLease, leaseEnabled, scrollMotion) {
        if (!leaseEnabled || paths == null || primaryKey == null || primaryLease == null) return@LaunchedEffect
        var needPrimary = primaryLease.animation == null
        var needResult = resultKey != null && resultLease != null && resultLease.animation == null
        if (!needPrimary && !needResult) return@LaunchedEffect

        // Fast-path warm pool hits immediately without waiting for scroll settle!
        if (needPrimary) {
            SkottieAnimationPool.tryAcquireCached(primaryKey)?.let { cachedPrimary ->
                if (primaryLease.adopt(cachedPrimary)) {
                    primaryAnim = cachedPrimary
                    needPrimary = false
                }
            }
        }
        if (needResult && resultKey != null && resultLease != null) {
            SkottieAnimationPool.tryAcquireCached(resultKey)?.let { cachedResult ->
                if (resultLease.adopt(cachedResult)) {
                    resultAnim = cachedResult
                    needResult = false
                }
            }
        }
        if (!needPrimary && !needResult) return@LaunchedEffect

        scrollMotion?.awaitSettled()
        if (!isActive) return@LaunchedEffect

        if (needPrimary) {
            val fallbackPrimaryPath = QqFaceCatalog.resolveSuperEmojiLottiePaths(faceId, null)?.primaryAssetPath
            val builtPrimary = SkottieAnimationPool.acquire(primaryKey) {
                loadBundledLottieJsonBytes(paths.primaryAssetPath)
                    ?: fallbackPrimaryPath?.let(::loadBundledLottieJsonBytes)
            }
            if (!isActive) {
                if (builtPrimary != null) SkottieAnimationPool.release(primaryKey, builtPrimary)
                return@LaunchedEffect
            }
            if (builtPrimary != null && primaryLease.adopt(builtPrimary)) {
                primaryAnim = builtPrimary
            }
        }

        val resultAssetPath = paths.resultAssetPath
        if (needResult && resultAssetPath != null && resultKey != null && resultLease != null) {
            val builtResult = SkottieAnimationPool.acquire(resultKey) {
                loadBundledLottieJsonBytes(resultAssetPath)
            }
            if (!isActive) {
                if (builtResult != null) SkottieAnimationPool.release(resultKey, builtResult)
                return@LaunchedEffect
            }
            if (builtResult != null && resultLease.adopt(builtResult)) {
                resultAnim = builtResult
            }
        }
    }

    val shouldPlay = leaseEnabled && windowFocused && isVisibleOnScreen && !finishedTwoStage

    LaunchedEffect(primaryAnim, resultAnim, replayToken, shouldPlay, scrollMotion, primaryRestingProgress) {
        val first = primaryAnim ?: return@LaunchedEffect
        if (!shouldPlay) {
            if (!finishedTwoStage && resultAnim == null && primaryRestingProgress != null && !windowFocused) {
                currentTimeSec.floatValue = -1f
            }
            return@LaunchedEffect
        }
        val second = resultAnim
        if (second == null) {
            val dur = first.duration.coerceAtLeast(0.016f)
            val fps = first.fPS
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
        } else {
            if (stage == 0) {
                val firstDur = first.duration.coerceAtLeast(0.016f)
                val firstFps = first.fPS
                val targetFirstFps = firstFps.takeIf { it.isFinite() && it in 10f..60f } ?: 30f
                val firstIntervalMs = (1000f / targetFirstFps).roundToLong().coerceAtLeast(16L)
                var resumeFirstSec = currentTimeSec.floatValue.coerceAtLeast(0f)
                if (scrollMotion?.isScrollingNow == true) {
                    scrollMotion.awaitSettled()
                }
                var startFirstNs = System.nanoTime()
                while (isActive) {
                    if (scrollMotion?.isScrollingNow == true) {
                        scrollMotion.awaitSettled()
                        resumeFirstSec = currentTimeSec.floatValue.coerceAtLeast(0f)
                        startFirstNs = System.nanoTime()
                    }
                    val nowMs = System.nanoTime() / 1_000_000L
                    delay(computeAlignedFrameDelayMs(firstIntervalMs, nowMs))
                    if (scrollMotion?.isScrollingNow == true) {
                        scrollMotion.awaitSettled()
                        resumeFirstSec = currentTimeSec.floatValue.coerceAtLeast(0f)
                        startFirstNs = System.nanoTime()
                        continue
                    }
                    val frameNs = System.nanoTime()
                    val elapsedSec = resumeFirstSec + ((frameNs - startFirstNs).coerceAtLeast(0L)) / 1_000_000_000f
                    val quantized = quantizeSkottieClampedTimeSec(elapsedSec, firstDur, firstFps)
                    if (quantized != currentTimeSec.floatValue) {
                        currentTimeSec.floatValue = quantized
                    }
                    if (elapsedSec >= firstDur) {
                        currentTimeSec.floatValue = safeSkottieEndTimeSec(firstDur, firstFps)
                        break
                    }
                }
                if (!isActive) return@LaunchedEffect
                stage = 1
                currentTimeSec.floatValue = 0f
            }
            val secondDur = second.duration.coerceAtLeast(0.016f)
            val secondFps = second.fPS
            val targetSecondFps = secondFps.takeIf { it.isFinite() && it in 10f..60f } ?: 30f
            val secondIntervalMs = (1000f / targetSecondFps).roundToLong().coerceAtLeast(16L)
            var resumeSecondSec = currentTimeSec.floatValue.coerceAtLeast(0f)
            if (scrollMotion?.isScrollingNow == true) {
                scrollMotion.awaitSettled()
            }
            var startSecondNs = System.nanoTime()
            while (isActive) {
                if (scrollMotion?.isScrollingNow == true) {
                    scrollMotion.awaitSettled()
                    resumeSecondSec = currentTimeSec.floatValue.coerceAtLeast(0f)
                    startSecondNs = System.nanoTime()
                }
                val nowMs = System.nanoTime() / 1_000_000L
                delay(computeAlignedFrameDelayMs(secondIntervalMs, nowMs))
                if (scrollMotion?.isScrollingNow == true) {
                    scrollMotion.awaitSettled()
                    resumeSecondSec = currentTimeSec.floatValue.coerceAtLeast(0f)
                    startSecondNs = System.nanoTime()
                    continue
                }
                val frameNs = System.nanoTime()
                val elapsedSec = resumeSecondSec + ((frameNs - startSecondNs).coerceAtLeast(0L)) / 1_000_000_000f
                val quantized = quantizeSkottieClampedTimeSec(elapsedSec, secondDur, secondFps)
                if (quantized != currentTimeSec.floatValue) {
                    currentTimeSec.floatValue = quantized
                }
                if (elapsedSec >= secondDur) {
                    currentTimeSec.floatValue = safeSkottieEndTimeSec(secondDur, secondFps)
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
            .onLayoutRectChanged(
                throttleMillis = 120L,
                debounceMillis = 120L,
            ) { bounds ->
                val visible = bounds.fractionVisibleInWindow() > 0f
                if (isVisibleOnScreen != visible) {
                    isVisibleOnScreen = visible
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
                val rawT = currentTimeSec.floatValue
                val t = if (rawT >= 0f) {
                    rawT
                } else {
                    computeSkottieRestingTimeSec(
                        animation = activeAnim,
                        restingProgress = if (stage == 0) primaryRestingProgress ?: 0f else 0f,
                    )
                }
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
        } else if (leaseEnabled) {
            BundledQqFace(
                faceId = faceId,
                contentDescription = label,
                animated = true,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(modifier = Modifier.fillMaxSize())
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
