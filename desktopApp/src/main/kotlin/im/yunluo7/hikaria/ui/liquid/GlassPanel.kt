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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.asSkiaPath
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ObserverModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.observeReads
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop as KyantBackdrop
import com.kyant.backdrop.BackdropEffectScope as KyantBackdropEffectScope
import com.kyant.backdrop.drawBackdrop as kyantDrawBackdrop
import com.kyant.backdrop.drawPlainBackdrop as kyantDrawPlainBackdrop
import com.kyant.backdrop.effects.blur as kyantBlur
import com.kyant.backdrop.effects.lens as kyantLens
import com.kyant.backdrop.effects.vibrancy as kyantVibrancy
import im.yunluo7.hikaria.platform.LocalWindowDeepHibernating
import im.yunluo7.hikaria.platform.LocalWindowHibernating
import im.yunluo7.hikaria.ui.animation.DropletGlassMorphContainer
import im.yunluo7.hikaria.ui.animation.LocalDropletMorphContext
import im.yunluo7.hikaria.ui.theme.GlassMaterialStyle
import im.yunluo7.hikaria.ui.theme.LocalLiquidGlass
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.skia.BlendMode as SkiaBlendMode
import org.jetbrains.skia.ClipMode as SkiaClipMode
import org.jetbrains.skia.Color4f
import org.jetbrains.skia.ColorFilter as SkiaColorFilter
import org.jetbrains.skia.ColorMatrix as SkiaColorMatrix
import org.jetbrains.skia.FilterBlurMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Gradient
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.MaskFilter
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.Paint as SkiaPaint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.RRect as SkiaRRect
import org.jetbrains.skia.Rect as SkiaRect
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Shader as SkiaShader
import org.jetbrains.skia.Surface as SkiaSurface
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.BackdropEffectScope
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import kotlin.math.ceil
import kotlin.math.floor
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
 * 供脱离主布局树的弹出层（如全端右键 `Popup` 菜单）采样真实实时窗口内容（包含聊天列表、头像、消息气泡、贴纸等）的
 * 按需录制控制器：无右键弹出菜单时 `activePopupCount == 0`，主窗口零额外离屏录制开销；
 * 任一右键菜单弹出时即时启用单趟整窗录制，使所有右键菜单均呈现与消息气泡菜单一致的实时亚克力/液态玻璃材质。
 */
@Stable
class WindowSceneBackdropController(
    val backdrop: SinglePassLayerBackdrop,
) {
    init {
        backdrop.requiresDeferredSnapshotCapture = true
    }

    var activePopupCount: Int by mutableIntStateOf(0)
        private set

    val hasActivePopup: Boolean by derivedStateOf { activePopupCount > 0 }

    fun acquire() {
        activePopupCount += 1
    }

    fun release() {
        activePopupCount = (activePopupCount - 1).coerceAtLeast(0)
    }
}

val LocalWindowSceneBackdrop = staticCompositionLocalOf<WindowSceneBackdropController?> { null }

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

private class StaticWallpaperSnapshotNode(
    var snapshot: StaticPanelWallpaperSnapshot,
    var tintColor: Color,
) : Modifier.Node(), DrawModifierNode, LayoutAwareModifierNode, GlobalPositionAwareModifierNode {
    private var latestCoordinates: LayoutCoordinates? = null
    private var lastPositionInRoot: Offset = Offset.Unspecified
    private var lastSize: IntSize = IntSize.Zero

    private fun syncCoordinates(coordinates: LayoutCoordinates) {
        if (!coordinates.isAttached) return
        latestCoordinates = coordinates
        val pos = coordinates.positionInRoot()
        val sz = coordinates.size
        if (pos != lastPositionInRoot || sz != lastSize) {
            lastPositionInRoot = pos
            lastSize = sz
            invalidateDraw()
        }
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        syncCoordinates(coordinates)
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        syncCoordinates(coordinates)
    }

    override fun onDetach() {
        latestCoordinates = null
        lastPositionInRoot = Offset.Unspecified
        lastSize = IntSize.Zero
    }

    override fun ContentDrawScope.draw() {
        drawAlignedWallpaperSnapshot(snapshot, latestCoordinates)
        if (tintColor.alpha > 0.002f) {
            drawRect(tintColor)
        }
        drawContent()
    }
}

private data class StaticWallpaperSnapshotElement(
    val snapshot: StaticPanelWallpaperSnapshot,
    val tintColor: Color,
) : ModifierNodeElement<StaticWallpaperSnapshotNode>() {
    override fun create(): StaticWallpaperSnapshotNode = StaticWallpaperSnapshotNode(snapshot, tintColor)

    override fun update(node: StaticWallpaperSnapshotNode) {
        var dirty = false
        if (node.snapshot !== snapshot) {
            node.snapshot = snapshot
            dirty = true
        }
        if (node.tintColor != tintColor) {
            node.tintColor = tintColor
            dirty = true
        }
        if (dirty) {
            node.invalidateDraw()
        }
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "staticWallpaperSnapshotBackdrop"
    }
}

private fun Modifier.staticWallpaperSnapshotBackdrop(
    snapshot: StaticPanelWallpaperSnapshot,
    tintColor: Color = Color.Transparent,
): Modifier = this.then(StaticWallpaperSnapshotElement(snapshot, tintColor))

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

private val ClearRecordDensity = Density(1f)
private val UnsetContentKey = Any()

private fun currentComposeSnapshotId(): Long = Snapshot.current.snapshotId

private object GraphicsLayerNestedSubLayerDetector {
    private val trackerField = runCatching {
        GraphicsLayer::class.java.getDeclaredField("childDependenciesTracker").apply { isAccessible = true }
    }.getOrNull()

    private val dependencyField = runCatching {
        trackerField?.type?.getDeclaredField("dependency")?.apply { isAccessible = true }
    }.getOrNull()

    private val dependenciesSetField = runCatching {
        trackerField?.type?.getDeclaredField("dependenciesSet")?.apply { isAccessible = true }
    }.getOrNull()

    private val setIsNotEmptyMethod = runCatching {
        dependenciesSetField?.type?.getMethod("isNotEmpty")
    }.getOrNull()

    fun hasNestedSubLayers(layer: GraphicsLayer): Boolean {
        val tf = trackerField ?: return true
        val df = dependencyField ?: return true
        val sf = dependenciesSetField ?: return true
        return runCatching {
            val tracker = tf.get(layer) ?: return@runCatching false
            if (df.get(tracker) != null) return@runCatching true
            val set = sf.get(tracker) ?: return@runCatching false
            val nonEmpty = setIsNotEmptyMethod?.invoke(set) as? Boolean ?: true
            nonEmpty
        }.getOrDefault(true)
    }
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
    private val recordedSizeState = mutableStateOf(IntSize.Zero)
    internal val recordedSize: IntSize
        get() = recordedSizeState.value
    internal var hasRecordedOnce: Boolean = false
    internal var recordVersion: Long = 0L
    internal var lastVerifiedSnapshotId: Long = 0L
    internal var requiresDeferredSnapshotCapture: Boolean = false
    private val staticRecordVersionState = mutableLongStateOf(0L)
    internal val staticRecordVersion: Long
        get() = staticRecordVersionState.longValue
    internal var clearRecordCount: Int = 0
        private set
    internal var onInvalidateDraw: (() -> Unit)? = null
    private var postRecordListeners: MutableList<() -> Unit>? = null

    internal fun updateRecordedSize(size: IntSize) {
        lastRecordedSize = size
        if (recordedSizeState.value != size) {
            recordedSizeState.value = size
        }
    }

    internal fun needsDeferredSnapshotCapture(): Boolean =
        requiresDeferredSnapshotCapture || GraphicsLayerNestedSubLayerDetector.hasNestedSubLayers(graphicsLayer)

    internal fun markStaticRecorded() {
        staticRecordVersionState.longValue += 1L
    }

    internal fun requestRedraw() {
        onInvalidateDraw?.invoke()
    }

    internal fun notifyOnceAfterNextRecord(listener: () -> Unit) {
        val list = postRecordListeners ?: ArrayList<() -> Unit>(2).also { postRecordListeners = it }
        if (listener !in list) {
            list.add(listener)
        }
    }

    internal fun markVerified() {
        val snapId = currentComposeSnapshotId()
        if (snapId > lastVerifiedSnapshotId) {
            lastVerifiedSnapshotId = snapId
        }
        val listeners = postRecordListeners
        if (!listeners.isNullOrEmpty()) {
            postRecordListeners = null
            for (i in 0 until listeners.size) {
                listeners[i].invoke()
            }
        }
    }

    internal fun markRecorded() {
        recordVersion += 1L
        markVerified()
    }

    fun invalidateStaticCache() {
        hasRecordedOnce = false
        lastStaticKey = null
        updateRecordedSize(IntSize.Zero)
    }

    /**
     * Releases any recorded full-window `RenderNode` (`SkPicture`) display list and all
     * `sk_sp<SkImage>` references pinned inside [graphicsLayer] by recording an empty 1x1 command
     * list and resetting static cache state.
     */
    fun clearRecordedContent() {
        val wasRecorded = hasRecordedOnce
        invalidateStaticCache()
        lastVerifiedSnapshotId = 0L
        postRecordListeners = null
        if (!graphicsLayer.isReleased) {
            runCatching {
                graphicsLayer.record(
                    density = ClearRecordDensity,
                    layoutDirection = LayoutDirection.Ltr,
                    size = IntSize(1, 1),
                ) {}
            }
            if (wasRecorded) {
                clearRecordCount += 1
            }
        }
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
        drawBackdropAtOffset(offset, downscaleFactor)
    }

    internal fun DrawScope.drawBackdropAtOffset(
        offset: Offset,
        downscaleFactor: Int,
    ) {
        if (graphicsLayer.isReleased) return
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

private const val MAX_REGION_SNAPSHOT_EDGE_PX = 4096

// 饱和度 1.5x 活力增强矩阵（与 Kyant VibrantColorFilter 及 WallpaperLayer 完全对齐）
private val LIULI_VIBRANCY_COLOR_MATRIX = SkiaColorMatrix(
    floatArrayOf(
        1.3935f, -0.3575f, -0.0360f, 0f, 0f,
        -0.1065f, 1.1425f, -0.0360f, 0f, 0f,
        -0.1065f, -0.3575f, 1.4640f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    ),
)

internal fun convertBlurRadiusToSigma(radiusPx: Float): Float =
    if (radiusPx > 0.1f) radiusPx * 0.57735f + 0.5f else 0f

internal fun computePreBlurDownscale(blurRadiusPx: Float): Float = when {
    blurRadiusPx >= 18f -> 4f
    blurRadiusPx >= 6f -> 2f
    else -> 1f
}

private data class PreBlurCacheKey(
    val blurBucket: Int,
    val vibrancy: Boolean,
)

private data class PreBlurredRegionSnapshot(
    val image: SkiaImage,
    val cropLeft: Int,
    val cropTop: Int,
    val cropWidth: Int,
    val cropHeight: Int,
    val downscaleX: Float,
    val downscaleY: Float,
    val contentKey: Any?,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val firstRecordVersion: Long = 0L,
    val secondRecordVersion: Long = 0L,
    val version: Long = 0L,
) {
    fun covers(reqLeft: Int, reqTop: Int, reqRight: Int, reqBottom: Int): Boolean =
        reqLeft >= cropLeft &&
            reqTop >= cropTop &&
            reqRight <= cropLeft + cropWidth &&
            reqBottom <= cropTop + cropHeight
}

data class PreBlurredRegionSample(
    val image: SkiaImage,
    val cropLeft: Int,
    val cropTop: Int,
    val downscaleX: Float,
    val downscaleY: Float,
    val offsetInSource: Offset,
    val version: Long,
)

interface PreBlurredRegionBackdropProvider {
    val hasRecordedLiveSource: Boolean
        get() = true

    val needsNextFrameRecapture: Boolean
        get() = false

    val pendingDeferredCaptureToken: Long
        get() = 0L

    fun markDeferredCaptureReady(token: Long) {}

    fun registerPostRecordInvalidation(listener: () -> Unit) {}

    fun resolvePreBlurredSample(
        density: Density,
        layoutDirection: LayoutDirection,
        coordinates: LayoutCoordinates?,
        blurRadiusPx: Float,
        vibrancy: Boolean,
    ): PreBlurredRegionSample?

    fun DrawScope.drawLivePreBlurFallback(
        density: Density,
        coordinates: LayoutCoordinates?,
    )
}

private fun closePreBlurredSnapshots(
    map: MutableMap<PreBlurCacheKey, PreBlurredRegionSnapshot>,
) {
    if (map.isEmpty()) return
    for (entry in map.values) {
        runCatching { entry.image.close() }
    }
    map.clear()
}

private fun putPreBlurredSnapshot(
    map: LinkedHashMap<PreBlurCacheKey, PreBlurredRegionSnapshot>,
    key: PreBlurCacheKey,
    snapshot: PreBlurredRegionSnapshot,
    maxEntries: Int,
) {
    val previous = map.put(key, snapshot)
    if (previous != null && previous.image !== snapshot.image) {
        runCatching { previous.image.close() }
    }
    while (map.size > maxEntries) {
        val eldestKey = map.entries.firstOrNull()?.key ?: break
        val removed = map.remove(eldestKey)
        if (removed != null && removed.image !== snapshot.image) {
            runCatching { removed.image.close() }
        }
    }
}

private var nextPreBlurredSnapshotVersion: Long = 1L

private fun capturePreBlurredLayersSnapshot(
    captureDrawScope: CanvasDrawScope,
    density: Density,
    layoutDirection: LayoutDirection,
    cropLeft: Int,
    cropTop: Int,
    cropWidth: Int,
    cropHeight: Int,
    blurRadiusPx: Float,
    vibrancy: Boolean,
    contentKey: Any?,
    sourceWidth: Int,
    sourceHeight: Int,
    firstRecordVersion: Long = 0L,
    secondRecordVersion: Long = 0L,
    drawLayers: DrawScope.() -> Unit,
): PreBlurredRegionSnapshot? {
    if (cropWidth <= 0 || cropHeight <= 0) return null
    if (cropWidth > MAX_REGION_SNAPSHOT_EDGE_PX || cropHeight > MAX_REGION_SNAPSHOT_EDGE_PX) return null
    val ds = computePreBlurDownscale(blurRadiusPx)
    val scaledW = ceil(cropWidth.toDouble() / ds.toDouble()).toInt().coerceIn(1, 2048)
    val scaledH = ceil(cropHeight.toDouble() / ds.toDouble()).toInt().coerceIn(1, 2048)
    val actualDsX = cropWidth.toFloat() / scaledW.toFloat()
    val actualDsY = cropHeight.toFloat() / scaledH.toFloat()
    val rawBitmap = runCatching { ImageBitmap(scaledW, scaledH) }.getOrNull() ?: return null
    val rawCanvas = Canvas(rawBitmap)
    captureDrawScope.draw(
        density = density,
        layoutDirection = layoutDirection,
        canvas = rawCanvas,
        size = Size(scaledW.toFloat(), scaledH.toFloat()),
    ) {
        withTransform({
            scale(scaleX = 1f / actualDsX, scaleY = 1f / actualDsY, pivot = Offset.Zero)
            translate(left = -cropLeft.toFloat(), top = -cropTop.toFloat())
        }) {
            drawLayers()
        }
    }

    val sigma = convertBlurRadiusToSigma(blurRadiusPx)
    val sigmaX = sigma / actualDsX
    val sigmaY = sigma / actualDsY
    val needsFilter = vibrancy || sigmaX > 0.1f || sigmaY > 0.1f
    val outImage: SkiaImage = if (needsFilter) {
        runCatching {
            SkiaSurface.makeRasterN32Premul(scaledW, scaledH).use { surface ->
                val cf = if (vibrancy) SkiaColorFilter.makeMatrix(LIULI_VIBRANCY_COLOR_MATRIX) else null
                val cfFilter = cf?.let { ImageFilter.makeColorFilter(it, null, null) }
                val finalFilter = if (sigmaX > 0.1f || sigmaY > 0.1f) {
                    ImageFilter.makeBlur(sigmaX, sigmaY, FilterTileMode.CLAMP, cfFilter, null)
                } else {
                    cfFilter
                }
                try {
                    SkiaImage.makeFromBitmap(rawBitmap.asSkiaBitmap()).use { srcImg ->
                        SkiaPaint().use { paint ->
                            paint.imageFilter = finalFilter
                            surface.canvas.drawImage(srcImg, 0f, 0f, paint)
                        }
                    }
                } finally {
                    if (finalFilter !== cfFilter) finalFilter?.close()
                    cfFilter?.close()
                    cf?.close()
                }
                surface.makeImageSnapshot()
            }
        }.also {
            runCatching { rawBitmap.asSkiaBitmap().close() }
        }.getOrNull() ?: return null
    } else {
        runCatching {
            val skBmp = rawBitmap.asSkiaBitmap()
            skBmp.setImmutable()
            SkiaImage.makeFromBitmap(skBmp)
        }.also {
            runCatching { rawBitmap.asSkiaBitmap().close() }
        }.getOrNull() ?: return null
    }

    val ver = nextPreBlurredSnapshotVersion++
    return PreBlurredRegionSnapshot(
        image = outImage,
        cropLeft = cropLeft,
        cropTop = cropTop,
        cropWidth = cropWidth,
        cropHeight = cropHeight,
        downscaleX = actualDsX,
        downscaleY = actualDsY,
        contentKey = contentKey,
        sourceWidth = sourceWidth,
        sourceHeight = sourceHeight,
        firstRecordVersion = firstRecordVersion,
        secondRecordVersion = secondRecordVersion,
        version = ver,
    )
}

private data class CapturedRegionSnapshot(
    val image: SkiaImage,
    val cropLeft: Int,
    val cropTop: Int,
    val cropWidth: Int,
    val cropHeight: Int,
    val contentKey: Any?,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val firstRecordVersion: Long = 0L,
    val secondRecordVersion: Long = 0L,
) {
    fun covers(reqLeft: Int, reqTop: Int, reqRight: Int, reqBottom: Int): Boolean =
        reqLeft >= cropLeft &&
            reqTop >= cropTop &&
            reqRight <= cropLeft + cropWidth &&
            reqBottom <= cropTop + cropHeight
}

private fun DrawScope.drawSnapshotWithDownscale(
    image: SkiaImage,
    offsetInSnapshotX: Float,
    offsetInSnapshotY: Float,
    downscaleFactor: Int,
    onResidualUpdated: (Float, Float) -> Unit,
) {
    if (image.isClosed) return
    withTransform({
        if (downscaleFactor > 1) {
            val invScale = 1f / downscaleFactor
            val sx = offsetInSnapshotX * invScale
            val sy = offsetInSnapshotY * invScale
            val snappedX = (Math.rint(sx * 0.5).toInt() * 2).toFloat()
            val snappedY = (Math.rint(sy * 0.5).toInt() * 2).toFloat()
            onResidualUpdated((sx - snappedX) * downscaleFactor, (sy - snappedY) * downscaleFactor)
            translate(left = -snappedX, top = -snappedY)
            scale(scaleX = invScale, scaleY = invScale, pivot = Offset.Zero)
        } else {
            onResidualUpdated(0f, 0f)
            translate(left = -offsetInSnapshotX, top = -offsetInSnapshotY)
        }
    }) {
        drawIntoCanvas { composeCanvas ->
            composeCanvas.skiaCanvas.drawImage(image, 0f, 0f)
        }
    }
}

private fun captureCroppedLayersSnapshot(
    captureDrawScope: CanvasDrawScope,
    density: Density,
    layoutDirection: LayoutDirection,
    cropLeft: Int,
    cropTop: Int,
    cropWidth: Int,
    cropHeight: Int,
    contentKey: Any?,
    sourceWidth: Int,
    sourceHeight: Int,
    firstRecordVersion: Long = 0L,
    secondRecordVersion: Long = 0L,
    drawLayers: DrawScope.() -> Unit,
): CapturedRegionSnapshot? {
    if (cropWidth <= 0 || cropHeight <= 0) return null
    if (cropWidth > MAX_REGION_SNAPSHOT_EDGE_PX || cropHeight > MAX_REGION_SNAPSHOT_EDGE_PX) return null
    val rawBitmap = runCatching { ImageBitmap(cropWidth, cropHeight) }.getOrNull() ?: return null
    val outImage = try {
        val canvas = Canvas(rawBitmap)
        captureDrawScope.draw(
            density = density,
            layoutDirection = layoutDirection,
            canvas = canvas,
            size = Size(cropWidth.toFloat(), cropHeight.toFloat()),
        ) {
            translate(left = -cropLeft.toFloat(), top = -cropTop.toFloat()) {
                drawLayers()
            }
        }
        val skBmp = rawBitmap.asSkiaBitmap()
        skBmp.setImmutable()
        SkiaImage.makeFromBitmap(skBmp)
    } catch (_: Throwable) {
        null
    } finally {
        runCatching { rawBitmap.asSkiaBitmap().close() }
    } ?: return null
    return CapturedRegionSnapshot(
        image = outImage,
        cropLeft = cropLeft,
        cropTop = cropTop,
        cropWidth = cropWidth,
        cropHeight = cropHeight,
        contentKey = contentKey,
        sourceWidth = sourceWidth,
        sourceHeight = sourceHeight,
        firstRecordVersion = firstRecordVersion,
        secondRecordVersion = secondRecordVersion,
    )
}

/**
 * 供独立 `Popup` 窗口采样主窗口 [SinglePassLayerBackdrop] 的坐标对齐与紧边界快照包装器：
 *
 * 1) 同场景直接走 `localPositionOf`，跨原生弹出窗口时用 `PopupPositionProvider` 算出的窗口偏移对齐；
 * 2) 首次拿到已录制的主窗口帧后，仅裁剪光栅化弹出菜单紧边界区域（含模糊/折射采样外扩）到不可变 `ImageBitmap`，
 *    并通知调用方立即释放根窗口 `SinglePassBackdropNode` 录制：
 *    彻底消除“每帧整窗录制 + 弹出层内部整窗嵌套 `RenderNode` 模糊回放”导致的 20–30% GPU 占用；
 * 3) 若子菜单展开导致菜单尺寸超出已捕获裁剪区，自动触发单帧重采再释放，视觉与实时采样完全一致。
 */
@Stable
class PopupWindowAlignedBackdrop(
    private val delegate: SinglePassLayerBackdrop,
    private val popupWindowOriginProvider: () -> IntOffset?,
    private val popupWindowSizeProvider: () -> IntSize? = { null },
    private val snapshotPaddingPx: Int = 96,
    private val minRecordVersionForCapture: Long = 0L,
    private val onSnapshotStateChanged: ((captured: Boolean) -> Unit)? = null,
) : Backdrop, KyantBackdrop, PreBlurredRegionBackdropProvider {
    override val isCoordinatesDependent: Boolean = true

    private var _offsetResidualX: Float = 0f
    private var _offsetResidualY: Float = 0f

    override val offsetResidualX: Float
        get() = _offsetResidualX

    override val offsetResidualY: Float
        get() = _offsetResidualY

    private val captureDrawScope = CanvasDrawScope()
    private var snapshot: CapturedRegionSnapshot? = null
    private val preBlurredSnapshots = LinkedHashMap<PreBlurCacheKey, PreBlurredRegionSnapshot>(4, 0.75f, true)
    private var notifiedCaptured: Boolean = false
    private var requiredRecordVersion: Long = minRecordVersionForCapture
    private var pendingCaptureAfterRecord: Boolean = false
    private var deferredCaptureToken: Long = 0L
    private var deferredReadyToken: Long = 0L
    private var nextDeferredTokenSeq: Long = 1L

    override val hasRecordedLiveSource: Boolean
        get() = !delegate.graphicsLayer.isReleased &&
            delegate.hasRecordedOnce &&
            delegate.lastRecordedSize.width > 0 &&
            delegate.lastRecordedSize.height > 0

    override val needsNextFrameRecapture: Boolean
        get() = pendingCaptureAfterRecord

    override val pendingDeferredCaptureToken: Long
        get() = if (deferredCaptureToken > 0L && deferredReadyToken != deferredCaptureToken) {
            deferredCaptureToken
        } else {
            0L
        }

    override fun markDeferredCaptureReady(token: Long) {
        if (token > 0L && token == deferredCaptureToken) {
            deferredReadyToken = token
        }
    }

    override fun registerPostRecordInvalidation(listener: () -> Unit) {
        delegate.notifyOnceAfterNextRecord(listener)
    }

    internal var liveReplayCount: Int = 0
        private set

    internal var snapshotCaptureCount: Int = 0
        private set

    internal var snapshotHitCount: Int = 0
        private set

    private fun replaceSnapshot(next: CapturedRegionSnapshot?) {
        val prev = snapshot
        snapshot = next
        if (prev != null && prev.image !== next?.image) {
            runCatching { prev.image.close() }
        }
    }

    fun dispose() {
        replaceSnapshot(null)
        closePreBlurredSnapshots(preBlurredSnapshots)
        notifiedCaptured = false
        pendingCaptureAfterRecord = false
        deferredCaptureToken = 0L
        deferredReadyToken = 0L
    }

    private fun computeAlignedOffset(
        sourceCoords: LayoutCoordinates,
        targetCoords: LayoutCoordinates,
    ): Offset = try {
        sourceCoords.localPositionOf(targetCoords, Offset.Zero)
    } catch (_: Exception) {
        val popupOrigin = popupWindowOriginProvider()
        val targetRootSize = targetCoords.findRootCoordinates().size
        if (popupOrigin != null && targetRootSize != sourceCoords.size) {
            val localInPopup = targetCoords.positionInRoot()
            Offset(popupOrigin.x + localInPopup.x, popupOrigin.y + localInPopup.y) - sourceCoords.positionInWindow()
        } else {
            targetCoords.positionInWindow() - sourceCoords.positionInWindow()
        }
    }

    override fun resolvePreBlurredSample(
        density: Density,
        layoutDirection: LayoutDirection,
        coordinates: LayoutCoordinates?,
        blurRadiusPx: Float,
        vibrancy: Boolean,
    ): PreBlurredRegionSample? {
        val targetCoords = coordinates ?: return null
        val sourceCoords = delegate.layerCoordinates ?: return null
        if (!targetCoords.isAttached || !sourceCoords.isAttached) return null
        val offset = computeAlignedOffset(sourceCoords, targetCoords)

        val srcW = delegate.lastRecordedSize.width.takeIf { it > 0 } ?: sourceCoords.size.width
        val srcH = delegate.lastRecordedSize.height.takeIf { it > 0 } ?: sourceCoords.size.height
        val targetW = targetCoords.size.width.coerceAtLeast(1)
        val targetH = targetCoords.size.height.coerceAtLeast(1)
        val pad = max(snapshotPaddingPx, ceil(blurRadiusPx * 1.5f).toInt()).coerceIn(32, 160)

        val reqLeft = (floor(offset.x).toInt() - pad).coerceIn(0, (srcW - 1).coerceAtLeast(0))
        val reqTop = (floor(offset.y).toInt() - pad).coerceIn(0, (srcH - 1).coerceAtLeast(0))
        val reqRight = (ceil(offset.x).toInt() + targetW + pad).coerceIn(reqLeft + 1, srcW.coerceAtLeast(reqLeft + 1))
        val reqBottom = (ceil(offset.y).toInt() + targetH + pad).coerceIn(reqTop + 1, srcH.coerceAtLeast(reqTop + 1))

        val cacheKey = PreBlurCacheKey(
            blurBucket = (blurRadiusPx * 2f).roundToInt().coerceAtLeast(0),
            vibrancy = vibrancy,
        )
        val existing = preBlurredSnapshots[cacheKey]
        if (existing != null &&
            !existing.image.isClosed &&
            existing.sourceWidth == srcW &&
            existing.sourceHeight == srcH &&
            existing.covers(reqLeft, reqTop, reqRight, reqBottom)
        ) {
            snapshotHitCount += 1
            pendingCaptureAfterRecord = false
            return PreBlurredRegionSample(
                image = existing.image,
                cropLeft = existing.cropLeft,
                cropTop = existing.cropTop,
                downscaleX = existing.downscaleX,
                downscaleY = existing.downscaleY,
                offsetInSource = offset,
                version = existing.version,
            )
        }

        if (existing != null && notifiedCaptured) {
            // Re-enable root scene recording for expanded/resized popup bounds and invalidate any
            // previous deferred barrier so fresh pixels capture on Frame T+1 without border smear.
            notifiedCaptured = false
            requiredRecordVersion = delegate.recordVersion
            deferredCaptureToken = 0L
            deferredReadyToken = 0L
            onSnapshotStateChanged?.invoke(false)
        }

        val canCaptureNow = !delegate.graphicsLayer.isReleased &&
            delegate.hasRecordedOnce &&
            delegate.recordVersion > requiredRecordVersion &&
            delegate.lastRecordedSize.width > 0 &&
            delegate.lastRecordedSize.height > 0

        if (canCaptureNow && srcW > 0 && srcH > 0) {
            // When windowSceneBackdrop wraps nested OwnedLayers (e.g., LazyColumn), NEVER bake
            // mid-loop on Frame T while dirtyLayers[1..N] still hold pre-scroll pixels! Render
            // live GPU delegate on Frame T and bake on Frame T+1 after withFrameNanos flips ready.
            if (delegate.needsDeferredSnapshotCapture()) {
                if (deferredCaptureToken == 0L) {
                    deferredCaptureToken = nextDeferredTokenSeq++
                    deferredReadyToken = 0L
                }
                if (deferredReadyToken != deferredCaptureToken) {
                    pendingCaptureAfterRecord = true
                    return null
                }
            }
            val overshootSlack = 24
            var capLeft = (reqLeft - overshootSlack).coerceIn(0, (srcW - 1).coerceAtLeast(0))
            var capTop = (reqTop - overshootSlack).coerceIn(0, (srcH - 1).coerceAtLeast(0))
            var capRight = (reqRight + overshootSlack).coerceIn(capLeft + 1, srcW.coerceAtLeast(capLeft + 1))
            var capBottom = (reqBottom + overshootSlack).coerceIn(capTop + 1, srcH.coerceAtLeast(capTop + 1))
            val popupOrigin = popupWindowOriginProvider()
            val popupSize = popupWindowSizeProvider()
            if (popupOrigin != null && popupSize != null && popupSize.width > 0 && popupSize.height > 0) {
                val srcWinPos = sourceCoords.positionInWindow()
                val pLeft = (popupOrigin.x - srcWinPos.x.roundToInt() - pad - overshootSlack).coerceIn(0, srcW - 1)
                val pTop = (popupOrigin.y - srcWinPos.y.roundToInt() - pad - overshootSlack).coerceIn(0, srcH - 1)
                val pRight = (popupOrigin.x - srcWinPos.x.roundToInt() + popupSize.width + pad + overshootSlack)
                    .coerceIn(pLeft + 1, srcW)
                val pBottom = (popupOrigin.y - srcWinPos.y.roundToInt() + popupSize.height + pad + overshootSlack)
                    .coerceIn(pTop + 1, srcH)
                capLeft = min(capLeft, pLeft)
                capTop = min(capTop, pTop)
                capRight = max(capRight, pRight)
                capBottom = max(capBottom, pBottom)
            }
            val capW = (capRight - capLeft).coerceAtLeast(1)
            val capH = (capBottom - capTop).coerceAtLeast(1)
            val captured = capturePreBlurredLayersSnapshot(
                captureDrawScope = captureDrawScope,
                density = density,
                layoutDirection = layoutDirection,
                cropLeft = capLeft,
                cropTop = capTop,
                cropWidth = capW,
                cropHeight = capH,
                blurRadiusPx = blurRadiusPx,
                vibrancy = vibrancy,
                contentKey = delegate.recordVersion,
                sourceWidth = srcW,
                sourceHeight = srcH,
            ) {
                drawLayer(delegate.graphicsLayer)
            }
            if (captured != null) {
                putPreBlurredSnapshot(preBlurredSnapshots, cacheKey, captured, maxEntries = 4)
                pendingCaptureAfterRecord = false
                deferredCaptureToken = 0L
                deferredReadyToken = 0L
                snapshotCaptureCount += 1
                if (!notifiedCaptured) {
                    notifiedCaptured = true
                    onSnapshotStateChanged?.invoke(true)
                }
                return PreBlurredRegionSample(
                    image = captured.image,
                    cropLeft = captured.cropLeft,
                    cropTop = captured.cropTop,
                    downscaleX = captured.downscaleX,
                    downscaleY = captured.downscaleY,
                    offsetInSource = offset,
                    version = captured.version,
                )
            }
        }
        pendingCaptureAfterRecord = true
        // Only fall back to undersized existing snapshot if delegate has not recorded live pixels yet;
        // otherwise return null so LiuliPreBlurredGlassNode draws live delegate across the full submenu
        // bounds without smearing clamped border pixels (#170 C5).
        if (!hasRecordedLiveSource && existing != null && !existing.image.isClosed) {
            return PreBlurredRegionSample(
                image = existing.image,
                cropLeft = existing.cropLeft,
                cropTop = existing.cropTop,
                downscaleX = existing.downscaleX,
                downscaleY = existing.downscaleY,
                offsetInSource = offset,
                version = existing.version,
            )
        }
        return null
    }

    internal fun DrawScope.drawRootBackdropFallback(
        rootBackdrop: SinglePassLayerBackdrop,
        coordinates: LayoutCoordinates?,
    ): Boolean {
        val targetCoords = coordinates ?: return false
        val sourceCoords = rootBackdrop.layerCoordinates ?: return false
        if (!targetCoords.isAttached || !sourceCoords.isAttached) return false
        if (rootBackdrop.graphicsLayer.isReleased || !rootBackdrop.hasRecordedOnce) return false
        val offset = computeAlignedOffset(sourceCoords, targetCoords)
        with(rootBackdrop) {
            drawBackdropAtOffset(offset, downscaleFactor = 1)
        }
        return true
    }

    internal fun DrawScope.drawStaticSnapshotFallback(
        staticSnapshot: StaticPanelWallpaperSnapshot,
        coordinates: LayoutCoordinates?,
    ): Boolean {
        val targetCoords = coordinates ?: return false
        val rootCoords = staticSnapshot.rootCoordsProvider() ?: return false
        if (!targetCoords.isAttached || !rootCoords.isAttached) return false
        val rootW = rootCoords.size.width.toFloat()
        val rootH = rootCoords.size.height.toFloat()
        if (rootW <= 1f || rootH <= 1f) return false
        val bmpW = staticSnapshot.bitmap.width.toFloat()
        val bmpH = staticSnapshot.bitmap.height.toFloat()
        if (bmpW <= 1f || bmpH <= 1f) return false
        val scale = if (staticSnapshot.fitCover) {
            max(rootW / bmpW, rootH / bmpH)
        } else {
            min(rootW / bmpW, rootH / bmpH)
        }
        val dstW = (bmpW * scale).roundToInt().coerceAtLeast(1)
        val dstH = (bmpH * scale).roundToInt().coerceAtLeast(1)
        val dstX = ((rootW - dstW) * 0.5f).roundToInt()
        val dstY = ((rootH - dstH) * 0.5f).roundToInt()
        val offset = computeAlignedOffset(rootCoords, targetCoords)
        translate(left = -offset.x, top = -offset.y) {
            drawImage(
                image = staticSnapshot.bitmap,
                dstOffset = IntOffset(dstX, dstY),
                dstSize = IntSize(dstW, dstH),
            )
        }
        return true
    }

    override fun DrawScope.drawLivePreBlurFallback(
        density: Density,
        coordinates: LayoutCoordinates?,
    ) {
        val targetCoords = coordinates ?: return
        val sourceCoords = delegate.layerCoordinates ?: return
        if (!targetCoords.isAttached || !sourceCoords.isAttached) return
        if (delegate.graphicsLayer.isReleased) return
        val offset = computeAlignedOffset(sourceCoords, targetCoords)
        liveReplayCount += 1
        with(delegate) {
            drawBackdropAtOffset(offset, downscaleFactor = 1)
        }
    }

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
        downscaleFactor: Int,
    ) {
        drawAligned(density, coordinates, downscaleFactor)
    }

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        drawAligned(density, coordinates, downscaleFactor = 1)
    }

    private fun DrawScope.drawAligned(
        density: Density,
        coordinates: LayoutCoordinates?,
        downscaleFactor: Int,
    ) {
        val targetCoords = coordinates ?: return
        val sourceCoords = delegate.layerCoordinates ?: return
        if (!targetCoords.isAttached || !sourceCoords.isAttached) return
        val offset = try {
            sourceCoords.localPositionOf(targetCoords, Offset.Zero)
        } catch (_: Exception) {
            val popupOrigin = popupWindowOriginProvider()
            val targetRootSize = targetCoords.findRootCoordinates().size
            if (popupOrigin != null && targetRootSize != sourceCoords.size) {
                val localInPopup = targetCoords.positionInRoot()
                Offset(popupOrigin.x + localInPopup.x, popupOrigin.y + localInPopup.y) - sourceCoords.positionInWindow()
            } else {
                targetCoords.positionInWindow() - sourceCoords.positionInWindow()
            }
        }

        val srcW = delegate.lastRecordedSize.width.takeIf { it > 0 } ?: sourceCoords.size.width
        val srcH = delegate.lastRecordedSize.height.takeIf { it > 0 } ?: sourceCoords.size.height
        val targetW = targetCoords.size.width.coerceAtLeast(1)
        val targetH = targetCoords.size.height.coerceAtLeast(1)
        val pad = snapshotPaddingPx.coerceAtLeast(32)

        val reqLeft = (floor(offset.x).toInt() - pad).coerceIn(0, (srcW - 1).coerceAtLeast(0))
        val reqTop = (floor(offset.y).toInt() - pad).coerceIn(0, (srcH - 1).coerceAtLeast(0))
        val reqRight = (ceil(offset.x).toInt() + targetW + pad).coerceIn(reqLeft + 1, srcW.coerceAtLeast(reqLeft + 1))
        val reqBottom = (ceil(offset.y).toInt() + targetH + pad).coerceIn(reqTop + 1, srcH.coerceAtLeast(reqTop + 1))

        val existing = snapshot
        if (existing != null &&
            !existing.image.isClosed &&
            existing.sourceWidth == srcW &&
            existing.sourceHeight == srcH &&
            existing.covers(reqLeft, reqTop, reqRight, reqBottom)
        ) {
            snapshotHitCount += 1
            drawSnapshotWithDownscale(
                image = existing.image,
                offsetInSnapshotX = offset.x - existing.cropLeft,
                offsetInSnapshotY = offset.y - existing.cropTop,
                downscaleFactor = downscaleFactor,
            ) { rx, ry ->
                _offsetResidualX = rx
                _offsetResidualY = ry
            }
            return
        }

        // If a previous snapshot existed but popup grew (e.g. entering a submenu) or window resized,
        // request root scene recording to re-enable WITHOUT discarding the previous snapshot until
        // fresh pixels are captured (eliminates 1-frame transparent flash).
        if (existing != null && notifiedCaptured) {
            notifiedCaptured = false
            requiredRecordVersion = delegate.recordVersion
            deferredCaptureToken = 0L
            deferredReadyToken = 0L
            onSnapshotStateChanged?.invoke(false)
        }

        val canCaptureNow = !delegate.graphicsLayer.isReleased &&
            delegate.hasRecordedOnce &&
            delegate.recordVersion > requiredRecordVersion &&
            delegate.lastRecordedSize.width > 0 &&
            delegate.lastRecordedSize.height > 0

        if (canCaptureNow && srcW > 0 && srcH > 0) {
            if (delegate.needsDeferredSnapshotCapture()) {
                if (deferredCaptureToken == 0L) {
                    deferredCaptureToken = nextDeferredTokenSeq++
                    deferredReadyToken = 0L
                }
                if (deferredReadyToken != deferredCaptureToken) {
                    pendingCaptureAfterRecord = true
                    liveReplayCount += 1
                    with(delegate) {
                        drawBackdropAtOffset(offset, downscaleFactor)
                    }
                    _offsetResidualX = delegate.offsetResidualX
                    _offsetResidualY = delegate.offsetResidualY
                    return
                }
            }
            // Union requested target bounds with full resting popup bounds (if known from PopupPositionProvider)
            // so the entire droplet opening animation + settled state shares ONE tight cropped snapshot!
            val overshootSlack = 24
            var capLeft = (reqLeft - overshootSlack).coerceIn(0, (srcW - 1).coerceAtLeast(0))
            var capTop = (reqTop - overshootSlack).coerceIn(0, (srcH - 1).coerceAtLeast(0))
            var capRight = (reqRight + overshootSlack).coerceIn(capLeft + 1, srcW.coerceAtLeast(capLeft + 1))
            var capBottom = (reqBottom + overshootSlack).coerceIn(capTop + 1, srcH.coerceAtLeast(capTop + 1))
            val popupOrigin = popupWindowOriginProvider()
            val popupSize = popupWindowSizeProvider()
            if (popupOrigin != null && popupSize != null && popupSize.width > 0 && popupSize.height > 0) {
                val srcWinPos = sourceCoords.positionInWindow()
                val pLeft = (popupOrigin.x - srcWinPos.x.roundToInt() - pad - overshootSlack).coerceIn(0, srcW - 1)
                val pTop = (popupOrigin.y - srcWinPos.y.roundToInt() - pad - overshootSlack).coerceIn(0, srcH - 1)
                val pRight = (popupOrigin.x - srcWinPos.x.roundToInt() + popupSize.width + pad + overshootSlack)
                    .coerceIn(pLeft + 1, srcW)
                val pBottom = (popupOrigin.y - srcWinPos.y.roundToInt() + popupSize.height + pad + overshootSlack)
                    .coerceIn(pTop + 1, srcH)
                capLeft = min(capLeft, pLeft)
                capTop = min(capTop, pTop)
                capRight = max(capRight, pRight)
                capBottom = max(capBottom, pBottom)
            }
            val capW = (capRight - capLeft).coerceAtLeast(1)
            val capH = (capBottom - capTop).coerceAtLeast(1)
            val captured = captureCroppedLayersSnapshot(
                captureDrawScope = captureDrawScope,
                density = density,
                layoutDirection = layoutDirection,
                cropLeft = capLeft,
                cropTop = capTop,
                cropWidth = capW,
                cropHeight = capH,
                contentKey = delegate.recordVersion,
                sourceWidth = srcW,
                sourceHeight = srcH,
            ) {
                drawLayer(delegate.graphicsLayer)
            }
            if (captured != null) {
                replaceSnapshot(captured)
                pendingCaptureAfterRecord = false
                deferredCaptureToken = 0L
                deferredReadyToken = 0L
                snapshotCaptureCount += 1
                if (!notifiedCaptured) {
                    notifiedCaptured = true
                    onSnapshotStateChanged?.invoke(true)
                }
                drawSnapshotWithDownscale(
                    image = captured.image,
                    offsetInSnapshotX = offset.x - captured.cropLeft,
                    offsetInSnapshotY = offset.y - captured.cropTop,
                    downscaleFactor = downscaleFactor,
                ) { rx, ry ->
                    _offsetResidualX = rx
                    _offsetResidualY = ry
                }
                return
            }
        }

        if (!hasRecordedLiveSource && existing != null && !existing.image.isClosed) {
            drawSnapshotWithDownscale(
                image = existing.image,
                offsetInSnapshotX = offset.x - existing.cropLeft,
                offsetInSnapshotY = offset.y - existing.cropTop,
                downscaleFactor = downscaleFactor,
            ) { rx, ry ->
                _offsetResidualX = rx
                _offsetResidualY = ry
            }
            return
        }

        if (delegate.graphicsLayer.isReleased || !delegate.hasRecordedOnce) return
        liveReplayCount += 1
        with(delegate) {
            drawBackdropAtOffset(offset, downscaleFactor)
        }
        _offsetResidualX = delegate.offsetResidualX
        _offsetResidualY = delegate.offsetResidualY
    }
}

/**
 * 同窗口浮层（如消息右键菜单、快速回应胶囊、展开回应面板、表情面板）使用的局部区域快照 Backdrop：
 *
 * 将底层壁纸 (`first`) 与实时消息层 (`second`) 在当前浮层的紧边界区域一次性合成光栅化为不可变 `ImageBitmap`，
 * 当背后聊天列表未滚动且内容未变时（例如悬停菜单项、播放水滴展开/收起动画），直接复用纹理贴图送入玻璃模糊/折射管线，
 * 避免每帧在离屏模糊层中重放整棵 `LazyColumn` 的 `RenderNode` 显示列表；列表滚动或新消息到达时自动刷新。
 */
@Stable
class CachedCombinedRegionBackdrop(
    private val first: SinglePassLayerBackdrop?,
    private val second: SinglePassLayerBackdrop?,
    private val contentKeyProvider: () -> Any?,
    private val bypassCacheProvider: () -> Boolean = { false },
    private val snapshotPaddingPx: Int = 96,
    private val anchorRegionCoordsProvider: (() -> LayoutCoordinates?)? = null,
    private val extraBottomPaddingPx: Int = 0,
) : Backdrop, KyantBackdrop, PreBlurredRegionBackdropProvider {
    override val isCoordinatesDependent: Boolean = true

    private var _offsetResidualX: Float = 0f
    private var _offsetResidualY: Float = 0f

    override val offsetResidualX: Float
        get() = _offsetResidualX

    override val offsetResidualY: Float
        get() = _offsetResidualY

    private val captureDrawScope = CanvasDrawScope()
    private var snapshot: CapturedRegionSnapshot? = null
    private val preBlurredSnapshots = LinkedHashMap<PreBlurCacheKey, PreBlurredRegionSnapshot>(4, 0.75f, true)
    private var pendingTransitionCapture: Boolean = false
    private var lastObservedContentKey: Any? = UnsetContentKey
    private var wasBypassing: Boolean = false
    private var deferredCaptureToken: Long = 0L
    private var deferredCaptureReadyToken: Long = 0L
    private var nextDeferredTokenSeq: Long = 1L
    private var requiredSnapshotIdForImmediate: Long = 0L
    private var lastRequestedImmediateRedrawSnapId: Long = -1L
    private var awaitingRecordVersionAdvance: Boolean = false
    private var staleFirstRecordVersion: Long = -1L
    private var staleSecondRecordVersion: Long = -1L
    private var lastScheduledDrawCombinedToken: Long = 0L
    private var hasPendingUnionBounds: Boolean = false
    private var pendingUnionLeft: Int = 0
    private var pendingUnionTop: Int = 0
    private var pendingUnionRight: Int = 0
    private var pendingUnionBottom: Int = 0
    private val drawCombinedWakeState = mutableLongStateOf(0L)
    internal var postFrameWakeScheduler: ((token: Long) -> Unit)? = null

    override val hasRecordedLiveSource: Boolean
        get() = (first != null && !first.graphicsLayer.isReleased && first.hasRecordedOnce) ||
            (second != null && !second.graphicsLayer.isReleased && second.hasRecordedOnce)

    override val needsNextFrameRecapture: Boolean
        get() = pendingTransitionCapture

    override val pendingDeferredCaptureToken: Long
        get() = if (deferredCaptureToken > 0L && deferredCaptureReadyToken != deferredCaptureToken) {
            deferredCaptureToken
        } else {
            0L
        }

    override fun markDeferredCaptureReady(token: Long) {
        if (token > 0L && token == deferredCaptureToken) {
            deferredCaptureReadyToken = token
        }
    }

    internal fun notifyDrawCombinedWake() {
        drawCombinedWakeState.longValue += 1L
    }

    private fun clearPendingUnionBounds() {
        hasPendingUnionBounds = false
        pendingUnionLeft = 0
        pendingUnionTop = 0
        pendingUnionRight = 0
        pendingUnionBottom = 0
    }

    private fun unionPendingBounds(left: Int, top: Int, right: Int, bottom: Int) {
        if (!hasPendingUnionBounds) {
            hasPendingUnionBounds = true
            pendingUnionLeft = left
            pendingUnionTop = top
            pendingUnionRight = right
            pendingUnionBottom = bottom
        } else {
            pendingUnionLeft = min(pendingUnionLeft, left)
            pendingUnionTop = min(pendingUnionTop, top)
            pendingUnionRight = max(pendingUnionRight, right)
            pendingUnionBottom = max(pendingUnionBottom, bottom)
        }
    }

    private fun needsDeferredFrameBarrier(): Boolean =
        (first != null && first.needsDeferredSnapshotCapture()) ||
            (second != null && second.needsDeferredSnapshotCapture())

    private fun armDeferredBarrier(): Long {
        val next = nextDeferredTokenSeq++
        deferredCaptureToken = next
        deferredCaptureReadyToken = 0L
        return next
    }

    override fun registerPostRecordInvalidation(listener: () -> Unit) {
        val req = requiredSnapshotIdForImmediate
        val needFirst = first != null && (
            !first.hasRecordedOnce ||
                awaitingRecordVersionAdvance ||
                (req > 0L && first.lastVerifiedSnapshotId < req)
            )
        val needSecond = second != null && (
            !second.hasRecordedOnce ||
                awaitingRecordVersionAdvance ||
                (req > 0L && second.lastVerifiedSnapshotId < req)
            )
        if (needFirst) first?.notifyOnceAfterNextRecord(listener)
        if (needSecond) second?.notifyOnceAfterNextRecord(listener)
        if (!needFirst && !needSecond) {
            first?.notifyOnceAfterNextRecord(listener)
            second?.notifyOnceAfterNextRecord(listener)
        }
    }

    internal var liveReplayCount: Int = 0
        private set

    internal var snapshotCaptureCount: Int = 0
        private set

    internal var snapshotHitCount: Int = 0
        private set

    private fun replaceSnapshot(next: CapturedRegionSnapshot?) {
        val prev = snapshot
        snapshot = next
        if (prev != null && prev.image !== next?.image) {
            runCatching { prev.image.close() }
        }
    }

    private fun areSourcesFreshForImmediateSnapshot(): Boolean {
        val req = requiredSnapshotIdForImmediate
        if (req <= 0L) return true
        val firstFresh = first == null || first.lastVerifiedSnapshotId >= req
        val secondFresh = second == null || second.lastVerifiedSnapshotId >= req
        return firstFresh && secondFresh
    }

    private fun requestStaleSourcesRedrawOnceImmediate() {
        val req = requiredSnapshotIdForImmediate
        if (req <= 0L || lastRequestedImmediateRedrawSnapId >= req) return
        lastRequestedImmediateRedrawSnapId = req
        if (first != null && first.lastVerifiedSnapshotId < req) {
            first.requestRedraw()
        }
        if (second != null && second.lastVerifiedSnapshotId < req) {
            second.requestRedraw()
        }
    }

    private fun resetFreshnessState() {
        pendingTransitionCapture = false
        lastObservedContentKey = UnsetContentKey
        wasBypassing = false
        deferredCaptureToken = 0L
        deferredCaptureReadyToken = 0L
        requiredSnapshotIdForImmediate = 0L
        lastRequestedImmediateRedrawSnapId = -1L
        awaitingRecordVersionAdvance = false
        staleFirstRecordVersion = -1L
        staleSecondRecordVersion = -1L
        lastScheduledDrawCombinedToken = 0L
        clearPendingUnionBounds()
    }

    fun invalidate() {
        replaceSnapshot(null)
        closePreBlurredSnapshots(preBlurredSnapshots)
        resetFreshnessState()
    }

    fun dispose() {
        replaceSnapshot(null)
        closePreBlurredSnapshots(preBlurredSnapshots)
        resetFreshnessState()
    }

    override fun resolvePreBlurredSample(
        density: Density,
        layoutDirection: LayoutDirection,
        coordinates: LayoutCoordinates?,
        blurRadiusPx: Float,
        vibrancy: Boolean,
    ): PreBlurredRegionSample? {
        val targetCoords = coordinates ?: return null
        if (!targetCoords.isAttached) return null
        val primarySource = first ?: second ?: return null
        val primaryCoords = primarySource.layerCoordinates
        if (primaryCoords == null || !primaryCoords.isAttached) return null

        val firstReady = first == null || (!first.graphicsLayer.isReleased && first.hasRecordedOnce)
        val secondReady = second == null || (!second.graphicsLayer.isReleased && second.hasRecordedOnce)
        val firstVer = first?.recordVersion ?: 0L
        val secondVer = second?.recordVersion ?: 0L

        if (bypassCacheProvider()) {
            // Keep reading contentKeyProvider() inside observeReads so child OwnedLayers
            // (e.g., StickerPanel) stay subscribed to scroll/displacement state changes while bypassing.
            val liveKey = contentKeyProvider()
            replaceSnapshot(null)
            closePreBlurredSnapshots(preBlurredSnapshots)
            wasBypassing = true
            lastObservedContentKey = liveKey
            deferredCaptureReadyToken = 0L
            awaitingRecordVersionAdvance = false
            clearPendingUnionBounds()
            pendingTransitionCapture = !firstReady || !secondReady
            return null
        }

        if (!firstReady || !secondReady) {
            if (needsDeferredFrameBarrier() && pendingDeferredCaptureToken == 0L) {
                armDeferredBarrier()
            }
            pendingTransitionCapture = true
            return null
        }

        val offsetInPrimary = computeOffset(primarySource, targetCoords) ?: return null
        val srcW = primarySource.lastRecordedSize.width.takeIf { it > 0 } ?: primaryCoords.size.width
        val srcH = primarySource.lastRecordedSize.height.takeIf { it > 0 } ?: primaryCoords.size.height
        if (srcW <= 0 || srcH <= 0) return null

        val targetW = targetCoords.size.width.coerceAtLeast(1)
        val targetH = targetCoords.size.height.coerceAtLeast(1)
        val pad = max(snapshotPaddingPx, ceil(blurRadiusPx * 1.5f).toInt()).coerceIn(32, 160)
        val reqLeft = (floor(offsetInPrimary.x).toInt() - pad).coerceIn(0, (srcW - 1).coerceAtLeast(0))
        val reqTop = (floor(offsetInPrimary.y).toInt() - pad).coerceIn(0, (srcH - 1).coerceAtLeast(0))
        val reqRight = (ceil(offsetInPrimary.x).toInt() + targetW + pad)
            .coerceIn(reqLeft + 1, srcW.coerceAtLeast(reqLeft + 1))
        val reqBottom = (ceil(offsetInPrimary.y).toInt() + targetH + pad)
            .coerceIn(reqTop + 1, srcH.coerceAtLeast(reqTop + 1))

        val currentContentKey = contentKeyProvider()
        val cacheKey = PreBlurCacheKey(
            blurBucket = (blurRadiusPx * 2f).roundToInt().coerceAtLeast(0),
            vibrancy = vibrancy,
        )

        val deferBarrier = needsDeferredFrameBarrier()
        val firstObservation = lastObservedContentKey === UnsetContentKey
        val keyChanged = !firstObservation && lastObservedContentKey != currentContentKey
        if (wasBypassing || keyChanged || firstObservation) {
            // Inspect ALL cached blur buckets (not just preBlurredSnapshots[cacheKey]) so multi-role
            // sibling panels in one WithCachedRegionBackdrop never miss a stale record (#170 C3).
            val prevSnapshot = snapshot
            val hadUnchangedRecordVersion = keyChanged && (
                preBlurredSnapshots.values.any {
                    firstVer == it.firstRecordVersion && secondVer == it.secondRecordVersion
                } || (prevSnapshot != null && firstVer == prevSnapshot.firstRecordVersion && secondVer == prevSnapshot.secondRecordVersion)
            )
            wasBypassing = false
            lastObservedContentKey = currentContentKey
            clearPendingUnionBounds()
            if (!firstObservation) {
                replaceSnapshot(null)
                closePreBlurredSnapshots(preBlurredSnapshots)
            }
            if (deferBarrier) {
                // Compose 1.12 RootNodeOwner updates dirtyLayers[0..N] in FIFO order: outer OwnedLayer
                // runs ChatMessageEdgeFadeNode + glass BEFORE inner LazyColumn OwnedLayers update.
                // NEVER CPU-rasterize on Frame T; render 100% fresh LIVE GPU drawLayer fallback on
                // Frame T and bake on Frame T+1 strictly after withFrameNanos flips the barrier!
                armDeferredBarrier()
                awaitingRecordVersionAdvance = false
            } else {
                requiredSnapshotIdForImmediate = currentComposeSnapshotId()
                if (hadUnchangedRecordVersion) {
                    awaitingRecordVersionAdvance = true
                    staleFirstRecordVersion = firstVer
                    staleSecondRecordVersion = secondVer
                } else if (!keyChanged) {
                    awaitingRecordVersionAdvance = false
                }
            }
        }

        val existing = preBlurredSnapshots[cacheKey]
        if (existing != null &&
            !existing.image.isClosed &&
            existing.contentKey == currentContentKey &&
            existing.sourceWidth == srcW &&
            existing.sourceHeight == srcH &&
            existing.covers(reqLeft, reqTop, reqRight, reqBottom)
        ) {
            pendingTransitionCapture = false
            snapshotHitCount += 1
            return PreBlurredRegionSample(
                image = existing.image,
                cropLeft = existing.cropLeft,
                cropTop = existing.cropTop,
                downscaleX = existing.downscaleX,
                downscaleY = existing.downscaleY,
                offsetInSource = offsetInPrimary,
                version = existing.version,
            )
        }

        val overshootSlack = 24
        if (deferBarrier) {
            if (existing != null) {
                // Panel resized/moved or a second same-bucket sibling sits outside existing crop:
                // union existing crop + new requested bounds so all siblings converge in one bake
                // with zero ping-pong thrashing (#179/#180 #1). If the post-frame barrier already
                // passed for this settled contentKey, bake the unioned crop immediately!
                unionPendingBounds(
                    existing.cropLeft,
                    existing.cropTop,
                    existing.cropLeft + existing.cropWidth,
                    existing.cropTop + existing.cropHeight,
                )
                unionPendingBounds(
                    reqLeft - overshootSlack,
                    reqTop - overshootSlack,
                    reqRight + overshootSlack,
                    reqBottom + overshootSlack,
                )
                if (deferredCaptureToken == 0L) {
                    preBlurredSnapshots.remove(cacheKey)?.let { removed ->
                        runCatching { removed.image.close() }
                    }
                    armDeferredBarrier()
                }
            } else if (deferredCaptureToken == 0L) {
                armDeferredBarrier()
            }
            if (deferredCaptureReadyToken != deferredCaptureToken) {
                unionPendingBounds(
                    reqLeft - overshootSlack,
                    reqTop - overshootSlack,
                    reqRight + overshootSlack,
                    reqBottom + overshootSlack,
                )
                pendingTransitionCapture = true
                return null
            }
        } else {
            if (existing != null) {
                unionPendingBounds(
                    existing.cropLeft,
                    existing.cropTop,
                    existing.cropLeft + existing.cropWidth,
                    existing.cropTop + existing.cropHeight,
                )
                unionPendingBounds(
                    reqLeft - overshootSlack,
                    reqTop - overshootSlack,
                    reqRight + overshootSlack,
                    reqBottom + overshootSlack,
                )
            }
            if (awaitingRecordVersionAdvance &&
                (firstVer != staleFirstRecordVersion || secondVer != staleSecondRecordVersion)
            ) {
                awaitingRecordVersionAdvance = false
            }
            if (!areSourcesFreshForImmediateSnapshot() || awaitingRecordVersionAdvance) {
                unionPendingBounds(
                    reqLeft - overshootSlack,
                    reqTop - overshootSlack,
                    reqRight + overshootSlack,
                    reqBottom + overshootSlack,
                )
                pendingTransitionCapture = true
                requestStaleSourcesRedrawOnceImmediate()
                return null
            }
        }

        var capLeft = (reqLeft - overshootSlack).coerceIn(0, (srcW - 1).coerceAtLeast(0))
        var capTop = (reqTop - overshootSlack).coerceIn(0, (srcH - 1).coerceAtLeast(0))
        var capRight = (reqRight + overshootSlack).coerceIn(capLeft + 1, srcW.coerceAtLeast(capLeft + 1))
        var capBottom = (reqBottom + overshootSlack).coerceIn(capTop + 1, srcH.coerceAtLeast(capTop + 1))
        if (hasPendingUnionBounds) {
            capLeft = min(capLeft, pendingUnionLeft.coerceIn(0, (srcW - 1).coerceAtLeast(0)))
            capTop = min(capTop, pendingUnionTop.coerceIn(0, (srcH - 1).coerceAtLeast(0)))
            capRight = max(capRight, pendingUnionRight.coerceIn(capLeft + 1, srcW.coerceAtLeast(capLeft + 1)))
            capBottom = max(capBottom, pendingUnionBottom.coerceIn(capTop + 1, srcH.coerceAtLeast(capTop + 1)))
        }
        val anchorCoords = anchorRegionCoordsProvider?.invoke()
        if (anchorCoords != null && anchorCoords.isAttached && anchorCoords.size.width > 0 && anchorCoords.size.height > 0) {
            val anchorOffset = computeOffset(primarySource, anchorCoords)
            if (anchorOffset != null) {
                val aLeft = (floor(anchorOffset.x).toInt() - pad - overshootSlack).coerceIn(0, srcW - 1)
                val aTop = (floor(anchorOffset.y).toInt() - pad - overshootSlack).coerceIn(0, srcH - 1)
                val aRight = (ceil(anchorOffset.x).toInt() + anchorCoords.size.width + pad + overshootSlack)
                    .coerceIn(aLeft + 1, srcW)
                val aBottom = (ceil(anchorOffset.y).toInt() + anchorCoords.size.height + pad + overshootSlack + extraBottomPaddingPx.coerceAtLeast(0))
                    .coerceIn(aTop + 1, srcH)
                capLeft = min(capLeft, aLeft)
                capTop = min(capTop, aTop)
                capRight = max(capRight, aRight)
                capBottom = max(capBottom, aBottom)
            }
        }
        val capW = (capRight - capLeft).coerceAtLeast(1)
        val capH = (capBottom - capTop).coerceAtLeast(1)

        val secondOffsetInPrimary: Offset? = if (first != null && second != null) {
            val secondCoords = second.layerCoordinates
            if (secondCoords != null && secondCoords.isAttached) {
                try {
                    primaryCoords.localPositionOf(secondCoords, Offset.Zero)
                } catch (_: Exception) {
                    secondCoords.positionInWindow() - primaryCoords.positionInWindow()
                }
            } else {
                null
            }
        } else {
            Offset.Zero
        }

        val captured = capturePreBlurredLayersSnapshot(
            captureDrawScope = captureDrawScope,
            density = density,
            layoutDirection = layoutDirection,
            cropLeft = capLeft,
            cropTop = capTop,
            cropWidth = capW,
            cropHeight = capH,
            blurRadiusPx = blurRadiusPx,
            vibrancy = vibrancy,
            contentKey = currentContentKey,
            sourceWidth = srcW,
            sourceHeight = srcH,
            firstRecordVersion = firstVer,
            secondRecordVersion = secondVer,
        ) {
            if (first != null && !first.graphicsLayer.isReleased) {
                drawLayer(first.graphicsLayer)
            }
            if (second != null && !second.graphicsLayer.isReleased) {
                val sOff = secondOffsetInPrimary
                if (sOff != null) {
                    if (sOff.x != 0f || sOff.y != 0f) {
                        translate(left = sOff.x, top = sOff.y) {
                            drawLayer(second.graphicsLayer)
                        }
                    } else {
                        drawLayer(second.graphicsLayer)
                    }
                }
            }
        } ?: return null

        putPreBlurredSnapshot(preBlurredSnapshots, cacheKey, captured, maxEntries = 4)
        pendingTransitionCapture = false
        snapshotCaptureCount += 1
        return PreBlurredRegionSample(
            image = captured.image,
            cropLeft = captured.cropLeft,
            cropTop = captured.cropTop,
            downscaleX = captured.downscaleX,
            downscaleY = captured.downscaleY,
            offsetInSource = offsetInPrimary,
            version = captured.version,
        )
    }

    override fun DrawScope.drawLivePreBlurFallback(
        density: Density,
        coordinates: LayoutCoordinates?,
    ) {
        val targetCoords = coordinates ?: return
        if (!targetCoords.isAttached) return
        drawLiveFallback(targetCoords, downscaleFactor = 1)
    }

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
        downscaleFactor: Int,
    ) {
        drawCombined(density, coordinates, downscaleFactor)
    }

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        drawCombined(density, coordinates, downscaleFactor = 1)
    }

    private fun computeOffset(source: SinglePassLayerBackdrop, target: LayoutCoordinates): Offset? {
        val srcCoords = source.layerCoordinates ?: return null
        if (!srcCoords.isAttached || !target.isAttached) return null
        return try {
            srcCoords.localPositionOf(target, Offset.Zero)
        } catch (_: Exception) {
            target.positionInWindow() - srcCoords.positionInWindow()
        }
    }

    private fun DrawScope.drawLiveFallback(
        coordinates: LayoutCoordinates,
        downscaleFactor: Int,
    ) {
        liveReplayCount += 1
        first?.let {
            if (!it.graphicsLayer.isReleased) {
                computeOffset(it, coordinates)?.let { off ->
                    with(it) { drawBackdropAtOffset(off, downscaleFactor) }
                    _offsetResidualX = it.offsetResidualX
                    _offsetResidualY = it.offsetResidualY
                }
            }
        }
        second?.let {
            if (!it.graphicsLayer.isReleased) {
                computeOffset(it, coordinates)?.let { off ->
                    with(it) { drawBackdropAtOffset(off, downscaleFactor) }
                    _offsetResidualX = it.offsetResidualX
                    _offsetResidualY = it.offsetResidualY
                }
            }
        }
    }

    private fun DrawScope.drawCombined(
        density: Density,
        coordinates: LayoutCoordinates?,
        downscaleFactor: Int,
    ) {
        val targetCoords = coordinates ?: return
        if (!targetCoords.isAttached) return

        val primarySource = first ?: second ?: return
        val primaryCoords = primarySource.layerCoordinates
        if (primaryCoords == null || !primaryCoords.isAttached) return

        val firstReady = first == null || (!first.graphicsLayer.isReleased && first.hasRecordedOnce)
        val secondReady = second == null || (!second.graphicsLayer.isReleased && second.hasRecordedOnce)
        val firstVer = first?.recordVersion ?: 0L
        val secondVer = second?.recordVersion ?: 0L

        if (bypassCacheProvider()) {
            val liveKey = contentKeyProvider()
            replaceSnapshot(null)
            closePreBlurredSnapshots(preBlurredSnapshots)
            wasBypassing = true
            lastObservedContentKey = liveKey
            deferredCaptureReadyToken = 0L
            awaitingRecordVersionAdvance = false
            clearPendingUnionBounds()
            drawLiveFallback(targetCoords, downscaleFactor)
            return
        }

        if (!firstReady || !secondReady) {
            drawLiveFallback(targetCoords, downscaleFactor)
            return
        }

        val offsetInPrimary = computeOffset(primarySource, targetCoords) ?: run {
            drawLiveFallback(targetCoords, downscaleFactor)
            return
        }
        val srcW = primarySource.lastRecordedSize.width.takeIf { it > 0 } ?: primaryCoords.size.width
        val srcH = primarySource.lastRecordedSize.height.takeIf { it > 0 } ?: primaryCoords.size.height
        if (srcW <= 0 || srcH <= 0) {
            drawLiveFallback(targetCoords, downscaleFactor)
            return
        }

        val targetW = targetCoords.size.width.coerceAtLeast(1)
        val targetH = targetCoords.size.height.coerceAtLeast(1)
        val pad = snapshotPaddingPx.coerceAtLeast(32)
        val reqLeft = (floor(offsetInPrimary.x).toInt() - pad).coerceIn(0, (srcW - 1).coerceAtLeast(0))
        val reqTop = (floor(offsetInPrimary.y).toInt() - pad).coerceIn(0, (srcH - 1).coerceAtLeast(0))
        val reqRight = (ceil(offsetInPrimary.x).toInt() + targetW + pad)
            .coerceIn(reqLeft + 1, srcW.coerceAtLeast(reqLeft + 1))
        val reqBottom = (ceil(offsetInPrimary.y).toInt() + targetH + pad)
            .coerceIn(reqTop + 1, srcH.coerceAtLeast(reqTop + 1))

        val currentContentKey = contentKeyProvider()
        val deferBarrier = needsDeferredFrameBarrier()
        val firstObservation = lastObservedContentKey === UnsetContentKey
        val keyChanged = !firstObservation && lastObservedContentKey != currentContentKey
        if (wasBypassing || keyChanged || firstObservation) {
            val prevSnapshot = snapshot
            val hadUnchangedRecordVersion = keyChanged && (
                preBlurredSnapshots.values.any {
                    firstVer == it.firstRecordVersion && secondVer == it.secondRecordVersion
                } || (prevSnapshot != null && firstVer == prevSnapshot.firstRecordVersion && secondVer == prevSnapshot.secondRecordVersion)
            )
            wasBypassing = false
            lastObservedContentKey = currentContentKey
            clearPendingUnionBounds()
            if (!firstObservation) {
                replaceSnapshot(null)
                closePreBlurredSnapshots(preBlurredSnapshots)
            }
            if (deferBarrier) {
                armDeferredBarrier()
                awaitingRecordVersionAdvance = false
            } else {
                requiredSnapshotIdForImmediate = currentComposeSnapshotId()
                if (hadUnchangedRecordVersion) {
                    awaitingRecordVersionAdvance = true
                    staleFirstRecordVersion = firstVer
                    staleSecondRecordVersion = secondVer
                } else if (!keyChanged) {
                    awaitingRecordVersionAdvance = false
                }
            }
        }

        val existing = snapshot
        if (existing != null &&
            !existing.image.isClosed &&
            existing.contentKey == currentContentKey &&
            existing.sourceWidth == srcW &&
            existing.sourceHeight == srcH &&
            existing.covers(reqLeft, reqTop, reqRight, reqBottom)
        ) {
            snapshotHitCount += 1
            drawSnapshotWithDownscale(
                image = existing.image,
                offsetInSnapshotX = offsetInPrimary.x - existing.cropLeft,
                offsetInSnapshotY = offsetInPrimary.y - existing.cropTop,
                downscaleFactor = downscaleFactor,
            ) { rx, ry ->
                _offsetResidualX = rx
                _offsetResidualY = ry
            }
            return
        }

        val overshootSlack = 24
        if (deferBarrier) {
            if (existing != null) {
                unionPendingBounds(
                    existing.cropLeft,
                    existing.cropTop,
                    existing.cropLeft + existing.cropWidth,
                    existing.cropTop + existing.cropHeight,
                )
                unionPendingBounds(
                    reqLeft - overshootSlack,
                    reqTop - overshootSlack,
                    reqRight + overshootSlack,
                    reqBottom + overshootSlack,
                )
                if (deferredCaptureToken == 0L) {
                    replaceSnapshot(null)
                    armDeferredBarrier()
                }
            } else if (deferredCaptureToken == 0L) {
                armDeferredBarrier()
            }
            if (deferredCaptureReadyToken != deferredCaptureToken) {
                // Subscribe DrawBackdropNode to the post-frame wake state strictly while waiting (#180 #3).
                @Suppress("UNUSED_EXPRESSION")
                drawCombinedWakeState.longValue
                unionPendingBounds(
                    reqLeft - overshootSlack,
                    reqTop - overshootSlack,
                    reqRight + overshootSlack,
                    reqBottom + overshootSlack,
                )
                val tok = deferredCaptureToken
                if (lastScheduledDrawCombinedToken != tok) {
                    lastScheduledDrawCombinedToken = tok
                    postFrameWakeScheduler?.invoke(tok)
                }
                drawLiveFallback(targetCoords, downscaleFactor)
                return
            }
        } else {
            if (existing != null) {
                unionPendingBounds(
                    existing.cropLeft,
                    existing.cropTop,
                    existing.cropLeft + existing.cropWidth,
                    existing.cropTop + existing.cropHeight,
                )
                unionPendingBounds(
                    reqLeft - overshootSlack,
                    reqTop - overshootSlack,
                    reqRight + overshootSlack,
                    reqBottom + overshootSlack,
                )
            }
            if (awaitingRecordVersionAdvance &&
                (firstVer != staleFirstRecordVersion || secondVer != staleSecondRecordVersion)
            ) {
                awaitingRecordVersionAdvance = false
            }
            if (!areSourcesFreshForImmediateSnapshot() || awaitingRecordVersionAdvance) {
                unionPendingBounds(
                    reqLeft - overshootSlack,
                    reqTop - overshootSlack,
                    reqRight + overshootSlack,
                    reqBottom + overshootSlack,
                )
                requestStaleSourcesRedrawOnceImmediate()
                drawLiveFallback(targetCoords, downscaleFactor)
                return
            }
        }

        // Expand capture bounds to cover the full resting anchor region plus spring-overshoot slack
        // (and optional bridge extension) so all droplet animation frames share ONE snapshot capture.
        var capLeft = (reqLeft - overshootSlack).coerceIn(0, (srcW - 1).coerceAtLeast(0))
        var capTop = (reqTop - overshootSlack).coerceIn(0, (srcH - 1).coerceAtLeast(0))
        var capRight = (reqRight + overshootSlack).coerceIn(capLeft + 1, srcW.coerceAtLeast(capLeft + 1))
        var capBottom = (reqBottom + overshootSlack).coerceIn(capTop + 1, srcH.coerceAtLeast(capTop + 1))
        if (hasPendingUnionBounds) {
            capLeft = min(capLeft, pendingUnionLeft.coerceIn(0, (srcW - 1).coerceAtLeast(0)))
            capTop = min(capTop, pendingUnionTop.coerceIn(0, (srcH - 1).coerceAtLeast(0)))
            capRight = max(capRight, pendingUnionRight.coerceIn(capLeft + 1, srcW.coerceAtLeast(capLeft + 1)))
            capBottom = max(capBottom, pendingUnionBottom.coerceIn(capTop + 1, srcH.coerceAtLeast(capTop + 1)))
        }
        val anchorCoords = anchorRegionCoordsProvider?.invoke()
        if (anchorCoords != null && anchorCoords.isAttached && anchorCoords.size.width > 0 && anchorCoords.size.height > 0) {
            val anchorOffset = computeOffset(primarySource, anchorCoords)
            if (anchorOffset != null) {
                val aLeft = (floor(anchorOffset.x).toInt() - pad - overshootSlack).coerceIn(0, srcW - 1)
                val aTop = (floor(anchorOffset.y).toInt() - pad - overshootSlack).coerceIn(0, srcH - 1)
                val aRight = (ceil(anchorOffset.x).toInt() + anchorCoords.size.width + pad + overshootSlack)
                    .coerceIn(aLeft + 1, srcW)
                val aBottom = (ceil(anchorOffset.y).toInt() + anchorCoords.size.height + pad + overshootSlack + extraBottomPaddingPx.coerceAtLeast(0))
                    .coerceIn(aTop + 1, srcH)
                capLeft = min(capLeft, aLeft)
                capTop = min(capTop, aTop)
                capRight = max(capRight, aRight)
                capBottom = max(capBottom, aBottom)
            }
        }
        val capW = (capRight - capLeft).coerceAtLeast(1)
        val capH = (capBottom - capTop).coerceAtLeast(1)

        // Compute second layer's top-left relative to primarySource so both layers align pixel-for-pixel.
        val secondOffsetInPrimary: Offset? = if (first != null && second != null) {
            val secondCoords = second.layerCoordinates
            if (secondCoords != null && secondCoords.isAttached) {
                try {
                    primaryCoords.localPositionOf(secondCoords, Offset.Zero)
                } catch (_: Exception) {
                    secondCoords.positionInWindow() - primaryCoords.positionInWindow()
                }
            } else {
                null
            }
        } else {
            Offset.Zero
        }

        val captured = captureCroppedLayersSnapshot(
            captureDrawScope = captureDrawScope,
            density = density,
            layoutDirection = layoutDirection,
            cropLeft = capLeft,
            cropTop = capTop,
            cropWidth = capW,
            cropHeight = capH,
            contentKey = currentContentKey,
            sourceWidth = srcW,
            sourceHeight = srcH,
            firstRecordVersion = firstVer,
            secondRecordVersion = secondVer,
        ) {
            if (first != null && !first.graphicsLayer.isReleased) {
                drawLayer(first.graphicsLayer)
            }
            if (second != null && !second.graphicsLayer.isReleased) {
                val sOff = secondOffsetInPrimary
                if (sOff != null) {
                    if (sOff.x != 0f || sOff.y != 0f) {
                        translate(left = sOff.x, top = sOff.y) {
                            drawLayer(second.graphicsLayer)
                        }
                    } else {
                        drawLayer(second.graphicsLayer)
                    }
                }
            }
        }

        if (captured != null) {
            replaceSnapshot(captured)
            snapshotCaptureCount += 1
            drawSnapshotWithDownscale(
                image = captured.image,
                offsetInSnapshotX = offsetInPrimary.x - captured.cropLeft,
                offsetInSnapshotY = offsetInPrimary.y - captured.cropTop,
                downscaleFactor = downscaleFactor,
            ) { rx, ry ->
                _offsetResidualX = rx
                _offsetResidualY = ry
            }
        } else {
            drawLiveFallback(targetCoords, downscaleFactor)
        }
    }
}

/**
 * 供单个同窗口浮层（右键菜单、快速回应胶囊、表情面板）使用的局部区域快照上下文：
 * 通过 [LocalGlassBackdropSources] 向上游获取底层壁纸与实时聊天层，各浮层各自持有一份紧边界快照，
 * 互不争抢且在关闭时自动释放。
 */
@Stable
class GlassBackdropRegionSources(
    val first: SinglePassLayerBackdrop?,
    val second: SinglePassLayerBackdrop?,
    val contentKeyProvider: () -> Any?,
    val bypassCacheProvider: () -> Boolean = { false },
)

val LocalGlassBackdropRegionSources = staticCompositionLocalOf<GlassBackdropRegionSources?> { null }

@Composable
fun WithCachedRegionBackdrop(
    resetKey: Any? = Unit,
    anchorRegionCoordsProvider: (() -> LayoutCoordinates?)? = null,
    extraBottomPaddingDp: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    val sources = LocalGlassBackdropRegionSources.current
    if (sources == null || (sources.first == null && sources.second == null)) {
        content()
        return
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val snapshotPadPx = with(density) { 48.dp.roundToPx() }
    val extraBottomPx = with(density) { extraBottomPaddingDp.roundToPx() }
    val postFrameScope = rememberCoroutineScope()
    val cachedBackdrop = remember(sources, resetKey, snapshotPadPx, extraBottomPx, anchorRegionCoordsProvider, postFrameScope) {
        CachedCombinedRegionBackdrop(
            first = sources.first,
            second = sources.second,
            contentKeyProvider = sources.contentKeyProvider,
            bypassCacheProvider = sources.bypassCacheProvider,
            snapshotPaddingPx = snapshotPadPx,
            anchorRegionCoordsProvider = anchorRegionCoordsProvider,
            extraBottomPaddingPx = extraBottomPx,
        ).also { bd ->
            bd.postFrameWakeScheduler = { token ->
                postFrameScope.launch {
                    withFrameNanos { }
                    bd.markDeferredCaptureReady(token)
                    bd.notifyDrawCombinedWake()
                }
            }
        }
    }
    val isHibernating = LocalWindowHibernating.current
    val isLiveResizing = LocalWindowLiveResizing.current
    LaunchedEffect(cachedBackdrop, isHibernating, isLiveResizing) {
        if (isHibernating || isLiveResizing) {
            cachedBackdrop.dispose()
        }
    }
    androidx.compose.runtime.DisposableEffect(cachedBackdrop) {
        onDispose {
            cachedBackdrop.dispose()
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalBackdrop provides cachedBackdrop,
        LocalLiquidBackdrop provides cachedBackdrop,
        content = content,
    )
}

@Composable
fun rememberSinglePassLayerBackdrop(): SinglePassLayerBackdrop {
    val graphicsLayer = rememberGraphicsLayer()
    val backdrop = remember(graphicsLayer) { SinglePassLayerBackdrop(graphicsLayer) }
    val isHibernating = LocalWindowHibernating.current
    val prevHibernatingRef = remember(backdrop) { booleanArrayOf(isHibernating) }
    SideEffect {
        val wasHibernating = prevHibernatingRef[0]
        if (wasHibernating != isHibernating) {
            prevHibernatingRef[0] = isHibernating
            if (isHibernating) {
                backdrop.clearRecordedContent()
            } else {
                backdrop.requestRedraw()
            }
        }
    }
    LaunchedEffect(backdrop, isHibernating) {
        if (isHibernating && backdrop.hasRecordedOnce) {
            backdrop.clearRecordedContent()
        }
    }
    return backdrop
}

private class SinglePassBackdropNode(
    var backdrop: SinglePassLayerBackdrop,
    var staticContentKey: Any?,
    var enabled: Boolean,
    var enabledProvider: (() -> Boolean)?,
) : Modifier.Node(), DrawModifierNode, LayoutAwareModifierNode, ObserverModifierNode, CompositionLocalConsumerModifierNode {
    var latestCoordinates: LayoutCoordinates? = null
    private var resolvedEnabled: Boolean = enabled
    val invalidateCallback: () -> Unit = {
        if (isAttached) {
            invalidateDraw()
        }
    }

    override fun onAttach() {
        backdrop.onInvalidateDraw = invalidateCallback
        syncEnabled(invalidateIfChanged = false)
    }

    override fun onObservedReadsChanged() {
        syncEnabled(invalidateIfChanged = true)
    }

    fun syncEnabled(invalidateIfChanged: Boolean) {
        val provider = enabledProvider
        val next = if (provider != null) {
            var value = false
            observeReads { value = provider() }
            value
        } else {
            enabled
        }
        if (next != resolvedEnabled) {
            val wasEnabled = resolvedEnabled
            resolvedEnabled = next
            if (wasEnabled && !next) {
                backdrop.clearRecordedContent()
            }
            if (invalidateIfChanged) {
                invalidateDraw()
            }
        }
    }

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
        if (backdrop.onInvalidateDraw === invalidateCallback) {
            backdrop.onInvalidateDraw = null
        }
        backdrop.layerCoordinates = null
        backdrop.clearRecordedContent()
    }

    override fun ContentDrawScope.draw() {
        val hibernating = currentValueOf(LocalWindowHibernating)
        if (!resolvedEnabled || hibernating) {
            if (backdrop.hasRecordedOnce) {
                backdrop.clearRecordedContent()
            }
            drawContent()
            return
        }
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
            backdrop.updateRecordedSize(currentSize)
            backdrop.hasRecordedOnce = true
            backdrop.markRecorded()
            if (key != null) {
                backdrop.markStaticRecorded()
            }
        } else {
            backdrop.markVerified()
        }
        drawLayer(layer)
    }
}

private data class SinglePassBackdropElement(
    val backdrop: SinglePassLayerBackdrop,
    val staticContentKey: Any?,
    val enabled: Boolean,
    val enabledProvider: (() -> Boolean)? = null,
) : ModifierNodeElement<SinglePassBackdropNode>() {
    override fun create(): SinglePassBackdropNode =
        SinglePassBackdropNode(backdrop, staticContentKey, enabled, enabledProvider)

    override fun update(node: SinglePassBackdropNode) {
        var needsInvalidate = false
        if (node.backdrop !== backdrop) {
            if (node.backdrop.onInvalidateDraw === node.invalidateCallback) {
                node.backdrop.onInvalidateDraw = null
            }
            node.backdrop.layerCoordinates = null
            node.backdrop = backdrop
            if (node.isAttached) {
                backdrop.onInvalidateDraw = node.invalidateCallback
            }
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
        val enabledChanged = node.enabled != enabled || node.enabledProvider != enabledProvider
        if (enabledChanged) {
            node.enabled = enabled
            node.enabledProvider = enabledProvider
            if (node.isAttached) {
                node.syncEnabled(invalidateIfChanged = true)
            }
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
 * 当 [enabled] 为 `false` 时直接透传 `drawContent()`，零录制开销。
 */
fun Modifier.singlePassLayerBackdrop(
    backdrop: SinglePassLayerBackdrop,
    staticContentKey: Any? = null,
    enabled: Boolean = true,
): Modifier = this.then(SinglePassBackdropElement(backdrop, staticContentKey, enabled, enabledProvider = null))

/**
 * 延迟观察型单趟录制修饰符：在 `ObserverModifierNode` 内部读取 [enabledProvider]，
 * 开关切换时仅失效绘制层，严禁触发整棵根窗口组合树重组。
 */
fun Modifier.singlePassLayerBackdrop(
    backdrop: SinglePassLayerBackdrop,
    staticContentKey: Any? = null,
    enabledProvider: () -> Boolean,
): Modifier = this.then(SinglePassBackdropElement(backdrop, staticContentKey, enabled = true, enabledProvider = enabledProvider))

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
) : Modifier.Node(), DrawModifierNode, LayoutAwareModifierNode, CompositionLocalConsumerModifierNode {
    var latestCoordinates: LayoutCoordinates? = null
    private val layerPaint = Paint()
    private var cachedTopSplitY: Float = -1f
    private var cachedTopBrush: Brush? = null
    private var cachedBottomStartY: Float = -1f
    private var cachedBottomEndY: Float = -1f
    private var cachedBottomBrush: Brush? = null
    val invalidateCallback: () -> Unit = {
        if (isAttached) {
            invalidateDraw()
        }
    }

    override fun onAttach() {
        backdrop?.let {
            it.requiresDeferredSnapshotCapture = true
            it.onInvalidateDraw = invalidateCallback
        }
    }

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
        if (backdrop?.onInvalidateDraw === invalidateCallback) {
            backdrop?.onInvalidateDraw = null
        }
        backdrop?.layerCoordinates = null
        backdrop?.clearRecordedContent()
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
        if (currentValueOf(LocalWindowHibernating)) {
            backdrop?.clearRecordedContent()
            if (backdrop == null && !backingLayer.isReleased) {
                runCatching {
                    backingLayer.record(
                        density = ClearRecordDensity,
                        layoutDirection = LayoutDirection.Ltr,
                        size = IntSize(1, 1),
                    ) {}
                }
            }
            drawContent()
            return
        }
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
            it.requiresDeferredSnapshotCapture = true
            it.updateRecordedSize(IntSize(intW, intH))
            it.hasRecordedOnce = true
            it.markRecorded()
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
            if (node.backdrop?.onInvalidateDraw === node.invalidateCallback) {
                node.backdrop?.onInvalidateDraw = null
            }
            node.backdrop?.layerCoordinates = null
            node.backdrop = backdrop
            if (node.isAttached) {
                backdrop?.requiresDeferredSnapshotCapture = true
                backdrop?.onInvalidateDraw = node.invalidateCallback
            }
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

private val EdgeBlurTopColors: Array<Color4f> = arrayOf(
    Color4f(0f, 0f, 0f, 0f),
    Color4f(0f, 0f, 0f, 0.25f),
    Color4f(0f, 0f, 0f, 0.55f),
    Color4f(0f, 0f, 0f, 0.20f),
    Color4f(0f, 0f, 0f, 0f),
)
private val EdgeBlurTopStops: FloatArray = floatArrayOf(0.00f, 0.22f, 0.48f, 0.78f, 1.00f)

private val EdgeBlurBottomColors: Array<Color4f> = arrayOf(
    Color4f(0f, 0f, 0f, 0f),
    Color4f(0f, 0f, 0f, 0.22f),
    Color4f(0f, 0f, 0f, 0.48f),
    Color4f(0f, 0f, 0f, 0.18f),
    Color4f(0f, 0f, 0f, 0f),
)
private val EdgeBlurBottomStops: FloatArray = floatArrayOf(0.00f, 0.25f, 0.52f, 0.80f, 1.00f)

private class CachedEdgeBlurOverlayNode(
    var contentBackdrop: SinglePassLayerBackdrop,
    var fromTop: Boolean,
    var blurRadiusDp: Dp,
    var contentKeyProvider: () -> Any?,
    var bypassCacheProvider: () -> Boolean,
) : Modifier.Node(), DrawModifierNode, LayoutAwareModifierNode, ObserverModifierNode, CompositionLocalConsumerModifierNode {
    private var latestCoordinates: LayoutCoordinates? = null
    private val captureDrawScope = CanvasDrawScope()
    private var cachedImage: SkiaImage? = null
    private var cachedKey: Any? = null
    private var cachedWidth: Int = 0
    private var cachedHeight: Int = 0
    private var cachedFromTop: Boolean = fromTop
    private var cachedBlurPx: Float = -1f
    private var cachedSourceVersion: Long = -1L
    private var requiredSnapshotIdForImmediate: Long = 0L
    private var lastObservedKey: Any? = UnsetContentKey
    private var wasBypassing: Boolean = false
    private var awaitingVersionAdvance: Boolean = false
    private var staleSourceVersion: Long = -1L
    private var deferredCaptureToken: Long = 0L
    private var deferredCaptureReadyToken: Long = 0L
    private var nextDeferredTokenSeq: Long = 1L
    private var deferredCaptureJob: Job? = null
    private var scheduledDeferredToken: Long = 0L
    private var postRecordWakeJob: Job? = null

    private var liveBlurPaint: SkiaPaint? = null
    private var liveBlurFilter: ImageFilter? = null
    private var liveBlurSigma: Float = -1f
    private var liveMaskPaint: SkiaPaint? = null
    private var liveMaskShader: SkiaShader? = null
    private var liveMaskHeight: Float = -1f
    private var liveMaskFromTop: Boolean = fromTop

    private val postRecordInvalidate: () -> Unit = {
        if (isAttached) {
            invalidateDraw()
            if (postRecordWakeJob?.isActive != true) {
                postRecordWakeJob = coroutineScope.launch {
                    withFrameNanos { }
                    if (isAttached) {
                        invalidateDraw()
                    }
                }
            }
        }
    }

    private fun scheduleDeferredCaptureAfterFrame(token: Long) {
        if (token <= 0L) return
        if (scheduledDeferredToken == token && deferredCaptureJob?.isActive == true) return
        scheduledDeferredToken = token
        deferredCaptureJob?.cancel()
        if (!isAttached) return
        deferredCaptureJob = coroutineScope.launch {
            withFrameNanos { }
            if (token == deferredCaptureToken) {
                deferredCaptureReadyToken = token
            }
            if (isAttached) {
                invalidateDraw()
            }
        }
    }

    override fun onObservedReadsChanged() {
        invalidateDraw()
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        if (coordinates.isAttached) {
            latestCoordinates = coordinates
        }
    }

    private fun releaseCachedImage() {
        val img = cachedImage
        cachedImage = null
        if (img != null) {
            runCatching { img.close() }
        }
    }

    fun resetBackdropState() {
        deferredCaptureJob?.cancel()
        deferredCaptureJob = null
        scheduledDeferredToken = 0L
        postRecordWakeJob?.cancel()
        postRecordWakeJob = null
        releaseCachedImage()
        cachedKey = null
        requiredSnapshotIdForImmediate = 0L
        lastObservedKey = UnsetContentKey
        wasBypassing = false
        awaitingVersionAdvance = false
        staleSourceVersion = -1L
        deferredCaptureToken = 0L
        deferredCaptureReadyToken = 0L
    }

    override fun onDetach() {
        latestCoordinates = null
        resetBackdropState()
        liveBlurPaint?.let { p ->
            p.imageFilter = null
            p.close()
        }
        liveBlurPaint = null
        liveBlurFilter?.close()
        liveBlurFilter = null
        liveBlurSigma = -1f
        liveMaskPaint?.let { p ->
            p.shader = null
            p.close()
        }
        liveMaskPaint = null
        liveMaskShader?.close()
        liveMaskShader = null
        liveMaskHeight = -1f
    }

    private fun obtainLiveBlurPaint(sigma: Float): SkiaPaint {
        val paint = liveBlurPaint ?: SkiaPaint().also { liveBlurPaint = it }
        if (liveBlurSigma != sigma) {
            val next = if (sigma > 0.1f) {
                ImageFilter.makeBlur(sigma, sigma, FilterTileMode.CLAMP, null, null)
            } else {
                null
            }
            paint.imageFilter = next
            liveBlurFilter?.close()
            liveBlurFilter = next
            liveBlurSigma = sigma
        }
        return paint
    }

    private fun obtainLiveMaskPaint(heightPx: Float, top: Boolean): SkiaPaint {
        val paint = liveMaskPaint ?: SkiaPaint().apply {
            blendMode = SkiaBlendMode.DST_IN
        }.also { liveMaskPaint = it }
        if (liveMaskHeight != heightPx || liveMaskFromTop != top || liveMaskShader == null) {
            val next = SkiaShader.makeLinearGradient(
                x0 = 0f,
                y0 = 0f,
                x1 = 0f,
                y1 = heightPx,
                gradient = Gradient(
                    Gradient.Colors(
                        colors = if (top) EdgeBlurTopColors else EdgeBlurBottomColors,
                        positions = if (top) EdgeBlurTopStops else EdgeBlurBottomStops,
                        tileMode = FilterTileMode.CLAMP,
                        colorSpace = null,
                    ),
                ),
            )
            paint.shader = next
            liveMaskShader?.close()
            liveMaskShader = next
            liveMaskHeight = heightPx
            liveMaskFromTop = top
        }
        return paint
    }

    private fun DrawScope.drawLiveEdgeBlur(
        offset: Offset,
        blurPx: Float,
    ) {
        val layer = contentBackdrop.graphicsLayer
        if (layer.isReleased) return
        val w = size.width
        val h = size.height
        val sigma = convertBlurRadiusToSigma(blurPx)
        val blurPaint = obtainLiveBlurPaint(sigma)
        val maskPaint = obtainLiveMaskPaint(h, fromTop)
        drawIntoCanvas { composeCanvas ->
            val sk = composeCanvas.skiaCanvas
            val outerBounds = SkiaRect.makeWH(w, h)
            sk.saveLayer(outerBounds, null)
            try {
                sk.saveLayer(outerBounds, blurPaint)
                try {
                    withTransform({
                        translate(left = -offset.x, top = -offset.y)
                    }) {
                        drawLayer(layer)
                    }
                } finally {
                    sk.restore()
                }
                sk.drawRect(outerBounds, maskPaint)
            } finally {
                sk.restore()
            }
        }
    }

    override fun ContentDrawScope.draw() {
        if (currentValueOf(LocalWindowHibernating)) {
            releaseCachedImage()
            drawContent()
            return
        }
        val coords = latestCoordinates
        val sourceCoords = contentBackdrop.layerCoordinates
        if (coords == null || !coords.isAttached || sourceCoords == null || !sourceCoords.isAttached) {
            drawContent()
            return
        }
        if (contentBackdrop.graphicsLayer.isReleased || !contentBackdrop.hasRecordedOnce) {
            drawContent()
            return
        }
        val intW = size.width.roundToInt()
        val intH = size.height.roundToInt()
        if (intW <= 0 || intH <= 0) {
            drawContent()
            return
        }
        val offset = try {
            sourceCoords.localPositionOf(coords, Offset.Zero)
        } catch (_: Exception) {
            coords.positionInWindow() - sourceCoords.positionInWindow()
        }
        val blurPx = blurRadiusDp.toPx()

        var bypass = false
        var currentKey: Any? = null
        observeReads {
            bypass = bypassCacheProvider()
            currentKey = contentKeyProvider()
        }
        val currentVer = contentBackdrop.recordVersion
        val deferBarrier = contentBackdrop.needsDeferredSnapshotCapture()
        if (bypass) {
            releaseCachedImage()
            wasBypassing = true
            lastObservedKey = currentKey
            deferredCaptureReadyToken = 0L
            awaitingVersionAdvance = false
            drawLiveEdgeBlur(offset, blurPx)
            drawContent()
            return
        }

        val firstObservation = lastObservedKey === UnsetContentKey
        val keyChanged = !firstObservation && lastObservedKey != currentKey
        val geomChanged = cachedImage != null &&
            (cachedWidth != intW || cachedHeight != intH || cachedFromTop != fromTop || cachedBlurPx != blurPx)
        if (wasBypassing || keyChanged || firstObservation || geomChanged) {
            val hadCached = cachedImage != null
            wasBypassing = false
            lastObservedKey = currentKey
            if (!firstObservation) {
                releaseCachedImage()
            }
            if (deferBarrier) {
                deferredCaptureToken = nextDeferredTokenSeq++
                deferredCaptureReadyToken = 0L
                awaitingVersionAdvance = false
            } else {
                requiredSnapshotIdForImmediate = currentComposeSnapshotId()
                if (keyChanged && hadCached && currentVer == cachedSourceVersion) {
                    awaitingVersionAdvance = true
                    staleSourceVersion = currentVer
                } else if (!keyChanged) {
                    awaitingVersionAdvance = false
                }
            }
        }

        val existing = cachedImage
        if (existing != null &&
            !existing.isClosed &&
            cachedKey == currentKey &&
            cachedWidth == intW &&
            cachedHeight == intH &&
            cachedFromTop == fromTop &&
            cachedBlurPx == blurPx
        ) {
            drawIntoCanvas { composeCanvas ->
                composeCanvas.skiaCanvas.drawImageRect(
                    image = existing,
                    src = SkiaRect.makeWH(existing.width.toFloat(), existing.height.toFloat()),
                    dst = SkiaRect.makeWH(size.width, size.height),
                    samplingMode = SamplingMode.LINEAR,
                    paint = null,
                    strict = false,
                )
            }
            drawContent()
            return
        }

        if (deferBarrier) {
            if (deferredCaptureToken == 0L) {
                deferredCaptureToken = nextDeferredTokenSeq++
                deferredCaptureReadyToken = 0L
            }
            if (deferredCaptureReadyToken != deferredCaptureToken) {
                releaseCachedImage()
                drawLiveEdgeBlur(offset, blurPx)
                drawContent()
                scheduleDeferredCaptureAfterFrame(deferredCaptureToken)
                return
            }
        } else {
            if (awaitingVersionAdvance && currentVer != staleSourceVersion) {
                awaitingVersionAdvance = false
            }
            if (contentBackdrop.lastVerifiedSnapshotId < requiredSnapshotIdForImmediate || awaitingVersionAdvance) {
                releaseCachedImage()
                drawLiveEdgeBlur(offset, blurPx)
                drawContent()
                contentBackdrop.notifyOnceAfterNextRecord(postRecordInvalidate)
                return
            }
        }

        val ds = if (blurPx >= 16f) 4f else 2f
        val scaledW = ceil(intW.toDouble() / ds.toDouble()).toInt().coerceIn(1, 2048)
        val scaledH = ceil(intH.toDouble() / ds.toDouble()).toInt().coerceIn(1, 1024)
        val dsX = intW.toFloat() / scaledW.toFloat()
        val dsY = intH.toFloat() / scaledH.toFloat()
        val padScaled = ceil((blurPx * 1.5f) / min(dsX, dsY)).toInt().coerceIn(4, 48)
        val rawW = scaledW + padScaled * 2
        val rawH = scaledH + padScaled * 2
        val captured: SkiaImage? = runCatching {
            val rawBitmap = ImageBitmap(rawW, rawH)
            try {
                val rawCanvas = Canvas(rawBitmap)
                captureDrawScope.draw(
                    density = this,
                    layoutDirection = layoutDirection,
                    canvas = rawCanvas,
                    size = Size(rawW.toFloat(), rawH.toFloat()),
                ) {
                    withTransform({
                        translate(left = padScaled.toFloat(), top = padScaled.toFloat())
                        scale(scaleX = 1f / dsX, scaleY = 1f / dsY, pivot = Offset.Zero)
                        translate(left = -offset.x, top = -offset.y)
                    }) {
                        drawLayer(contentBackdrop.graphicsLayer)
                    }
                }
                val sigma = convertBlurRadiusToSigma(blurPx)
                val sigmaX = sigma / dsX
                val sigmaY = sigma / dsY
                SkiaSurface.makeRasterN32Premul(scaledW, scaledH).use { surface ->
                    val sk = surface.canvas
                    sk.clear(0)
                    val blurFilter = if (sigmaX > 0.1f || sigmaY > 0.1f) {
                        ImageFilter.makeBlur(sigmaX, sigmaY, FilterTileMode.CLAMP, null, null)
                    } else {
                        null
                    }
                    try {
                        SkiaImage.makeFromBitmap(rawBitmap.asSkiaBitmap()).use { rawImg ->
                            SkiaPaint().use { p ->
                                p.imageFilter = blurFilter
                                sk.drawImage(rawImg, -padScaled.toFloat(), -padScaled.toFloat(), p)
                            }
                        }
                    } finally {
                        blurFilter?.close()
                    }
                    SkiaShader.makeLinearGradient(
                        x0 = 0f,
                        y0 = 0f,
                        x1 = 0f,
                        y1 = scaledH.toFloat(),
                        gradient = Gradient(
                            Gradient.Colors(
                                colors = if (fromTop) EdgeBlurTopColors else EdgeBlurBottomColors,
                                positions = if (fromTop) EdgeBlurTopStops else EdgeBlurBottomStops,
                                tileMode = FilterTileMode.CLAMP,
                                colorSpace = null,
                            ),
                        ),
                    ).use { maskShader ->
                        SkiaPaint().use { maskPaint ->
                            maskPaint.shader = maskShader
                            maskPaint.blendMode = SkiaBlendMode.DST_IN
                            sk.drawRect(SkiaRect.makeWH(scaledW.toFloat(), scaledH.toFloat()), maskPaint)
                        }
                    }
                    surface.makeImageSnapshot()
                }
            } finally {
                runCatching { rawBitmap.asSkiaBitmap().close() }
            }
        }.getOrNull()

        if (captured != null) {
            val prev = cachedImage
            if (prev != null && prev !== captured) {
                runCatching { prev.close() }
            }
            cachedImage = captured
            cachedKey = currentKey
            cachedWidth = intW
            cachedHeight = intH
            cachedFromTop = fromTop
            cachedBlurPx = blurPx
            cachedSourceVersion = currentVer
            drawIntoCanvas { composeCanvas ->
                composeCanvas.skiaCanvas.drawImageRect(
                    image = captured,
                    src = SkiaRect.makeWH(captured.width.toFloat(), captured.height.toFloat()),
                    dst = SkiaRect.makeWH(size.width, size.height),
                    samplingMode = SamplingMode.LINEAR,
                    paint = null,
                    strict = false,
                )
            }
        } else {
            drawLiveEdgeBlur(offset, blurPx)
        }
        drawContent()
    }
}

private data class CachedEdgeBlurOverlayElement(
    val contentBackdrop: SinglePassLayerBackdrop,
    val fromTop: Boolean,
    val blurRadiusDp: Dp,
    val contentKeyProvider: () -> Any?,
    val bypassCacheProvider: () -> Boolean,
) : ModifierNodeElement<CachedEdgeBlurOverlayNode>() {
    override fun create(): CachedEdgeBlurOverlayNode = CachedEdgeBlurOverlayNode(
        contentBackdrop = contentBackdrop,
        fromTop = fromTop,
        blurRadiusDp = blurRadiusDp,
        contentKeyProvider = contentKeyProvider,
        bypassCacheProvider = bypassCacheProvider,
    )

    override fun update(node: CachedEdgeBlurOverlayNode) {
        var dirty = false
        if (node.contentBackdrop !== contentBackdrop) {
            node.contentBackdrop = contentBackdrop
            node.resetBackdropState()
            dirty = true
        }
        if (node.fromTop != fromTop) {
            node.fromTop = fromTop
            dirty = true
        }
        if (node.blurRadiusDp != blurRadiusDp) {
            node.blurRadiusDp = blurRadiusDp
            dirty = true
        }
        node.contentKeyProvider = contentKeyProvider
        node.bypassCacheProvider = bypassCacheProvider
        if (dirty) node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "cachedEdgeBlurOverlay"
    }
}

/**
 * 仅对消息层（[contentBackdrop]）在顶部/底部边缘采样并模糊后按带状遮罩叠画，
 * 空白壁纸区域 Alpha 为 0，不会形成矩形边界或遮罩色带。窗口缩放期间自动跳过。
 * 当提供 [contentKeyProvider] 且背后列表静止时，自动复用降采样预烘边缘模糊贴图（零每帧 FBO / 零模糊开销），
 * 列表滚动时通过 [bypassCacheProvider] 无缝切回实时 GPU 模糊。
 */
@Composable
fun Modifier.chatMessageEdgeBlurOverlay(
    contentBackdrop: Backdrop,
    fromTop: Boolean,
    blurRadiusDp: Dp = 10.dp,
    contentKeyProvider: (() -> Any?)? = null,
    bypassCacheProvider: (() -> Boolean)? = null,
): Modifier {
    if (LocalWindowLiveResizing.current || LocalWindowHibernating.current) return this
    if (contentBackdrop is SinglePassLayerBackdrop && contentKeyProvider != null) {
        return this.then(
            CachedEdgeBlurOverlayElement(
                contentBackdrop = contentBackdrop,
                fromTop = fromTop,
                blurRadiusDp = blurRadiusDp,
                contentKeyProvider = contentKeyProvider,
                bypassCacheProvider = bypassCacheProvider ?: { false },
            ),
        )
    }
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
    contentKeyProvider: (() -> Any?)? = null,
    bypassCacheProvider: (() -> Boolean)? = null,
): Modifier {
    if (LocalWindowLiveResizing.current || LocalWindowHibernating.current) return this
    if (contentBackdrop is Backdrop) {
        return chatMessageEdgeBlurOverlay(
            contentBackdrop = contentBackdrop,
            fromTop = fromTop,
            blurRadiusDp = blurRadiusDp,
            contentKeyProvider = contentKeyProvider,
            bypassCacheProvider = bypassCacheProvider,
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
    if (isSamplingRootOnly && blurOverrideDp == null && !LocalWindowDeepHibernating.current) {
        val staticSnapshot = LocalPreBlurredPanelSnapshot.current
        if (staticSnapshot != null) {
            return this
                .clip(shape)
                .staticWallpaperSnapshotBackdrop(staticSnapshot)
        }
    }
    if (LocalWindowHibernating.current) return this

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

private const val LIULI_REFRACTION_SKSL = """
uniform shader content;
uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;

float radiusAt(float2 coord, float4 radii) {
    if (coord.x >= 0.0) {
        if (coord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (coord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}

float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    float outside = length(max(cornerCoord, 0.0)) - radius;
    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}

float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
        return sign(coord) * normalize(max(cornerCoord, 0.0));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}

float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = (coord + offset) - halfSize;
    float radius = radiusAt(centeredCoord, cornerRadii);

    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    if (-sd >= refractionHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);

    float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = normalize(gradSdRoundedRect(centeredCoord, halfSize, gradRadius) + depthEffect * normalize(centeredCoord));

    float2 refractedCoord = coord + d * grad;
    return content.eval(refractedCoord);
}
"""

private const val LIULI_REFRACTION_DISPERSION_SKSL = """
uniform shader content;
uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;
uniform float chromaticAberration;

float radiusAt(float2 coord, float4 radii) {
    if (coord.x >= 0.0) {
        if (coord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (coord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}

float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    float outside = length(max(cornerCoord, 0.0)) - radius;
    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}

float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
        return sign(coord) * normalize(max(cornerCoord, 0.0));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}

float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = (coord + offset) - halfSize;
    float radius = radiusAt(centeredCoord, cornerRadii);

    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    if (-sd >= refractionHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);

    float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = normalize(gradSdRoundedRect(centeredCoord, halfSize, gradRadius) + depthEffect * normalize(centeredCoord));

    float2 refractedCoord = coord + d * grad;
    float dispersionIntensity = chromaticAberration * ((centeredCoord.x * centeredCoord.y) / (halfSize.x * halfSize.y));
    float2 dispersedCoord = d * grad * dispersionIntensity;

    half4 color = half4(0.0);

    half4 red = content.eval(refractedCoord + dispersedCoord);
    color.r += red.r / 3.5;
    color.a += red.a / 7.0;

    half4 orange = content.eval(refractedCoord + dispersedCoord * (2.0 / 3.0));
    color.r += orange.r / 3.5;
    color.g += orange.g / 7.0;
    color.a += orange.a / 7.0;

    half4 yellow = content.eval(refractedCoord + dispersedCoord * (1.0 / 3.0));
    color.r += yellow.r / 3.5;
    color.g += yellow.g / 3.5;
    color.a += yellow.a / 7.0;

    half4 green = content.eval(refractedCoord);
    color.g += green.g / 3.5;
    color.a += green.a / 7.0;

    half4 cyan = content.eval(refractedCoord - dispersedCoord * (1.0 / 3.0));
    color.g += cyan.g / 3.5;
    color.b += cyan.b / 3.0;
    color.a += cyan.a / 7.0;

    half4 blue = content.eval(refractedCoord - dispersedCoord * (2.0 / 3.0));
    color.b += blue.b / 3.0;
    color.a += blue.a / 7.0;

    half4 purple = content.eval(refractedCoord - dispersedCoord);
    color.r += purple.r / 7.0;
    color.b += purple.b / 3.0;
    color.a += purple.a / 7.0;

    return color;
}
"""

private val LiuliRefractionEffect: RuntimeEffect? by lazy {
    runCatching { RuntimeEffect.makeForShader(LIULI_REFRACTION_SKSL) }.getOrNull()
}

private val LiuliRefractionDispersionEffect: RuntimeEffect? by lazy {
    runCatching { RuntimeEffect.makeForShader(LIULI_REFRACTION_DISPERSION_SKSL) }.getOrNull()
}

private fun RoundRect.toInsetSkiaRRect(inset: Float): SkiaRRect? {
    val l = left + inset
    val t = top + inset
    val r = right - inset
    val b = bottom - inset
    if (r - l <= 2f || b - t <= 2f) return null
    val tlx = (topLeftCornerRadius.x - inset).coerceAtLeast(0f)
    val tly = (topLeftCornerRadius.y - inset).coerceAtLeast(0f)
    val trx = (topRightCornerRadius.x - inset).coerceAtLeast(0f)
    val try_ = (topRightCornerRadius.y - inset).coerceAtLeast(0f)
    val brx = (bottomRightCornerRadius.x - inset).coerceAtLeast(0f)
    val bry = (bottomRightCornerRadius.y - inset).coerceAtLeast(0f)
    val blx = (bottomLeftCornerRadius.x - inset).coerceAtLeast(0f)
    val bly = (bottomLeftCornerRadius.y - inset).coerceAtLeast(0f)
    return if (tlx == tly && tlx == trx && tlx == try_ && tlx == brx && tlx == bry && tlx == blx && tlx == bly) {
        SkiaRRect.makeLTRB(l, t, r, b, tlx)
    } else {
        SkiaRRect.makeComplexLTRB(
            l,
            t,
            r,
            b,
            floatArrayOf(tlx, tly, trx, try_, brx, bry, blx, bly),
        )
    }
}

/**
 * 零离屏 FBO 预模糊玻璃渲染节点（同时支持液态玻璃与磨砂玻璃）：
 *
 * 1) 背后内容静止时直接采样 [PreBlurredRegionBackdropProvider] 的降采样预烘模糊+活力贴图，
 *    将 `backdropShader` 直接绑定到主帧缓冲绘制，彻底消除每帧 2 个全尺寸离屏 FBO 与 1:1 高斯模糊开销；
 * 2) 液态玻璃折射/色散模式下，按精确几何内缩将面板拆分为：
 *    - 约 90% 内部平坦区：单次硬件双线性贴图采样（零 RuntimeShader 计算）；
 *    - 约 10% 外缘折射环：精确运行液态折射/7-tap 色散着色器，视觉与原管线像素等价；
 * 3) 当背后聊天列表实时滚动（`sample == null`）时自动无缝切回实时 GPU `ImageFilter` 管线，零重组零闪烁。
 */
private class LiuliPreBlurredGlassNode(
    var provider: PreBlurredRegionBackdropProvider,
    var shape: Shape,
    var blurDp: Float,
    var vibrancy: Boolean,
    var tintColor: Color,
    var useLens: Boolean,
    var refHeightDp: Float,
    var refAmountDp: Float,
    var depthEffect: Boolean,
    var chromaticAberration: Boolean,
) : Modifier.Node(), DrawModifierNode, LayoutAwareModifierNode, ObserverModifierNode, CompositionLocalConsumerModifierNode {
    private var latestCoordinates: LayoutCoordinates? = null
    private var deferredCaptureJob: Job? = null
    private var scheduledDeferredToken: Long = 0L
    private var postRecordWakeJob: Job? = null

    private val postRecordInvalidate: () -> Unit = {
        if (isAttached) {
            invalidateDraw()
            if (postRecordWakeJob?.isActive != true) {
                postRecordWakeJob = coroutineScope.launch {
                    withFrameNanos { }
                    if (isAttached) {
                        invalidateDraw()
                    }
                }
            }
        }
    }

    private fun scheduleRecaptureIfNeeded() {
        val token = provider.pendingDeferredCaptureToken
        if (token > 0L) {
            if (scheduledDeferredToken == token && deferredCaptureJob?.isActive == true) return
            scheduledDeferredToken = token
            deferredCaptureJob?.cancel()
            if (!isAttached) return
            val currentProvider = provider
            deferredCaptureJob = coroutineScope.launch {
                withFrameNanos { }
                currentProvider.markDeferredCaptureReady(token)
                if (isAttached) {
                    invalidateDraw()
                }
            }
            return
        }
        if (provider.needsNextFrameRecapture) {
            provider.registerPostRecordInvalidation(postRecordInvalidate)
        }
    }

    override fun onObservedReadsChanged() {
        invalidateDraw()
    }

    private var plainAaPaint: SkiaPaint? = null
    private var plainNoAaPaint: SkiaPaint? = null
    private var lensPaint: SkiaPaint? = null
    private var tintPaint: SkiaPaint? = null
    private var cachedTintArgb: Int = 0

    private var cachedBackdropShader: SkiaShader? = null
    private var cachedSampleVer: Long = -1L
    private var cachedSampleTx: Float = Float.NaN
    private var cachedSampleTy: Float = Float.NaN
    private var cachedSampleDsX: Float = Float.NaN
    private var cachedSampleDsY: Float = Float.NaN

    private var cachedLensShader: SkiaShader? = null
    private var cachedLensSampleVer: Long = -1L
    private var cachedLensTx: Float = Float.NaN
    private var cachedLensTy: Float = Float.NaN
    private var cachedLensSize: Size = Size.Unspecified
    private var cachedLensRadii: FloatArray? = null
    private var cachedLensRefH: Float = -1f
    private var cachedLensRefA: Float = -1f
    private var cachedLensDepth: Boolean = false
    private var cachedLensDispersion: Boolean = false

    private var liveFilterPaint: SkiaPaint? = null
    private var cachedLiveFilter: ImageFilter? = null
    private var cachedLiveSigma: Float = -1f
    private var cachedLiveVibrancy: Boolean = false
    private var cachedLiveUseLens: Boolean = false
    private var cachedLiveSize: Size = Size.Unspecified
    private var cachedLiveRadii: FloatArray? = null
    private var cachedLiveRefH: Float = -1f
    private var cachedLiveRefA: Float = -1f
    private var cachedLiveDepth: Boolean = false
    private var cachedLiveDispersion: Boolean = false

    override fun onPlaced(coordinates: LayoutCoordinates) {
        if (coordinates.isAttached) {
            latestCoordinates = coordinates
        }
    }

    private fun releaseCachedShaders() {
        plainAaPaint?.shader = null
        plainNoAaPaint?.shader = null
        lensPaint?.shader = null
        cachedBackdropShader?.close()
        cachedBackdropShader = null
        cachedLensShader?.close()
        cachedLensShader = null
        liveFilterPaint?.imageFilter = null
        cachedLiveFilter?.close()
        cachedLiveFilter = null
        cachedSampleVer = -1L
        cachedLensSampleVer = -1L
        cachedLiveSigma = -1f
    }

    fun resetProviderState() {
        deferredCaptureJob?.cancel()
        deferredCaptureJob = null
        scheduledDeferredToken = 0L
        postRecordWakeJob?.cancel()
        postRecordWakeJob = null
        releaseCachedShaders()
    }

    override fun onDetach() {
        latestCoordinates = null
        resetProviderState()
        releaseCachedShaders()
        plainAaPaint?.close()
        plainAaPaint = null
        plainNoAaPaint?.close()
        plainNoAaPaint = null
        lensPaint?.close()
        lensPaint = null
        tintPaint?.close()
        tintPaint = null
        liveFilterPaint?.close()
        liveFilterPaint = null
    }

    private fun obtainTintPaint(color: Color): SkiaPaint? {
        if (color.alpha <= 0.002f) return null
        val argb = color.toArgb()
        val paint = tintPaint ?: SkiaPaint().apply {
            isAntiAlias = true
            this.color = argb
        }.also {
            tintPaint = it
            cachedTintArgb = argb
        }
        if (cachedTintArgb != argb) {
            paint.color = argb
            cachedTintArgb = argb
        }
        return paint
    }

    private fun obtainBackdropShader(sample: PreBlurredRegionSample): SkiaShader {
        val tx = sample.cropLeft.toFloat() - sample.offsetInSource.x
        val ty = sample.cropTop.toFloat() - sample.offsetInSource.y
        val existing = cachedBackdropShader
        if (existing != null &&
            cachedSampleVer == sample.version &&
            cachedSampleTx == tx &&
            cachedSampleTy == ty &&
            cachedSampleDsX == sample.downscaleX &&
            cachedSampleDsY == sample.downscaleY
        ) {
            return existing
        }
        val matrix = Matrix33(
            sample.downscaleX, 0f, tx,
            0f, sample.downscaleY, ty,
            0f, 0f, 1f,
        )
        val next = sample.image.makeShader(
            tmx = FilterTileMode.CLAMP,
            tmy = FilterTileMode.CLAMP,
            sampling = SamplingMode.LINEAR,
            localMatrix = matrix,
        )
        plainAaPaint?.shader = next
        plainNoAaPaint?.shader = next
        cachedBackdropShader?.close()
        cachedBackdropShader = next
        cachedSampleVer = sample.version
        cachedSampleTx = tx
        cachedSampleTy = ty
        cachedSampleDsX = sample.downscaleX
        cachedSampleDsY = sample.downscaleY
        return next
    }

    private fun obtainLensShader(
        sample: PreBlurredRegionSample,
        backdropShader: SkiaShader,
        size: Size,
        radii: FloatArray,
        refHeightPx: Float,
        refAmountPx: Float,
    ): SkiaShader? {
        val tx = sample.cropLeft.toFloat() - sample.offsetInSource.x
        val ty = sample.cropTop.toFloat() - sample.offsetInSource.y
        val radiiMatch = cachedLensRadii?.contentEquals(radii) == true
        val existing = cachedLensShader
        if (existing != null &&
            cachedLensSampleVer == sample.version &&
            cachedLensTx == tx &&
            cachedLensTy == ty &&
            cachedLensSize == size &&
            radiiMatch &&
            cachedLensRefH == refHeightPx &&
            cachedLensRefA == refAmountPx &&
            cachedLensDepth == depthEffect &&
            cachedLensDispersion == chromaticAberration
        ) {
            return existing
        }
        val effect = (if (chromaticAberration) LiuliRefractionDispersionEffect else LiuliRefractionEffect)
            ?: return null
        val next = RuntimeShaderBuilder(effect).use { builder ->
            builder.uniform("size", size.width, size.height)
            builder.uniform("offset", 0f, 0f)
            builder.uniform("cornerRadii", radii[0], radii[1], radii[2], radii[3])
            builder.uniform("refractionHeight", refHeightPx)
            builder.uniform("refractionAmount", -refAmountPx)
            builder.uniform("depthEffect", if (depthEffect) 1f else 0f)
            if (chromaticAberration) {
                builder.uniform("chromaticAberration", 1f)
            }
            builder.child("content", backdropShader)
            builder.makeShader()
        }
        lensPaint?.shader = next
        cachedLensShader?.close()
        cachedLensShader = next
        cachedLensSampleVer = sample.version
        cachedLensTx = tx
        cachedLensTy = ty
        cachedLensSize = size
        cachedLensRadii = radii.copyOf()
        cachedLensRefH = refHeightPx
        cachedLensRefA = refAmountPx
        cachedLensDepth = depthEffect
        cachedLensDispersion = chromaticAberration
        return next
    }

    private fun obtainLiveFilterPaint(
        sigma: Float,
        size: Size,
        radii: FloatArray?,
        refHeightPx: Float,
        refAmountPx: Float,
        enableLens: Boolean,
    ): SkiaPaint {
        val paint = liveFilterPaint ?: SkiaPaint().also { liveFilterPaint = it }
        val radiiMatch = (radii == null && cachedLiveRadii == null) ||
            (radii != null && cachedLiveRadii?.contentEquals(radii) == true)
        val same = cachedLiveSigma == sigma &&
            cachedLiveVibrancy == vibrancy &&
            cachedLiveUseLens == enableLens &&
            (!enableLens || (
                cachedLiveSize == size &&
                    radiiMatch &&
                    cachedLiveRefH == refHeightPx &&
                    cachedLiveRefA == refAmountPx &&
                    cachedLiveDepth == depthEffect &&
                    cachedLiveDispersion == chromaticAberration
                ))
        if (!same) {
            val cf = if (vibrancy) SkiaColorFilter.makeMatrix(LIULI_VIBRANCY_COLOR_MATRIX) else null
            var chain: ImageFilter? = cf?.let { ImageFilter.makeColorFilter(it, null, null) }
            cf?.close()
            if (sigma > 0.1f) {
                val prev = chain
                val blurFilter = ImageFilter.makeBlur(sigma, sigma, FilterTileMode.CLAMP, prev, null)
                prev?.close()
                chain = blurFilter
            }
            if (enableLens && radii != null && refHeightPx > 0.5f && refAmountPx > 0.5f) {
                val effect = if (chromaticAberration) LiuliRefractionDispersionEffect else LiuliRefractionEffect
                if (effect != null) {
                    val prev = chain
                    val lensFilter = RuntimeShaderBuilder(effect).use { builder ->
                        builder.uniform("size", size.width, size.height)
                        builder.uniform("offset", 0f, 0f)
                        builder.uniform("cornerRadii", radii[0], radii[1], radii[2], radii[3])
                        builder.uniform("refractionHeight", refHeightPx)
                        builder.uniform("refractionAmount", -refAmountPx)
                        builder.uniform("depthEffect", if (depthEffect) 1f else 0f)
                        if (chromaticAberration) {
                            builder.uniform("chromaticAberration", 1f)
                        }
                        ImageFilter.makeRuntimeShader(builder, "content", prev)
                    }
                    prev?.close()
                    chain = lensFilter
                }
            }
            paint.imageFilter = chain
            cachedLiveFilter?.close()
            cachedLiveFilter = chain
            cachedLiveSigma = sigma
            cachedLiveVibrancy = vibrancy
            cachedLiveUseLens = enableLens
            cachedLiveSize = size
            cachedLiveRadii = radii?.copyOf()
            cachedLiveRefH = refHeightPx
            cachedLiveRefA = refAmountPx
            cachedLiveDepth = depthEffect
            cachedLiveDispersion = chromaticAberration
        }
        return paint
    }

    override fun ContentDrawScope.draw() {
        if (currentValueOf(LocalWindowHibernating)) {
            releaseCachedShaders()
            drawContent()
            return
        }
        val w = size.width
        val h = size.height
        if (w <= 0.5f || h <= 0.5f) {
            drawContent()
            return
        }
        val blurPx = if (blurDp > 0.1f) blurDp.dp.toPx() else 0f
        val outline = shape.createOutline(size, layoutDirection, this)
        val minDimPx = min(w, h)
        val effectiveRefH = if (useLens && outline is Outline.Rounded && refHeightDp > 0.1f && minDimPx > 2f) {
            min(refHeightDp.dp.toPx(), (minDimPx * 0.45f).coerceAtLeast(1f))
        } else {
            0f
        }
        val effectiveRefA = if (useLens && outline is Outline.Rounded && refAmountDp > 0.1f && minDimPx > 2f) {
            min(refAmountDp.dp.toPx(), (minDimPx * 0.90f).coerceAtLeast(1f))
        } else {
            0f
        }
        val activeLens = useLens && outline is Outline.Rounded && effectiveRefH > 0.5f && effectiveRefA > 0.5f
        val radii = if (outline is Outline.Rounded) {
            val rr = outline.roundRect
            floatArrayOf(
                rr.topLeftCornerRadius.x,
                rr.topRightCornerRadius.x,
                rr.bottomRightCornerRadius.x,
                rr.bottomLeftCornerRadius.x,
            )
        } else {
            null
        }
        var sample: PreBlurredRegionSample? = null
        observeReads {
            sample = provider.resolvePreBlurredSample(
                density = this,
                layoutDirection = layoutDirection,
                coordinates = latestCoordinates,
                blurRadiusPx = blurPx,
                vibrancy = vibrancy,
            )
        }
        val resolvedSample = sample
        val tint = obtainTintPaint(tintColor)

        if (resolvedSample != null) {
            val backdropShader = obtainBackdropShader(resolvedSample)
            val aaPaint = plainAaPaint ?: SkiaPaint().apply { isAntiAlias = true }.also { plainAaPaint = it }
            aaPaint.shader = backdropShader

            drawIntoCanvas { composeCanvas ->
                val sk = composeCanvas.skiaCanvas
                sk.save()
                try {
                    when (outline) {
                        is Outline.Rounded -> {
                            val outerRRect = outline.roundRect.toSkiaRRect()
                            sk.clipRRect(outerRRect, SkiaClipMode.INTERSECT, true)
                            if (activeLens && radii != null) {
                                val shader = obtainLensShader(
                                    sample = resolvedSample,
                                    backdropShader = backdropShader,
                                    size = size,
                                    radii = radii,
                                    refHeightPx = effectiveRefH,
                                    refAmountPx = effectiveRefA,
                                )
                                if (shader != null) {
                                    val lp = lensPaint ?: SkiaPaint().apply { isAntiAlias = true }.also { lensPaint = it }
                                    lp.shader = shader
                                    val inset = ceil(effectiveRefH.toDouble()).toFloat() + 1f
                                    val innerRRect = if (w > inset * 2f + 4f && h > inset * 2f + 4f) {
                                        outline.roundRect.toInsetSkiaRRect(inset)
                                    } else {
                                        null
                                    }
                                    if (innerRRect != null) {
                                        val noAa = plainNoAaPaint
                                            ?: SkiaPaint().apply { isAntiAlias = false }.also { plainNoAaPaint = it }
                                        noAa.shader = backdropShader
                                        sk.drawRRect(innerRRect, noAa)
                                        sk.save()
                                        try {
                                            sk.clipRRect(innerRRect, SkiaClipMode.DIFFERENCE, false)
                                            sk.drawRRect(outerRRect, lp)
                                        } finally {
                                            sk.restore()
                                        }
                                    } else {
                                        sk.drawRRect(outerRRect, lp)
                                    }
                                } else {
                                    sk.drawRRect(outerRRect, aaPaint)
                                }
                            } else {
                                sk.drawRRect(outerRRect, aaPaint)
                            }
                            if (tint != null) {
                                sk.drawRRect(outerRRect, tint)
                            }
                        }

                        is Outline.Rectangle -> {
                            val rect = SkiaRect.makeLTRB(
                                outline.rect.left,
                                outline.rect.top,
                                outline.rect.right,
                                outline.rect.bottom,
                            )
                            sk.clipRect(rect, SkiaClipMode.INTERSECT, true)
                            sk.drawRect(rect, aaPaint)
                            if (tint != null) {
                                sk.drawRect(rect, tint)
                            }
                        }

                        is Outline.Generic -> {
                            val path = outline.path.asSkiaPath()
                            sk.clipPath(path, SkiaClipMode.INTERSECT, true)
                            sk.drawPath(path, aaPaint)
                            if (tint != null) {
                                sk.drawPath(path, tint)
                            }
                        }
                    }
                } finally {
                    sk.restore()
                }
            }
            drawContent()
            scheduleRecaptureIfNeeded()
            return
        }

        // Frame-0 Popup fallback when windowSceneBackdrop has not recorded yet: fall back to the
        // always-warm rootBackdrop (with live blur/lens) or pre-blurred staticPanelSnapshot instead
        // of drawing an empty 1x1 cleared GraphicsLayer (eliminates 1-frame transparent flash!).
        val popupProvider = provider as? PopupWindowAlignedBackdrop
        if (popupProvider != null && !provider.hasRecordedLiveSource) {
            val rootFallback = ((currentValueOf(LocalRootBackdrop) as? SinglePassLayerBackdrop)
                ?: (currentValueOf(LocalLiquidRootBackdrop) as? SinglePassLayerBackdrop))
                ?.takeIf { !it.graphicsLayer.isReleased && it.hasRecordedOnce }
            val staticFallback = if (rootFallback == null) currentValueOf(LocalPreBlurredPanelSnapshot) else null
            if (rootFallback == null && staticFallback != null) {
                drawIntoCanvas { composeCanvas ->
                    val sk = composeCanvas.skiaCanvas
                    sk.save()
                    try {
                        when (outline) {
                            is Outline.Rounded -> sk.clipRRect(outline.roundRect.toSkiaRRect(), SkiaClipMode.INTERSECT, true)
                            is Outline.Rectangle -> sk.clipRect(
                                SkiaRect.makeLTRB(
                                    outline.rect.left,
                                    outline.rect.top,
                                    outline.rect.right,
                                    outline.rect.bottom,
                                ),
                                SkiaClipMode.INTERSECT,
                                true,
                            )
                            is Outline.Generic -> sk.clipPath(outline.path.asSkiaPath(), SkiaClipMode.INTERSECT, true)
                        }
                        with(popupProvider) {
                            drawStaticSnapshotFallback(staticFallback, latestCoordinates)
                        }
                        if (tint != null) {
                            sk.drawRect(SkiaRect.makeWH(w, h), tint)
                        }
                    } finally {
                        sk.restore()
                    }
                }
                drawContent()
                scheduleRecaptureIfNeeded()
                return
            }
            val sigma = convertBlurRadiusToSigma(blurPx)
            val filterPaint = obtainLiveFilterPaint(
                sigma = sigma,
                size = size,
                radii = radii,
                refHeightPx = effectiveRefH,
                refAmountPx = effectiveRefA,
                enableLens = activeLens,
            )
            val pad = max(blurPx, effectiveRefA).coerceIn(0f, 160f)
            val paddedBounds = SkiaRect.makeLTRB(-pad, -pad, w + pad, h + pad)
            drawIntoCanvas { composeCanvas ->
                val sk = composeCanvas.skiaCanvas
                sk.save()
                try {
                    when (outline) {
                        is Outline.Rounded -> sk.clipRRect(outline.roundRect.toSkiaRRect(), SkiaClipMode.INTERSECT, true)
                        is Outline.Rectangle -> sk.clipRect(
                            SkiaRect.makeLTRB(
                                outline.rect.left,
                                outline.rect.top,
                                outline.rect.right,
                                outline.rect.bottom,
                            ),
                            SkiaClipMode.INTERSECT,
                            true,
                        )
                        is Outline.Generic -> sk.clipPath(outline.path.asSkiaPath(), SkiaClipMode.INTERSECT, true)
                    }
                    if (rootFallback != null) {
                        sk.saveLayer(paddedBounds, filterPaint)
                        try {
                            with(popupProvider) {
                                drawRootBackdropFallback(rootFallback, latestCoordinates)
                            }
                        } finally {
                            sk.restore()
                        }
                    }
                    if (tint != null) {
                        sk.drawRect(SkiaRect.makeWH(w, h), tint)
                    }
                } finally {
                    sk.restore()
                }
            }
            drawContent()
            scheduleRecaptureIfNeeded()
            return
        }

        // Live GPU fallback (only during active chat list scrolling or 1-frame content transition)
        val sigma = convertBlurRadiusToSigma(blurPx)
        val filterPaint = obtainLiveFilterPaint(
            sigma = sigma,
            size = size,
            radii = radii,
            refHeightPx = effectiveRefH,
            refAmountPx = effectiveRefA,
            enableLens = activeLens,
        )
        val pad = max(blurPx, effectiveRefA).coerceIn(0f, 160f)
        val paddedBounds = SkiaRect.makeLTRB(-pad, -pad, w + pad, h + pad)
        drawIntoCanvas { composeCanvas ->
            val sk = composeCanvas.skiaCanvas
            sk.save()
            try {
                when (outline) {
                    is Outline.Rounded -> sk.clipRRect(outline.roundRect.toSkiaRRect(), SkiaClipMode.INTERSECT, true)
                    is Outline.Rectangle -> sk.clipRect(
                        SkiaRect.makeLTRB(
                            outline.rect.left,
                            outline.rect.top,
                            outline.rect.right,
                            outline.rect.bottom,
                        ),
                        SkiaClipMode.INTERSECT,
                        true,
                    )
                    is Outline.Generic -> sk.clipPath(outline.path.asSkiaPath(), SkiaClipMode.INTERSECT, true)
                }
                sk.saveLayer(paddedBounds, filterPaint)
                try {
                    with(provider) {
                        drawLivePreBlurFallback(this@draw, latestCoordinates)
                    }
                } finally {
                    sk.restore()
                }
                if (tint != null) {
                    sk.drawRect(SkiaRect.makeWH(w, h), tint)
                }
            } finally {
                sk.restore()
            }
        }
        drawContent()
        scheduleRecaptureIfNeeded()
    }
}

private data class LiuliPreBlurredGlassElement(
    val provider: PreBlurredRegionBackdropProvider,
    val shape: Shape,
    val blurDp: Float,
    val vibrancy: Boolean,
    val tintColor: Color,
    val useLens: Boolean,
    val refHeightDp: Float,
    val refAmountDp: Float,
    val depthEffect: Boolean,
    val chromaticAberration: Boolean,
) : ModifierNodeElement<LiuliPreBlurredGlassNode>() {
    override fun create(): LiuliPreBlurredGlassNode = LiuliPreBlurredGlassNode(
        provider = provider,
        shape = shape,
        blurDp = blurDp,
        vibrancy = vibrancy,
        tintColor = tintColor,
        useLens = useLens,
        refHeightDp = refHeightDp,
        refAmountDp = refAmountDp,
        depthEffect = depthEffect,
        chromaticAberration = chromaticAberration,
    )

    override fun update(node: LiuliPreBlurredGlassNode) {
        var dirty = false
        if (node.provider !== provider) {
            node.provider = provider
            node.resetProviderState()
            dirty = true
        }
        if (node.shape != shape) {
            node.shape = shape
            dirty = true
        }
        if (node.blurDp != blurDp) {
            node.blurDp = blurDp
            dirty = true
        }
        if (node.vibrancy != vibrancy) {
            node.vibrancy = vibrancy
            dirty = true
        }
        if (node.tintColor != tintColor) {
            node.tintColor = tintColor
            dirty = true
        }
        if (node.useLens != useLens) {
            node.useLens = useLens
            dirty = true
        }
        if (node.refHeightDp != refHeightDp) {
            node.refHeightDp = refHeightDp
            dirty = true
        }
        if (node.refAmountDp != refAmountDp) {
            node.refAmountDp = refAmountDp
            dirty = true
        }
        if (node.depthEffect != depthEffect) {
            node.depthEffect = depthEffect
            dirty = true
        }
        if (node.chromaticAberration != chromaticAberration) {
            node.chromaticAberration = chromaticAberration
            dirty = true
        }
        if (dirty) node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "liuliPreBlurredGlass"
    }
}

private fun Modifier.liuliPreBlurredGlass(
    provider: PreBlurredRegionBackdropProvider,
    shape: Shape,
    blurDp: Float,
    vibrancy: Boolean,
    tintColor: Color,
    useLens: Boolean = false,
    refHeightDp: Float = 0f,
    refAmountDp: Float = 0f,
    depthEffect: Boolean = false,
    chromaticAberration: Boolean = false,
): Modifier = this.then(
    LiuliPreBlurredGlassElement(
        provider = provider,
        shape = shape,
        blurDp = blurDp,
        vibrancy = vibrancy,
        tintColor = tintColor,
        useLens = useLens,
        refHeightDp = refHeightDp,
        refAmountDp = refAmountDp,
        depthEffect = depthEffect,
        chromaticAberration = chromaticAberration,
    ),
)

private const val LIULI_SPECULAR_HIGHLIGHT_SKSL = """
uniform float2 size;
uniform float4 cornerRadii;
layout(color) uniform half4 color;
uniform float angle;
uniform float falloff;
uniform float strokeWidth;

float radiusAt(float2 coord, float4 radii) {
    if (coord.x >= 0.0) {
        if (coord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (coord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}

float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    float outside = length(max(cornerCoord, 0.0)) - radius;
    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}

float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
        return sign(coord) * normalize(max(cornerCoord, 0.0));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = coord - halfSize;
    float radius = radiusAt(centeredCoord, cornerRadii);
    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    float edgeDist = max(-sd, 0.0);
    float sigma = max(strokeWidth, 0.5);
    float edgeMask = exp(-0.5 * (edgeDist * edgeDist) / (sigma * sigma));
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);
    float2 normal = float2(cos(angle), sin(angle));
    float d = dot(grad, normal);
    float intensity = pow(abs(d), falloff) * edgeMask;
    return color * intensity;
}
"""

private val LiuliSpecularHighlightEffect: RuntimeEffect? by lazy {
    runCatching { RuntimeEffect.makeForShader(LIULI_SPECULAR_HIGHLIGHT_SKSL) }.getOrNull()
}

private fun RoundRect.toSkiaRRect(): SkiaRRect {
    val tlx = topLeftCornerRadius.x
    val tly = topLeftCornerRadius.y
    val trx = topRightCornerRadius.x
    val try_ = topRightCornerRadius.y
    val brx = bottomRightCornerRadius.x
    val bry = bottomRightCornerRadius.y
    val blx = bottomLeftCornerRadius.x
    val bly = bottomLeftCornerRadius.y
    return if (tlx == tly && tlx == trx && tlx == try_ && tlx == brx && tlx == bry && tlx == blx && tlx == bly) {
        SkiaRRect.makeLTRB(left, top, right, bottom, tlx)
    } else {
        SkiaRRect.makeComplexLTRB(
            left,
            top,
            right,
            bottom,
            floatArrayOf(tlx, tly, trx, try_, brx, bry, blx, bly),
        )
    }
}

/**
 * 零离屏 FBO 的内挖空解析阴影节点：
 * 使用 `ClipMode.DIFFERENCE` 挖空玻璃内部 + Skia 解析圆角高斯模糊（`MaskFilter.makeBlur` -> `SkRRectBlurEffect`），
 * 与传统离屏 `ShadowNode`（每帧分配 `(w+4r)*(h+4r)` FBO + `DstOut`）像素等价，但彻底消除每帧离屏渲染目标分配与双趟模糊开销。
 */
private class LiuliCutoutDropShadowNode(
    var shape: Shape,
    var radius: Dp,
    var color: Color,
) : Modifier.Node(), DrawModifierNode {
    private var skiaPaint: SkiaPaint? = null
    private var cachedMaskFilter: MaskFilter? = null
    private var cachedRadiusPx: Float = -1f
    private var cachedColorArgb: Int = 0

    override fun onDetach() {
        skiaPaint?.let { p ->
            p.maskFilter = null
            p.close()
        }
        skiaPaint = null
        cachedMaskFilter?.close()
        cachedMaskFilter = null
        cachedRadiusPx = -1f
    }

    private fun obtainPaint(radiusPx: Float, argb: Int): SkiaPaint {
        val paint = skiaPaint ?: SkiaPaint().apply { isAntiAlias = true }.also { skiaPaint = it }
        if (cachedColorArgb != argb) {
            paint.color = argb
            cachedColorArgb = argb
        }
        if (cachedRadiusPx != radiusPx) {
            val nextFilter = if (radiusPx > 0.1f) {
                MaskFilter.makeBlur(FilterBlurMode.NORMAL, radiusPx)
            } else {
                null
            }
            paint.maskFilter = nextFilter
            cachedMaskFilter?.close()
            cachedMaskFilter = nextFilter
            cachedRadiusPx = radiusPx
        }
        return paint
    }

    override fun ContentDrawScope.draw() {
        val alpha = color.alpha
        val w = size.width
        val h = size.height
        if (alpha > 0.004f && w > 0.5f && h > 0.5f) {
            val radiusPx = radius.toPx()
            if (radiusPx > 0.1f) {
                val outline = shape.createOutline(size, layoutDirection, this)
                val paint = obtainPaint(radiusPx, color.toArgb())
                drawIntoCanvas { composeCanvas ->
                    val sk = composeCanvas.skiaCanvas
                    sk.save()
                    try {
                        when (outline) {
                            is Outline.Rounded -> {
                                val rrect = outline.roundRect.toSkiaRRect()
                                sk.clipRRect(rrect, SkiaClipMode.DIFFERENCE, true)
                                sk.drawRRect(rrect, paint)
                            }

                            is Outline.Rectangle -> {
                                val rect = SkiaRect.makeLTRB(
                                    outline.rect.left,
                                    outline.rect.top,
                                    outline.rect.right,
                                    outline.rect.bottom,
                                )
                                sk.clipRect(rect, SkiaClipMode.DIFFERENCE, true)
                                sk.drawRect(rect, paint)
                            }

                            is Outline.Generic -> {
                                val path = outline.path.asSkiaPath()
                                sk.clipPath(path, SkiaClipMode.DIFFERENCE, true)
                                sk.drawPath(path, paint)
                            }
                        }
                    } finally {
                        sk.restore()
                    }
                }
            }
        }
        drawContent()
    }
}

private data class LiuliCutoutDropShadowElement(
    val shape: Shape,
    val radius: Dp,
    val color: Color,
) : ModifierNodeElement<LiuliCutoutDropShadowNode>() {
    override fun create(): LiuliCutoutDropShadowNode = LiuliCutoutDropShadowNode(shape, radius, color)

    override fun update(node: LiuliCutoutDropShadowNode) {
        var dirty = false
        if (node.shape != shape) {
            node.shape = shape
            dirty = true
        }
        if (node.radius != radius) {
            node.radius = radius
            dirty = true
        }
        if (node.color != color) {
            node.color = color
            dirty = true
        }
        if (dirty) node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "liuliCutoutDropShadow"
    }
}

private fun Modifier.liuliCutoutDropShadow(
    shape: Shape,
    radius: Dp,
    color: Color,
): Modifier = this.then(LiuliCutoutDropShadowElement(shape, radius, color))

/**
 * 零离屏 FBO、零软件 MaskFilter 的液态玻璃解析定向镜面高光节点：
 * 使用 SDF 高斯边缘衰减在约 6px 外缘窄环上直接绘制 45° 定向高光 + `BlendMode.PLUS`，
 * 彻底避免 Skia 对 `PaintMode.STROKE + MaskFilter.makeBlur` 回退到全尺寸 A8 软件模糊遮罩，
 * 并在水滴展开与稳态下保持 100% 锐利解析高光。
 */
private class LiuliSpecularHighlightNode(
    var shape: Shape,
    var width: Dp,
    var alpha: Float,
) : Modifier.Node(), DrawModifierNode {
    private var skiaPaint: SkiaPaint? = null
    private var cachedShader: SkiaShader? = null
    private var cachedWidthPx: Float = -1f
    private var cachedSize: Size = Size.Unspecified
    private var cachedRadii: FloatArray? = null
    private var cachedEffectiveAlpha: Float = -1f

    override fun onDetach() {
        skiaPaint?.let { p ->
            p.shader = null
            p.close()
        }
        skiaPaint = null
        cachedShader?.close()
        cachedShader = null
        cachedWidthPx = -1f
        cachedSize = Size.Unspecified
        cachedRadii = null
        cachedEffectiveAlpha = -1f
    }

    private fun obtainPaint(
        size: Size,
        radii: FloatArray,
        widthPx: Float,
        effectiveAlpha: Float,
    ): SkiaPaint {
        val paint = skiaPaint ?: SkiaPaint().apply {
            isAntiAlias = true
            mode = PaintMode.FILL
            blendMode = SkiaBlendMode.PLUS
            color = 0xFFFFFFFF.toInt()
        }.also { skiaPaint = it }

        val radiiMatches = cachedRadii?.contentEquals(radii) == true
        if (cachedSize != size ||
            !radiiMatches ||
            cachedWidthPx != widthPx ||
            cachedEffectiveAlpha != effectiveAlpha ||
            cachedShader == null
        ) {
            val effect = LiuliSpecularHighlightEffect
            val nextShader = if (effect != null) {
                RuntimeShaderBuilder(effect).use { builder ->
                    builder.uniform("size", size.width, size.height)
                    builder.uniform("cornerRadii", radii[0], radii[1], radii[2], radii[3])
                    builder.uniform("color", effectiveAlpha, effectiveAlpha, effectiveAlpha, effectiveAlpha)
                    builder.uniform("angle", (45.0 * Math.PI / 180.0).toFloat())
                    builder.uniform("falloff", 1f)
                    builder.uniform("strokeWidth", widthPx)
                    builder.makeShader()
                }
            } else {
                null
            }
            paint.shader = nextShader
            cachedShader?.close()
            cachedShader = nextShader
            cachedSize = size
            cachedRadii = radii.copyOf()
            cachedWidthPx = widthPx
            cachedEffectiveAlpha = effectiveAlpha
        }

        return paint
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val effectiveAlpha = (0.5f * alpha).coerceIn(0f, 1f)
        if (effectiveAlpha <= 0.004f || size.width <= 1f || size.height <= 1f) return
        val widthPx = width.toPx()
        if (widthPx <= 0.1f) return

        val outline = shape.createOutline(size, layoutDirection, this)
        val radii = when (outline) {
            is Outline.Rounded -> {
                val rr = outline.roundRect
                floatArrayOf(
                    rr.topLeftCornerRadius.x,
                    rr.topRightCornerRadius.x,
                    rr.bottomRightCornerRadius.x,
                    rr.bottomLeftCornerRadius.x,
                )
            }
            else -> floatArrayOf(0f, 0f, 0f, 0f)
        }
        val paint = obtainPaint(size, radii, widthPx, effectiveAlpha)
        val rimDepth = ceil((widthPx * 3.5f + 2f).toDouble()).toFloat()
        drawIntoCanvas { composeCanvas ->
            val sk = composeCanvas.skiaCanvas
            sk.save()
            try {
                when (outline) {
                    is Outline.Rounded -> {
                        val rrect = outline.roundRect.toSkiaRRect()
                        sk.clipRRect(rrect, SkiaClipMode.INTERSECT, true)
                        val innerRim = if (size.width > rimDepth * 2f + 4f && size.height > rimDepth * 2f + 4f) {
                            outline.roundRect.toInsetSkiaRRect(rimDepth)
                        } else {
                            null
                        }
                        if (innerRim != null) {
                            sk.clipRRect(innerRim, SkiaClipMode.DIFFERENCE, false)
                        }
                        sk.drawRRect(rrect, paint)
                    }

                    is Outline.Rectangle -> {
                        val rect = SkiaRect.makeLTRB(
                            outline.rect.left,
                            outline.rect.top,
                            outline.rect.right,
                            outline.rect.bottom,
                        )
                        sk.clipRect(rect, SkiaClipMode.INTERSECT, true)
                        if (size.width > rimDepth * 2f + 4f && size.height > rimDepth * 2f + 4f) {
                            val inner = SkiaRect.makeLTRB(
                                outline.rect.left + rimDepth,
                                outline.rect.top + rimDepth,
                                outline.rect.right - rimDepth,
                                outline.rect.bottom - rimDepth,
                            )
                            sk.clipRect(inner, SkiaClipMode.DIFFERENCE, false)
                        }
                        sk.drawRect(rect, paint)
                    }

                    is Outline.Generic -> {
                        val path = outline.path.asSkiaPath()
                        sk.clipPath(path, SkiaClipMode.INTERSECT, true)
                        sk.drawPath(path, paint)
                    }
                }
            } finally {
                sk.restore()
            }
        }
    }
}

private data class LiuliSpecularHighlightElement(
    val shape: Shape,
    val width: Dp,
    val alpha: Float,
) : ModifierNodeElement<LiuliSpecularHighlightNode>() {
    override fun create(): LiuliSpecularHighlightNode = LiuliSpecularHighlightNode(shape, width, alpha)

    override fun update(node: LiuliSpecularHighlightNode) {
        var dirty = false
        if (node.shape != shape) {
            node.shape = shape
            dirty = true
        }
        if (node.width != width) {
            node.width = width
            dirty = true
        }
        if (node.alpha != alpha) {
            node.alpha = alpha
            dirty = true
        }
        if (dirty) node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "liuliSpecularHighlight"
    }
}

private fun Modifier.liuliSpecularHighlight(
    shape: Shape,
    width: Dp,
    alpha: Float,
): Modifier = this.then(LiuliSpecularHighlightElement(shape, width, alpha))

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
    val isHibernating = LocalWindowHibernating.current
    val isDeepHibernating = LocalWindowDeepHibernating.current
    val bypassBackdrop = isLiveResizing || isHibernating
    val inDropletMorph = LocalDropletMorphContext.current != null

    if (liuli.materialStyle == GlassMaterialStyle.LIQUID) {
        val staticSnapshot = if (
            !solid &&
            !isDeepHibernating &&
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
        val useLiquidBackdrop = staticSnapshot == null && !solid && !bypassBackdrop && LocalLiquidGlass.current && liquidBackdrop != null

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
                .clip(shape)
                .staticWallpaperSnapshotBackdrop(staticSnapshot, tintColor)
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
            val liquidShadowColor = Color.Black.copy(alpha = liquidShadowAlpha)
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
            val bridgeEffects: KyantBackdropEffectScope.() -> Unit = remember(liquidVibrancy, effectiveBlurDp) {
                {
                    if (liquidVibrancy) {
                        kyantVibrancy()
                    }
                    if (effectiveBlurDp > 0.1f) {
                        kyantBlur(effectiveBlurDp.dp.toPx())
                    }
                }
            }
            val drawSurface: DrawScope.() -> Unit = remember(tintColor) {
                { drawRect(tintColor) }
            }
            val preBlurredProvider = liquidBackdrop as? PreBlurredRegionBackdropProvider
            // 将玻璃背景层与内容子树解耦；处于水滴展开/收回态时直接用同款液态玻璃材质形变（无遮罩）。
            // 当采样源支持预模糊快照（如表情面板、右键菜单、聊天顶/底栏）时直接走零离屏 FBO 的预模糊+边缘折射管线，
            // 将每个液态玻璃面板的离屏 FBO 数从 3 个降至 0 个并跳过每帧全尺寸高斯模糊与内部色散着色。
            DropletGlassMorphContainer(
                restingShape = shape,
                modifier = modifier,
                backdropSurface = { surfaceShape, surfaceModifier ->
                    val surfaceShapeProvider = remember(surfaceShape) { { surfaceShape } }
                    val surfaceCanLens = surfaceShape.supportsLiquidLens()
                    val useSpecularHighlight = highlightAlpha > 0.01f && canLens && surfaceCanLens
                    val surfaceBackdropModifier = if (preBlurredProvider != null) {
                        Modifier.liuliPreBlurredGlass(
                            provider = preBlurredProvider,
                            shape = surfaceShape,
                            blurDp = effectiveBlurDp,
                            vibrancy = liquidVibrancy,
                            tintColor = tintColor,
                            useLens = canLens && surfaceCanLens,
                            refHeightDp = refHeightDp * lensHeightScale,
                            refAmountDp = refAmountDp * lensAmountScale,
                            depthEffect = depthEffect,
                            chromaticAberration = chromaticAberration,
                        )
                    } else {
                        Modifier.kyantDrawBackdrop(
                            backdrop = liquidBackdrop,
                            shape = surfaceShapeProvider,
                            effects = if (surfaceCanLens) liquidEffects else bridgeEffects,
                            highlight = null,
                            shadow = null,
                            onDrawSurface = drawSurface,
                        )
                    }
                    Box(
                        modifier = surfaceModifier
                            .then(
                                if (liquidShadowAlpha > 0.005f) {
                                    Modifier.liuliCutoutDropShadow(
                                        shape = surfaceShape,
                                        radius = shadowRadius,
                                        color = liquidShadowColor,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .then(surfaceBackdropModifier)
                            .then(
                                if (useSpecularHighlight) {
                                    Modifier.liuliSpecularHighlight(
                                        shape = surfaceShape,
                                        width = highlightWidth,
                                        alpha = highlightAlpha,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .then(
                                if (highlightAlpha <= 0.05f || !canLens || !surfaceCanLens) {
                                    Modifier.border(0.75.dp, liuli.hairline, surfaceShape)
                                } else {
                                    Modifier
                                },
                            ),
                    )
                },
                bridgeSurface = { bridgeShape, bridgeModifier ->
                    val bridgeShapeProvider = remember(bridgeShape) { { bridgeShape } }
                    Box(
                        modifier = if (preBlurredProvider != null) {
                            bridgeModifier.liuliPreBlurredGlass(
                                provider = preBlurredProvider,
                                shape = bridgeShape,
                                blurDp = effectiveBlurDp,
                                vibrancy = liquidVibrancy,
                                tintColor = tintColor,
                                useLens = false,
                            )
                        } else {
                            bridgeModifier.kyantDrawBackdrop(
                                backdrop = liquidBackdrop,
                                shape = bridgeShapeProvider,
                                effects = bridgeEffects,
                                highlight = null,
                                shadow = null,
                                onDrawSurface = drawSurface,
                            )
                        },
                    )
                },
                content = content,
            )
            return
        }

        if (isLiveResizing && !inDropletMorph) {
            Box(
                modifier = modifier
                    .clip(shape)
                    .background(tintColor, shape)
                    .border(1.dp, liuli.hairline, shape),
                content = content,
            )
            return
        }

        val fallbackShadow = remember(shadowRadius, liquidShadowAlpha) {
            Shadow(
                radius = shadowRadius,
                color = Color.Black,
                alpha = liquidShadowAlpha,
            )
        }
        DropletGlassMorphContainer(
            restingShape = shape,
            modifier = modifier,
            backdropSurface = { surfaceShape, surfaceModifier ->
                Box(
                    modifier = surfaceModifier
                        .then(
                            if (!isLiveResizing) {
                                Modifier.dropShadow(shape = surfaceShape, shadow = fallbackShadow)
                            } else {
                                Modifier
                            },
                        )
                        .clip(surfaceShape)
                        .background(tintColor, surfaceShape)
                        .border(1.dp, liuli.hairline, surfaceShape),
                )
            },
            bridgeSurface = { bridgeShape, bridgeModifier ->
                Box(
                    modifier = bridgeModifier
                        .clip(bridgeShape)
                        .background(tintColor, bridgeShape),
                )
            },
            content = content,
        )
        return
    }

    val staticSnapshot = if (
        !solid &&
        !isDeepHibernating &&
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
    val useGlassBlur = staticSnapshot == null && LocalLiquidGlass.current && !bypassBackdrop && backdrop != null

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
        val fastModifier = modifier
            .then(
                if (!isLiveResizing) {
                    Modifier.dropShadow(shape = shape, shadow = panelShadow)
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .staticWallpaperSnapshotBackdrop(staticSnapshot, tintColor)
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

    if (isLiveResizing && !inDropletMorph) {
        val resizeModifier = modifier
            .clip(shape)
            .background(tintColor, shape)
            .border(1.dp, liuli.hairline, shape)
        Box(modifier = resizeModifier, content = content)
        return
    }

    if (useGlassBlur && !solid) {
        val preBlurredProvider = backdrop as? PreBlurredRegionBackdropProvider
        val effectiveFrostedBlurDp = (blurOverrideDp ?: liuli.blurDp).coerceAtLeast(0f)
        // 将磨砂玻璃背景层与内容子树解耦；处于水滴展开/收回态时直接用同款磨砂玻璃材质形变（无遮罩）。
        // 当采样源支持预模糊快照时走零 FBO 预烘模糊贴图直绘，彻底消除每帧多级模糊金字塔开销。
        DropletGlassMorphContainer(
            restingShape = shape,
            modifier = modifier,
            backdropSurface = { surfaceShape, surfaceModifier ->
                val surfaceBorder = if (showGlow && liuli.glowColor.alpha > 0.005f) {
                    Modifier.border(
                        width = 1.dp,
                        color = liuli.glowColor.copy(alpha = (liuli.glowColor.alpha * 1.15f).coerceAtMost(0.45f)),
                        shape = surfaceShape,
                    )
                } else {
                    Modifier.border(1.dp, liuli.hairline, surfaceShape)
                }
                val surfaceFillModifier = if (preBlurredProvider != null && effectiveFrostedBlurDp > 0.5f) {
                    Modifier.liuliPreBlurredGlass(
                        provider = preBlurredProvider,
                        shape = surfaceShape,
                        blurDp = effectiveFrostedBlurDp,
                        vibrancy = false,
                        tintColor = tintColor,
                        useLens = false,
                    )
                } else {
                    Modifier
                        .liuliBackdropBlur(
                            shape = surfaceShape,
                            enabled = true,
                            blurOverrideDp = blurOverrideDp,
                        )
                        .clip(surfaceShape)
                        .background(tintColor, surfaceShape)
                }
                Box(
                    modifier = surfaceModifier
                        .dropShadow(shape = surfaceShape, shadow = panelShadow)
                        .then(surfaceFillModifier)
                        .then(surfaceBorder),
                )
            },
            bridgeSurface = { bridgeShape, bridgeModifier ->
                Box(
                    modifier = if (preBlurredProvider != null && effectiveFrostedBlurDp > 0.5f) {
                        bridgeModifier.liuliPreBlurredGlass(
                            provider = preBlurredProvider,
                            shape = bridgeShape,
                            blurDp = effectiveFrostedBlurDp,
                            vibrancy = false,
                            tintColor = tintColor,
                            useLens = false,
                        )
                    } else {
                        bridgeModifier
                            .liuliBackdropBlur(
                                shape = bridgeShape,
                                enabled = true,
                                blurOverrideDp = blurOverrideDp,
                            )
                            .clip(bridgeShape)
                            .background(tintColor, bridgeShape)
                    },
                )
            },
            content = content,
        )
        return
    }

    DropletGlassMorphContainer(
        restingShape = shape,
        modifier = modifier,
        backdropSurface = { surfaceShape, surfaceModifier ->
            val surfaceBorder = if (showGlow && liuli.glowColor.alpha > 0.005f) {
                Modifier.border(
                    width = 1.dp,
                    color = liuli.glowColor.copy(alpha = (liuli.glowColor.alpha * 1.15f).coerceAtMost(0.45f)),
                    shape = surfaceShape,
                )
            } else {
                Modifier.border(1.dp, liuli.hairline, surfaceShape)
            }
            Box(
                modifier = surfaceModifier
                    .then(
                        if (!isLiveResizing) {
                            Modifier.dropShadow(shape = surfaceShape, shadow = panelShadow)
                        } else {
                            Modifier
                        },
                    )
                    .clip(surfaceShape)
                    .background(tintColor, surfaceShape)
                    .then(surfaceBorder),
            )
        },
        bridgeSurface = { bridgeShape, bridgeModifier ->
            Box(
                modifier = bridgeModifier
                    .clip(bridgeShape)
                    .background(tintColor, bridgeShape),
            )
        },
        content = content,
    )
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
