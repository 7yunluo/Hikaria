// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.liquid

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop as KyantBackdrop
import com.kyant.backdrop.BackdropEffectScope as KyantBackdropEffectScope
import com.kyant.backdrop.drawBackdrop as kyantDrawBackdrop
import com.kyant.backdrop.drawPlainBackdrop as kyantDrawPlainBackdrop
import com.kyant.backdrop.effects.blur as kyantBlur
import com.kyant.backdrop.effects.lens as kyantLens
import com.kyant.backdrop.effects.vibrancy as kyantVibrancy
import com.kyant.backdrop.highlight.Highlight as KyantHighlight
import com.kyant.backdrop.shadow.Shadow as KyantShadow
import im.yunluo7.hikaria.ui.theme.GlassMaterialStyle
import im.yunluo7.hikaria.ui.theme.LocalLiquidGlass
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.BackdropEffectScope
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 全窗唯一底层采样源（由 WallpaperLayer 提供）。
 * 遵守单层玻璃铁律：只允许外层浮岛面板以及直接铺在壁纸上的聊天气泡/输入控件采样此 Backdrop，
 * 面板内部子组件严禁再挂 drawBackdrop。
 */
val LocalRootBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * 当前作用域的 Backdrop 采样源。
 * 默认回退到 [LocalRootBackdrop]；在聊天面板顶栏/底栏等浮层作用域中，可提供合并了消息列表内容的 [CombinedBackdrop]。
 */
val LocalBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * 液态玻璃模式下的全窗底层采样源（由 WallpaperLayer 提供）。
 */
val LocalLiquidRootBackdrop = staticCompositionLocalOf<KyantBackdrop?> { null }

/**
 * 液态玻璃模式下当前作用域的采样源（默认回退到 [LocalLiquidRootBackdrop]）。
 */
val LocalLiquidBackdrop = staticCompositionLocalOf<KyantBackdrop?> { null }

/**
 * 静态侧栏面板的离线预烘壁纸快照：直接通过 GPU 纹理贴图绘制，跳过每帧 Offscreen + Blur/Lens Pass。
 */
@Stable
class StaticPanelWallpaperSnapshot(
    val bitmap: ImageBitmap,
    val fitCover: Boolean,
    val rootCoordsProvider: () -> LayoutCoordinates?,
)

val LocalPreBlurredPanelSnapshot = staticCompositionLocalOf<StaticPanelWallpaperSnapshot?> { null }

/**
 * 标记窗口当前是否处于原生拖拽缩放过程中；使用 compositionLocalOf 以避免整棵树全量重组。
 */
val LocalWindowLiveResizing = compositionLocalOf { false }

enum class GlassPanelRole {
    PANEL,
    CAPSULE,
    POPOVER,
}

internal fun Shape.supportsLiquidLens(): Boolean =
    this is CornerBasedShape

private class PanelCoordsHolder {
    var coords: LayoutCoordinates? = null
}

private fun blendGlassColor(a: Color, b: Color, ratio: Float): Color {
    val t = ratio.coerceIn(0f, 1f)
    val inv = 1f - t
    return Color(
        red = (a.red * inv + b.red * t).coerceIn(0f, 1f),
        green = (a.green * inv + b.green * t).coerceIn(0f, 1f),
        blue = (a.blue * inv + b.blue * t).coerceIn(0f, 1f),
        alpha = 1f,
    )
}

private fun DrawScope.drawAlignedWallpaperSnapshot(
    snapshot: StaticPanelWallpaperSnapshot,
    panelCoords: LayoutCoordinates?,
) {
    val target = panelCoords ?: return
    val root = snapshot.rootCoordsProvider() ?: return
    if (!target.isAttached || !root.isAttached) return
    val rootW = root.size.width.toFloat()
    val rootH = root.size.height.toFloat()
    if (rootW <= 1f || rootH <= 1f) return
    val bmpW = snapshot.bitmap.width.toFloat()
    val bmpH = snapshot.bitmap.height.toFloat()
    if (bmpW <= 1f || bmpH <= 1f) return

    val scale = if (snapshot.fitCover) {
        max(rootW / bmpW, rootH / bmpH)
    } else {
        min(rootW / bmpW, rootH / bmpH)
    }
    val dstW = (bmpW * scale).roundToInt().coerceAtLeast(1)
    val dstH = (bmpH * scale).roundToInt().coerceAtLeast(1)
    val dstX = ((rootW - dstW) * 0.5f).roundToInt()
    val dstY = ((rootH - dstH) * 0.5f).roundToInt()

    val offset = try {
        root.localPositionOf(target, Offset.Zero)
    } catch (_: Exception) {
        target.positionInWindow() - root.positionInWindow()
    }
    translate(left = -offset.x, top = -offset.y) {
        drawImage(
            image = snapshot.bitmap,
            dstOffset = IntOffset(dstX, dstY),
            dstSize = IntSize(dstW, dstH),
        )
    }
}

/**
 * 将底层壁纸与上层实时内容（如全铺滚动聊天列表）合成为单个 Backdrop，供浮层面板一次采样模糊。
 */
@Immutable
class CombinedBackdrop(
    private val first: Backdrop,
    private val second: Backdrop,
) : Backdrop {
    override val isCoordinatesDependent: Boolean
        get() = first.isCoordinatesDependent || second.isCoordinatesDependent

    override val offsetResidualX: Float
        get() = second.offsetResidualX

    override val offsetResidualY: Float
        get() = second.offsetResidualY

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
        downscaleFactor: Int,
    ) {
        with(first) {
            drawBackdrop(density, coordinates, layerBlock, downscaleFactor)
        }
        with(second) {
            drawBackdrop(density, coordinates, layerBlock, downscaleFactor)
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CombinedBackdrop) return false
        return first == other.first && second == other.second
    }

    override fun hashCode(): Int = 31 * first.hashCode() + second.hashCode()
}

private val RectangleShapeProvider: () -> Shape = { RectangleShape }
private val EmptyDrawSurface: DrawScope.() -> Unit = {}

private val TopMessageBlurMaskBrush = Brush.verticalGradient(
    0.00f to Color.Transparent,
    0.22f to Color.Black.copy(alpha = 0.25f),
    0.48f to Color.Black.copy(alpha = 0.55f),
    0.78f to Color.Black.copy(alpha = 0.20f),
    1.00f to Color.Transparent,
)

private val BottomMessageBlurMaskBrush = Brush.verticalGradient(
    0.00f to Color.Transparent,
    0.25f to Color.Black.copy(alpha = 0.22f),
    0.52f to Color.Black.copy(alpha = 0.48f),
    0.80f to Color.Black.copy(alpha = 0.18f),
    1.00f to Color.Transparent,
)

private val OffscreenLayerBlock: GraphicsLayerScope.() -> Unit = {
    compositingStrategy = CompositingStrategy.Offscreen
}

/**
 * 单趟录制的双协议 Backdrop（同时实现 Miuix [Backdrop] 与 Kyant [KyantBackdrop]）。
 *
 * 标准 `layerBackdrop` 在单帧内会先后两次调用 `drawContent()`（先直接绘制到目标，再二次遍历子树录制到 `GraphicsLayer`）。
 * [SinglePassLayerBackdrop] 仅执行一次 `graphicsLayer.record { drawContent() }`，再直接 `drawLayer(graphicsLayer)` 回放，
 * 将聊天列表与根壁纸的绘制遍历开销减半；对静态内容（传入 [staticContentKey]）更可在 key 与尺寸未变时完全跳过重录。
 */
@Stable
class SinglePassLayerBackdrop(
    val graphicsLayer: GraphicsLayer,
) : Backdrop, KyantBackdrop {
    override val isCoordinatesDependent: Boolean = true

    internal var layerCoordinates: LayoutCoordinates? by mutableStateOf(null)

    private var _offsetResidualX: Float = 0f
    private var _offsetResidualY: Float = 0f

    override val offsetResidualX: Float
        get() = _offsetResidualX

    override val offsetResidualY: Float
        get() = _offsetResidualY

    internal var lastStaticKey: Any? = null
    internal var lastRecordedSize: IntSize = IntSize.Zero
    internal var hasRecordedOnce: Boolean = false

    fun invalidateStaticCache() {
        hasRecordedOnce = false
        lastStaticKey = null
        lastRecordedSize = IntSize.Zero
    }

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
        downscaleFactor: Int,
    ) {
        drawBackdropInternal(coordinates, downscaleFactor)
    }

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        drawBackdropInternal(coordinates, downscaleFactor = 1)
    }

    private fun DrawScope.drawBackdropInternal(
        coordinates: LayoutCoordinates?,
        downscaleFactor: Int,
    ) {
        val targetCoords = coordinates ?: return
        val sourceCoords = layerCoordinates ?: return
        if (!targetCoords.isAttached || !sourceCoords.isAttached) return
        if (graphicsLayer.isReleased) return
        val offset = try {
            sourceCoords.localPositionOf(targetCoords, Offset.Zero)
        } catch (_: Exception) {
            targetCoords.positionInWindow() - sourceCoords.positionInWindow()
        }
        withTransform({
            if (downscaleFactor > 1) {
                val invScale = 1f / downscaleFactor
                val sx = offset.x * invScale
                val sy = offset.y * invScale
                val snappedX = (Math.rint(sx * 0.5).toInt() * 2).toFloat()
                val snappedY = (Math.rint(sy * 0.5).toInt() * 2).toFloat()
                _offsetResidualX = (sx - snappedX) * downscaleFactor
                _offsetResidualY = (sy - snappedY) * downscaleFactor
                translate(left = -snappedX, top = -snappedY)
                scale(scaleX = invScale, scaleY = invScale, pivot = Offset.Zero)
            } else {
                _offsetResidualX = 0f
                _offsetResidualY = 0f
                translate(left = -offset.x, top = -offset.y)
            }
        }) {
            drawLayer(graphicsLayer)
        }
    }
}

@Composable
fun rememberSinglePassLayerBackdrop(): SinglePassLayerBackdrop {
    val graphicsLayer = rememberGraphicsLayer()
    return remember(graphicsLayer) { SinglePassLayerBackdrop(graphicsLayer) }
}

private class SinglePassBackdropNode(
    var backdrop: SinglePassLayerBackdrop,
    var staticContentKey: Any?,
) : Modifier.Node(), DrawModifierNode, LayoutAwareModifierNode {
    var latestCoordinates: LayoutCoordinates? = null

    override fun onPlaced(coordinates: LayoutCoordinates) {
        if (coordinates.isAttached) {
            latestCoordinates = coordinates
            if (backdrop.layerCoordinates !== coordinates) {
                backdrop.layerCoordinates = coordinates
            }
        }
    }

    override fun onDetach() {
        latestCoordinates = null
        backdrop.layerCoordinates = null
    }

    override fun ContentDrawScope.draw() {
        val layer = backdrop.graphicsLayer
        if (layer.isReleased) {
            drawContent()
            return
        }
        val w = size.width.roundToInt()
        val h = size.height.roundToInt()
        if (w <= 0 || h <= 0) {
            drawContent()
            return
        }
        val currentSize = IntSize(w, h)
        val key = staticContentKey
        val canReuseStatic = key != null &&
            backdrop.hasRecordedOnce &&
            backdrop.lastStaticKey == key &&
            backdrop.lastRecordedSize == currentSize
        if (!canReuseStatic) {
            layer.record(size = currentSize) {
                this@draw.drawContent()
            }
            backdrop.lastStaticKey = key
            backdrop.lastRecordedSize = currentSize
            backdrop.hasRecordedOnce = true
        }
        drawLayer(layer)
    }
}

private data class SinglePassBackdropElement(
    val backdrop: SinglePassLayerBackdrop,
    val staticContentKey: Any?,
) : ModifierNodeElement<SinglePassBackdropNode>() {
    override fun create(): SinglePassBackdropNode = SinglePassBackdropNode(backdrop, staticContentKey)

    override fun update(node: SinglePassBackdropNode) {
        var needsInvalidate = false
        if (node.backdrop !== backdrop) {
            node.backdrop.layerCoordinates = null
            node.backdrop = backdrop
            val coords = node.latestCoordinates
            if (coords != null && coords.isAttached) {
                backdrop.layerCoordinates = coords
            }
            needsInvalidate = true
        }
        if (node.staticContentKey != staticContentKey) {
            node.staticContentKey = staticContentKey
            needsInvalidate = true
        }
        if (needsInvalidate) {
            node.invalidateDraw()
        }
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "singlePassLayerBackdrop"
    }
}

/**
 * 将当前节点子树单趟录制到 [backdrop] 并回放。
 * 对静态内容（如壁纸层）传入 [staticContentKey]，在 key 与尺寸未变化时滚动帧直接复用已录制图层，避免重复遍历绘制。
 */
fun Modifier.singlePassLayerBackdrop(
    backdrop: SinglePassLayerBackdrop,
    staticContentKey: Any? = null,
): Modifier = this.then(SinglePassBackdropElement(backdrop, staticContentKey))

private val EdgeFadeTopStops: Array<Pair<Float, Color>> = arrayOf(
    0.00f to Color.Transparent,
    0.28f to Color.Transparent,
    0.57f to Color.Black.copy(alpha = 0.32f),
    0.81f to Color.Black.copy(alpha = 0.78f),
    1.00f to Color.Black,
)

private val EdgeFadeBottomStops: Array<Pair<Float, Color>> = arrayOf(
    0.00f to Color.Black,
    0.25f to Color.Black.copy(alpha = 0.82f),
    0.55f to Color.Black.copy(alpha = 0.42f),
    0.82f to Color.Black.copy(alpha = 0.10f),
    1.00f to Color.Transparent,
)

private class ChatMessageEdgeFadeNode(
    var topFadeHeight: Dp,
    var bottomFadeHeight: Dp,
    var backingLayer: GraphicsLayer,
    var backdrop: SinglePassLayerBackdrop?,
) : Modifier.Node(), DrawModifierNode, LayoutAwareModifierNode {
    var latestCoordinates: LayoutCoordinates? = null
    private val layerPaint = Paint()
    private var cachedTopSplitY: Float = -1f
    private var cachedTopBrush: Brush? = null
    private var cachedBottomStartY: Float = -1f
    private var cachedBottomEndY: Float = -1f
    private var cachedBottomBrush: Brush? = null

    override fun onPlaced(coordinates: LayoutCoordinates) {
        if (coordinates.isAttached) {
            latestCoordinates = coordinates
            val bd = backdrop
            if (bd != null && bd.layerCoordinates !== coordinates) {
                bd.layerCoordinates = coordinates
            }
        }
    }

    override fun onDetach() {
        latestCoordinates = null
        backdrop?.layerCoordinates = null
    }

    private fun obtainTopBrush(topSplitY: Float): Brush {
        val cached = cachedTopBrush
        if (cached != null && cachedTopSplitY == topSplitY) return cached
        return Brush.verticalGradient(
            colorStops = EdgeFadeTopStops,
            startY = 0f,
            endY = topSplitY,
        ).also {
            cachedTopSplitY = topSplitY
            cachedTopBrush = it
        }
    }

    private fun obtainBottomBrush(startY: Float, endY: Float): Brush {
        val cached = cachedBottomBrush
        if (cached != null && cachedBottomStartY == startY && cachedBottomEndY == endY) return cached
        return Brush.verticalGradient(
            colorStops = EdgeFadeBottomStops,
            startY = startY,
            endY = endY,
        ).also {
            cachedBottomStartY = startY
            cachedBottomEndY = endY
            cachedBottomBrush = it
        }
    }

    override fun ContentDrawScope.draw() {
        val w = size.width
        val h = size.height
        val intW = w.roundToInt()
        val intH = h.roundToInt()
        val layer = backdrop?.graphicsLayer ?: backingLayer
        if (intW <= 0 || intH <= 0 || layer.isReleased) {
            drawContent()
            return
        }

        val maxFadePx = (h * 0.45f).roundToInt().toFloat()
        val topSplitY = topFadeHeight.toPx().roundToInt().toFloat().coerceIn(0f, maxFadePx)
        val bottomFadePx = bottomFadeHeight.toPx().roundToInt().toFloat().coerceIn(0f, maxFadePx)
        val bottomSplitY = (h - bottomFadePx).coerceAtLeast(topSplitY)
        val hasTopFade = topSplitY > 0.5f
        val hasBottomFade = (h - bottomSplitY) > 0.5f

        if (!hasTopFade && !hasBottomFade && backdrop == null) {
            drawContent()
            return
        }

        // 单趟录制完整清晰消息层：供浮层 Backdrop 采样与本帧分带显示复用，消除双倍 drawContent()
        layer.record(size = IntSize(intW, intH)) {
            this@draw.drawContent()
        }
        backdrop?.let {
            it.lastRecordedSize = IntSize(intW, intH)
            it.hasRecordedOnce = true
        }

        // 中央约 85% 区域直接绘制到主帧缓冲：零离屏 FBO、零 DstIn 混合、零像素拷贝
        if (bottomSplitY > topSplitY) {
            clipRect(left = 0f, top = topSplitY, right = w, bottom = bottomSplitY) {
                drawLayer(layer)
            }
        }

        // 仅对顶部窄带建立紧边界 saveLayer 执行边缘淡出
        if (hasTopFade) {
            val canvas = drawContext.canvas
            canvas.saveLayer(Rect(0f, 0f, w, topSplitY), layerPaint)
            try {
                drawLayer(layer)
                drawRect(
                    brush = obtainTopBrush(topSplitY),
                    topLeft = Offset.Zero,
                    size = Size(w, topSplitY),
                    blendMode = BlendMode.DstIn,
                )
            } finally {
                canvas.restore()
            }
        }

        // 仅对底部窄带建立紧边界 saveLayer 执行边缘淡出
        if (hasBottomFade) {
            val canvas = drawContext.canvas
            canvas.saveLayer(Rect(0f, bottomSplitY, w, h), layerPaint)
            try {
                drawLayer(layer)
                drawRect(
                    brush = obtainBottomBrush(bottomSplitY, h),
                    topLeft = Offset(0f, bottomSplitY),
                    size = Size(w, h - bottomSplitY),
                    blendMode = BlendMode.DstIn,
                )
            } finally {
                canvas.restore()
            }
        }
    }
}

private data class ChatMessageEdgeFadeElement(
    val topFadeHeight: Dp,
    val bottomFadeHeight: Dp,
    val backingLayer: GraphicsLayer,
    val backdrop: SinglePassLayerBackdrop?,
) : ModifierNodeElement<ChatMessageEdgeFadeNode>() {
    override fun create(): ChatMessageEdgeFadeNode = ChatMessageEdgeFadeNode(
        topFadeHeight = topFadeHeight,
        bottomFadeHeight = bottomFadeHeight,
        backingLayer = backingLayer,
        backdrop = backdrop,
    )

    override fun update(node: ChatMessageEdgeFadeNode) {
        var needsInvalidate = false
        if (node.topFadeHeight != topFadeHeight) {
            node.topFadeHeight = topFadeHeight
            needsInvalidate = true
        }
        if (node.bottomFadeHeight != bottomFadeHeight) {
            node.bottomFadeHeight = bottomFadeHeight
            needsInvalidate = true
        }
        if (node.backingLayer !== backingLayer) {
            node.backingLayer = backingLayer
            needsInvalidate = true
        }
        if (node.backdrop !== backdrop) {
            node.backdrop?.layerCoordinates = null
            node.backdrop = backdrop
            val coords = node.latestCoordinates
            if (coords != null && coords.isAttached) {
                backdrop?.layerCoordinates = coords
            }
            needsInvalidate = true
        }
        if (needsInvalidate) {
            node.invalidateDraw()
        }
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "chatMessageEdgeFadeAndBackdrop"
    }
}

/**
 * 合并“单趟录制清晰消息到 [backdrop]”与“分带边缘淡出”的零全屏 FBO 管线：
 * 1) 整个 `LazyColumn` 每帧仅遍历绘制一次；
 * 2) 中央主体区域直接绘制到主帧缓冲（彻底消除全视口 `CompositingStrategy.Offscreen` FBO）；
 * 3) 仅顶部/底部两条窄带使用紧边界 `saveLayer` 应用 `BlendMode.DstIn` 淡出。
 */
@Composable
fun Modifier.chatMessageEdgeFadeAndBackdrop(
    topFadeHeight: Dp,
    bottomFadeHeight: Dp,
    backdrop: SinglePassLayerBackdrop? = null,
): Modifier {
    val fallbackLayer = if (backdrop == null) rememberGraphicsLayer() else backdrop.graphicsLayer
    return this.then(
        ChatMessageEdgeFadeElement(
            topFadeHeight = topFadeHeight,
            bottomFadeHeight = bottomFadeHeight,
            backingLayer = fallbackLayer,
            backdrop = backdrop,
        ),
    )
}

/**
 * 仅对消息列表自身应用顶部与底部的边缘垂直淡出（BlendMode.DstIn），不叠加任何背景或矩形遮罩，
 * 避免与壁纸产生分界线。保留旧签名以兼容测试与外部调用，内部同样采用分带紧边界离屏层以避免全屏 FBO。
 */
@Composable
fun Modifier.chatMessageEdgeFadeMask(
    topFadeHeight: Dp,
    bottomFadeHeight: Dp,
): Modifier = chatMessageEdgeFadeAndBackdrop(
    topFadeHeight = topFadeHeight,
    bottomFadeHeight = bottomFadeHeight,
    backdrop = null,
)

/**
 * 仅对消息层（[contentBackdrop]）在顶部/底部边缘采样并模糊后按带状遮罩叠画，
 * 空白壁纸区域 Alpha 为 0，不会形成矩形边界或遮罩色带。窗口缩放期间自动跳过。
 */
@Composable
fun Modifier.chatMessageEdgeBlurOverlay(
    contentBackdrop: Backdrop,
    fromTop: Boolean,
    blurRadiusDp: Dp = 10.dp,
): Modifier {
    if (LocalWindowLiveResizing.current) return this
    val maskBrush = if (fromTop) TopMessageBlurMaskBrush else BottomMessageBlurMaskBrush
    val effects: BackdropEffectScope.() -> Unit = remember(blurRadiusDp) {
        {
            val px = blurRadiusDp.toPx()
            downscaleFactor = if (px >= 16f) 4 else 2
            blur(px, px)
        }
    }
    val drawMask: ContentDrawScope.() -> Unit = remember(maskBrush) {
        {
            drawContent()
            drawRect(
                brush = maskBrush,
                blendMode = BlendMode.DstIn,
            )
        }
    }
    return this
        .graphicsLayer(OffscreenLayerBlock)
        .drawWithContent(drawMask)
        .drawBackdrop(
            backdrop = contentBackdrop,
            shape = RectangleShapeProvider,
            effects = effects,
            onDrawSurface = EmptyDrawSurface,
        )
}

/**
 * 液态玻璃模式下仅对消息层（[contentBackdrop]）在顶部/底部边缘采样并模糊后按带状遮罩叠画。
 * 当 [contentBackdrop] 同时实现 Miuix [Backdrop]（如 [SinglePassLayerBackdrop]）时直接复用降采样模糊管线，
 * 将边缘雾化模糊的 GPU 像素着色量降低 4~16 倍；窗口缩放期间自动跳过以保持帧率。
 */
@Composable
fun Modifier.liquidChatMessageEdgeBlurOverlay(
    contentBackdrop: KyantBackdrop,
    fromTop: Boolean,
    blurRadiusDp: Dp = 10.dp,
): Modifier {
    if (LocalWindowLiveResizing.current) return this
    if (contentBackdrop is Backdrop) {
        return chatMessageEdgeBlurOverlay(
            contentBackdrop = contentBackdrop,
            fromTop = fromTop,
            blurRadiusDp = blurRadiusDp,
        )
    }
    val maskBrush = if (fromTop) TopMessageBlurMaskBrush else BottomMessageBlurMaskBrush
    val effects: KyantBackdropEffectScope.() -> Unit = remember(blurRadiusDp) {
        {
            val px = blurRadiusDp.toPx()
            if (px > 0.1f) {
                kyantBlur(px)
            }
        }
    }
    val drawMask: ContentDrawScope.() -> Unit = remember(maskBrush) {
        {
            drawContent()
            drawRect(
                brush = maskBrush,
                blendMode = BlendMode.DstIn,
            )
        }
    }
    return this
        .graphicsLayer(OffscreenLayerBlock)
        .drawWithContent(drawMask)
        .kyantDrawPlainBackdrop(
            backdrop = contentBackdrop,
            shape = RectangleShapeProvider,
            effects = effects,
        )
}

/**
 * 在开启实时玻璃且模糊半径 > 0.5dp 时，按当前激活的材质（磨砂 / 液态）采样 Backdrop。
 * 当仅采样根壁纸且存在离线预烘快照（如透明聊天气泡）时，自动走单次纹理贴图快路径，避免每个气泡每帧触发离屏模糊/折射。
 */
@Composable
fun Modifier.liuliBackdropBlur(
    shape: Shape,
    enabled: Boolean = true,
    blurOverrideDp: Float? = null,
): Modifier {
    if (!enabled) return this
    if (LocalWindowLiveResizing.current) return this
    val liuli = LocalLiuliPalette.current
    if (!LocalLiquidGlass.current) return this

    val isSamplingRootOnly = LocalBackdrop.current == null && LocalLiquidBackdrop.current == null
    if (isSamplingRootOnly && blurOverrideDp == null) {
        val staticSnapshot = LocalPreBlurredPanelSnapshot.current
        if (staticSnapshot != null) {
            val coordsHolder = remember { PanelCoordsHolder() }
            return this
                .onPlaced { coords ->
                    if (coords.isAttached) {
                        coordsHolder.coords = coords
                    }
                }
                .clip(shape)
                .drawBehind {
                    drawAlignedWallpaperSnapshot(staticSnapshot, coordsHolder.coords)
                }
        }
    }

    val shapeProvider = remember(shape) { { shape } }
    if (liuli.materialStyle == GlassMaterialStyle.LIQUID) {
        val liquidBackdrop = LocalLiquidBackdrop.current ?: LocalLiquidRootBackdrop.current ?: return this
        val effectiveBlurDp = (blurOverrideDp ?: liuli.liquidBlurDp).coerceAtLeast(0f)
        val liquidVibrancy = liuli.liquidVibrancy
        val canLens = shape.supportsLiquidLens()
        val refHeightDp = liuli.liquidRefractionHeightDp
        val refAmountDp = liuli.liquidRefractionAmountDp
        val effects: KyantBackdropEffectScope.() -> Unit = remember(
            liquidVibrancy,
            effectiveBlurDp,
            canLens,
            refHeightDp,
            refAmountDp,
        ) {
            {
                if (liquidVibrancy) {
                    kyantVibrancy()
                }
                if (effectiveBlurDp > 0.1f) {
                    kyantBlur(effectiveBlurDp.dp.toPx())
                }
                if (canLens && refHeightDp > 0.1f && refAmountDp > 0.1f) {
                    val minDimPx = minOf(size.width, size.height)
                    if (minDimPx > 2f) {
                        val heightPx = minOf((refHeightDp * 0.55f).dp.toPx(), minDimPx * 0.45f)
                        val amountPx = minOf((refAmountDp * 0.50f).dp.toPx(), minDimPx * 0.90f)
                        if (heightPx > 0.5f && amountPx > 0.5f) {
                            kyantLens(
                                refractionHeight = heightPx,
                                refractionAmount = amountPx,
                                depthEffect = false,
                                chromaticAberration = false,
                            )
                        }
                    }
                }
            }
        }
        return this.kyantDrawPlainBackdrop(
            backdrop = liquidBackdrop,
            shape = shapeProvider,
            effects = effects,
        )
    }

    val backdrop: Backdrop = LocalBackdrop.current ?: LocalRootBackdrop.current ?: return this
    val effectiveBlurDp = (blurOverrideDp ?: liuli.blurDp).coerceAtLeast(0f)
    if (effectiveBlurDp <= 0.5f) return this
    val effects: BackdropEffectScope.() -> Unit = remember(effectiveBlurDp) {
        {
            val px = effectiveBlurDp.dp.toPx()
            downscaleFactor = if (px >= 24f) 4 else 2
            blur(px, px)
        }
    }
    return this.drawBackdrop(
        backdrop = backdrop,
        shape = shapeProvider,
        effects = effects,
    )
}

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    opacityOverride: Float? = null,
    blurOverrideDp: Float? = null,
    elevated: Boolean = false,
    showGlow: Boolean = true,
    solid: Boolean = false,
    containerColor: Color? = null,
    role: GlassPanelRole = if (elevated) GlassPanelRole.POPOVER else GlassPanelRole.PANEL,
    content: @Composable BoxScope.() -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val isLiveResizing = LocalWindowLiveResizing.current

    if (liuli.materialStyle == GlassMaterialStyle.LIQUID) {
        val staticSnapshot = if (
            !solid &&
            LocalLiquidGlass.current &&
            role == GlassPanelRole.PANEL &&
            LocalLiquidBackdrop.current == null &&
            blurOverrideDp == null
        ) {
            LocalPreBlurredPanelSnapshot.current
        } else {
            null
        }
        val liquidBackdrop = LocalLiquidBackdrop.current ?: LocalLiquidRootBackdrop.current
        val useLiquidBackdrop = staticSnapshot == null && !solid && !isLiveResizing && LocalLiquidGlass.current && liquidBackdrop != null

        val effectiveAlpha = when {
            solid -> 1f
            staticSnapshot != null && containerColor != null -> (liuli.liquidSurfaceAlpha + 0.54f).coerceIn(0.68f, 0.90f)
            staticSnapshot != null && opacityOverride != null -> opacityOverride.coerceIn(0.02f, 0.96f)
            staticSnapshot != null -> (liuli.liquidSurfaceAlpha + if (liuli.hasWallpaper) 0.12f else 0.26f).coerceIn(0.10f, 0.78f)
            isLiveResizing && containerColor != null -> (liuli.liquidSurfaceAlpha + 0.64f).coerceIn(0.76f, 0.94f)
            isLiveResizing -> (liuli.liquidSurfaceAlpha + if (liuli.hasWallpaper) 0.28f else 0.42f).coerceIn(0.32f, 0.88f)
            containerColor != null -> (liuli.liquidSurfaceAlpha + 0.54f).coerceIn(0.68f, 0.90f)
            !useLiquidBackdrop -> (liuli.liquidSurfaceAlpha + 0.64f).coerceIn(0.84f, 0.96f)
            opacityOverride != null -> opacityOverride.coerceIn(0.02f, 0.96f)
            role == GlassPanelRole.CAPSULE -> liuli.liquidSurfaceAlpha.coerceIn(0.02f, 0.65f)
            role == GlassPanelRole.PANEL -> (liuli.liquidSurfaceAlpha + if (liuli.hasWallpaper) 0.12f else 0.26f).coerceIn(0.10f, 0.78f)
            else -> (liuli.liquidSurfaceAlpha + 0.24f).coerceIn(0.24f, 0.84f)
        }

        val baseSurfaceTint = containerColor ?: if (liuli.isDark) {
            blendGlassColor(Color(0xFF141824), liuli.acrylicBase, 0.42f)
        } else {
            blendGlassColor(Color.White, liuli.acrylicBase, 0.22f)
        }
        val tintColor = baseSurfaceTint.copy(alpha = effectiveAlpha)

        val effectiveBlurDp = (
            blurOverrideDp ?: (
                liuli.liquidBlurDp * when (role) {
                    GlassPanelRole.CAPSULE -> 1.0f
                    GlassPanelRole.PANEL -> 1.35f
                    GlassPanelRole.POPOVER -> 1.50f
                }
                )
            ).coerceIn(0f, 32f)
        val lensHeightScale = when (role) {
            GlassPanelRole.CAPSULE -> 1.0f
            GlassPanelRole.PANEL -> 0.68f
            GlassPanelRole.POPOVER -> 0.72f
        }
        val lensAmountScale = when (role) {
            GlassPanelRole.CAPSULE -> 1.0f
            GlassPanelRole.PANEL -> 0.58f
            GlassPanelRole.POPOVER -> 0.64f
        }
        val depthEffect = role == GlassPanelRole.CAPSULE
        val chromaticAberration = liuli.liquidDispersion

        val highlightAlpha = if (showGlow) {
            (liuli.liquidHighlightStrength * if (liuli.isDark) 0.88f else 1.0f).coerceIn(0f, 1f)
        } else {
            0f
        }
        val highlightWidth = if (role == GlassPanelRole.CAPSULE) 1.0.dp else 0.75.dp
        val shadowRadius = when (role) {
            GlassPanelRole.CAPSULE -> 14.dp
            GlassPanelRole.POPOVER -> 18.dp
            GlassPanelRole.PANEL -> 12.dp
        }
        val liquidShadowAlpha = (
            liuli.shadowAlpha * when (role) {
                GlassPanelRole.POPOVER -> 1.15f
                GlassPanelRole.CAPSULE -> 0.85f
                GlassPanelRole.PANEL -> 0.70f
            }
            ).coerceIn(0f, 0.58f)

        // 静态壁纸侧栏快路径：直接贴预烘模糊壁纸 + 着色 + 高光描边，避免每帧对百万静态像素运行 Offscreen 与折射着色器
        if (staticSnapshot != null) {
            val coordsHolder = remember { PanelCoordsHolder() }
            val borderBrush = remember(highlightAlpha, liuli.isDark, liuli.hairline) {
                if (highlightAlpha > 0.05f) {
                    val topAlpha = (highlightAlpha * if (liuli.isDark) 0.34f else 0.52f).coerceIn(0.08f, 0.65f)
                    val bottomAlpha = (highlightAlpha * if (liuli.isDark) 0.14f else 0.24f).coerceIn(0.04f, 0.35f)
                    Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = topAlpha),
                            liuli.hairline,
                            Color.White.copy(alpha = bottomAlpha),
                        ),
                    )
                } else {
                    null
                }
            }
            val panelShadow = remember(shadowRadius, liquidShadowAlpha) {
                if (liquidShadowAlpha > 0.005f) {
                    Shadow(
                        radius = shadowRadius,
                        color = Color.Black,
                        alpha = liquidShadowAlpha,
                    )
                } else {
                    null
                }
            }
            val fastModifier = modifier
                .then(
                    if (!isLiveResizing && panelShadow != null) {
                        Modifier.dropShadow(shape = shape, shadow = panelShadow)
                    } else {
                        Modifier
                    },
                )
                .onPlaced { coords ->
                    if (coords.isAttached) {
                        coordsHolder.coords = coords
                    }
                }
                .clip(shape)
                .drawBehind {
                    drawAlignedWallpaperSnapshot(staticSnapshot, coordsHolder.coords)
                    drawRect(tintColor)
                }
                .then(
                    if (borderBrush != null) {
                        Modifier.border(width = highlightWidth, brush = borderBrush, shape = shape)
                    } else {
                        Modifier.border(width = 0.75.dp, color = liuli.hairline, shape = shape)
                    },
                )
            Box(modifier = fastModifier, content = content)
            return
        }

        val canLens = shape.supportsLiquidLens()
        if (useLiquidBackdrop) {
            val shapeProvider = remember(shape) { { shape } }
            val highlightProvider: (() -> KyantHighlight)? = remember(highlightWidth, highlightAlpha, canLens) {
                if (highlightAlpha > 0.01f && canLens) {
                    val cached = KyantHighlight(
                        width = highlightWidth,
                        blurRadius = highlightWidth,
                        alpha = highlightAlpha,
                    )
                    val provider: () -> KyantHighlight = { cached }
                    provider
                } else {
                    null
                }
            }
            val shadowProvider: (() -> KyantShadow)? = remember(shadowRadius, liquidShadowAlpha) {
                if (liquidShadowAlpha > 0.005f) {
                    val cached = KyantShadow(
                        radius = shadowRadius,
                        color = Color.Black.copy(alpha = liquidShadowAlpha),
                    )
                    val provider: () -> KyantShadow = { cached }
                    provider
                } else {
                    null
                }
            }
            val liquidVibrancy = liuli.liquidVibrancy
            val refHeightDp = liuli.liquidRefractionHeightDp
            val refAmountDp = liuli.liquidRefractionAmountDp
            val liquidEffects: KyantBackdropEffectScope.() -> Unit = remember(
                liquidVibrancy,
                effectiveBlurDp,
                canLens,
                refHeightDp,
                refAmountDp,
                lensHeightScale,
                lensAmountScale,
                depthEffect,
                chromaticAberration,
            ) {
                {
                    if (liquidVibrancy) {
                        kyantVibrancy()
                    }
                    if (effectiveBlurDp > 0.1f) {
                        kyantBlur(effectiveBlurDp.dp.toPx())
                    }
                    if (canLens && refHeightDp > 0.1f && refAmountDp > 0.1f) {
                        val minDimPx = minOf(size.width, size.height)
                        if (minDimPx > 2f) {
                            val heightPx = minOf(
                                (refHeightDp * lensHeightScale).dp.toPx(),
                                (minDimPx * 0.45f).coerceAtLeast(1f),
                            )
                            val amountPx = minOf(
                                (refAmountDp * lensAmountScale).dp.toPx(),
                                (minDimPx * 0.90f).coerceAtLeast(1f),
                            )
                            if (heightPx > 0.5f && amountPx > 0.5f) {
                                kyantLens(
                                    refractionHeight = heightPx,
                                    refractionAmount = amountPx,
                                    depthEffect = depthEffect,
                                    chromaticAberration = chromaticAberration,
                                )
                            }
                        }
                    }
                }
            }
            val drawSurface: DrawScope.() -> Unit = remember(tintColor) {
                { drawRect(tintColor) }
            }
            val backdropDrawModifier = Modifier
                .kyantDrawBackdrop(
                    backdrop = liquidBackdrop,
                    shape = shapeProvider,
                    effects = liquidEffects,
                    highlight = highlightProvider,
                    shadow = shadowProvider,
                    onDrawSurface = drawSurface,
                )
                .then(
                    if (highlightAlpha <= 0.05f || !canLens) {
                        Modifier.border(0.75.dp, liuli.hairline, shape)
                    } else {
                        Modifier
                    },
                )
            // 将玻璃背景层与内容子树解耦，避免 DrawBackdropNode 的 Offscreen 策略把整个内容子树栅格化进离屏 FBO
            Box(
                modifier = modifier,
                propagateMinConstraints = true,
            ) {
                Box(modifier = Modifier.matchParentSize().then(backdropDrawModifier))
                Box(
                    modifier = Modifier.clip(shape),
                    propagateMinConstraints = true,
                    content = content,
                )
            }
            return
        }

        val fallbackModifier = if (isLiveResizing) {
            modifier
                .clip(shape)
                .background(tintColor, shape)
                .border(1.dp, liuli.hairline, shape)
        } else {
            val fallbackShadow = remember(shadowRadius, liquidShadowAlpha) {
                Shadow(
                    radius = shadowRadius,
                    color = Color.Black,
                    alpha = liquidShadowAlpha,
                )
            }
            modifier
                .dropShadow(
                    shape = shape,
                    shadow = fallbackShadow,
                )
                .clip(shape)
                .background(tintColor, shape)
                .border(1.dp, liuli.hairline, shape)
        }

        Box(modifier = fallbackModifier, content = content)
        return
    }

    val staticSnapshot = if (
        !solid &&
        LocalLiquidGlass.current &&
        !elevated &&
        role == GlassPanelRole.PANEL &&
        LocalBackdrop.current == null &&
        blurOverrideDp == null
    ) {
        LocalPreBlurredPanelSnapshot.current
    } else {
        null
    }
    val backdrop: Backdrop? = LocalBackdrop.current ?: LocalRootBackdrop.current
    val useGlassBlur = staticSnapshot == null && LocalLiquidGlass.current && !isLiveResizing && backdrop != null

    val baseOpacity = opacityOverride ?: if (elevated) {
        maxOf(liuli.materialOpacity + 0.24f, 0.84f).coerceAtMost(0.96f)
    } else {
        liuli.materialOpacity
    }
    val effectiveAlpha = if (solid) {
        1f
    } else {
        when {
            staticSnapshot != null && !liuli.hasWallpaper && !elevated -> maxOf(baseOpacity, 0.88f)
            staticSnapshot != null -> baseOpacity.coerceIn(0.20f, 0.96f)
            isLiveResizing -> maxOf(baseOpacity + 0.16f, 0.72f).coerceAtMost(0.96f)
            !liuli.hasWallpaper && !elevated -> maxOf(baseOpacity, 0.88f)
            !useGlassBlur -> maxOf(baseOpacity + 0.22f, 0.88f).coerceAtMost(0.96f)
            else -> baseOpacity.coerceIn(0.20f, 0.96f)
        }
    }

    val tintColor = (containerColor ?: if (elevated) liuli.acrylicElevated else liuli.acrylicBase)
        .copy(alpha = effectiveAlpha)
    val shadowRadius = if (elevated) 16.dp else 10.dp
    val shadowAlpha = (liuli.shadowAlpha * if (elevated) 1.25f else 0.75f).coerceIn(0f, 0.85f)
    val panelShadow = remember(shadowRadius, shadowAlpha) {
        Shadow(
            radius = shadowRadius,
            color = Color.Black,
            alpha = shadowAlpha,
        )
    }

    if (staticSnapshot != null) {
        val coordsHolder = remember { PanelCoordsHolder() }
        val fastModifier = modifier
            .then(
                if (!isLiveResizing) {
                    Modifier.dropShadow(shape = shape, shadow = panelShadow)
                } else {
                    Modifier
                },
            )
            .onPlaced { coords ->
                if (coords.isAttached) {
                    coordsHolder.coords = coords
                }
            }
            .clip(shape)
            .drawBehind {
                drawAlignedWallpaperSnapshot(staticSnapshot, coordsHolder.coords)
                drawRect(tintColor)
            }
            .then(
                if (showGlow && liuli.glowColor.alpha > 0.005f) {
                    Modifier.border(
                        width = 1.dp,
                        color = liuli.glowColor.copy(alpha = (liuli.glowColor.alpha * 1.15f).coerceAtMost(0.45f)),
                        shape = shape,
                    )
                } else {
                    Modifier.border(1.dp, liuli.hairline, shape)
                },
            )
        Box(modifier = fastModifier, content = content)
        return
    }

    if (isLiveResizing) {
        val resizeModifier = modifier
            .clip(shape)
            .background(tintColor, shape)
            .border(1.dp, liuli.hairline, shape)
        Box(modifier = resizeModifier, content = content)
        return
    }

    val borderModifier = if (showGlow && liuli.glowColor.alpha > 0.005f) {
        Modifier.border(
            width = 1.dp,
            color = liuli.glowColor.copy(alpha = (liuli.glowColor.alpha * 1.15f).coerceAtMost(0.45f)),
            shape = shape,
        )
    } else {
        Modifier.border(1.dp, liuli.hairline, shape)
    }

    if (useGlassBlur && !solid) {
        // 将磨砂玻璃背景层与内容子树解耦，避免 DrawBackdropNode 将整个内容子树拉入离屏合成
        val backdropLayerModifier = Modifier
            .dropShadow(
                shape = shape,
                shadow = panelShadow,
            )
            .liuliBackdropBlur(
                shape = shape,
                enabled = true,
                blurOverrideDp = blurOverrideDp,
            )
            .clip(shape)
            .background(tintColor, shape)
            .then(borderModifier)
        Box(
            modifier = modifier,
            propagateMinConstraints = true,
        ) {
            Box(modifier = Modifier.matchParentSize().then(backdropLayerModifier))
            Box(
                modifier = Modifier.clip(shape),
                propagateMinConstraints = true,
                content = content,
            )
        }
        return
    }

    val panelModifier = modifier
        .dropShadow(
            shape = shape,
            shadow = panelShadow,
        )
        .clip(shape)
        .background(tintColor, shape)
        .then(borderModifier)

    Box(modifier = panelModifier, content = content)
}

@Composable
fun SolidFloatingCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    backgroundColor: Color = LocalLiuliPalette.current.acrylicElevated.copy(alpha = 0.94f),
    borderColor: Color = LocalLiuliPalette.current.hairline,
    elevationDp: Dp = 8.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val shadowAlpha = LocalLiuliPalette.current.shadowAlpha
    val cardShadow = remember(elevationDp, shadowAlpha) {
        Shadow(
            radius = elevationDp,
            color = Color.Black,
            alpha = shadowAlpha,
        )
    }
    Box(
        modifier = modifier
            .dropShadow(
                shape = shape,
                shadow = cardShadow,
            )
            .clip(shape)
            .background(backgroundColor, shape)
            .border(1.dp, borderColor, shape),
        content = content,
    )
}
