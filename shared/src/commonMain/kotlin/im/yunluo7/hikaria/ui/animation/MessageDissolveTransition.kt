// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.animation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * 消息删除粒子抹消动画的物理参数与渲染规范。
 */
object MessageDissolveSpec {
    const val LONGEVITY = 1.5f
    const val TIME_SCALE = 1.15f
    const val UV_OFFSET = 0.6f
    const val INITIAL_SPEED_BASE = 260f
    const val HORIZONTAL_DRIFT_ACCEL = 19f
    const val VERTICAL_UP_ACCEL = -65f
    const val EFFECT_FRACTION_DURATION = 0.35f
    const val PARTICLE_ACTIVATION_LEAD = 0.1f
    const val PARTICLE_ACTIVATION_WINDOW = 0.2f
    const val LIFE_MIN = 0.7f
    const val LIFE_MAX = 1.5f
    const val LIFE_SCALE = 1.15f
    const val LIFE_DECAY_RATE = 1.2f
    const val ALPHA_FADE_THRESHOLD = 0.55f
    const val DEAD_EXTRA_TIME = 0.9f
    const val LIST_COLLAPSE_DURATION_MS = 250
    const val REPLACEMENT_REVEAL_DELAY_MS = 140
    const val REPLACEMENT_REVEAL_DURATION_MS = 240
    const val REPLACEMENT_REVEAL_INITIAL_SCALE = 0.92f
    const val DEFAULT_MAX_PARTICLES_PER_MESSAGE = 12_000
    const val DEFAULT_MAX_PARTICLES_TOTAL = 24_000

    fun hashRand(x: Float, y: Float, seed: Float): Float {
        val dot = x * 12.9898f + y * (4.1414f - seed * 0.42f)
        val raw = sin(dot.toDouble()) * 43758.5453
        return (raw - floor(raw)).toFloat()
    }
}

/**
 * 单批消息删除粒子数据，使用纯原始数组保存粒子状态与三角面片顶点缓存，避免每帧分配对象。
 */
@Stable
class DissolveParticleBatch private constructor(
    val particleCount: Int,
    val halfSizePx: Float,
    private val density: Float,
    internal val uvX: FloatArray,
    internal val posX: FloatArray,
    internal val posY: FloatArray,
    internal val velX: FloatArray,
    internal val velY: FloatArray,
    internal val life: FloatArray,
    internal val baseRgb: IntArray,
    internal val baseAlpha: IntArray,
    internal val cleared: BooleanArray,
) {
    val vertexCount: Int = particleCount * 6
    val vertexPositions: FloatArray = FloatArray(vertexCount * 2)
    val vertexColors: IntArray = IntArray(vertexCount)

    var simTime: Float = 0f
        private set

    var aliveParticleCount: Int = particleCount
        private set

    val isFinished: Boolean
        get() = aliveParticleCount == 0 || simTime > MessageDissolveSpec.LONGEVITY + MessageDissolveSpec.DEAD_EXTRA_TIME

    init {
        writeAllActiveVertices()
    }

    private fun writeAllActiveVertices() {
        for (i in 0 until particleCount) {
            if (life[i] <= 0f) {
                clearParticleQuad(i)
            } else {
                writeParticleQuad(i, life[i])
            }
        }
    }

    private fun writeParticleQuad(index: Int, currentLife: Float) {
        val alphaRatio = (currentLife / MessageDissolveSpec.ALPHA_FADE_THRESHOLD).coerceIn(0f, 1f)
        val alphaByte = (baseAlpha[index] * alphaRatio).roundToInt().coerceIn(0, 255)
        val color = (alphaByte shl 24) or baseRgb[index]
        val cx = posX[index]
        val cy = posY[index]
        val l = cx - halfSizePx
        val t = cy - halfSizePx
        val r = cx + halfSizePx
        val b = cy + halfSizePx

        val pBase = index * 12
        vertexPositions[pBase] = l
        vertexPositions[pBase + 1] = t
        vertexPositions[pBase + 2] = r
        vertexPositions[pBase + 3] = t
        vertexPositions[pBase + 4] = l
        vertexPositions[pBase + 5] = b
        vertexPositions[pBase + 6] = r
        vertexPositions[pBase + 7] = t
        vertexPositions[pBase + 8] = r
        vertexPositions[pBase + 9] = b
        vertexPositions[pBase + 10] = l
        vertexPositions[pBase + 11] = b

        val cBase = index * 6
        vertexColors[cBase] = color
        vertexColors[cBase + 1] = color
        vertexColors[cBase + 2] = color
        vertexColors[cBase + 3] = color
        vertexColors[cBase + 4] = color
        vertexColors[cBase + 5] = color
    }

    private fun clearParticleQuad(index: Int) {
        if (cleared[index]) return
        cleared[index] = true
        val pBase = index * 12
        for (k in 0 until 12) {
            vertexPositions[pBase + k] = 0f
        }
        val cBase = index * 6
        for (k in 0 until 6) {
            vertexColors[cBase + k] = 0
        }
    }

    internal fun translate(dx: Float, dy: Float) {
        if (dx == 0f && dy == 0f) return
        val posXArr = posX
        val posYArr = posY
        val clearedArr = cleared
        val vPos = vertexPositions
        for (i in 0 until particleCount) {
            posXArr[i] += dx
            posYArr[i] += dy
            if (!clearedArr[i]) {
                val pBase = i * 12
                vPos[pBase] += dx
                vPos[pBase + 1] += dy
                vPos[pBase + 2] += dx
                vPos[pBase + 3] += dy
                vPos[pBase + 4] += dx
                vPos[pBase + 5] += dy
                vPos[pBase + 6] += dx
                vPos[pBase + 7] += dy
                vPos[pBase + 8] += dx
                vPos[pBase + 9] += dy
                vPos[pBase + 10] += dx
                vPos[pBase + 11] += dy
            }
        }
    }

    fun step(deltaSeconds: Float) {
        val clampedDt = deltaSeconds.coerceIn(0f, 0.05f)
        val scaledDt = clampedDt * MessageDissolveSpec.TIME_SCALE
        simTime += scaledDt
        val curSimTime = simTime
        val effectFraction =
            (curSimTime.coerceIn(0f, MessageDissolveSpec.EFFECT_FRACTION_DURATION)) /
                MessageDissolveSpec.EFFECT_FRACTION_DURATION
        val oneMinusEffect = 1f - effectFraction

        val uvXArr = uvX
        val posXArr = posX
        val posYArr = posY
        val velXArr = velX
        val velYArr = velY
        val lifeArr = life
        val baseRgbArr = baseRgb
        val baseAlphaArr = baseAlpha
        val clearedArr = cleared
        val vPos = vertexPositions
        val vCol = vertexColors
        val half = halfSizePx
        val count = particleCount

        val baseAct = MessageDissolveSpec.PARTICLE_ACTIVATION_LEAD + curSimTime
        val uvOffset = MessageDissolveSpec.UV_OFFSET
        val actWindow = MessageDissolveSpec.PARTICLE_ACTIVATION_WINDOW
        val invActWindow = 1f / actWindow
        val horizAccelBase = MessageDissolveSpec.HORIZONTAL_DRIFT_ACCEL * oneMinusEffect * density
        val vertAccelBase = MessageDissolveSpec.VERTICAL_UP_ACCEL * density
        val lifeDecayRate = MessageDissolveSpec.LIFE_DECAY_RATE
        val fadeThreshold = MessageDissolveSpec.ALPHA_FADE_THRESHOLD
        val invFadeThreshold = 1f / fadeThreshold
        val advance = scaledDt > 0f

        var liveCount = 0
        for (i in 0 until count) {
            val curLife = lifeArr[i]
            if (curLife <= 0f) {
                if (!clearedArr[i]) clearParticleQuad(i)
                continue
            }

            if (advance) {
                val rawAct = baseAct - uvXArr[i] * uvOffset
                if (rawAct > 0f) {
                    val activation = if (rawAct >= actWindow) 1f else rawAct * invActWindow
                    val stepDt = scaledDt * activation
                    val vx = velXArr[i]
                    val vy = velYArr[i]
                    val nx = posXArr[i] + vx * stepDt
                    val ny = posYArr[i] + vy * stepDt
                    posXArr[i] = nx
                    posYArr[i] = ny
                    velXArr[i] = vx + (if (vx > 0f) horizAccelBase else -horizAccelBase) * stepDt
                    velYArr[i] = vy + vertAccelBase * stepDt
                    val nextLife = curLife - lifeDecayRate * stepDt
                    if (nextLife <= 0f) {
                        lifeArr[i] = 0f
                        clearParticleQuad(i)
                        continue
                    }
                    lifeArr[i] = nextLife

                    val alphaByte = if (nextLife >= fadeThreshold) {
                        baseAlphaArr[i]
                    } else {
                        (baseAlphaArr[i] * (nextLife * invFadeThreshold)).roundToInt().coerceIn(0, 255)
                    }
                    val color = (alphaByte shl 24) or baseRgbArr[i]
                    val l = nx - half
                    val t = ny - half
                    val r = nx + half
                    val b = ny + half

                    val pBase = i * 12
                    vPos[pBase] = l
                    vPos[pBase + 1] = t
                    vPos[pBase + 2] = r
                    vPos[pBase + 3] = t
                    vPos[pBase + 4] = l
                    vPos[pBase + 5] = b
                    vPos[pBase + 6] = r
                    vPos[pBase + 7] = t
                    vPos[pBase + 8] = r
                    vPos[pBase + 9] = b
                    vPos[pBase + 10] = l
                    vPos[pBase + 11] = b

                    val cBase = i * 6
                    vCol[cBase] = color
                    vCol[cBase + 1] = color
                    vCol[cBase + 2] = color
                    vCol[cBase + 3] = color
                    vCol[cBase + 4] = color
                    vCol[cBase + 5] = color
                }
            }
            liveCount++
        }
        aliveParticleCount = liveCount
    }

    companion object {
        private const val MIN_ALPHA = 12

        fun fromPixels(
            pixels: IntArray,
            width: Int,
            height: Int,
            originX: Float,
            originY: Float,
            density: Float,
            maxParticles: Int = MessageDissolveSpec.DEFAULT_MAX_PARTICLES_PER_MESSAGE,
            seed: Float = Random.nextFloat() * 2f,
        ): DissolveParticleBatch? {
            if (width <= 0 || height <= 0 || pixels.size < width * height || maxParticles <= 0) return null

            var contentMinX = width
            var contentMaxX = -1
            var contentMinY = height
            var contentMaxY = -1
            var opaqueCount = 0
            for (y in 0 until height) {
                val rowOffset = y * width
                for (x in 0 until width) {
                    val alpha = (pixels[rowOffset + x] ushr 24) and 0xFF
                    if (alpha >= MIN_ALPHA) {
                        if (x < contentMinX) contentMinX = x
                        if (x > contentMaxX) contentMaxX = x
                        if (y < contentMinY) contentMinY = y
                        if (y > contentMaxY) contentMaxY = y
                        opaqueCount++
                    }
                }
            }
            if (opaqueCount == 0 || contentMaxX < contentMinX || contentMaxY < contentMinY) return null

            val minStep = maxOf(1, (0.4f * density).roundToInt())
            val adaptiveStep = ceil(sqrt(opaqueCount.toDouble() / maxParticles.toDouble())).toInt()
            val step = maxOf(minStep, adaptiveStep)

            // Align start coordinates to multiples of `step` so the sampled grid matches (0, step, 2*step, ...)
            // bit-for-bit while skipping transparent margins and bounding scratch capacity tightly.
            val startX = ((contentMinX + step - 1) / step) * step
            val startY = ((contentMinY + step - 1) / step) * step
            if (startX > contentMaxX || startY > contentMaxY) return null
            val boundedCols = ((contentMaxX - startX) / step) + 1
            val boundedRows = ((contentMaxY - startY) / step) + 1
            val capacity = minOf(boundedCols * boundedRows, opaqueCount).coerceAtLeast(1)

            val tmpUvX = FloatArray(capacity)
            val tmpPosX = FloatArray(capacity)
            val tmpPosY = FloatArray(capacity)
            val tmpVelX = FloatArray(capacity)
            val tmpVelY = FloatArray(capacity)
            val tmpLife = FloatArray(capacity)
            val tmpRgb = IntArray(capacity)
            val tmpAlpha = IntArray(capacity)

            val safeDensity = density.coerceAtLeast(0.5f)
            val invSpanX = 1f / maxOf(1, contentMaxX - contentMinX).toFloat()
            val invSpanY = 1f / maxOf(1, height - 1).toFloat()
            val speedScale = MessageDissolveSpec.INITIAL_SPEED_BASE * safeDensity
            val twoPi = (PI * 2.0).toFloat()
            val lifeMinScaled = MessageDissolveSpec.LIFE_MIN / MessageDissolveSpec.LIFE_SCALE
            val lifeRangeScaled = (MessageDissolveSpec.LIFE_MAX - MessageDissolveSpec.LIFE_MIN) / MessageDissolveSpec.LIFE_SCALE

            var count = 0
            var y = startY
            while (y <= contentMaxY) {
                val rowOffset = y * width
                val v = y.toFloat() * invSpanY
                val threeV = 3f * v
                val fiveV = 5f * v
                val py = originY + y.toFloat()
                var x = startX
                while (x <= contentMaxX) {
                    val argb = pixels[rowOffset + x]
                    val alpha = (argb ushr 24) and 0xFF
                    if (alpha >= MIN_ALPHA && count < capacity) {
                        val u = (x - contentMinX).toFloat() * invSpanX
                        val dir = MessageDissolveSpec.hashRand(3f * u, threeV, seed) * twoPi
                        val speed = (0.1f + MessageDissolveSpec.hashRand(5f * u, fiveV, seed) * 0.1f) * speedScale
                        val pLife = lifeMinScaled + MessageDissolveSpec.hashRand(u, v, seed) * lifeRangeScaled

                        tmpUvX[count] = u
                        tmpPosX[count] = originX + x.toFloat()
                        tmpPosY[count] = py
                        tmpVelX[count] = cos(dir) * speed
                        tmpVelY[count] = sin(dir) * speed
                        tmpLife[count] = pLife
                        tmpRgb[count] = argb and 0x00FFFFFF
                        tmpAlpha[count] = alpha
                        count++
                    }
                    x += step
                }
                y += step
            }
            if (count == 0) return null

            val halfSize = maxOf(0.8f, (step + 1f) * 0.5f)
            val exactFit = count == capacity
            return DissolveParticleBatch(
                particleCount = count,
                halfSizePx = halfSize,
                density = safeDensity,
                uvX = if (exactFit) tmpUvX else tmpUvX.copyOf(count),
                posX = if (exactFit) tmpPosX else tmpPosX.copyOf(count),
                posY = if (exactFit) tmpPosY else tmpPosY.copyOf(count),
                velX = if (exactFit) tmpVelX else tmpVelX.copyOf(count),
                velY = if (exactFit) tmpVelY else tmpVelY.copyOf(count),
                life = if (exactFit) tmpLife else tmpLife.copyOf(count),
                baseRgb = if (exactFit) tmpRgb else tmpRgb.copyOf(count),
                baseAlpha = if (exactFit) tmpAlpha else tmpAlpha.copyOf(count),
                cleared = BooleanArray(count),
            )
        }
    }
}

expect fun DrawScope.drawDissolveParticleBatch(batch: DissolveParticleBatch)

/**
 * Releases a strictly local, unescaped [ImageBitmap] produced by `GraphicsLayer.toImageBitmap()`
 * immediately after its pixels have been copied into a CPU `IntArray`.
 * MUST NEVER be called on any [ImageBitmap] held by Compose UI state or caches.
 */
internal expect fun releaseCapturedDissolveBitmap(bitmap: ImageBitmap)

internal class DissolveItemHost(
    var coords: LayoutCoordinates?,
    var graphicsLayer: GraphicsLayer? = null,
)

/**
 * 协调聊天列表行截图与粒子抹消动效的控制器。
 */
@Stable
class MessageDissolveController {
    private var containerCoords: LayoutCoordinates? = null
    internal var listTopY by mutableFloatStateOf(0f)
        private set

    internal val capturingKeys = mutableStateMapOf<String, Boolean>()
    internal val revealingNoticeKeys = mutableStateMapOf<String, Long>()
    internal val activeBatches = mutableStateListOf<DissolveParticleBatch>()
    internal var frameTick by mutableLongStateOf(0L)
        private set

    private var revealTokenSeq = 0L
    private val itemHosts = HashMap<String, DissolveItemHost>()
    private val dissolvingKeys = HashSet<String>()

    val hasActiveBatches: Boolean
        get() = activeBatches.isNotEmpty()

    fun isDissolving(stableKey: String): Boolean =
        stableKey.isNotBlank() && dissolvingKeys.contains(stableKey)

    fun registerReplacementReveal(stableKey: String) {
        val trimmed = stableKey.trim()
        if (trimmed.isEmpty()) return
        if (revealingNoticeKeys.size >= MAX_REVEALING_NOTICE_KEYS && !revealingNoticeKeys.containsKey(trimmed)) {
            var oldestKey: String? = null
            var oldestToken = Long.MAX_VALUE
            for ((k, tok) in revealingNoticeKeys) {
                if (tok < oldestToken) {
                    oldestToken = tok
                    oldestKey = k
                }
            }
            if (oldestKey != null) {
                revealingNoticeKeys.remove(oldestKey)
            }
        }
        revealingNoticeKeys[trimmed] = ++revealTokenSeq
    }

    fun clear() {
        capturingKeys.clear()
        revealingNoticeKeys.clear()
        activeBatches.clear()
        itemHosts.clear()
        dissolvingKeys.clear()
    }

    fun clearReplacementReveal(stableKey: String, token: Long? = null) {
        val trimmed = stableKey.trim()
        if (trimmed.isEmpty()) return
        if (token == null || revealingNoticeKeys[trimmed] == token) {
            revealingNoticeKeys.remove(trimmed)
        }
    }

    fun isRevealingReplacement(stableKey: String): Boolean =
        stableKey.isNotBlank() && revealingNoticeKeys.containsKey(stableKey)

    fun hasVisibleHost(stableKey: String): Boolean {
        val host = itemHosts[stableKey] ?: return false
        val bounds = relativeBoundsOf(host.coords) ?: return false
        val rootHeight = containerCoords?.size?.height?.toFloat() ?: 0f
        return !(rootHeight > 0f && (bounds.bottom <= listTopY || bounds.top >= rootHeight))
    }

    fun updateContainerCoords(coords: LayoutCoordinates) {
        containerCoords = coords
    }

    fun updateListTop(coords: LayoutCoordinates, extraTopPx: Float = 0f) {
        val root = containerCoords ?: return
        if (!root.isAttached || !coords.isAttached) return
        val topLeft = root.localPositionOf(coords, Offset.Zero)
        val nextTop = topLeft.y + extraTopPx
        if (listTopY != nextTop) {
            listTopY = nextTop
        }
    }

    internal fun registerItemCoords(stableKey: String, coords: LayoutCoordinates) {
        val existing = itemHosts[stableKey]
        if (existing != null) {
            existing.coords = coords
        } else {
            itemHosts[stableKey] = DissolveItemHost(coords, null)
        }
    }

    internal fun registerItemHost(stableKey: String, coords: LayoutCoordinates, graphicsLayer: GraphicsLayer) {
        val existing = itemHosts[stableKey]
        if (existing != null) {
            existing.coords = coords
            existing.graphicsLayer = graphicsLayer
        } else {
            itemHosts[stableKey] = DissolveItemHost(coords, graphicsLayer)
        }
    }

    internal fun registerCaptureLayer(stableKey: String, graphicsLayer: GraphicsLayer?) {
        val existing = itemHosts[stableKey]
        if (existing != null) {
            existing.graphicsLayer = graphicsLayer
        }
    }

    internal fun unregisterItemHost(stableKey: String) {
        itemHosts.remove(stableKey)
        capturingKeys.remove(stableKey)
    }

    private fun relativeBoundsOf(itemCoords: LayoutCoordinates?): Rect? {
        val root = containerCoords ?: return null
        if (!root.isAttached || itemCoords == null || !itemCoords.isAttached) return null
        val topLeft = root.localPositionOf(itemCoords, Offset.Zero)
        val size = itemCoords.size
        if (size.width <= 0 || size.height <= 0) return null
        return Rect(topLeft, Size(size.width.toFloat(), size.height.toFloat()))
    }

    /**
     * 先按需等待前置动画并截帧生成粒子批次，再同步回调 [onCommitDelete] 移除消息，保证视觉无缝衔接。
     */
    suspend fun dissolveAndCommit(
        stableKeys: List<String>,
        density: Float,
        beforeCapture: (suspend () -> Unit)? = null,
        replacementRevealKey: String? = null,
        onCommitDelete: () -> Unit,
    ) {
        val uniqueKeys = stableKeys.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (uniqueKeys.isEmpty()) {
            onCommitDelete()
            return
        }

        dissolvingKeys.addAll(uniqueKeys)
        try {
            beforeCapture?.invoke()

            val root = containerCoords
            val rootHeight = root?.size?.height?.toFloat() ?: 0f
            val visibleHosts = uniqueKeys.mapNotNull { key ->
                val host = itemHosts[key] ?: return@mapNotNull null
                val bounds = relativeBoundsOf(host.coords) ?: return@mapNotNull null
                if (rootHeight > 0f && (bounds.bottom <= listTopY || bounds.top >= rootHeight)) {
                    return@mapNotNull null
                }
                Triple(key, host, bounds)
            }

            if (visibleHosts.isEmpty()) {
                return
            }

            visibleHosts.forEach { (key, _, _) -> capturingKeys[key] = true }

            // 等待三帧以确保惰性挂载的 GraphicsLayer 完成组合与重绘录制
            withFrameNanos { }
            withFrameNanos { }
            withFrameNanos { }

            val perItemLimit = (MessageDissolveSpec.DEFAULT_MAX_PARTICLES_TOTAL / visibleHosts.size)
                .coerceIn(1_500, MessageDissolveSpec.DEFAULT_MAX_PARTICLES_PER_MESSAGE)

            val createdEntries = ArrayList<Triple<DissolveItemHost, Rect, DissolveParticleBatch>>(visibleHosts.size)
            for ((_, host, initialBounds) in visibleHosts) {
                val layer = host.graphicsLayer ?: continue
                val captureBounds = relativeBoundsOf(host.coords) ?: initialBounds
                val bitmap: ImageBitmap = try {
                    layer.toImageBitmap()
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    continue
                }
                val w = bitmap.width
                val h = bitmap.height
                val pixels: IntArray? = try {
                    if (w <= 0 || h <= 0) {
                        null
                    } else {
                        val buf = IntArray(w * h)
                        val ok = runCatching {
                            bitmap.readPixels(buffer = buf, startX = 0, startY = 0, width = w, height = h)
                        }.isSuccess
                        if (ok) buf else null
                    }
                } finally {
                    releaseCapturedDissolveBitmap(bitmap)
                }
                if (pixels == null) continue
                val batch = withContext(Dispatchers.Default) {
                    DissolveParticleBatch.fromPixels(
                        pixels = pixels,
                        width = w,
                        height = h,
                        originX = captureBounds.left,
                        originY = captureBounds.top,
                        density = density,
                        maxParticles = perItemLimit,
                    )
                }
                if (batch != null) {
                    createdEntries.add(Triple(host, captureBounds, batch))
                }
            }
            if (createdEntries.isNotEmpty()) {
                val newBatches = ArrayList<DissolveParticleBatch>(createdEntries.size)
                for ((host, captureBounds, batch) in createdEntries) {
                    val latestBounds = relativeBoundsOf(host.coords)
                    if (latestBounds != null) {
                        val dx = latestBounds.left - captureBounds.left
                        val dy = latestBounds.top - captureBounds.top
                        batch.translate(dx, dy)
                    }
                    newBatches.add(batch)
                }
                if (!replacementRevealKey.isNullOrBlank()) {
                    registerReplacementReveal(replacementRevealKey)
                }
                activeBatches.addAll(newBatches)
            }
        } finally {
            uniqueKeys.forEach { key ->
                capturingKeys.remove(key)
                dissolvingKeys.remove(key)
            }
            onCommitDelete()
        }
    }

    internal fun stepBatches(deltaSeconds: Float) {
        if (activeBatches.isEmpty()) return
        for (i in activeBatches.lastIndex downTo 0) {
            val batch = activeBatches[i]
            batch.step(deltaSeconds)
            if (batch.isFinished) {
                activeBatches.removeAt(i)
            }
        }
        frameTick++
    }

    companion object {
        private const val MAX_REVEALING_NOTICE_KEYS = 64
    }
}

private data class DissolveTopInsetClipShape(private val top: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val t = top.coerceIn(0f, size.height)
        return Outline.Rectangle(Rect(0f, t, size.width, size.height))
    }
}

/**
 * 挂载在消息行外层容器上，仅在该行被请求删除截帧时惰性挂载 GraphicsLayer 录制一帧，平常零图层与滚动定位开销。
 */
@Composable
fun Modifier.messageDissolveCapture(
    stableKey: String,
    controller: MessageDissolveController?,
): Modifier {
    if (controller == null || stableKey.isBlank()) return this
    val isCapturing by remember(controller, stableKey) {
        derivedStateOf { controller.capturingKeys.containsKey(stableKey) }
    }

    DisposableEffect(stableKey, controller) {
        onDispose {
            controller.unregisterItemHost(stableKey)
        }
    }

    val base = this.onPlaced { coords ->
        controller.registerItemCoords(stableKey, coords)
    }
    if (!isCapturing) {
        return base
    }
    val graphicsLayer = rememberGraphicsLayer()
    DisposableEffect(stableKey, controller, graphicsLayer) {
        controller.registerCaptureLayer(stableKey, graphicsLayer)
        onDispose {
            controller.registerCaptureLayer(stableKey, null)
        }
    }
    return base.drawWithContent {
        graphicsLayer.record {
            this@drawWithContent.drawContent()
        }
        drawLayer(graphicsLayer)
    }
}

/**
 * 挂载在消息行外层容器上，仅当该行作为粒子抹消的原子替换提示条首次出现时，
 * 延迟一小段破散时间后执行柔和的淡入与轻缩放，避免第 0 帧生硬闪现。
 */
@Composable
fun Modifier.messageDissolveReplacementReveal(
    stableKey: String,
    controller: MessageDissolveController?,
): Modifier {
    if (controller == null || stableKey.isBlank()) return this
    val revealToken by remember(controller, stableKey) {
        derivedStateOf { controller.revealingNoticeKeys[stableKey] }
    }
    val token = revealToken ?: return this
    val progress = remember(stableKey, token) { Animatable(0f) }
    LaunchedEffect(stableKey, token) {
        try {
            delay(MessageDissolveSpec.REPLACEMENT_REVEAL_DELAY_MS.toLong())
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = MessageDissolveSpec.REPLACEMENT_REVEAL_DURATION_MS,
                    easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f),
                ),
            )
        } finally {
            controller.clearReplacementReveal(stableKey, token)
        }
    }
    return this.graphicsLayer {
        val p = progress.value.coerceIn(0f, 1f)
        alpha = p
        val s = MessageDissolveSpec.REPLACEMENT_REVEAL_INITIAL_SCALE +
            (1f - MessageDissolveSpec.REPLACEMENT_REVEAL_INITIAL_SCALE) * p
        scaleX = s
        scaleY = s
    }
}

/**
 * 聊天根容器内的粒子抹消覆盖层，驱动并渲染所有进行中的删除粒子批次。
 */
@Composable
fun MessageDissolveOverlay(
    controller: MessageDissolveController,
    modifier: Modifier = Modifier,
) {
    val active = controller.activeBatches.isNotEmpty()
    if (!active) return

    LaunchedEffect(active) {
        var lastFrameNs = -1L
        while (controller.activeBatches.isNotEmpty()) {
            withFrameNanos { frameNs ->
                val dt = if (lastFrameNs < 0L) 0f else ((frameNs - lastFrameNs) / 1_000_000_000.0).toFloat()
                lastFrameNs = frameNs
                controller.stepBatches(dt)
            }
        }
    }

    val listTopY = controller.listTopY
    val clipShape = remember(listTopY) {
        if (listTopY > 0f) DissolveTopInsetClipShape(listTopY) else null
    }
    val clipModifier = if (clipShape != null) modifier.clip(clipShape) else modifier

    Canvas(modifier = clipModifier.fillMaxSize()) {
        // 读取 frameTick 以建立状态订阅，在每帧渲染全部活跃粒子批次
        controller.frameTick
        val batches = controller.activeBatches
        for (i in 0 until batches.size) {
            drawDissolveParticleBatch(batches[i])
        }
    }
}
