// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.graphics.drawable.Animatable as PlatformAnimatable
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.DrawableImage
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Scale
import im.yunluo7.hikaria.HikariaApplication
import im.yunluo7.hikaria.data.ImageContainerInspector
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.formatStorageSize
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.protocol.DecodedMediaMeta
import im.yunluo7.hikaria.protocol.ImageVisualKind
import im.yunluo7.hikaria.protocol.MediaVisualMetaCache
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import im.yunluo7.hikaria.ui.components.horizontalScrollbar
import im.yunluo7.hikaria.ui.media.AnimatedMediaImage
import im.yunluo7.hikaria.ui.media.AndroidTiledImageSession
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.media.OriginalImageFileInfo
import im.yunluo7.hikaria.ui.media.computeViewerZoomPolicy
import im.yunluo7.hikaria.ui.media.computeVisibleTiles
import im.yunluo7.hikaria.ui.media.inspectOriginalImageFile
import im.yunluo7.hikaria.ui.media.shouldUseTiledDetail
import im.yunluo7.hikaria.ui.theme.DialogSystemBarAppearance
import im.yunluo7.hikaria.ui.theme.LocalIsOnWifiNetwork
import im.yunluo7.hikaria.ui.theme.LocalLoadOriginalImagesByDefault
import im.yunluo7.hikaria.ui.theme.LocalShowMessageSeconds
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.Forward
import top.yukonga.miuix.kmp.icon.extended.GridView
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.Recent
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.roundToInt

private const val BASE_DOUBLE_TAP_ZOOM_SCALE = 3.0f
private const val MIN_PINCH_SCALE = 0.75f
private const val BASE_MAX_SETTLED_SCALE = 4.0f
private const val MIN_DRAG_DISMISS_ALPHA = 0.35f
private const val DISMISS_FLING_VELOCITY_THRESHOLD = 900f
private const val ANIMATED_VIEWER_MAX_DECODE_PX = 1280
private const val STATIC_VIEWER_FALLBACK_MAX_DECODE_PX = 2048
private val ViewerTopScrimBrush = Brush.verticalGradient(
    colors = listOf(Color.Black.copy(alpha = 0.62f), Color.Transparent),
)
private val ViewerBottomScrimBrush = Brush.verticalGradient(
    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.68f)),
)
private val ViewerPillShape = RoundedCornerShape(16.dp)

data class GalleryImageItem(
    val message: Message,
    val file: MessageFile,
    val autoLoadOriginal: Boolean = false,
)

/**
 * Builds a message carrying only [file], for forwarding the media currently shown in the viewer.
 */
internal fun buildSingleMediaForwardMessage(message: Message, file: MessageFile): Message = message.copy(
    content = "",
    code = null,
    replyTo = null,
    files = listOf(file),
)

/**
 * Computes the rendered dimensions of an image inside the viewer container under [ContentScale.Fit].
 */
internal fun computeFittedImageSize(
    containerWidth: Float,
    containerHeight: Float,
    imageWidth: Float,
    imageHeight: Float,
): Pair<Float, Float> {
    val safeCw = containerWidth.coerceAtLeast(0f)
    val safeCh = containerHeight.coerceAtLeast(0f)
    if (safeCw <= 0f || safeCh <= 0f || imageWidth <= 0f || imageHeight <= 0f) {
        return safeCw to safeCh
    }
    val scale = minOf(safeCw / imageWidth, safeCh / imageHeight)
    return (imageWidth * scale) to (imageHeight * scale)
}

/**
 * Computes symmetric pan limits `(maxPanX, maxPanY)` matching `PhotoViewer.updateMinMax` semantics.
 */
internal fun computePanBounds(
    containerWidth: Float,
    containerHeight: Float,
    fittedWidth: Float,
    fittedHeight: Float,
    scale: Float,
): Pair<Float, Float> {
    val maxX = ((fittedWidth * scale - containerWidth) / 2f).coerceAtLeast(0f)
    val maxY = ((fittedHeight * scale - containerHeight) / 2f).coerceAtLeast(0f)
    return maxX to maxY
}

/**
 * Locks vertical swipe-to-dismiss once vertical movement exceeds [thresholdPx] with a 2x vertical bias,
 * matching `dy >= dp(30) && dy / 2 > dx`.
 */
internal fun shouldLockVerticalDismissDrag(
    totalDx: Float,
    totalDy: Float,
    thresholdPx: Float,
): Boolean = abs(totalDy) >= thresholdPx && abs(totalDy) > 2f * abs(totalDx)

/**
 * Aborts vertical dismiss tracking when a horizontal swipe is clearly intended for the pager.
 */
internal fun shouldAbortVerticalDismissDrag(
    totalDx: Float,
    totalDy: Float,
    touchSlopPx: Float,
): Boolean = abs(totalDx) > touchSlopPx && abs(totalDx) > abs(totalDy)

/**
 * Computes the viewer backdrop alpha while dragging vertically, fading smoothly as distance reaches `containerWidth / 4`.
 */
internal fun computeDragDismissBackgroundAlpha(
    dragOffsetY: Float,
    containerWidth: Float,
): Float {
    val maxValue = (containerWidth / 4f).coerceAtLeast(1f)
    val fraction = (abs(dragOffsetY) / maxValue).coerceIn(0f, 1f)
    return (1f - (1f - MIN_DRAG_DISMISS_ALPHA) * fraction).coerceIn(MIN_DRAG_DISMISS_ALPHA, 1f)
}

/**
 * Determines whether releasing a vertical drag should dismiss the viewer (distance > H/6 or fast matching fling).
 */
internal fun shouldDismissOnVerticalDragRelease(
    dragOffsetY: Float,
    velocityY: Float,
    containerHeight: Float,
    minFlingDistancePx: Float,
): Boolean {
    if (containerHeight > 0f && abs(dragOffsetY) > containerHeight / 6f) {
        return true
    }
    return abs(velocityY) >= DISMISS_FLING_VELOCITY_THRESHOLD &&
        dragOffsetY * velocityY > 0f &&
        abs(dragOffsetY) >= minFlingDistancePx
}

/**
 * Computes the clamped target translation `(x, y)` for a double-tap zoom around `(tapX, tapY)`.
 */
internal fun computeDoubleTapTargetOffset(
    tapX: Float,
    tapY: Float,
    containerWidth: Float,
    containerHeight: Float,
    currentScale: Float,
    currentOffsetX: Float,
    currentOffsetY: Float,
    targetScale: Float,
    maxPanX: Float,
    maxPanY: Float,
): Pair<Float, Float> {
    val safeScale = currentScale.coerceAtLeast(0.01f)
    val ratio = targetScale / safeScale
    val cx = tapX - containerWidth / 2f
    val cy = tapY - containerHeight / 2f
    val safeMaxX = maxPanX.coerceAtLeast(0f)
    val safeMaxY = maxPanY.coerceAtLeast(0f)
    val targetX = (cx - (cx - currentOffsetX) * ratio).coerceIn(-safeMaxX, safeMaxX)
    val targetY = (cy - (cy - currentOffsetY) * ratio).coerceIn(-safeMaxY, safeMaxY)
    return targetX to targetY
}

/**
 * Computes the clamped target translation `(x, y)` for pinch-to-zoom around `(centroidX, centroidY)` plus pan.
 */
internal fun computePinchTargetOffset(
    centroidX: Float,
    centroidY: Float,
    containerWidth: Float,
    containerHeight: Float,
    oldScale: Float,
    newScale: Float,
    oldOffsetX: Float,
    oldOffsetY: Float,
    panDx: Float,
    panDy: Float,
    maxPanX: Float,
    maxPanY: Float,
): Pair<Float, Float> {
    val safeOldScale = oldScale.coerceAtLeast(0.01f)
    val ratio = newScale / safeOldScale
    val cx = centroidX - containerWidth / 2f
    val cy = centroidY - containerHeight / 2f
    val safeMaxX = maxPanX.coerceAtLeast(0f)
    val safeMaxY = maxPanY.coerceAtLeast(0f)
    val targetX = ((cx + panDx) - (cx - oldOffsetX) * ratio).coerceIn(-safeMaxX, safeMaxX)
    val targetY = ((cy + panDy) - (cy - oldOffsetY) * ratio).coerceIn(-safeMaxY, safeMaxY)
    return targetX to targetY
}

/**
 * Resolves chrome visibility and zoom state transitions when scale changes:
 * fades chrome out on entering zoom, keeps manual toggles while zoomed, and restores on zoom-out.
 */
internal fun resolveChromeVisibilityOnScaleChange(
    currentShowChrome: Boolean,
    wasZoomed: Boolean,
    newScale: Float,
): Pair<Boolean, Boolean> {
    val isZoomed = newScale > 1.05f
    val nextShowChrome = when {
        !wasZoomed && isZoomed -> false
        wasZoomed && !isZoomed -> true
        else -> currentShowChrome
    }
    return nextShowChrome to isZoomed
}

@Composable
fun FullScreenImageViewer(
    items: List<GalleryImageItem>,
    initialIndex: Int,
    savingImage: Boolean,
    onRefreshMessage: (Message) -> Unit,
    onSaveImage: (GalleryImageItem) -> Unit,
    onForward: ((GalleryImageItem) -> Unit)? = null,
    onOpenPhotoWall: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    BaseMediaViewer(
        items = items,
        initialIndex = initialIndex,
        stagePadding = 0.dp,
        allowOnDemandOriginal = true,
        fallbackEmptyText = "图片暂无链接，可点击刷新",
        topTitle = { item -> item.file.name ?: "图片查看" },
        closeContentDescription = "关闭大图",
        onDismiss = onDismiss,
        bottomActions = { currentItem, dismissAndThen ->
            ViewerPillButton(
                label = "刷新",
                onClick = { onRefreshMessage(currentItem.message) },
            )
            if (onForward != null && currentItem.file.url.isNotBlank()) {
                ViewerPillButton(
                    label = "转发",
                    icon = MiuixIcons.Forward,
                    onClick = { dismissAndThen { onForward(currentItem) } },
                )
            }
            if (currentItem.file.url.isNotBlank()) {
                ViewerPillButton(
                    label = if (savingImage) "保存中…" else "保存到相册",
                    enabled = !savingImage,
                    onClick = { onSaveImage(currentItem) },
                )
            }
            if (onOpenPhotoWall != null) {
                ViewerPillButton(
                    label = "图片墙",
                    icon = MiuixIcons.GridView,
                    onClick = { dismissAndThen(onOpenPhotoWall) },
                )
            }
        },
    )
}

@Composable
fun FullScreenStickerViewer(
    items: List<GalleryImageItem>,
    initialIndex: Int,
    savingImage: Boolean,
    onRefreshMessage: (Message) -> Unit,
    onSaveImage: (GalleryImageItem) -> Unit,
    onSaveToLocalStickers: ((GalleryImageItem) -> Unit)? = null,
    onForward: ((GalleryImageItem) -> Unit)? = null,
    onOpenRecentStickers: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    BaseMediaViewer(
        items = items,
        initialIndex = initialIndex,
        stagePadding = 24.dp,
        allowOnDemandOriginal = false,
        fallbackEmptyText = "表情暂无链接，可点击刷新",
        topTitle = { item ->
            item.message.username.takeIf { it.isNotBlank() }?.let { "$it 发送的表情" } ?: "表情查看"
        },
        closeContentDescription = "关闭表情查看",
        onDismiss = onDismiss,
        bottomActions = { currentItem, dismissAndThen ->
            ViewerPillButton(
                label = "刷新",
                onClick = { onRefreshMessage(currentItem.message) },
            )
            if (onSaveToLocalStickers != null && currentItem.file.url.isNotBlank()) {
                ViewerPillButton(
                    label = "存到表情库",
                    icon = MiuixIcons.Favorites,
                    onClick = { onSaveToLocalStickers(currentItem) },
                )
            }
            if (onForward != null && currentItem.file.url.isNotBlank()) {
                ViewerPillButton(
                    label = "转发",
                    icon = MiuixIcons.Forward,
                    onClick = { dismissAndThen { onForward(currentItem) } },
                )
            }
            if (currentItem.file.url.isNotBlank()) {
                ViewerPillButton(
                    label = if (savingImage) "保存中…" else "保存",
                    enabled = !savingImage,
                    onClick = { onSaveImage(currentItem) },
                )
            }
            if (onOpenRecentStickers != null) {
                ViewerPillButton(
                    label = "最近表情",
                    icon = MiuixIcons.Recent,
                    onClick = { dismissAndThen(onOpenRecentStickers) },
                )
            }
        },
    )
}

@Composable
private fun BaseMediaViewer(
    items: List<GalleryImageItem>,
    initialIndex: Int,
    stagePadding: Dp,
    allowOnDemandOriginal: Boolean = false,
    fallbackEmptyText: String,
    topTitle: (GalleryImageItem) -> String,
    closeContentDescription: String,
    onDismiss: () -> Unit,
    bottomActions: @Composable (currentItem: GalleryImageItem, dismissAndThen: (() -> Unit) -> Unit) -> Unit,
) {
    if (items.isEmpty()) return

    val safeInitial = initialIndex.coerceIn(0, items.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInitial) { items.size }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val mediaCache = (context.applicationContext as? HikariaApplication)?.mediaCacheManager
    val loadOriginalByDefault = LocalLoadOriginalImagesByDefault.current
    val isOnWifi = LocalIsOnWifiNetwork.current
    val effectiveAutoDownloadGifMaxBytes = QqImageUrlPolicy.effectiveAutoDownloadGifMaxBytes(
        loadOriginalByDefault = loadOriginalByDefault,
        isOnWifi = isOnWifi,
    )
    val density = LocalDensity.current
    val minFlingDistancePx = with(density) { 24.dp.toPx() }

    var showChrome by remember { mutableStateOf(true) }
    var wasZoomed by remember { mutableStateOf(false) }
    var activeScale by remember { mutableFloatStateOf(1f) }
    var isVerticalDragging by remember { mutableStateOf(false) }
    var isDismissing by remember { mutableStateOf(false) }
    var dismissingByDrag by remember { mutableStateOf(false) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var loadedOriginalKeys by remember(items) { mutableStateOf<Set<String>>(emptySet()) }
    var probeRevision by remember(items) { mutableIntStateOf(0) }
    var loadingOriginalKey by remember { mutableStateOf<String?>(null) }
    var loadingOriginalProgress by remember { mutableStateOf<Float?>(null) }
    var nativeSizeByKey by remember(items) { mutableStateOf<Map<String, IntSize>>(emptyMap()) }

    fun itemCacheKey(item: GalleryImageItem): String =
        MediaCacheKey.forMessageFile(item.message.roomId, item.message.id, item.file)

    fun isOversizedUnloadedGifFor(item: GalleryImageItem): Boolean {
        val key = itemCacheKey(item)
        if (effectiveAutoDownloadGifMaxBytes == null || item.autoLoadOriginal || key in loadedOriginalKeys) return false
        if (mediaCache?.peekHasCachedOriginal(key, item.file.url) == true) return false
        val probe = mediaCache?.peekProbeInfo(item.file.url) ?: return false
        return probe.exceedsAutoDownloadGifLimitFor(effectiveAutoDownloadGifMaxBytes)
    }

    fun resolvedMediaMetaFor(item: GalleryImageItem): Pair<String, String?> {
        val key = itemCacheKey(item)
        val cachedEntry = mediaCache?.peekCachedEntry(key)
            ?: mediaCache?.peekCachedEntryByUrl(item.file.url)
        val cachedMime = cachedEntry?.mimeType?.takeIf {
            it.isNotBlank() && it != "application/octet-stream"
        }
        val effectiveMime = when {
            QqImageUrlPolicy.isLikelyAnimatedHint(mimeType = cachedMime.orEmpty(), fileName = cachedEntry?.fileName) ->
                cachedMime ?: item.file.type
            item.file.type.isNotBlank() && item.file.type != "application/octet-stream" ->
                item.file.type
            !cachedMime.isNullOrBlank() -> cachedMime
            else -> QqImageUrlPolicy.inferImageMimeFromUrl(item.file.url, fallback = "image/jpeg")
        }
        val effectiveName = item.file.name?.takeIf { it.isNotBlank() } ?: cachedEntry?.fileName
        return effectiveMime to effectiveName
    }

    fun isOriginalReadyFor(item: GalleryImageItem): Boolean {
        @Suppress("UNUSED_EXPRESSION")
        probeRevision
        val key = itemCacheKey(item)
        if (loadOriginalByDefault || item.autoLoadOriginal || key in loadedOriginalKeys) return true
        if (mediaCache?.peekHasCachedOriginal(key, item.file.url) == true) return true
        if (isOversizedUnloadedGifFor(item)) return false
        if (!allowOnDemandOriginal) return true
        if (mediaCache?.peekProbeInfo(item.file.url)?.isGif == true) return true
        val (resolvedMime, resolvedName) = resolvedMediaMetaFor(item)
        if (MediaVisualMetaCache.get(key, item.file.url)?.isAnimated == true ||
            ImageContainerInspector.isAnimatedMime(resolvedMime)
        ) {
            return true
        }
        val canUseThumbnail = QqImageUrlPolicy.shouldUseThumbnail(
            url = item.file.url,
            category = MediaCacheKey.categoryForFile(item.file),
            mimeType = resolvedMime,
            fileName = resolvedName,
            loadOriginalByDefault = false,
            width = item.file.width,
            height = item.file.height,
            fileSizeBytes = item.file.size,
            maxAutoDownloadGifBytes = effectiveAutoDownloadGifMaxBytes,
        )
        return !canUseThumbnail
    }

    LaunchedEffect(pagerState.currentPage, items, mediaCache) {
        val mgr = mediaCache ?: return@LaunchedEffect
        val item = items.getOrNull(pagerState.currentPage) ?: return@LaunchedEffect
        val key = itemCacheKey(item)
        if (key !in loadedOriginalKeys && !mgr.peekHasCachedOriginal(key, item.file.url)) {
            val (foundOnDisk, foundProbe) = withContext(Dispatchers.IO) {
                mgr.hasCachedOriginal(key, item.file.url) to (mgr.getProbeInfo(item.file.url) != null)
            }
            if (foundOnDisk) {
                loadedOriginalKeys = loadedOriginalKeys + key
            }
            if (foundProbe) {
                probeRevision += 1
            }
        }
        coroutineScope {
            launch {
                mgr.observeOriginalCached(key, item.file.url).collect {
                    loadedOriginalKeys = loadedOriginalKeys + key
                }
            }
            launch {
                mgr.observeProbeUpdated(item.file.url).collect {
                    probeRevision += 1
                }
            }
        }
    }

    val enterProgress = remember { Animatable(0f) }
    val verticalDragOffsetY = remember { Animatable(0f) }
    var dragReturnJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(Unit) {
        enterProgress.animateTo(1f, tween(durationMillis = 200, easing = FastOutSlowInEasing))
    }

    LaunchedEffect(pagerState.currentPage) {
        activeScale = 1f
        wasZoomed = false
        showChrome = true
    }

    fun dismissWithAnimation(
        dragDirectionY: Float? = null,
        velocityY: Float = 0f,
        afterDismiss: (() -> Unit)? = null,
    ) {
        if (isDismissing) return
        isDismissing = true
        dismissingByDrag = dragDirectionY != null
        isVerticalDragging = false
        dragReturnJob?.cancel()
        coroutineScope.launch {
            if (dragDirectionY != null) {
                val heightFallback = rootSize.height.toFloat().coerceAtLeast(800f)
                val targetY = if (dragDirectionY >= 0f) heightFallback else -heightFallback
                val remaining = abs(targetY - verticalDragOffsetY.value)
                val speed = abs(velocityY).coerceAtLeast(1800f)
                val durationMs = ((remaining / speed) * 1000f).roundToInt().coerceIn(120, 220)
                coroutineScope {
                    launch {
                        verticalDragOffsetY.animateTo(
                            targetValue = targetY,
                            animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
                        )
                    }
                    launch {
                        enterProgress.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
                        )
                    }
                }
            } else {
                enterProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                )
            }
            onDismiss()
            afterDismiss?.invoke()
        }
    }

    Dialog(
        onDismissRequest = { dismissWithAnimation(null) },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        DialogSystemBarAppearance(
            darkStatusBar = true,
            darkNavigationBar = true,
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { rootSize = it }
                .drawBehind {
                    val offsetY = verticalDragOffsetY.value
                    val dragAlpha = if (isVerticalDragging || offsetY != 0f) {
                        computeDragDismissBackgroundAlpha(
                            dragOffsetY = offsetY,
                            containerWidth = rootSize.width.toFloat(),
                        )
                    } else {
                        1f
                    }
                    val effectiveAlpha = (enterProgress.value * dragAlpha).coerceIn(0f, 1f)
                    if (effectiveAlpha > 0f) {
                        drawRect(Color.Black.copy(alpha = effectiveAlpha))
                    }
                },
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = activeScale <= 1.05f && !isVerticalDragging && !isDismissing,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val enterP = enterProgress.value
                        val enterScale = if (dismissingByDrag) 1f else lerp(0.92f, 1f, enterP)
                        scaleX = enterScale
                        scaleY = enterScale
                        alpha = if (dismissingByDrag) 1f else enterP
                    },
            ) { page ->
                val item = items.getOrNull(page) ?: return@HorizontalPager
                val pageKey = itemCacheKey(item)
                val pageOversizedGif = isOversizedUnloadedGifFor(item)
                ZoomableGalleryImage(
                    item = item,
                    stagePadding = stagePadding,
                    allowOnDemandOriginal = allowOnDemandOriginal || pageOversizedGif,
                    isOriginalReady = isOriginalReadyFor(item),
                    isOversizedUnloadedGif = pageOversizedGif,
                    fallbackEmptyText = fallbackEmptyText,
                    isCurrentPage = pagerState.currentPage == page,
                    isPagerScrolling = pagerState.isScrollInProgress,
                    isDismissing = isDismissing,
                    verticalDragOffsetY = { verticalDragOffsetY.value },
                    onNativeSizeResolved = { resolvedSize ->
                        if (resolvedSize.width > 0 && resolvedSize.height > 0) {
                            nativeSizeByKey = nativeSizeByKey + (pageKey to resolvedSize)
                        }
                    },
                    onScaleChanged = { newScale ->
                        if (pagerState.currentPage == page) {
                            activeScale = newScale
                            val (nextChrome, nextZoomed) = resolveChromeVisibilityOnScaleChange(
                                currentShowChrome = showChrome,
                                wasZoomed = wasZoomed,
                                newScale = newScale,
                            )
                            showChrome = nextChrome
                            wasZoomed = nextZoomed
                        }
                    },
                    onTapDismiss = { dismissWithAnimation(null) },
                    onToggleChrome = { showChrome = !showChrome },
                    onVerticalDragStart = {
                        dragReturnJob?.cancel()
                        isVerticalDragging = true
                    },
                    onVerticalDragUpdate = { offsetY ->
                        coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                            verticalDragOffsetY.snapTo(offsetY)
                        }
                    },
                    onVerticalDragEnd = { offsetY, velocityY ->
                        if (
                            shouldDismissOnVerticalDragRelease(
                                dragOffsetY = offsetY,
                                velocityY = velocityY,
                                containerHeight = rootSize.height.toFloat(),
                                minFlingDistancePx = minFlingDistancePx,
                            )
                        ) {
                            dismissWithAnimation(dragDirectionY = offsetY, velocityY = velocityY)
                        } else {
                            isVerticalDragging = false
                            dragReturnJob = coroutineScope.launch {
                                verticalDragOffsetY.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                            }
                        }
                    },
                    onVerticalDragCancel = {
                        isVerticalDragging = false
                        dragReturnJob = coroutineScope.launch {
                            verticalDragOffsetY.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                            )
                        }
                    },
                )
            }

            val currentItem = items.getOrNull(pagerState.currentPage) ?: items.first()
            val chromeVisible = showChrome && !isVerticalDragging && !isDismissing

            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(tween(200, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(200, easing = FastOutSlowInEasing)),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ViewerTopScrimBrush)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {}
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = topTitle(currentItem),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (items.size > 1) {
                            Text(
                                text = "${pagerState.currentPage + 1} / ${items.size}",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.72f),
                            )
                        }
                    }
                    IconButton(onClick = { dismissWithAnimation(null) }) {
                        Icon(
                            imageVector = MiuixIcons.Close,
                            contentDescription = closeContentDescription,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(tween(200, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(200, easing = FastOutSlowInEasing)),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ViewerBottomScrimBrush)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {}
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val currentKey = itemCacheKey(currentItem)
                    val showSeconds = LocalShowMessageSeconds.current
                    val resolvedNative = nativeSizeByKey[currentKey]
                    val dims = when {
                        resolvedNative != null -> "${resolvedNative.width} × ${resolvedNative.height}"
                        currentItem.file.width != null && currentItem.file.height != null ->
                            "${currentItem.file.width} × ${currentItem.file.height}"
                        else -> MessageFormatter.formatMessageTimestamp(currentItem.message, showSeconds)
                    }
                    Text(
                        text = dims,
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.78f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val actionScrollState = rememberScrollState()
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(bottom = 6.dp)
                                .horizontalScrollbar(
                                    state = actionScrollState,
                                    compact = true,
                                    bottomPadding = 0.dp,
                                    color = Color.White.copy(alpha = 0.5f),
                                )
                                .horizontalScroll(actionScrollState),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val currentOriginalReady = isOriginalReadyFor(currentItem)
                            val currentOversizedGif = isOversizedUnloadedGifFor(currentItem)
                            val currentProbeSize = mediaCache?.peekProbeInfo(currentItem.file.url)?.contentLengthBytes
                            if ((allowOnDemandOriginal || currentOversizedGif) && !currentOriginalReady && currentItem.file.url.isNotBlank()) {
                                val isLoadingOriginal = loadingOriginalKey == currentKey
                                val originalLabel = if (isLoadingOriginal) {
                                    loadingOriginalProgress?.let { "原图 ${(it * 100).roundToInt()}%" } ?: "加载原图…"
                                } else if (currentOversizedGif) {
                                    currentProbeSize?.let { "加载 GIF (${formatStorageSize(it)})" } ?: "加载 GIF 原图"
                                } else {
                                    "查看原图"
                                }
                                ViewerPillButton(
                                    label = originalLabel,
                                    icon = MiuixIcons.Image,
                                    enabled = !isLoadingOriginal,
                                    onClick = {
                                        val mgr = mediaCache
                                        if (mgr == null) {
                                            Toast.makeText(context, "缓存管理器不可用", Toast.LENGTH_SHORT).show()
                                            return@ViewerPillButton
                                        }
                                        loadingOriginalKey = currentKey
                                        loadingOriginalProgress = 0f
                                        coroutineScope.launch {
                                            try {
                                                val res = mgr.downloadAndCache(
                                                    cacheKey = currentKey,
                                                    roomId = currentItem.message.roomId,
                                                    messageId = currentItem.message.id,
                                                    category = MediaCacheKey.categoryForFile(currentItem.file),
                                                    url = currentItem.file.url,
                                                    suggestedName = currentItem.file.name,
                                                    mimeType = currentItem.file.type,
                                                    preferThumbnail = false,
                                                    autoDownloadGifMaxBytes = null,
                                                    probeOriginalForGif = false,
                                                    fileSizeBytes = currentItem.file.size,
                                                    onProgress = { ratio ->
                                                        if (loadingOriginalKey == currentKey) {
                                                            loadingOriginalProgress = ratio
                                                        }
                                                    },
                                                )
                                                if (res.isSuccess) {
                                                    val memCache = SingletonImageLoader.get(context).memoryCache
                                                    memCache?.remove(MemoryCache.Key(MediaCacheKey.thumbnailKeyFor(currentKey)))
                                                    memCache?.remove(MemoryCache.Key("${currentKey}:gifcap${QqImageUrlPolicy.MAX_AUTO_DOWNLOAD_GIF_BYTES}"))
                                                    memCache?.remove(MemoryCache.Key(currentKey))
                                                    loadedOriginalKeys = loadedOriginalKeys + currentKey
                                                } else {
                                                    Toast.makeText(context, "加载原图失败", Toast.LENGTH_SHORT).show()
                                                }
                                            } finally {
                                                if (loadingOriginalKey == currentKey) {
                                                    loadingOriginalKey = null
                                                    loadingOriginalProgress = null
                                                }
                                            }
                                        }
                                    },
                                )
                            }
                            bottomActions(currentItem) { after ->
                                dismissWithAnimation(null, afterDismiss = after)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomableGalleryImage(
    item: GalleryImageItem,
    stagePadding: Dp,
    allowOnDemandOriginal: Boolean,
    isOriginalReady: Boolean,
    isOversizedUnloadedGif: Boolean,
    fallbackEmptyText: String,
    isCurrentPage: Boolean,
    isPagerScrolling: Boolean,
    isDismissing: Boolean,
    verticalDragOffsetY: () -> Float,
    onNativeSizeResolved: (IntSize) -> Unit = {},
    onScaleChanged: (Float) -> Unit,
    onTapDismiss: () -> Unit,
    onToggleChrome: () -> Unit,
    onVerticalDragStart: () -> Unit,
    onVerticalDragUpdate: (Float) -> Unit,
    onVerticalDragEnd: (Float, Float) -> Unit,
    onVerticalDragCancel: () -> Unit,
) {
    val file = item.file
    val cacheKey = remember(item.message.roomId, item.message.id, file.fid, file.order, file.url) {
        MediaCacheKey.forMessageFile(item.message.roomId, item.message.id, file)
    }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val stagePaddingPx = with(density) { stagePadding.toPx() }
    val verticalLockThresholdPx = with(density) { 18.dp.toPx() }

    val currentIsPagerScrolling by rememberUpdatedState(isPagerScrolling)
    val currentIsDismissing by rememberUpdatedState(isDismissing)
    val currentOnNativeSizeResolved by rememberUpdatedState(onNativeSizeResolved)
    val currentOnTapDismiss by rememberUpdatedState(onTapDismiss)
    val currentOnToggleChrome by rememberUpdatedState(onToggleChrome)
    val currentOnVerticalDragStart by rememberUpdatedState(onVerticalDragStart)
    val currentOnVerticalDragUpdate by rememberUpdatedState(onVerticalDragUpdate)
    val currentOnVerticalDragEnd by rememberUpdatedState(onVerticalDragEnd)
    val currentOnVerticalDragCancel by rememberUpdatedState(onVerticalDragCancel)

    val scaleAnim = remember(cacheKey) { Animatable(1f) }
    val offsetAnim = remember(cacheKey) { Animatable(Offset.Zero, Offset.VectorConverter) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var baseBitmapSize by remember(cacheKey) { mutableStateOf(IntSize.Zero) }
    var nativeImageInfo by remember(cacheKey) { mutableStateOf<OriginalImageFileInfo?>(null) }
    var baseLoadedNonce by remember(cacheKey) { mutableIntStateOf(0) }
    var tiledSession by remember(cacheKey) { mutableStateOf<AndroidTiledImageSession?>(null) }
    var tileRevision by remember(cacheKey) { mutableIntStateOf(0) }
    var loadFailed by remember(cacheKey) { mutableStateOf(false) }
    var isLoading by remember(cacheKey) { mutableStateOf(false) }
    var manualRetryNonce by remember(cacheKey) { mutableIntStateOf(0) }
    LaunchedEffect(cacheKey, file.url) {
        loadFailed = false
        isLoading = false
        manualRetryNonce = 0
    }
    var activeGestureJob by remember { mutableStateOf<Job?>(null) }
    val context = LocalContext.current
    val mediaCache = (context.applicationContext as? HikariaApplication)?.mediaCacheManager
    val loadOriginalByDefault = LocalLoadOriginalImagesByDefault.current
    val isOnWifi = LocalIsOnWifiNetwork.current
    val autoDownloadGifMaxBytes = if (isOriginalReady) {
        null
    } else {
        QqImageUrlPolicy.effectiveAutoDownloadGifMaxBytes(
            loadOriginalByDefault = loadOriginalByDefault,
            isOnWifi = isOnWifi,
        )
    }
    LaunchedEffect(autoDownloadGifMaxBytes) {
        if (autoDownloadGifMaxBytes == null && loadFailed) {
            loadFailed = false
            manualRetryNonce += 1
        }
    }
    val animatedMediaHint = remember(
        cacheKey,
        file.url,
        file.type,
        file.name,
        mediaCache,
        baseLoadedNonce,
        isOriginalReady,
        isOversizedUnloadedGif,
    ) {
        if (isOversizedUnloadedGif && !isOriginalReady) {
            false
        } else {
            val cachedMime = mediaCache?.peekCachedEntry(cacheKey)?.mimeType
                ?: mediaCache?.peekCachedEntryByUrl(file.url)?.mimeType
            val resolvedMime = cachedMime?.takeIf { it.isNotBlank() && it != "application/octet-stream" } ?: file.type
            fun hasAnimatedExtension(nameOrUrl: String?): Boolean {
                val ext = nameOrUrl?.substringBefore('?')?.substringBefore('#')
                    ?.substringAfterLast('.', "")
                    ?.lowercase(java.util.Locale.US)
                    .orEmpty()
                return ext == "gif" || ext == "apng"
            }
            MediaVisualMetaCache.get(cacheKey, file.url)?.isAnimated == true ||
                mediaCache?.peekProbeInfo(file.url)?.isGif == true ||
                ImageContainerInspector.isAnimatedMime(resolvedMime) ||
                hasAnimatedExtension(file.name) ||
                hasAnimatedExtension(file.url)
        }
    }
    val downloadProgress by if (isLoading && !loadFailed && mediaCache != null) {
        remember(mediaCache, cacheKey, isOriginalReady, manualRetryNonce) {
            val progressKey = if (!isOriginalReady) {
                MediaCacheKey.thumbnailKeyFor(cacheKey)
            } else {
                cacheKey
            }
            mediaCache.observeDownloadProgress(progressKey)
        }.collectAsState(initial = null)
    } else {
        remember { mutableStateOf<Float?>(null) }
    }

    val effectiveImageSize = nativeImageInfo?.let { IntSize(it.nativeWidth, it.nativeHeight) }
        ?: baseBitmapSize.takeIf { it.width > 0 && it.height > 0 }
        ?: IntSize(file.width ?: 0, file.height ?: 0)
    val currentEffectiveImageSize by rememberUpdatedState(effectiveImageSize)
    val currentLoadFailed by rememberUpdatedState(loadFailed)

    fun currentZoomPolicy() = computeViewerZoomPolicy(
        stageWidth = (containerSize.width.toFloat() - 2f * stagePaddingPx).coerceAtLeast(0f),
        stageHeight = (containerSize.height.toFloat() - 2f * stagePaddingPx).coerceAtLeast(0f),
        imageWidth = currentEffectiveImageSize.width.toFloat(),
        imageHeight = currentEffectiveImageSize.height.toFloat(),
        baseDoubleTapScale = BASE_DOUBLE_TAP_ZOOM_SCALE,
        baseMaxScale = BASE_MAX_SETTLED_SCALE,
    )

    fun currentPanBounds(forScale: Float): Pair<Float, Float> {
        val cw = containerSize.width.toFloat()
        val ch = containerSize.height.toFloat()
        val stageW = (cw - 2f * stagePaddingPx).coerceAtLeast(0f)
        val stageH = (ch - 2f * stagePaddingPx).coerceAtLeast(0f)
        val (fittedW, fittedH) = computeFittedImageSize(
            containerWidth = stageW,
            containerHeight = stageH,
            imageWidth = currentEffectiveImageSize.width.toFloat(),
            imageHeight = currentEffectiveImageSize.height.toFloat(),
        )
        return computePanBounds(
            containerWidth = cw,
            containerHeight = ch,
            fittedWidth = fittedW,
            fittedHeight = fittedH,
            scale = forScale,
        )
    }

    DisposableEffect(cacheKey) {
        onDispose {
            tiledSession?.close()
            tiledSession = null
        }
    }

    LaunchedEffect(cacheKey, file.url, allowOnDemandOriginal, isOriginalReady, baseLoadedNonce) {
        if (!allowOnDemandOriginal || !isOriginalReady) {
            nativeImageInfo = null
            return@LaunchedEffect
        }
        val resolved = withContext(Dispatchers.IO) {
            val localFile = when {
                file.url.startsWith("file://", ignoreCase = true) ->
                    Uri.parse(file.url).path?.let(::File)?.takeIf {
                        it.exists() && it.isFile && it.length() > 0L
                    } ?: mediaCache?.getCachedOriginalFile(cacheKey, file.url, touchAccess = false)
                else -> mediaCache?.getCachedOriginalFile(cacheKey, file.url, touchAccess = false)
            }
            localFile?.let(::inspectOriginalImageFile)
        }
        nativeImageInfo = resolved
        if (resolved != null && resolved.nativeWidth > 0 && resolved.nativeHeight > 0) {
            currentOnNativeSizeResolved(IntSize(resolved.nativeWidth, resolved.nativeHeight))
            val existingMeta = MediaVisualMetaCache.get(cacheKey, file.url)
            if (existingMeta != null &&
                (existingMeta.width != resolved.nativeWidth || existingMeta.height != resolved.nativeHeight)
            ) {
                MediaVisualMetaCache.put(
                    cacheKey = cacheKey,
                    url = file.url,
                    meta = existingMeta.copy(
                        width = resolved.nativeWidth,
                        height = resolved.nativeHeight,
                    ),
                )
            }
        }
    }

    LaunchedEffect(isCurrentPage, allowOnDemandOriginal, isOriginalReady, nativeImageInfo) {
        val info = nativeImageInfo
        if (!isCurrentPage || !allowOnDemandOriginal || !isOriginalReady || info == null || info.isAnimated) {
            tiledSession?.close()
            tiledSession = null
            return@LaunchedEffect
        }
        val sessionRef = AtomicReference<AndroidTiledImageSession?>(null)
        try {
            val session = withContext(Dispatchers.IO) {
                AndroidTiledImageSession.open(info)?.also { sessionRef.set(it) }
            }
            tiledSession = session
            tileRevision += 1
            if (session != null) {
                awaitCancellation()
            }
        } finally {
            val active = sessionRef.getAndSet(null)
            if (tiledSession === active) {
                tiledSession = null
            }
            active?.close()
        }
    }

    LaunchedEffect(tiledSession, containerSize, stagePaddingPx, baseBitmapSize) {
        val session = tiledSession ?: return@LaunchedEffect
        val cw = containerSize.width.toFloat()
        val ch = containerSize.height.toFloat()
        val stageW = (cw - 2f * stagePaddingPx).coerceAtLeast(0f)
        val stageH = (ch - 2f * stagePaddingPx).coerceAtLeast(0f)
        if (cw <= 0f || ch <= 0f || stageW <= 0f || stageH <= 0f) return@LaunchedEffect

        snapshotFlow {
            Triple(scaleAnim.value, offsetAnim.value, verticalDragOffsetY())
        }.collectLatest { (currentScale, currentOffset, dragY) ->
            val (fittedW, fittedH) = computeFittedImageSize(
                containerWidth = stageW,
                containerHeight = stageH,
                imageWidth = session.nativeWidth.toFloat(),
                imageHeight = session.nativeHeight.toFloat(),
            )
            val renderedW = fittedW * currentScale
            val renderedH = fittedH * currentScale
            if (!shouldUseTiledDetail(
                    renderedWidth = renderedW,
                    renderedHeight = renderedH,
                    baseBitmapWidth = baseBitmapSize.width,
                    baseBitmapHeight = baseBitmapSize.height,
                    nativeWidth = session.nativeWidth,
                    nativeHeight = session.nativeHeight,
                )
            ) {
                return@collectLatest
            }
            val visibleTiles = computeVisibleTiles(
                viewportWidth = cw,
                viewportHeight = ch,
                stageWidth = stageW,
                stageHeight = stageH,
                imageWidth = session.nativeWidth,
                imageHeight = session.nativeHeight,
                scale = currentScale,
                offsetX = currentOffset.x,
                offsetY = currentOffset.y + dragY,
            )
            for (spec in visibleTiles) {
                if (!session.hasCachedTile(spec.key)) {
                    val decoded = withContext(Dispatchers.IO) {
                        session.decodeTile(spec)
                    }
                    if (decoded != null) {
                        tileRevision += 1
                    }
                }
            }
        }
    }

    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage) {
            activeGestureJob?.cancel()
            offsetAnim.updateBounds(null, null)
            scaleAnim.snapTo(1f)
            offsetAnim.snapTo(Offset.Zero)
        }
    }

    val currentOnScaleChanged by rememberUpdatedState(onScaleChanged)
    LaunchedEffect(scaleAnim) {
        snapshotFlow { scaleAnim.value > 1.05f }
            .distinctUntilChanged()
            .collect { zoomed ->
                currentOnScaleChanged(if (zoomed) scaleAnim.value else 1f)
            }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(cacheKey) {
                detectTapGestures(
                    onTap = {
                        if (currentIsDismissing) return@detectTapGestures
                        if (scaleAnim.value <= 1.05f) {
                            currentOnTapDismiss()
                        } else {
                            currentOnToggleChrome()
                        }
                    },
                    onDoubleTap = { tapOffset ->
                        if (currentIsDismissing || currentLoadFailed) return@detectTapGestures
                        activeGestureJob?.cancel()
                        activeGestureJob = scope.launch {
                            offsetAnim.updateBounds(null, null)
                            if (scaleAnim.value > 1.05f) {
                                coroutineScope {
                                    launch {
                                        scaleAnim.animateTo(
                                            targetValue = 1f,
                                            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                        )
                                    }
                                    launch {
                                        offsetAnim.animateTo(
                                            targetValue = Offset.Zero,
                                            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                        )
                                    }
                                }
                            } else {
                                val targetScale = currentZoomPolicy().doubleTapScale
                                val (maxX, maxY) = currentPanBounds(targetScale)
                                val (targetX, targetY) = computeDoubleTapTargetOffset(
                                    tapX = tapOffset.x,
                                    tapY = tapOffset.y,
                                    containerWidth = containerSize.width.toFloat(),
                                    containerHeight = containerSize.height.toFloat(),
                                    currentScale = scaleAnim.value,
                                    currentOffsetX = offsetAnim.value.x,
                                    currentOffsetY = offsetAnim.value.y,
                                    targetScale = targetScale,
                                    maxPanX = maxX,
                                    maxPanY = maxY,
                                )
                                coroutineScope {
                                    launch {
                                        scaleAnim.animateTo(
                                            targetValue = targetScale,
                                            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                        )
                                    }
                                    launch {
                                        offsetAnim.animateTo(
                                            targetValue = Offset(targetX, targetY),
                                            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                        )
                                    }
                                }
                            }
                        }
                    },
                )
            }
            .pointerInput(cacheKey) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (currentIsDismissing) return@awaitEachGesture
                    activeGestureJob?.cancel()
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        offsetAnim.updateBounds(null, null)
                    }

                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)

                    var gestureScale = scaleAnim.value
                    var gestureOffset = offsetAnim.value
                    var totalDx = 0f
                    var totalDy = 0f
                    var draggingDown = false
                    var canDragDown = gestureScale <= 1.05f && !currentIsPagerScrolling
                    var dragAnchorY = down.position.y
                    var currentDragY = 0f
                    var wasPinching = false
                    var wasZoomPanning = false

                    do {
                        val event = awaitPointerEvent()
                        var pointerCount = 0
                        var firstPressed: androidx.compose.ui.input.pointer.PointerInputChange? = null
                        val changes = event.changes
                        for (i in changes.indices) {
                            val ch = changes[i]
                            if (ch.pressed) {
                                if (firstPressed == null) firstPressed = ch
                                pointerCount++
                            }
                        }

                        if (pointerCount > 1) {
                            wasPinching = true
                            if (draggingDown) {
                                draggingDown = false
                                currentOnVerticalDragCancel()
                            }
                            canDragDown = false

                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            val oldScale = gestureScale
                            val maxPinch = currentZoomPolicy().maxPinchScale
                            val nextScale = (oldScale * zoomChange).coerceIn(MIN_PINCH_SCALE, maxPinch)
                            val (maxX, maxY) = currentPanBounds(nextScale)
                            val (nextX, nextY) = computePinchTargetOffset(
                                centroidX = centroid.x,
                                centroidY = centroid.y,
                                containerWidth = containerSize.width.toFloat(),
                                containerHeight = containerSize.height.toFloat(),
                                oldScale = oldScale,
                                newScale = nextScale,
                                oldOffsetX = gestureOffset.x,
                                oldOffsetY = gestureOffset.y,
                                panDx = panChange.x,
                                panDy = panChange.y,
                                maxPanX = maxX,
                                maxPanY = maxY,
                            )
                            gestureScale = nextScale
                            gestureOffset = Offset(nextX, nextY)
                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                scaleAnim.snapTo(gestureScale)
                                offsetAnim.snapTo(gestureOffset)
                            }
                            event.changes.forEach { change ->
                                if (change.positionChanged()) {
                                    change.consume()
                                }
                            }
                        } else if (pointerCount == 1) {
                            val primaryChange = firstPressed!!
                            if (gestureScale > 1.05f) {
                                if (primaryChange.positionChanged()) {
                                    val pan = event.calculatePan()
                                    wasZoomPanning = true
                                    val (maxX, maxY) = currentPanBounds(gestureScale)
                                    gestureOffset = Offset(
                                        x = (gestureOffset.x + pan.x).coerceIn(-maxX, maxX),
                                        y = (gestureOffset.y + pan.y).coerceIn(-maxY, maxY),
                                    )
                                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                        offsetAnim.snapTo(gestureOffset)
                                    }
                                    velocityTracker.addPosition(primaryChange.uptimeMillis, primaryChange.position)
                                    primaryChange.consume()
                                }
                            } else {
                                val pan = event.calculatePan()
                                totalDx += pan.x
                                totalDy += pan.y
                                if (!draggingDown) {
                                    if (
                                        primaryChange.isConsumed ||
                                        shouldAbortVerticalDismissDrag(totalDx, totalDy, touchSlop)
                                    ) {
                                        canDragDown = false
                                    } else if (
                                        canDragDown &&
                                        shouldLockVerticalDismissDrag(totalDx, totalDy, verticalLockThresholdPx)
                                    ) {
                                        draggingDown = true
                                        dragAnchorY = primaryChange.position.y
                                        currentDragY = 0f
                                        velocityTracker.resetTracking()
                                        velocityTracker.addPosition(primaryChange.uptimeMillis, primaryChange.position)
                                        currentOnVerticalDragStart()
                                        primaryChange.consume()
                                    }
                                } else {
                                    currentDragY = primaryChange.position.y - dragAnchorY
                                    velocityTracker.addPosition(primaryChange.uptimeMillis, primaryChange.position)
                                    currentOnVerticalDragUpdate(currentDragY)
                                    if (primaryChange.positionChanged()) {
                                        primaryChange.consume()
                                    }
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (draggingDown) {
                        val velocityY = velocityTracker.calculateVelocity().y
                        currentOnVerticalDragEnd(currentDragY, velocityY)
                    } else if (wasPinching) {
                        activeGestureJob = scope.launch {
                            offsetAnim.updateBounds(null, null)
                            if (gestureScale < 1f) {
                                coroutineScope {
                                    launch {
                                        scaleAnim.animateTo(
                                            targetValue = 1f,
                                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        )
                                    }
                                    launch {
                                        offsetAnim.animateTo(
                                            targetValue = Offset.Zero,
                                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        )
                                    }
                                }
                            } else {
                                val maxSettled = currentZoomPolicy().maxSettledScale
                                val targetScale = gestureScale.coerceIn(1f, maxSettled)
                                val (maxX, maxY) = currentPanBounds(targetScale)
                                val targetOffset = Offset(
                                    x = gestureOffset.x.coerceIn(-maxX, maxX),
                                    y = gestureOffset.y.coerceIn(-maxY, maxY),
                                )
                                coroutineScope {
                                    launch {
                                        scaleAnim.animateTo(
                                            targetValue = targetScale,
                                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        )
                                    }
                                    launch {
                                        offsetAnim.animateTo(
                                            targetValue = targetOffset,
                                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        )
                                    }
                                }
                            }
                        }
                    } else if (wasZoomPanning && gestureScale > 1.05f) {
                        val velocity = velocityTracker.calculateVelocity()
                        val (maxX, maxY) = currentPanBounds(gestureScale)
                        activeGestureJob = scope.launch {
                            try {
                                offsetAnim.updateBounds(
                                    lowerBound = Offset(-maxX, -maxY),
                                    upperBound = Offset(maxX, maxY),
                                )
                                offsetAnim.animateDecay(
                                    initialVelocity = Offset(velocity.x, velocity.y),
                                    animationSpec = exponentialDecay(frictionMultiplier = 2.5f),
                                )
                            } finally {
                                offsetAnim.updateBounds(null, null)
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (!loadFailed) {
            val requestModel = remember(
                context,
                cacheKey,
                item.message.roomId,
                item.message.id,
                file,
                allowOnDemandOriginal,
                isOriginalReady,
                isOversizedUnloadedGif,
                autoDownloadGifMaxBytes,
                animatedMediaHint,
                manualRetryNonce,
            ) {
                ImageRequest.Builder(context)
                    .data(
                        CachedMediaImage(
                            cacheKey = cacheKey,
                            roomId = item.message.roomId,
                            messageId = item.message.id,
                            category = MediaCacheKey.categoryForFile(file),
                            url = file.url,
                            fileName = file.name,
                            mimeType = file.type,
                            preferThumbnail = !isOriginalReady,
                            autoDownloadGifMaxBytes = autoDownloadGifMaxBytes,
                            probeOriginalForGif = !isOriginalReady && !isOversizedUnloadedGif,
                            fileSizeBytes = file.size,
                        ),
                    )
                    .apply {
                        precision(Precision.INEXACT)
                        if (allowOnDemandOriginal && isOriginalReady) {
                            if (animatedMediaHint) {
                                size(ANIMATED_VIEWER_MAX_DECODE_PX, ANIMATED_VIEWER_MAX_DECODE_PX)
                                scale(Scale.FIT)
                                memoryCacheKeyExtra("anim", "1")
                            } else {
                                size(2560, 2560)
                                scale(Scale.FIT)
                                memoryCacheKeyExtra("orig", "1")
                            }
                        } else if (animatedMediaHint) {
                            size(ANIMATED_VIEWER_MAX_DECODE_PX, ANIMATED_VIEWER_MAX_DECODE_PX)
                            scale(Scale.FIT)
                        } else {
                            size(STATIC_VIEWER_FALLBACK_MAX_DECODE_PX, STATIC_VIEWER_FALLBACK_MAX_DECODE_PX)
                            scale(Scale.FIT)
                        }
                        if (manualRetryNonce > 0) {
                            memoryCacheKeyExtra("retry", manualRetryNonce.toString())
                        }
                    }
                    .build()
            }
            fun handleLoadedImage(
                imageWidth: Int,
                imageHeight: Int,
                intrinsicWidth: Float,
                intrinsicHeight: Float,
                isAnim: Boolean,
            ) {
                isLoading = false
                if (imageWidth > 0 && imageHeight > 0) {
                    baseBitmapSize = IntSize(imageWidth, imageHeight)
                } else if (intrinsicWidth > 0f && intrinsicHeight > 0f) {
                    baseBitmapSize = IntSize(intrinsicWidth.toInt(), intrinsicHeight.toInt())
                }
                baseLoadedNonce += 1
                val nativeInfo = nativeImageInfo
                val metaWidth = nativeInfo?.nativeWidth ?: imageWidth
                val metaHeight = nativeInfo?.nativeHeight ?: imageHeight
                if (metaWidth > 0 && metaHeight > 0) {
                    val existingMeta = MediaVisualMetaCache.get(cacheKey, file.url)
                    val mergedAnim = existingMeta?.isAnimated == true || isAnim
                    val mergedSticker = existingMeta?.isSticker == true ||
                        MessageVisualClassifier.classifyMessageFile(
                            file = file,
                            decodedWidth = metaWidth,
                            decodedHeight = metaHeight,
                            isAnimated = mergedAnim,
                        ) == ImageVisualKind.STICKER
                    if (existingMeta == null ||
                        existingMeta.width != metaWidth ||
                        existingMeta.height != metaHeight ||
                        existingMeta.isAnimated != mergedAnim ||
                        existingMeta.isSticker != mergedSticker
                    ) {
                        MediaVisualMetaCache.put(
                            cacheKey = cacheKey,
                            url = file.url,
                            meta = DecodedMediaMeta(
                                width = metaWidth,
                                height = metaHeight,
                                isAnimated = mergedAnim,
                                isSticker = mergedSticker,
                                durationMs = existingMeta?.durationMs ?: 0L,
                            ),
                        )
                    }
                }
            }
            val viewerImageModifier = Modifier
                .fillMaxSize()
                .padding(stagePadding)
                .graphicsLayer {
                    val currentScale = scaleAnim.value
                    val currentOffset = offsetAnim.value
                    scaleX = currentScale
                    scaleY = currentScale
                    translationX = currentOffset.x
                    translationY = currentOffset.y + if (isCurrentPage) verticalDragOffsetY() else 0f
                }
            if (animatedMediaHint) {
                AnimatedMediaImage(
                    request = requestModel,
                    contentDescription = file.name ?: "图片",
                    contentScale = ContentScale.Fit,
                    isActive = isCurrentPage,
                    onLoading = { isLoading = true },
                    onSuccess = { img, anim ->
                        handleLoadedImage(
                            imageWidth = img.width,
                            imageHeight = img.height,
                            intrinsicWidth = img.width.toFloat(),
                            intrinsicHeight = img.height.toFloat(),
                            isAnim = anim,
                        )
                    },
                    onError = {
                        isLoading = false
                        loadFailed = true
                    },
                    modifier = viewerImageModifier,
                )
            } else {
                AsyncImage(
                    model = requestModel,
                    contentDescription = file.name ?: "图片",
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.Medium,
                    onLoading = { isLoading = true },
                    onSuccess = { state ->
                        val img = state.result.image
                        val isAnim = (img as? DrawableImage)?.drawable is PlatformAnimatable
                        val intrinsic = state.painter.intrinsicSize
                        handleLoadedImage(
                            imageWidth = img.width,
                            imageHeight = img.height,
                            intrinsicWidth = intrinsic.width,
                            intrinsicHeight = intrinsic.height,
                            isAnim = isAnim,
                        )
                    },
                    onError = {
                        isLoading = false
                        loadFailed = true
                    },
                    modifier = viewerImageModifier,
                )
            }
            val activeSession = tiledSession
            if (activeSession != null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    @Suppress("UNUSED_EXPRESSION")
                    tileRevision
                    val currentScale = scaleAnim.value
                    val currentOffset = offsetAnim.value
                    val dragY = if (isCurrentPage) verticalDragOffsetY() else 0f
                    val cw = size.width
                    val ch = size.height
                    val stageW = (cw - 2f * stagePaddingPx).coerceAtLeast(0f)
                    val stageH = (ch - 2f * stagePaddingPx).coerceAtLeast(0f)
                    val (fittedW, fittedH) = computeFittedImageSize(
                        containerWidth = stageW,
                        containerHeight = stageH,
                        imageWidth = activeSession.nativeWidth.toFloat(),
                        imageHeight = activeSession.nativeHeight.toFloat(),
                    )
                    val renderedW = fittedW * currentScale
                    val renderedH = fittedH * currentScale
                    if (!shouldUseTiledDetail(
                            renderedWidth = renderedW,
                            renderedHeight = renderedH,
                            baseBitmapWidth = baseBitmapSize.width,
                            baseBitmapHeight = baseBitmapSize.height,
                            nativeWidth = activeSession.nativeWidth,
                            nativeHeight = activeSession.nativeHeight,
                        )
                    ) {
                        return@Canvas
                    }
                    val visibleTiles = computeVisibleTiles(
                        viewportWidth = cw,
                        viewportHeight = ch,
                        stageWidth = stageW,
                        stageHeight = stageH,
                        imageWidth = activeSession.nativeWidth,
                        imageHeight = activeSession.nativeHeight,
                        scale = currentScale,
                        offsetX = currentOffset.x,
                        offsetY = currentOffset.y + dragY,
                    )
                    val scaleToScreenX = renderedW / activeSession.nativeWidth.toFloat()
                    val scaleToScreenY = renderedH / activeSession.nativeHeight.toFloat()
                    withTransform({
                        translate(
                            left = cw / 2f + currentOffset.x,
                            top = ch / 2f + currentOffset.y + dragY,
                        )
                    }) {
                        for (spec in visibleTiles) {
                            val tileBmp = activeSession.getCachedTile(spec.key) ?: continue
                            val dstLeft = ((spec.srcLeft * scaleToScreenX) - renderedW / 2f).roundToInt()
                            val dstTop = ((spec.srcTop * scaleToScreenY) - renderedH / 2f).roundToInt()
                            val dstRight = ((spec.srcRight * scaleToScreenX) - renderedW / 2f).roundToInt()
                            val dstBottom = ((spec.srcBottom * scaleToScreenY) - renderedH / 2f).roundToInt()
                            val dstW = (dstRight - dstLeft).coerceAtLeast(1)
                            val dstH = (dstBottom - dstTop).coerceAtLeast(1)
                            drawImage(
                                image = tileBmp,
                                srcOffset = IntOffset.Zero,
                                srcSize = IntSize(tileBmp.width, tileBmp.height),
                                dstOffset = IntOffset(dstLeft, dstTop),
                                dstSize = IntSize(dstW, dstH),
                                filterQuality = FilterQuality.Medium,
                            )
                        }
                    }
                }
            }
            if (isLoading) {
                MediaLoadingSpinner(
                    progress = downloadProgress,
                    size = 48.dp,
                )
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clickable {
                        loadFailed = false
                        isLoading = true
                        manualRetryNonce += 1
                    }
                    .padding(16.dp)
                    .graphicsLayer {
                        if (isCurrentPage) {
                            translationY = verticalDragOffsetY()
                        }
                    },
            ) {
                Icon(
                    imageVector = MiuixIcons.Image,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(56.dp),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = file.name ?: "$fallbackEmptyText（点击重试）",
                    fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.72f),
                )
            }
        }
    }
}

@Composable
internal fun ViewerPillButton(
    label: String,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(ViewerPillShape)
            .background(Color.White.copy(alpha = if (enabled) 0.2f else 0.1f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White.copy(alpha = if (enabled) 1f else 0.55f),
                modifier = Modifier.size(14.dp),
            )
        }
        Text(
            text = label,
            fontSize = 12.sp,
            color = Color.White.copy(alpha = if (enabled) 1f else 0.55f),
            fontWeight = FontWeight.Medium,
        )
    }
}
