// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.MediaCacheManager
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.protocol.MediaVisualMetaCache
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.DesktopTiledImageSession
import im.yunluo7.hikaria.ui.media.LocalLoadOriginalImagesByDefault
import im.yunluo7.hikaria.ui.media.LocalMediaCache
import im.yunluo7.hikaria.ui.media.ViewerZoomPolicy
import im.yunluo7.hikaria.ui.media.computeDownsampledSize
import im.yunluo7.hikaria.ui.media.computeViewerZoomPolicy
import im.yunluo7.hikaria.ui.media.computeVisibleTiles
import im.yunluo7.hikaria.ui.media.detectImageExtension
import im.yunluo7.hikaria.ui.media.mediaDecodeDispatcher
import im.yunluo7.hikaria.ui.media.mediaFileIoDispatcher
import im.yunluo7.hikaria.ui.media.quantizeDecodeDimensionPx
import im.yunluo7.hikaria.ui.media.resolveLocalMediaFile
import im.yunluo7.hikaria.ui.media.shouldUseTiledDetail
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.GridView
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.RotateLeft
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.roundToInt

private const val BASE_DOUBLE_TAP_ZOOM_SCALE = 3.0f

internal fun computeViewerBaseMaxDimensionPx(
    isOriginalReady: Boolean,
    viewportWidthPx: Int = 0,
    viewportHeightPx: Int = 0,
    density: Float = 1f,
): Int = if (isOriginalReady) 2560 else 1280
private const val MIN_VIEWER_SCALE = 0.75f
private const val BASE_MAX_VIEWER_SCALE = 4.0f
private const val MIN_DRAG_DISMISS_ALPHA = 0.35f
private const val DISMISS_FLING_VELOCITY_THRESHOLD = 900f
private val VIEWER_STAGE_PADDING_H = 36.dp
private val VIEWER_STAGE_PADDING_V = 56.dp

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

internal fun shouldLockVerticalDismissDrag(
    totalDx: Float,
    totalDy: Float,
    thresholdPx: Float,
): Boolean = abs(totalDy) >= thresholdPx && abs(totalDy) > 2f * abs(totalDx)

internal fun shouldAbortVerticalDismissDrag(
    totalDx: Float,
    totalDy: Float,
    touchSlopPx: Float,
): Boolean = abs(totalDx) > touchSlopPx && abs(totalDx) > abs(totalDy)

internal fun computeDragDismissBackgroundAlpha(
    dragOffsetY: Float,
    containerWidth: Float,
): Float {
    val maxValue = (containerWidth / 4f).coerceAtLeast(1f)
    val fraction = (abs(dragOffsetY) / maxValue).coerceIn(0f, 1f)
    return (1f - (1f - MIN_DRAG_DISMISS_ALPHA) * fraction).coerceIn(MIN_DRAG_DISMISS_ALPHA, 1f)
}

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

internal fun isPointInsideDisplayedImage(
    tapX: Float,
    tapY: Float,
    containerWidth: Float,
    containerHeight: Float,
    stagePaddingHorizontalPx: Float,
    stagePaddingVerticalPx: Float,
    imageWidth: Float,
    imageHeight: Float,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    rotationDeg: Float = 0f,
): Boolean {
    if (containerWidth <= 0f || containerHeight <= 0f || imageWidth <= 0f || imageHeight <= 0f) {
        return false
    }
    val stageW = (containerWidth - 2f * stagePaddingHorizontalPx).coerceAtLeast(0f)
    val stageH = (containerHeight - 2f * stagePaddingVerticalPx).coerceAtLeast(0f)
    val (fittedW, fittedH) = computeFittedImageSize(stageW, stageH, imageWidth, imageHeight)
    val normalizedQuarterTurns = (((rotationDeg / 90f).roundToInt() % 2) + 2) % 2
    val visualW = (if (normalizedQuarterTurns == 1) fittedH else fittedW) * scale
    val visualH = (if (normalizedQuarterTurns == 1) fittedW else fittedH) * scale
    val centerX = containerWidth / 2f + offsetX
    val centerY = containerHeight / 2f + offsetY
    return abs(tapX - centerX) <= visualW / 2f && abs(tapY - centerY) <= visualH / 2f
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ImageViewerDialog(
    urls: List<String>,
    initialIndex: Int,
    store: AppStore,
    onOpenPhotoWall: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    if (urls.isEmpty()) {
        onDismiss()
        return
    }
    val scope = rememberCoroutineScope()
    val mediaCache = LocalMediaCache.current
    val loadOriginalByDefault = LocalLoadOriginalImagesByDefault.current
    val density = LocalDensity.current
    val minFlingDistancePx = with(density) { 24.dp.toPx() }
    val safeInitial = initialIndex.coerceIn(0, urls.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInitial) { urls.size }

    var showChrome by remember { mutableStateOf(true) }
    var wasZoomed by remember { mutableStateOf(false) }
    var activeScale by remember { mutableFloatStateOf(1f) }
    var activeRotation by remember { mutableFloatStateOf(0f) }
    var isVerticalDragging by remember { mutableStateOf(false) }
    var isDismissing by remember { mutableStateOf(false) }
    var dismissingByDrag by remember { mutableStateOf(false) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var imageSizeByUrl by remember { mutableStateOf<Map<String, IntSize>>(emptyMap()) }
    var animatedByUrl by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var viewerCommandSeq by remember { mutableIntStateOf(0) }
    var pendingZoomDelta by remember { mutableFloatStateOf(0f) }
    var pendingResetToken by remember { mutableIntStateOf(0) }
    var loadedOriginalUrls by remember(urls) { mutableStateOf<Set<String>>(emptySet()) }
    var cachedOriginalUrls by remember(urls) { mutableStateOf<Set<String>>(emptySet()) }
    var loadingOriginalUrl by remember { mutableStateOf<String?>(null) }
    var loadingOriginalProgress by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(urls, pagerState.currentPage, mediaCache, loadOriginalByDefault) {
        if (loadOriginalByDefault || mediaCache == null) return@LaunchedEffect
        val startIdx = (pagerState.currentPage - 1).coerceAtLeast(0)
        val endIdx = (pagerState.currentPage + 1).coerceAtMost(urls.lastIndex)
        val newlyCached = withContext(mediaFileIoDispatcher) {
            buildList {
                for (i in startIdx..endIdx) {
                    val u = urls[i]
                    if (u !in cachedOriginalUrls && u !in loadedOriginalUrls &&
                        mediaCache.hasCachedOriginal(MediaCacheKey.forUrl(u), u)
                    ) {
                        add(u)
                    }
                }
            }
        }
        if (newlyCached.isNotEmpty()) {
            cachedOriginalUrls = cachedOriginalUrls + newlyCached
        }
    }

    fun isOriginalReadyFor(url: String): Boolean {
        val (mime, fileName) = resolveViewerUrlMediaMeta(url, mediaCache)
        val canUseThumbnail = QqImageUrlPolicy.shouldUseThumbnail(
            url = url,
            category = MediaCacheCategory.PHOTOS,
            mimeType = mime,
            fileName = fileName,
            loadOriginalByDefault = false,
            width = null,
            height = null,
        )
        if (!canUseThumbnail) return true
        if (loadOriginalByDefault || url in loadedOriginalUrls || url in cachedOriginalUrls) return true
        return mediaCache?.isCached(MediaCacheKey.forUrl(url)) == true
    }

    val enterProgress = remember { Animatable(0f) }
    val verticalDragOffsetY = remember { Animatable(0f) }
    val viewerFocusRequester = remember { FocusRequester() }
    var dragReturnJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(Unit) {
        runCatching { viewerFocusRequester.requestFocus() }
        enterProgress.animateTo(1f, tween(durationMillis = 200, easing = FastOutSlowInEasing))
    }

    LaunchedEffect(pagerState.currentPage) {
        activeScale = 1f
        activeRotation = 0f
        wasZoomed = false
        showChrome = true
        pendingZoomDelta = 0f
        viewerCommandSeq = 0
        pendingResetToken = 0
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
        scope.launch {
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

    fun stepPage(delta: Int) {
        val next = (pagerState.currentPage + delta).coerceIn(0, urls.lastIndex)
        if (next != pagerState.currentPage) {
            scope.launch { pagerState.animateScrollToPage(next) }
        }
    }

    val currentUrl = urls[pagerState.currentPage]

    suspend fun resolveCurrentBytes(): ByteArray? = withContext(Dispatchers.IO) {
        if (currentUrl.startsWith("file:/", ignoreCase = true)) {
            resolveLocalMediaFile(currentUrl)?.let { return@withContext it.readBytes() }
        }
        val viewerKey = MediaCacheKey.forUrl(currentUrl)
        val cached = mediaCache?.getCachedOriginalFile(viewerKey, currentUrl, touchAccess = true)
        if (cached != null && cached.exists()) {
            return@withContext cached.readBytes()
        }
        mediaCache?.downloadAndCache(
            cacheKey = viewerKey,
            roomId = store.selectedRoomId ?: 0L,
            messageId = "viewer",
            category = MediaCacheCategory.PHOTOS,
            url = currentUrl,
            preferThumbnail = false,
        )?.getOrNull()?.takeIf { it.exists() }?.readBytes()
    }

    fun copyCurrentImageToClipboard() {
        scope.launch {
            val bytes = resolveCurrentBytes()
            val copied = bytes != null && withContext(Dispatchers.IO) {
                DesktopPlatform.copyImageToClipboard(bytes)
            }
            if (copied) {
                store.emitLocalToast("已复制图片到剪贴板")
            } else {
                store.emitLocalToast("复制图片失败")
            }
        }
    }

    Dialog(
        onDismissRequest = { dismissWithAnimation() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(viewerFocusRequester)
                .focusable()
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
                    val alpha = (enterProgress.value * dragAlpha).coerceIn(0f, 1f)
                    if (alpha > 0f) {
                        drawRect(Color.Black.copy(alpha = alpha * 0.94f))
                    }
                }
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.Escape -> {
                            dismissWithAnimation()
                            true
                        }
                        Key.DirectionLeft -> {
                            stepPage(-1)
                            true
                        }
                        Key.DirectionRight -> {
                            stepPage(1)
                            true
                        }
                        Key.Equals, Key.Plus, Key.NumPadAdd -> {
                            pendingZoomDelta = 0.25f
                            viewerCommandSeq++
                            true
                        }
                        Key.Minus, Key.NumPadSubtract -> {
                            pendingZoomDelta = -0.25f
                            viewerCommandSeq++
                            true
                        }
                        Key.Zero, Key.NumPad0 -> {
                            pendingResetToken++
                            activeRotation = 0f
                            true
                        }
                        Key.C -> {
                            if (event.isCtrlPressed || event.isMetaPressed) {
                                copyCurrentImageToClipboard()
                                true
                            } else {
                                false
                            }
                        }
                        else -> false
                    }
                },
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = activeScale <= 1.05f && !isVerticalDragging && !isDismissing,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = enterProgress.value
                        val s = if (dismissingByDrag) 1f else lerp(0.92f, 1f, p)
                        scaleX = s
                        scaleY = s
                        alpha = if (dismissingByDrag) 1f else p
                    },
            ) { page ->
                val url = urls[page]
                val isCurrentPage = pagerState.currentPage == page
                ZoomableDesktopImagePage(
                    url = url,
                    roomId = store.selectedRoomId ?: 0L,
                    isCurrentPage = isCurrentPage,
                    isPagerScrolling = pagerState.isScrollInProgress,
                    isDismissing = isDismissing,
                    isOriginalReady = isOriginalReadyFor(url),
                    rotationDeg = if (isCurrentPage) activeRotation else 0f,
                    zoomCommandSeq = if (isCurrentPage) viewerCommandSeq else 0,
                    zoomCommandDelta = if (isCurrentPage) pendingZoomDelta else 0f,
                    resetToken = if (isCurrentPage) pendingResetToken else 0,
                    verticalDragOffsetY = { verticalDragOffsetY.value },
                    onDecoded = { w, h, anim ->
                        if (w > 0 && h > 0) {
                            imageSizeByUrl = imageSizeByUrl + (url to IntSize(w, h))
                        }
                        animatedByUrl = animatedByUrl + (url to anim)
                    },
                    onScaleChanged = { newScale ->
                        if (isCurrentPage) {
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
                        scope.launch(start = CoroutineStart.UNDISPATCHED) {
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
                            dragReturnJob = scope.launch {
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
                        dragReturnJob = scope.launch {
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

            val chromeVisible = showChrome && !isVerticalDragging && !isDismissing
            val currentSize = imageSizeByUrl[currentUrl]
            val currentIsAnimated = animatedByUrl[currentUrl] == true

            // 左右翻页浮钮（多图时）
            if (urls.size > 1 && chromeVisible) {
                if (pagerState.currentPage > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 18.dp)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.52f))
                            .border(0.6.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                            .clickable { stepPage(-1) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = MiuixIcons.ChevronBackward,
                            contentDescription = "上一张",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                if (pagerState.currentPage < urls.lastIndex) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 18.dp)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.52f))
                            .border(0.6.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                            .clickable { stepPage(1) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = MiuixIcons.ChevronForward,
                            contentDescription = "下一张",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // 顶部渐变信息栏（对齐 Android BaseMediaViewer）
            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(tween(200, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(200, easing = FastOutSlowInEasing)),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent),
                            ),
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {}
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = resolveLocalMediaFile(currentUrl)?.name
                                    ?: currentUrl.substringAfterLast('/').substringAfterLast('\\').substringBefore('?').ifBlank { "图片查看" },
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (currentIsAnimated) {
                                Text(
                                    text = "GIF",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.22f))
                                        .padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                            }
                        }
                        if (urls.size > 1) {
                            Text(
                                text = "${pagerState.currentPage + 1} / ${urls.size}",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.72f),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable { dismissWithAnimation() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Close,
                            contentDescription = "关闭大图",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // 底部渐变操作栏（对齐 Android BaseMediaViewer）
            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(tween(200, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(200, easing = FastOutSlowInEasing)),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.70f)),
                            ),
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {}
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val infoLabel = if (currentSize != null) {
                        "${currentSize.width} × ${currentSize.height} · ${(activeScale * 100).roundToInt()}%"
                    } else {
                        "${(activeScale * 100).roundToInt()}%"
                    }
                    Text(
                        text = infoLabel,
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.78f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val currentOriginalReady = isOriginalReadyFor(currentUrl)
                        if (!currentOriginalReady && !currentIsAnimated) {
                            val isLoadingOriginal = loadingOriginalUrl == currentUrl
                            val originalLabel = if (isLoadingOriginal) {
                                loadingOriginalProgress?.let { "原图 ${(it * 100).roundToInt()}%" } ?: "加载原图…"
                            } else {
                                "查看原图"
                            }
                            ViewerPillAction(
                                label = originalLabel,
                                icon = MiuixIcons.Image,
                                enabled = !isLoadingOriginal,
                                onClick = {
                                    val targetUrl = currentUrl
                                    loadingOriginalUrl = targetUrl
                                    loadingOriginalProgress = 0f
                                    val (origMime, origName) = resolveViewerUrlMediaMeta(targetUrl, mediaCache)
                                    scope.launch {
                                        try {
                                            val res = mediaCache?.downloadAndCache(
                                                cacheKey = MediaCacheKey.forUrl(targetUrl),
                                                roomId = store.selectedRoomId ?: 0L,
                                                messageId = "viewer",
                                                category = MediaCacheCategory.PHOTOS,
                                                url = targetUrl,
                                                suggestedName = origName,
                                                mimeType = origMime,
                                                preferThumbnail = false,
                                                onProgress = { ratio ->
                                                    if (loadingOriginalUrl == targetUrl) {
                                                        loadingOriginalProgress = ratio
                                                    }
                                                },
                                            )
                                            if (res?.isSuccess == true) {
                                                loadedOriginalUrls = loadedOriginalUrls + targetUrl
                                            } else {
                                                store.emitLocalToast("加载原图失败")
                                            }
                                        } finally {
                                            if (loadingOriginalUrl == targetUrl) {
                                                loadingOriginalUrl = null
                                                loadingOriginalProgress = null
                                            }
                                        }
                                    }
                                },
                            )
                        }
                        ViewerPillAction(
                            label = "旋转",
                            icon = MiuixIcons.RotateLeft,
                            onClick = { activeRotation = (activeRotation - 90f) % 360f },
                        )
                        ViewerPillAction(
                            label = "复制",
                            icon = MiuixIcons.Copy,
                            onClick = { copyCurrentImageToClipboard() },
                        )
                        ViewerPillAction(
                            label = "保存",
                            icon = MiuixIcons.Download,
                            onClick = {
                                scope.launch {
                                    val bytes = resolveCurrentBytes()
                                    if (bytes != null) {
                                        val ext = detectImageExtension(bytes)
                                        DesktopPlatform.saveBytesToFile(
                                            "hikaria_${System.currentTimeMillis()}.$ext",
                                            bytes,
                                        ).onSuccess { store.emitLocalToast("已保存至 ${it.name}") }
                                    } else {
                                        store.emitLocalToast("读取图片失败")
                                    }
                                }
                            },
                        )
                        ViewerPillAction(
                            label = "存到表情库",
                            icon = MiuixIcons.Favorites,
                            onClick = {
                                val targetUrl = currentUrl
                                scope.launch {
                                    val (localFile, cached) = withContext(mediaFileIoDispatcher) {
                                        val local = resolveLocalMediaFile(targetUrl)
                                        val viewerKey = MediaCacheKey.forUrl(targetUrl)
                                        val hit = if (local == null) {
                                            mediaCache?.getCachedOriginalFile(viewerKey, targetUrl, touchAccess = false)
                                                ?: mediaCache?.getCachedThumbnailFile(viewerKey, targetUrl, touchAccess = false)
                                        } else {
                                            null
                                        }
                                        local to hit
                                    }
                                    store.saveRemoteImageToLocalStickers(
                                        url = targetUrl,
                                        fileNameHint = localFile?.name,
                                        cachedFile = localFile ?: cached,
                                    )
                                }
                            },
                        )
                        if (onOpenPhotoWall != null) {
                            ViewerPillAction(
                                label = "图片墙",
                                icon = MiuixIcons.GridView,
                                onClick = { dismissWithAnimation(afterDismiss = onOpenPhotoWall) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ZoomableDesktopImagePage(
    url: String,
    roomId: Long,
    isCurrentPage: Boolean,
    isPagerScrolling: Boolean,
    isDismissing: Boolean,
    isOriginalReady: Boolean,
    rotationDeg: Float,
    zoomCommandSeq: Int,
    zoomCommandDelta: Float,
    resetToken: Int,
    verticalDragOffsetY: () -> Float,
    onDecoded: (width: Int, height: Int, isAnimated: Boolean) -> Unit,
    onScaleChanged: (Float) -> Unit,
    onTapDismiss: () -> Unit,
    onToggleChrome: () -> Unit,
    onVerticalDragStart: () -> Unit,
    onVerticalDragUpdate: (Float) -> Unit,
    onVerticalDragEnd: (Float, Float) -> Unit,
    onVerticalDragCancel: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val stagePadHPx = with(density) { VIEWER_STAGE_PADDING_H.toPx() }
    val stagePadVPx = with(density) { VIEWER_STAGE_PADDING_V.toPx() }
    val verticalLockThresholdPx = with(density) { 18.dp.toPx() }

    val currentIsPagerScrolling by rememberUpdatedState(isPagerScrolling)
    val currentIsDismissing by rememberUpdatedState(isDismissing)
    val currentRotationDeg by rememberUpdatedState(rotationDeg)
    val currentOnTapDismiss by rememberUpdatedState(onTapDismiss)
    val currentOnToggleChrome by rememberUpdatedState(onToggleChrome)
    val currentOnScaleChanged by rememberUpdatedState(onScaleChanged)
    val currentOnVerticalDragStart by rememberUpdatedState(onVerticalDragStart)
    val currentOnVerticalDragUpdate by rememberUpdatedState(onVerticalDragUpdate)
    val currentOnVerticalDragEnd by rememberUpdatedState(onVerticalDragEnd)
    val currentOnVerticalDragCancel by rememberUpdatedState(onVerticalDragCancel)

    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var imageSize by remember(url) { mutableStateOf(IntSize.Zero) }
    var isAnimatedPage by remember(url) { mutableStateOf(false) }
    var decodedNonce by remember(url) { mutableIntStateOf(0) }
    var originalFile by remember(url) { mutableStateOf<File?>(null) }
    var tiledSession by remember(url) { mutableStateOf<DesktopTiledImageSession?>(null) }
    var tileRevision by remember(url) { mutableIntStateOf(0) }
    val scaleAnim = remember(url) { Animatable(1f) }
    val offsetAnim = remember(url) { Animatable(Offset.Zero, Offset.VectorConverter) }
    val mediaCache = LocalMediaCache.current

    fun currentZoomPolicy(): ViewerZoomPolicy {
        val cw = containerSize.width.toFloat()
        val ch = containerSize.height.toFloat()
        val stageW = (cw - 2f * stagePadHPx).coerceAtLeast(0f)
        val stageH = (ch - 2f * stagePadVPx).coerceAtLeast(0f)
        return computeViewerZoomPolicy(
            stageWidth = stageW,
            stageHeight = stageH,
            imageWidth = imageSize.width.toFloat(),
            imageHeight = imageSize.height.toFloat(),
            rotationDeg = currentRotationDeg,
            baseDoubleTapScale = BASE_DOUBLE_TAP_ZOOM_SCALE,
            baseMaxScale = BASE_MAX_VIEWER_SCALE,
        )
    }

    fun currentPanBounds(scale: Float): Pair<Float, Float> {
        val cw = containerSize.width.toFloat()
        val ch = containerSize.height.toFloat()
        if (cw <= 0f || ch <= 0f || scale <= 1f) return 0f to 0f
        val stageW = (cw - 2f * stagePadHPx).coerceAtLeast(0f)
        val stageH = (ch - 2f * stagePadVPx).coerceAtLeast(0f)
        val (fw, fh) = computeFittedImageSize(
            containerWidth = stageW,
            containerHeight = stageH,
            imageWidth = imageSize.width.toFloat(),
            imageHeight = imageSize.height.toFloat(),
        )
        val normalizedQuarterTurns = (((currentRotationDeg / 90f).roundToInt() % 2) + 2) % 2
        val visualFittedW = if (normalizedQuarterTurns == 1) fh else fw
        val visualFittedH = if (normalizedQuarterTurns == 1) fw else fh
        return computePanBounds(cw, ch, visualFittedW, visualFittedH, scale)
    }

    DisposableEffect(url) {
        onDispose {
            tiledSession?.close()
            tiledSession = null
        }
    }

    val windowContainerSize = LocalWindowInfo.current.containerSize
    val effectiveViewportW = containerSize.width.takeIf { it > 0 } ?: windowContainerSize.width
    val effectiveViewportH = containerSize.height.takeIf { it > 0 } ?: windowContainerSize.height
    val baseMaxDimensionPx = computeViewerBaseMaxDimensionPx(
        isOriginalReady = isOriginalReady,
        viewportWidthPx = effectiveViewportW,
        viewportHeightPx = effectiveViewportH,
        density = density.density,
    )
    val baseBitmapSize = remember(imageSize, baseMaxDimensionPx) {
        if (imageSize.width > 0 && imageSize.height > 0) {
            val (bw, bh) = computeDownsampledSize(imageSize.width, imageSize.height, baseMaxDimensionPx)
            IntSize(bw, bh)
        } else {
            IntSize.Zero
        }
    }
    val hasExtraNativeDetail = imageSize.width > baseBitmapSize.width || imageSize.height > baseBitmapSize.height
    var tiledDetailNeeded by remember(url) { mutableStateOf(false) }

    LaunchedEffect(isCurrentPage, isOriginalReady, isAnimatedPage, hasExtraNativeDetail, containerSize, imageSize, baseBitmapSize) {
        if (!isCurrentPage || !isOriginalReady || isAnimatedPage || !hasExtraNativeDetail) {
            tiledDetailNeeded = false
            return@LaunchedEffect
        }
        val cw = containerSize.width.toFloat()
        val ch = containerSize.height.toFloat()
        val stageW = (cw - 2f * stagePadHPx).coerceAtLeast(0f)
        val stageH = (ch - 2f * stagePadVPx).coerceAtLeast(0f)
        if (stageW <= 0f || stageH <= 0f || imageSize.width <= 0 || imageSize.height <= 0) {
            tiledDetailNeeded = false
            return@LaunchedEffect
        }
        val (fittedW, fittedH) = computeFittedImageSize(
            containerWidth = stageW,
            containerHeight = stageH,
            imageWidth = imageSize.width.toFloat(),
            imageHeight = imageSize.height.toFloat(),
        )
        snapshotFlow { scaleAnim.value }.collect { currentScale ->
            val needed = shouldUseTiledDetail(
                renderedWidth = fittedW * currentScale,
                renderedHeight = fittedH * currentScale,
                baseBitmapWidth = baseBitmapSize.width,
                baseBitmapHeight = baseBitmapSize.height,
                nativeWidth = imageSize.width,
                nativeHeight = imageSize.height,
            )
            if (tiledDetailNeeded != needed) {
                tiledDetailNeeded = needed
            }
        }
    }

    LaunchedEffect(url, isOriginalReady, isAnimatedPage, decodedNonce, tiledDetailNeeded) {
        if (!isOriginalReady || isAnimatedPage || !tiledDetailNeeded) {
            if (!isOriginalReady || isAnimatedPage) {
                originalFile = null
            }
            return@LaunchedEffect
        }
        if (originalFile != null) return@LaunchedEffect
        val resolved = withContext(mediaFileIoDispatcher) {
            resolveLocalMediaFile(url)
                ?: mediaCache?.getCachedOriginalFile(MediaCacheKey.forUrl(url), url, touchAccess = false)
        }
        originalFile = resolved
    }

    LaunchedEffect(isCurrentPage, isOriginalReady, isAnimatedPage, tiledDetailNeeded, originalFile) {
        val file = originalFile
        if (!isCurrentPage || !isOriginalReady || isAnimatedPage || !tiledDetailNeeded || file == null) {
            tiledSession?.close()
            tiledSession = null
            return@LaunchedEffect
        }
        val sessionRef = AtomicReference<DesktopTiledImageSession?>(null)
        try {
            val session = withContext(mediaDecodeDispatcher) {
                DesktopTiledImageSession.open(file)?.also { sessionRef.set(it) }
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

    LaunchedEffect(tiledSession, containerSize, imageSize, rotationDeg, baseBitmapSize) {
        val session = tiledSession ?: return@LaunchedEffect
        val cw = containerSize.width.toFloat()
        val ch = containerSize.height.toFloat()
        val stageW = (cw - 2f * stagePadHPx).coerceAtLeast(0f)
        val stageH = (ch - 2f * stagePadVPx).coerceAtLeast(0f)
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
                rotationDeg = rotationDeg,
            )
            session.updateVisibleTilePriority(visibleTiles.map { it.key })
            for (spec in visibleTiles) {
                if (!session.hasCachedTile(spec.key)) {
                    val decoded = withContext(mediaDecodeDispatcher) {
                        session.decodeTile(spec)
                    }
                    if (decoded != null) {
                        tileRevision += 1
                    }
                }
            }
            // Refresh center-first MRU ordering after decoding outer tiles.
            session.updateVisibleTilePriority(visibleTiles.map { it.key })
        }
    }

    LaunchedEffect(scaleAnim) {
        snapshotFlow { scaleAnim.value }.collect { s ->
            currentOnScaleChanged(s)
        }
    }

    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage && (scaleAnim.value != 1f || offsetAnim.value != Offset.Zero)) {
            scaleAnim.snapTo(1f)
            offsetAnim.snapTo(Offset.Zero)
        }
    }

    LaunchedEffect(resetToken) {
        if (resetToken > 0) {
            coroutineScope {
                launch { scaleAnim.animateTo(1f, spring(stiffness = Spring.StiffnessMediumLow)) }
                launch { offsetAnim.animateTo(Offset.Zero, spring(stiffness = Spring.StiffnessMediumLow)) }
            }
        }
    }

    LaunchedEffect(zoomCommandSeq) {
        if (zoomCommandSeq > 0 && zoomCommandDelta != 0f) {
            val maxScale = currentZoomPolicy().maxSettledScale
            val factor = if (zoomCommandDelta > 0f) 1.25f else 1f / 1.25f
            val nextScale = (scaleAnim.value * factor).coerceIn(MIN_VIEWER_SCALE, maxScale)
            val (maxX, maxY) = currentPanBounds(nextScale)
            val nextOffset = if (nextScale <= 1.02f) {
                Offset.Zero
            } else {
                Offset(
                    offsetAnim.value.x.coerceIn(-maxX, maxX),
                    offsetAnim.value.y.coerceIn(-maxY, maxY),
                )
            }
            coroutineScope {
                launch { scaleAnim.animateTo(nextScale, spring(stiffness = Spring.StiffnessMediumLow)) }
                launch { offsetAnim.animateTo(nextOffset, spring(stiffness = Spring.StiffnessMediumLow)) }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .onPointerEvent(PointerEventType.Scroll) { event ->
                val firstChange = event.changes.firstOrNull() ?: return@onPointerEvent
                val dy = firstChange.scrollDelta.y
                if (dy == 0f) return@onPointerEvent
                val factor = if (dy < 0f) 1.15f else 1f / 1.15f
                val oldScale = scaleAnim.value
                val maxScale = currentZoomPolicy().maxSettledScale
                val nextScale = (oldScale * factor).coerceIn(MIN_VIEWER_SCALE, maxScale)
                val (maxX, maxY) = currentPanBounds(nextScale)
                val (tx, ty) = if (nextScale <= 1.02f) {
                    0f to 0f
                } else {
                    computeDoubleTapTargetOffset(
                        tapX = firstChange.position.x,
                        tapY = firstChange.position.y,
                        containerWidth = containerSize.width.toFloat(),
                        containerHeight = containerSize.height.toFloat(),
                        currentScale = oldScale,
                        currentOffsetX = offsetAnim.value.x,
                        currentOffsetY = offsetAnim.value.y,
                        targetScale = nextScale,
                        maxPanX = maxX,
                        maxPanY = maxY,
                    )
                }
                scope.launch {
                    scaleAnim.snapTo(nextScale)
                    offsetAnim.snapTo(Offset(tx, ty))
                }
            }
            .pointerInput(url) {
                detectTapGestures(
                    onTap = { tapOffset ->
                        if (currentIsDismissing) return@detectTapGestures
                        val insideImage = isPointInsideDisplayedImage(
                            tapX = tapOffset.x,
                            tapY = tapOffset.y,
                            containerWidth = containerSize.width.toFloat(),
                            containerHeight = containerSize.height.toFloat(),
                            stagePaddingHorizontalPx = stagePadHPx,
                            stagePaddingVerticalPx = stagePadVPx,
                            imageWidth = imageSize.width.toFloat(),
                            imageHeight = imageSize.height.toFloat(),
                            scale = scaleAnim.value,
                            offsetX = offsetAnim.value.x,
                            offsetY = offsetAnim.value.y,
                            rotationDeg = currentRotationDeg,
                        )
                        if (!insideImage) {
                            currentOnTapDismiss()
                        } else {
                            currentOnToggleChrome()
                        }
                    },
                    onDoubleTap = { tapOffset ->
                        if (currentIsDismissing) return@detectTapGestures
                        scope.launch {
                            val currentScale = scaleAnim.value
                            if (currentScale > 1.05f) {
                                coroutineScope {
                                    launch {
                                        scaleAnim.animateTo(1f, spring(stiffness = Spring.StiffnessMediumLow))
                                    }
                                    launch {
                                        offsetAnim.animateTo(Offset.Zero, spring(stiffness = Spring.StiffnessMediumLow))
                                    }
                                }
                            } else {
                                val insideImage = isPointInsideDisplayedImage(
                                    tapX = tapOffset.x,
                                    tapY = tapOffset.y,
                                    containerWidth = containerSize.width.toFloat(),
                                    containerHeight = containerSize.height.toFloat(),
                                    stagePaddingHorizontalPx = stagePadHPx,
                                    stagePaddingVerticalPx = stagePadVPx,
                                    imageWidth = imageSize.width.toFloat(),
                                    imageHeight = imageSize.height.toFloat(),
                                    scale = currentScale,
                                    offsetX = offsetAnim.value.x,
                                    offsetY = offsetAnim.value.y,
                                    rotationDeg = currentRotationDeg,
                                )
                                if (!insideImage) return@launch
                                val targetScale = currentZoomPolicy().doubleTapScale
                                val (maxX, maxY) = currentPanBounds(targetScale)
                                val (targetX, targetY) = computeDoubleTapTargetOffset(
                                    tapX = tapOffset.x,
                                    tapY = tapOffset.y,
                                    containerWidth = containerSize.width.toFloat(),
                                    containerHeight = containerSize.height.toFloat(),
                                    currentScale = currentScale,
                                    currentOffsetX = offsetAnim.value.x,
                                    currentOffsetY = offsetAnim.value.y,
                                    targetScale = targetScale,
                                    maxPanX = maxX,
                                    maxPanY = maxY,
                                )
                                coroutineScope {
                                    launch {
                                        scaleAnim.animateTo(targetScale, spring(stiffness = Spring.StiffnessMediumLow))
                                    }
                                    launch {
                                        offsetAnim.animateTo(
                                            Offset(targetX, targetY),
                                            spring(stiffness = Spring.StiffnessMediumLow),
                                        )
                                    }
                                }
                            }
                        }
                    },
                )
            }
            .pointerInput(url) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (currentIsDismissing) return@awaitEachGesture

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

                    do {
                        val event = awaitPointerEvent()
                        val pressedChanges = event.changes.filter { it.pressed }
                        if (pressedChanges.size == 1) {
                            val primaryChange = pressedChanges.first()
                            if (gestureScale > 1.05f) {
                                if (primaryChange.positionChanged()) {
                                    val pan = event.calculatePan()
                                    val (maxX, maxY) = currentPanBounds(gestureScale)
                                    gestureOffset = Offset(
                                        x = (gestureOffset.x + pan.x).coerceIn(-maxX, maxX),
                                        y = (gestureOffset.y + pan.y).coerceIn(-maxY, maxY),
                                    )
                                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                        offsetAnim.snapTo(gestureOffset)
                                    }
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
                    }
                }
            }
            .padding(horizontal = VIEWER_STAGE_PADDING_H, vertical = VIEWER_STAGE_PADDING_V),
        contentAlignment = Alignment.Center,
    ) {
        val (pageMime, pageFileName) = remember(url, mediaCache, isOriginalReady) {
            resolveViewerUrlMediaMeta(url, mediaCache)
        }
        CachedMediaImage(
            cacheKey = MediaCacheKey.forUrl(url),
            roomId = roomId,
            messageId = "viewer",
            category = MediaCacheCategory.PHOTOS,
            url = url,
            suggestedName = pageFileName,
            mimeType = pageMime,
            preferThumbnail = !isOriginalReady,
            contentScale = ContentScale.Fit,
            animated = isCurrentPage,
            maxDimensionPx = baseMaxDimensionPx,
            spinnerSize = 48.dp,
            onDecoded = { w, h, anim ->
                imageSize = IntSize(w, h)
                isAnimatedPage = anim
                decodedNonce += 1
                onDecoded(w, h, anim)
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scaleAnim.value
                    scaleY = scaleAnim.value
                    translationX = offsetAnim.value.x
                    translationY = offsetAnim.value.y + if (isCurrentPage) verticalDragOffsetY() else 0f
                    rotationZ = rotationDeg
                },
        )
        val activeSession = tiledSession
        if (activeSession != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                @Suppress("UNUSED_EXPRESSION")
                tileRevision
                val currentScale = scaleAnim.value
                val currentOffset = offsetAnim.value
                val dragY = if (isCurrentPage) verticalDragOffsetY() else 0f
                val stageW = size.width
                val stageH = size.height
                val cw = stageW + 2f * stagePadHPx
                val ch = stageH + 2f * stagePadVPx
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
                    rotationDeg = rotationDeg,
                )
                val scaleToScreenX = renderedW / activeSession.nativeWidth.toFloat()
                val scaleToScreenY = renderedH / activeSession.nativeHeight.toFloat()
                withTransform({
                    translate(
                        left = stageW / 2f + currentOffset.x,
                        top = stageH / 2f + currentOffset.y + dragY,
                    )
                    if (rotationDeg != 0f) {
                        rotate(degrees = rotationDeg, pivot = Offset.Zero)
                    }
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
    }
}

private fun resolveViewerUrlMediaMeta(
    url: String,
    mediaCache: MediaCacheManager?,
): Pair<String, String?> {
    val cached = mediaCache?.getCachedEntryByUrl(url)
    val mime = cached?.mimeType?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
        ?: QqImageUrlPolicy.inferImageMimeFromUrl(url, fallback = "image/jpeg")
    return mime to cached?.fileName
}

@Composable
internal fun ViewerPillAction(
    label: String,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = if (enabled) 0.16f else 0.08f))
            .border(0.6.dp, Color.White.copy(alpha = 0.14f), CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White.copy(alpha = if (enabled) 0.92f else 0.45f),
                modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
        }
        Text(
            text = label,
            fontSize = 12.sp,
            color = Color.White.copy(alpha = if (enabled) 0.92f else 0.45f),
        )
    }
}
