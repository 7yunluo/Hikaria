// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.SparseIntArray
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Scale
import im.yunluo7.hikaria.data.formatStorageSize
import im.yunluo7.hikaria.protocol.OutgoingMediaPolicy
import im.yunluo7.hikaria.ui.components.horizontalScrollbar
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.media.GalleryAccessLevel
import im.yunluo7.hikaria.ui.media.INITIAL_GALLERY_BATCH_LIMIT
import im.yunluo7.hikaria.ui.media.LocalGalleryImage
import im.yunluo7.hikaria.ui.media.LocalGallerySnapshot
import im.yunluo7.hikaria.ui.media.LocalVideoThumbnail
import im.yunluo7.hikaria.ui.media.MIN_GALLERY_COLUMNS
import im.yunluo7.hikaria.ui.media.PickerMediaType
import im.yunluo7.hikaria.ui.media.PickerSheetDetent
import im.yunluo7.hikaria.ui.media.SwipeUpSendDefaults
import im.yunluo7.hikaria.ui.media.buildAlbumsFromImages
import im.yunluo7.hikaria.ui.media.buildGallerySnapshot
import im.yunluo7.hikaria.ui.media.checkGalleryAccessLevel
import im.yunluo7.hikaria.ui.media.computeGalleryFastScrollTarget
import im.yunluo7.hikaria.ui.media.computePickerVisibleContentHeightPx
import im.yunluo7.hikaria.ui.media.computePinchedColumnCount
import im.yunluo7.hikaria.ui.media.computeSwipeUpLiftOffsetPx
import im.yunluo7.hikaria.ui.media.formatGalleryDateLabel
import im.yunluo7.hikaria.ui.media.formatVideoDuration
import im.yunluo7.hikaria.ui.media.loadLocalGalleryMedia
import im.yunluo7.hikaria.ui.media.requiredGalleryPermissions
import im.yunluo7.hikaria.ui.media.resolveSheetSnapTarget
import im.yunluo7.hikaria.ui.media.shouldAbortSwipeUpSend
import im.yunluo7.hikaria.ui.media.shouldLockSwipeUpSend
import im.yunluo7.hikaria.ui.media.shouldTriggerSwipeUpSend
import im.yunluo7.hikaria.ui.media.toggleMediaSelection
import im.yunluo7.hikaria.ui.theme.DialogSystemBarAppearance
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

private val PickerSheetMaxCornerShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
private val PickerTileCornerShape = RoundedCornerShape(10.dp)
private val PickerTileSquareShape = RoundedCornerShape(0.dp)
private val PickerBadgeShape = RoundedCornerShape(4.dp)
private val PickerAlbumCoverShape = RoundedCornerShape(8.dp)
private val PickerDragCardShape = RoundedCornerShape(12.dp)

private data class ActiveSwipeSendDrag(
    val image: LocalGalleryImage,
    val originInContainer: Offset,
    val tileSizePx: IntSize,
    val offsetYPx: Float,
    val isTriggered: Boolean,
)

@Composable
fun InAppImagePickerSheet(
    mediaType: PickerMediaType = PickerMediaType.ALL,
    maxItems: Int = OutgoingMediaPolicy.MAX_PREVIEW_IMAGES,
    initialSelectedItems: List<PendingMediaPreviewItem> = emptyList(),
    initialSendOriginalImages: Boolean = false,
    initialSendOriginalVideos: Boolean = false,
    confirmButtonLabel: String = "发送",
    showPreviewAndEdit: Boolean = true,
    enableSwipeUpSend: Boolean = true,
    onSendSelected: (items: List<PendingMediaPreviewItem>, sendOriginalImages: Boolean, sendOriginalVideos: Boolean) -> Unit,
    onQuickSendItem: ((item: PendingMediaPreviewItem, sendOriginal: Boolean) -> Unit)? = null,
    onMinimizeWithSelected: ((items: List<PendingMediaPreviewItem>, sendOriginalImages: Boolean, sendOriginalVideos: Boolean) -> Unit)? = null,
    onPreviewSelected: ((items: List<PendingMediaPreviewItem>, sendOriginalImages: Boolean, sendOriginalVideos: Boolean) -> Unit)? = null,
    onEditSelected: ((items: List<PendingMediaPreviewItem>, sendOriginalImages: Boolean, sendOriginalVideos: Boolean) -> Unit)? = null,
    onTakePhoto: ((currentSelected: List<PendingMediaPreviewItem>, sendOriginalImages: Boolean, sendOriginalVideos: Boolean) -> Unit)? = null,
    onFallbackSystemPicker: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val isVideoMode = mediaType == PickerMediaType.VIDEOS
    val isAllMediaMode = mediaType == PickerMediaType.ALL
    val allAlbumName = when (mediaType) {
        PickerMediaType.ALL -> "全部媒体"
        PickerMediaType.IMAGES -> "全部照片"
        PickerMediaType.VIDEOS -> "全部视频"
    }
    val albumCountUnit = when (mediaType) {
        PickerMediaType.ALL -> "项"
        PickerMediaType.IMAGES -> "张"
        PickerMediaType.VIDEOS -> "个"
    }

    var accessLevel by remember(mediaType) { mutableStateOf(checkGalleryAccessLevel(context, mediaType)) }
    var hasRequestedPermission by remember(mediaType) { mutableStateOf(false) }
    var reloadTrigger by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var gallerySnapshot by remember(allAlbumName) {
        mutableStateOf(
            LocalGallerySnapshot(
                albums = buildAlbumsFromImages(emptyList(), allAlbumName = allAlbumName),
            ),
        )
    }
    DisposableEffect(Unit) {
        onDispose {
            gallerySnapshot = LocalGallerySnapshot()
        }
    }
    var selectedBucketId by remember { mutableStateOf<Long?>(null) }
    var showAlbumSelector by remember { mutableStateOf(false) }
    val initialBySourceKey = remember(initialSelectedItems) {
        initialSelectedItems.associateBy { it.sourceUri.toString() }
    }
    var selectedKeys by remember(initialSelectedItems) {
        mutableStateOf(initialSelectedItems.map { it.sourceUri.toString() }.distinct())
    }
    var sendOriginalImages by remember(initialSendOriginalImages) {
        mutableStateOf(initialSendOriginalImages)
    }
    var sendOriginalVideos by remember(initialSendOriginalVideos) {
        mutableStateOf(initialSendOriginalVideos)
    }
    var isDismissing by remember { mutableStateOf(false) }

    val allImages = gallerySnapshot.allMedia
    val albums = gallerySnapshot.albums
    val currentAlbum = remember(albums, selectedBucketId) {
        albums.firstOrNull { it.bucketId == selectedBucketId } ?: albums.first()
    }
    val visibleImages = remember(gallerySnapshot, currentAlbum.bucketId) {
        currentAlbum.bucketId?.let { gallerySnapshot.mediaByBucket[it].orEmpty() } ?: gallerySnapshot.allMedia
    }
    val selectedIndexByKey = remember(selectedKeys) {
        HashMap<String, Int>(selectedKeys.size * 2).apply {
            selectedKeys.forEachIndexed { idx, key -> put(key, idx + 1) }
        }
    }
    val selectedItems = remember(selectedKeys, gallerySnapshot, initialBySourceKey) {
        if (selectedKeys.isEmpty()) {
            emptyList()
        } else {
            val missingKeys = selectedKeys.filter { it !in initialBySourceKey }
            val resolvedFromGallery = if (missingKeys.isEmpty()) {
                emptyMap()
            } else {
                gallerySnapshot.resolveMediaByKeys(missingKeys)
            }
            selectedKeys.mapNotNull { key ->
                initialBySourceKey[key] ?: resolvedFromGallery[key]?.toPendingPreviewItem()
            }
        }
    }
    val totalSelectedImageBytes = remember(selectedItems) {
        selectedItems.filter { !it.isVideo }.sumOf { it.sizeBytes.coerceAtLeast(0L) }
    }
    val totalSelectedVideoBytes = remember(selectedItems) {
        selectedItems.filter { it.isVideo }.sumOf { it.sizeBytes.coerceAtLeast(0L) }
    }
    val totalSelectedBytes = totalSelectedImageBytes + totalSelectedVideoBytes

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        accessLevel = checkGalleryAccessLevel(context, mediaType)
        reloadTrigger++
    }

    LaunchedEffect(mediaType) {
        if (accessLevel == GalleryAccessLevel.DENIED && !hasRequestedPermission) {
            hasRequestedPermission = true
            permissionLauncher.launch(requiredGalleryPermissions(mediaType))
        }
    }

    DisposableEffect(lifecycleOwner, mediaType) {
        var skipInitialResume = true
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (skipInitialResume) {
                    skipInitialResume = false
                    return@LifecycleEventObserver
                }
                val updated = checkGalleryAccessLevel(context, mediaType)
                accessLevel = updated
                if (updated != GalleryAccessLevel.DENIED) {
                    reloadTrigger++
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(accessLevel, reloadTrigger, mediaType, allAlbumName) {
        if (accessLevel != GalleryAccessLevel.DENIED) {
            isLoading = gallerySnapshot.allMedia.isEmpty()
            if (gallerySnapshot.allMedia.isEmpty()) {
                val initialLoaded = loadLocalGalleryMedia(context, mediaType, limit = INITIAL_GALLERY_BATCH_LIMIT)
                val initialSnap = withContext(Dispatchers.Default) {
                    buildGallerySnapshot(initialLoaded, allAlbumName = allAlbumName)
                }
                gallerySnapshot = initialSnap
                isLoading = false
                if (initialLoaded.size < INITIAL_GALLERY_BATCH_LIMIT) {
                    if (selectedKeys.isNotEmpty()) {
                        val missingKeys = selectedKeys.filter { it !in initialBySourceKey }
                        val present = if (missingKeys.isEmpty()) emptyMap() else initialSnap.resolveMediaByKeys(missingKeys)
                        selectedKeys = selectedKeys.filter { it in initialBySourceKey || it in present }
                    }
                    return@LaunchedEffect
                }
            }
            val fullLoaded = loadLocalGalleryMedia(context, mediaType, limit = null)
            val fullSnap = withContext(Dispatchers.Default) {
                buildGallerySnapshot(fullLoaded, allAlbumName = allAlbumName)
            }
            gallerySnapshot = fullSnap
            if (selectedKeys.isNotEmpty()) {
                val missingKeys = selectedKeys.filter { it !in initialBySourceKey }
                val present = if (missingKeys.isEmpty()) emptyMap() else fullSnap.resolveMediaByKeys(missingKeys)
                selectedKeys = selectedKeys.filter { it in initialBySourceKey || it in present }
            }
            isLoading = false
        } else {
            gallerySnapshot = LocalGallerySnapshot(
                albums = buildAlbumsFromImages(emptyList(), allAlbumName = allAlbumName),
            )
            isLoading = false
        }
    }

    fun finishDismiss() {
        val minimizeHandler = onMinimizeWithSelected
        if (minimizeHandler != null) {
            minimizeHandler(selectedItems, sendOriginalImages, sendOriginalVideos)
        } else {
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = {
            if (showAlbumSelector) {
                showAlbumSelector = false
            } else {
                finishDismiss()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val isDark = LocalChatColors.current.isDark
        val density = LocalDensity.current
        val touchSlopPx = LocalViewConfiguration.current.touchSlop
        var rootOriginInRoot by remember { mutableStateOf(Offset.Zero) }
        var activeSwipeSendDrag by remember { mutableStateOf<ActiveSwipeSendDrag?>(null) }
        var isSwipeFlyOutActive by remember { mutableStateOf(false) }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    rootOriginInRoot = coords.positionInRoot()
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            val fullHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val navBarBottomPx = with(density) {
                WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().toPx()
            }
            val minHalfPx = with(density) { 296.dp.toPx() } + navBarBottomPx
            val maxHalfPx = (with(density) { 392.dp.toPx() } + navBarBottomPx)
                .coerceAtMost(fullHeightPx * 0.56f)
            val halfHeightPx = (fullHeightPx * 0.42f + navBarBottomPx * 0.5f).coerceIn(
                minHalfPx.coerceAtMost(maxHalfPx),
                maxHalfPx,
            )
            val sheetHeightPx = remember { Animatable(0f) }
            var hasCompletedInitialOpen by remember { mutableStateOf(false) }

            LaunchedEffect(halfHeightPx) {
                if (!hasCompletedInitialOpen && !isDismissing) {
                    sheetHeightPx.animateTo(
                        targetValue = halfHeightPx,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    )
                    hasCompletedInitialOpen = true
                } else if (sheetHeightPx.value > fullHeightPx) {
                    sheetHeightPx.snapTo(fullHeightPx)
                }
            }

            fun dismissSheet() {
                if (isDismissing) return
                isDismissing = true
                scope.launch {
                    sheetHeightPx.animateTo(0f, tween(durationMillis = 190))
                    finishDismiss()
                }
            }

            fun snapTo(detent: PickerSheetDetent) {
                when (detent) {
                    PickerSheetDetent.DISMISS -> dismissSheet()
                    PickerSheetDetent.HALF -> scope.launch {
                        sheetHeightPx.animateTo(halfHeightPx, spring(stiffness = Spring.StiffnessMediumLow))
                    }
                    PickerSheetDetent.FULL -> scope.launch {
                        sheetHeightPx.animateTo(fullHeightPx, spring(stiffness = Spring.StiffnessMediumLow))
                    }
                }
            }

            val expandThresholdPx = (halfHeightPx + fullHeightPx) * 0.5f
            val isExpanded by remember(expandThresholdPx) {
                derivedStateOf { sheetHeightPx.value > expandThresholdPx }
            }
            DialogSystemBarAppearance(
                darkStatusBar = if (isExpanded) isDark else true,
                darkNavigationBar = isDark,
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val scrimAlpha = 0.48f * (sheetHeightPx.value / halfHeightPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                        if (scrimAlpha > 0f) {
                            drawRect(Color.Black.copy(alpha = scrimAlpha))
                        }
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { dismissSheet() },
                    ),
            )

            val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val animatedStatusBarTop by animateDpAsState(
                targetValue = if (isExpanded) statusBarTop else 0.dp,
                label = "picker_status_bar_top",
            )
            val horizontalListState = rememberLazyListState()
            val verticalGridState = rememberLazyGridState()
            var verticalColumnCount by remember { mutableIntStateOf(MIN_GALLERY_COLUMNS) }
            var isPinching by remember { mutableStateOf(false) }
            var showZoomPill by remember { mutableStateOf(false) }
            var contentTopInSheetPx by remember { mutableFloatStateOf(0f) }

            LaunchedEffect(verticalColumnCount, isPinching) {
                if (isPinching) {
                    showZoomPill = true
                } else if (showZoomPill) {
                    delay(800L)
                    showZoomPill = false
                }
            }

            val nestedScrollConnection = remember(halfHeightPx, fullHeightPx) {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        if (isDismissing || showAlbumSelector) return Offset.Zero
                        val deltaY = available.y
                        val current = sheetHeightPx.value
                        if (deltaY < 0f && current < fullHeightPx - 0.5f) {
                            val next = (current - deltaY).coerceIn(0f, fullHeightPx)
                            val consumedY = current - next
                            scope.launch { sheetHeightPx.snapTo(next) }
                            return Offset(0f, consumedY)
                        }
                        val atTop = if (isExpanded) {
                            verticalGridState.firstVisibleItemIndex == 0 && verticalGridState.firstVisibleItemScrollOffset == 0
                        } else {
                            true
                        }
                        if (deltaY > 0f && atTop) {
                            val next = (current - deltaY).coerceIn(0f, fullHeightPx)
                            val consumedY = current - next
                            scope.launch { sheetHeightPx.snapTo(next) }
                            return Offset(0f, consumedY)
                        }
                        return Offset.Zero
                    }

                    override suspend fun onPreFling(available: Velocity): Velocity {
                        if (isDismissing || showAlbumSelector) return Velocity.Zero
                        val current = sheetHeightPx.value
                        val betweenDetents = current > 1f &&
                            abs(current - halfHeightPx) > 2f &&
                            abs(current - fullHeightPx) > 2f
                        val atTop = if (isExpanded) {
                            verticalGridState.firstVisibleItemIndex == 0 && verticalGridState.firstVisibleItemScrollOffset == 0
                        } else {
                            true
                        }
                        val shouldIntercept = betweenDetents ||
                            (available.y < -600f && current < fullHeightPx - 2f) ||
                            (available.y > 600f && atTop)
                        if (shouldIntercept) {
                            snapTo(
                                resolveSheetSnapTarget(
                                    currentHeightPx = current,
                                    halfHeightPx = halfHeightPx,
                                    fullHeightPx = fullHeightPx,
                                    velocityY = available.y,
                                ),
                            )
                            return available
                        }
                        return Velocity.Zero
                    }
                }
            }

            val fullHeightDp = with(density) { fullHeightPx.toDp() }
            val surfaceColor = MiuixTheme.colorScheme.surface
            val maxCornerPx = with(density) { 24.dp.toPx() }
            var bottomBarHeightPx by remember { mutableIntStateOf(0) }
            val bottomBarHeightDp = with(density) { bottomBarHeightPx.toDp() }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(fullHeightDp)
                    .offset {
                        IntOffset(0, (fullHeightPx - sheetHeightPx.value).roundToInt().coerceAtLeast(0))
                    }
                    .graphicsLayer {
                        val fraction = ((sheetHeightPx.value - halfHeightPx) / (fullHeightPx - halfHeightPx).coerceAtLeast(1f))
                            .coerceIn(0f, 1f)
                        shape = when {
                            fraction <= 0.001f -> PickerSheetMaxCornerShape
                            fraction >= 0.999f -> RectangleShape
                            else -> {
                                val radiusPx = maxCornerPx * (1f - fraction)
                                RoundedCornerShape(topStart = radiusPx, topEnd = radiusPx)
                            }
                        }
                        clip = true
                    }
                    .background(surfaceColor)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .padding(top = animatedStatusBarTop),
            ) {
                // Drag handle + header bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .draggable(
                            orientation = Orientation.Vertical,
                            state = rememberDraggableState { delta ->
                                if (isDismissing) return@rememberDraggableState
                                val next = (sheetHeightPx.value - delta).coerceIn(0f, fullHeightPx)
                                scope.launch { sheetHeightPx.snapTo(next) }
                            },
                            onDragStopped = { velocity ->
                                snapTo(
                                    resolveSheetSnapTarget(
                                        currentHeightPx = sheetHeightPx.value,
                                        halfHeightPx = halfHeightPx,
                                        fullHeightPx = fullHeightPx,
                                        velocityY = velocity,
                                    ),
                                )
                            },
                        ),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                snapTo(if (isExpanded) PickerSheetDetent.HALF else PickerSheetDetent.FULL)
                            }
                            .padding(top = 10.dp, bottom = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(38.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.35f)),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .padding(horizontal = 8.dp),
                    ) {
                        if (onMinimizeWithSelected != null && selectedItems.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .height(32.dp)
                                    .clip(CircleShape)
                                    .background(MiuixTheme.colorScheme.surfaceContainer)
                                    .clickable { dismissSheet() }
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "⌄ 收起",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        } else {
                            IconButton(
                                onClick = { dismissSheet() },
                                modifier = Modifier.align(Alignment.CenterStart),
                            ) {
                                Icon(
                                    imageVector = MiuixIcons.Close,
                                    contentDescription = "关闭",
                                    tint = MiuixTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 76.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                modifier = Modifier
                                    .height(34.dp)
                                    .clip(CircleShape)
                                    .background(MiuixTheme.colorScheme.surfaceContainer)
                                    .clickable(enabled = accessLevel != GalleryAccessLevel.DENIED) {
                                        showAlbumSelector = !showAlbumSelector
                                    }
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = currentAlbum.name,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (accessLevel != GalleryAccessLevel.DENIED) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (showAlbumSelector) "▴" else "▾",
                                        fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .height(32.dp)
                                .clip(CircleShape)
                                .background(MiuixTheme.colorScheme.surfaceContainer)
                                .clickable {
                                    snapTo(if (isExpanded) PickerSheetDetent.HALF else PickerSheetDetent.FULL)
                                }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (isExpanded) "半屏" else "全屏",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }

                if (accessLevel == GalleryAccessLevel.LIMITED) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MiuixTheme.colorScheme.surfaceContainer)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = when (mediaType) {
                                PickerMediaType.ALL -> "当前仅可访问已选照片或视频"
                                PickerMediaType.IMAGES -> "当前仅可访问已选照片"
                                PickerMediaType.VIDEOS -> "当前仅可访问已选视频"
                            },
                            fontSize = 12.5.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "管理权限",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { permissionLauncher.launch(requiredGalleryPermissions(mediaType)) }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                // Content body: permission empty state, album overlay, half-screen single-row list, or full-screen pinch-zoom vertical grid
                val minVisibleContentPx = with(density) { 120.dp.toPx() }
                val estimatedHeaderHeightDp = if (accessLevel == GalleryAccessLevel.LIMITED) 102.dp else 66.dp
                val effectiveContentTopPx = if (contentTopInSheetPx > 0f) {
                    contentTopInSheetPx
                } else {
                    with(density) { estimatedHeaderHeightDp.toPx() }
                }
                val effectiveBottomBarPx = if (bottomBarHeightPx > 0) {
                    bottomBarHeightPx.toFloat()
                } else {
                    with(density) { 57.dp.toPx() } + navBarBottomPx
                }
                val stripHeightDp by remember(
                    halfHeightPx,
                    effectiveContentTopPx,
                    effectiveBottomBarPx,
                    minVisibleContentPx,
                    density,
                ) {
                    derivedStateOf {
                        val visiblePx = computePickerVisibleContentHeightPx(
                            sheetHeightPx = sheetHeightPx.value,
                            halfHeightPx = halfHeightPx,
                            contentTopInSheetPx = effectiveContentTopPx,
                            bottomBarHeightPx = effectiveBottomBarPx,
                            minVisibleContentPx = minVisibleContentPx,
                        )
                        with(density) { visiblePx.toDp() }.coerceAtMost(240.dp)
                    }
                }
                val takePhotoHandler = if (mediaType != PickerMediaType.VIDEOS && selectedBucketId == null) {
                    onTakePhoto?.let { handler ->
                        { handler(selectedItems, sendOriginalImages, sendOriginalVideos) }
                    }
                } else {
                    null
                }
                val currentColumnsState = rememberUpdatedState(verticalColumnCount)
                val maxLimitToastText = when (mediaType) {
                    PickerMediaType.ALL -> "最多选择 $maxItems 项媒体"
                    PickerMediaType.IMAGES -> "最多选择 $maxItems 张图片"
                    PickerMediaType.VIDEOS -> "最多选择 $maxItems 个视频"
                }
                val currentSelectedKeysState by rememberUpdatedState(selectedKeys)
                val currentMaxItems by rememberUpdatedState(maxItems)
                val currentLimitToast by rememberUpdatedState(maxLimitToastText)
                val onToggleSelectKey: (String) -> Unit = remember(context) {
                    { targetKey ->
                        val currentKeys = currentSelectedKeysState
                        val updated = toggleMediaSelection(
                            selectedKeys = currentKeys,
                            targetKey = targetKey,
                            maxItems = currentMaxItems,
                        )
                        if (updated.size == currentKeys.size && targetKey !in currentKeys) {
                            Toast.makeText(
                                context,
                                currentLimitToast,
                                Toast.LENGTH_SHORT,
                            ).show()
                        } else {
                            selectedKeys = updated
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .onGloballyPositioned { coords ->
                            val y = coords.positionInParent().y
                            if (abs(contentTopInSheetPx - y) > 0.5f) {
                                contentTopInSheetPx = y
                            }
                        }
                        .nestedScroll(nestedScrollConnection),
                ) {
                    when {
                        accessLevel == GalleryAccessLevel.DENIED -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    imageVector = MiuixIcons.Image,
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier.size(40.dp),
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = when (mediaType) {
                                        PickerMediaType.ALL -> "需要相册与视频访问权限以在应用内快速选图或视频"
                                        PickerMediaType.IMAGES -> "需要相册访问权限以在应用内快速选图"
                                        PickerMediaType.VIDEOS -> "需要视频访问权限以在应用内快速选视频"
                                    },
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    TextButton(
                                        text = "授予${if (isVideoMode) "视频" else "相册"}权限",
                                        onClick = {
                                            if (hasRequestedPermission) {
                                                val intent = Intent(
                                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                    Uri.fromParts("package", context.packageName, null),
                                                )
                                                runCatching { context.startActivity(intent) }
                                            } else {
                                                hasRequestedPermission = true
                                                permissionLauncher.launch(requiredGalleryPermissions(mediaType))
                                            }
                                        },
                                    )
                                    TextButton(
                                        text = "使用系统选择器",
                                        onClick = onFallbackSystemPicker,
                                    )
                                }
                            }
                        }

                        isLoading && allImages.isEmpty() -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "正在加载${if (isVideoMode) "视频" else "媒体"}…",
                                    fontSize = 13.5.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }

                        visibleImages.isEmpty() && takePhotoHandler == null -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = when (mediaType) {
                                        PickerMediaType.ALL -> "当前相册暂无照片或视频"
                                        PickerMediaType.IMAGES -> "当前相册暂无图片"
                                        PickerMediaType.VIDEOS -> "当前相册暂无视频"
                                    },
                                    fontSize = 13.5.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }

                        !isExpanded -> {
                            val swipeTriggerPx = with(density) { SwipeUpSendDefaults.TRIGGER_THRESHOLD_DP.dp.toPx() }
                            val swipeMaxLiftPx = with(density) { SwipeUpSendDefaults.MAX_LIFT_DP.dp.toPx() }
                            val swipeFlyOutPx = with(density) { 120.dp.toPx() }
                            val latestOnQuickSend by rememberUpdatedState(onQuickSendItem)
                            val latestSendOrigImg by rememberUpdatedState(sendOriginalImages)
                            val latestSendOrigVid by rememberUpdatedState(sendOriginalVideos)
                            val latestRootOrigin by rememberUpdatedState(rootOriginInRoot)
                            val latestSelectedKeys by rememberUpdatedState(selectedKeys)

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(stripHeightDp)
                                    .align(Alignment.TopStart),
                            ) {
                                LazyRow(
                                    state = horizontalListState,
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .horizontalScrollbar(horizontalListState, compact = true),
                                ) {
                                    if (takePhotoHandler != null) {
                                        item(key = "camera_tile", contentType = "camera_tile") {
                                            CameraGridTile(
                                                onClick = takePhotoHandler,
                                                columnCount = MIN_GALLERY_COLUMNS,
                                                modifier = Modifier
                                                    .fillMaxHeight()
                                                    .aspectRatio(0.9f)
                                                    .clip(PickerTileCornerShape),
                                            )
                                        }
                                    }

                                    items(
                                        items = visibleImages,
                                        key = { it.uriString },
                                        contentType = { if (it.isVideo) "gallery_video" else "gallery_image" },
                                    ) { image ->
                                        val selectionNumber = selectedIndexByKey[image.uriString]
                                        val isBeingDraggedOut = activeSwipeSendDrag?.image?.uriString == image.uriString
                                        var tileOriginInRoot by remember(image.uriString) { mutableStateOf(Offset.Zero) }
                                        var tileSizePx by remember(image.uriString) { mutableStateOf(IntSize.Zero) }
                                        val swipeModifier = if (enableSwipeUpSend && onQuickSendItem != null) {
                                            Modifier.pointerInput(image.uriString, enableSwipeUpSend) {
                                                awaitEachGesture {
                                                    val down = awaitFirstDown(requireUnconsumed = false)
                                                    if (isSwipeFlyOutActive) return@awaitEachGesture
                                                    var locked = false
                                                    var totalDx = 0f
                                                    var totalDy = 0f
                                                    var currentOffsetY = 0f
                                                    var lastTriggered = false
                                                    val velocityTracker = VelocityTracker()
                                                    velocityTracker.addPosition(down.uptimeMillis, down.position)
                                                    var prevPos = down.position

                                                    try {
                                                        while (true) {
                                                            val event = awaitPointerEvent(PointerEventPass.Main)
                                                            val pressedCount = event.changes.count { it.pressed }
                                                            if (pressedCount > 1) {
                                                                break
                                                            }
                                                            val change = event.changes.firstOrNull { it.id == down.id }
                                                                ?: event.changes.firstOrNull()
                                                                ?: break
                                                            if (!change.pressed) {
                                                                if (locked) {
                                                                    change.consume()
                                                                    val velocityY = velocityTracker.calculateVelocity().y
                                                                    val finalTriggered = shouldTriggerSwipeUpSend(
                                                                        liftOffsetPx = currentOffsetY,
                                                                        triggerThresholdPx = swipeTriggerPx,
                                                                        velocityYPxPerSec = velocityY,
                                                                    )
                                                                    val quickSend = latestOnQuickSend
                                                                    if (finalTriggered && quickSend != null) {
                                                                        val flyStart = ActiveSwipeSendDrag(
                                                                            image = image,
                                                                            originInContainer = tileOriginInRoot - latestRootOrigin,
                                                                            tileSizePx = tileSizePx,
                                                                            offsetYPx = currentOffsetY,
                                                                            isTriggered = true,
                                                                        )
                                                                        selectedKeys = latestSelectedKeys.filterNot { it == image.uriString }
                                                                        isSwipeFlyOutActive = true
                                                                        activeSwipeSendDrag = flyStart
                                                                        val sendOrig = if (image.isVideo) {
                                                                            latestSendOrigVid
                                                                        } else {
                                                                            latestSendOrigImg
                                                                        }
                                                                        scope.launch {
                                                                            try {
                                                                                val flyAnim = Animatable(flyStart.offsetYPx)
                                                                                flyAnim.animateTo(
                                                                                    targetValue = flyStart.offsetYPx - swipeFlyOutPx,
                                                                                    animationSpec = tween(durationMillis = 150),
                                                                                ) {
                                                                                    activeSwipeSendDrag = flyStart.copy(offsetYPx = value)
                                                                                }
                                                                                quickSend(image.toPendingPreviewItem(), sendOrig)
                                                                            } finally {
                                                                                activeSwipeSendDrag = null
                                                                                isSwipeFlyOutActive = false
                                                                            }
                                                                        }
                                                                    } else {
                                                                        activeSwipeSendDrag = null
                                                                    }
                                                                }
                                                                break
                                                            }

                                                            val delta = change.position - prevPos
                                                            prevPos = change.position
                                                            totalDx += delta.x
                                                            totalDy += delta.y
                                                            velocityTracker.addPosition(change.uptimeMillis, change.position)

                                                            if (!locked) {
                                                                if (shouldAbortSwipeUpSend(totalDx, totalDy, touchSlopPx)) {
                                                                    break
                                                                }
                                                                if (shouldLockSwipeUpSend(totalDx, totalDy, touchSlopPx)) {
                                                                    locked = true
                                                                }
                                                            }
                                                            if (locked) {
                                                                change.consume()
                                                                currentOffsetY = computeSwipeUpLiftOffsetPx(totalDy, swipeMaxLiftPx)
                                                                val triggered = shouldTriggerSwipeUpSend(
                                                                    liftOffsetPx = currentOffsetY,
                                                                    triggerThresholdPx = swipeTriggerPx,
                                                                )
                                                                if (triggered && !lastTriggered) {
                                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                }
                                                                lastTriggered = triggered
                                                                activeSwipeSendDrag = ActiveSwipeSendDrag(
                                                                    image = image,
                                                                    originInContainer = tileOriginInRoot - latestRootOrigin,
                                                                    tileSizePx = tileSizePx,
                                                                    offsetYPx = currentOffsetY,
                                                                    isTriggered = triggered,
                                                                )
                                                            }
                                                        }
                                                    } finally {
                                                        if (locked && !isSwipeFlyOutActive) {
                                                            activeSwipeSendDrag = null
                                                        }
                                                    }
                                                }
                                            }
                                        } else {
                                            Modifier
                                        }

                                        GalleryImageTile(
                                            image = image,
                                            selectionNumber = selectionNumber,
                                            columnCount = MIN_GALLERY_COLUMNS,
                                            cornerShape = PickerTileCornerShape,
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .aspectRatio(0.9f)
                                                .clip(PickerTileCornerShape)
                                                .alpha(if (isBeingDraggedOut) 0.22f else 1f)
                                                .onGloballyPositioned { coords ->
                                                    tileOriginInRoot = coords.positionInRoot()
                                                    tileSizePx = coords.size
                                                },
                                            innerGestureModifier = swipeModifier,
                                            onSelectKey = onToggleSelectKey,
                                        )
                                    }
                                }
                            }
                        }

                        else -> {
                            val gridSpacing = when {
                                verticalColumnCount >= 24 -> 0.5.dp
                                verticalColumnCount >= 16 -> 1.dp
                                else -> 2.dp
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(Unit) {
                                        awaitEachGesture {
                                            awaitFirstDown(requireUnconsumed = false)
                                            var pinching = false
                                            var startCols = currentColumnsState.value
                                            var cumulativeZoom = 1f
                                            do {
                                                val event = awaitPointerEvent()
                                                val pressedCount = event.changes.count { it.pressed }
                                                if (pressedCount >= 2) {
                                                    if (!pinching) {
                                                        pinching = true
                                                        isPinching = true
                                                        startCols = currentColumnsState.value
                                                        cumulativeZoom = 1f
                                                    }
                                                    val zoom = event.calculateZoom()
                                                    if (zoom.isFinite() && zoom > 0f) {
                                                        cumulativeZoom *= zoom
                                                        val nextCols = computePinchedColumnCount(
                                                            startColumns = startCols,
                                                            cumulativeZoom = cumulativeZoom,
                                                        )
                                                        if (nextCols != verticalColumnCount) {
                                                            verticalColumnCount = nextCols
                                                        }
                                                    }
                                                    event.changes.forEach { it.consume() }
                                                } else if (pinching) {
                                                    break
                                                }
                                            } while (event.changes.any { it.pressed })
                                            if (pinching) {
                                                isPinching = false
                                            }
                                        }
                                    },
                            ) {
                                GalleryFastScrollContainer(
                                    gridState = verticalGridState,
                                    mediaItems = visibleImages,
                                    columnCount = verticalColumnCount,
                                    hasCameraTile = takePhotoHandler != null,
                                    bottomInsetDp = bottomBarHeightDp,
                                    isPinching = isPinching,
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    LazyVerticalGrid(
                                        columns = GridCells.Fixed(verticalColumnCount),
                                        state = verticalGridState,
                                        contentPadding = PaddingValues(
                                            start = gridSpacing,
                                            top = gridSpacing,
                                            end = gridSpacing,
                                            bottom = bottomBarHeightDp + gridSpacing,
                                        ),
                                        horizontalArrangement = Arrangement.spacedBy(gridSpacing),
                                        verticalArrangement = Arrangement.spacedBy(gridSpacing),
                                        modifier = Modifier.fillMaxSize(),
                                    ) {
                                        if (takePhotoHandler != null) {
                                            item(key = "camera_tile", contentType = "camera_tile") {
                                                CameraGridTile(
                                                    onClick = takePhotoHandler,
                                                    columnCount = verticalColumnCount,
                                                    modifier = Modifier.aspectRatio(1f),
                                                )
                                            }
                                        }

                                        items(
                                            items = visibleImages,
                                            key = { it.uriString },
                                            contentType = { if (it.isVideo) "gallery_video" else "gallery_image" },
                                        ) { image ->
                                            val selectionNumber = selectedIndexByKey[image.uriString]
                                            GalleryImageTile(
                                                image = image,
                                                selectionNumber = selectionNumber,
                                                columnCount = verticalColumnCount,
                                                modifier = Modifier.aspectRatio(1f),
                                                onSelectKey = onToggleSelectKey,
                                            )
                                        }
                                    }
                                }

                                androidx.compose.animation.AnimatedVisibility(
                                    visible = showZoomPill,
                                    enter = fadeIn(tween(120)),
                                    exit = fadeOut(tween(220)),
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = 10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.72f))
                                            .padding(horizontal = 12.dp, vertical = 5.dp),
                                    ) {
                                        Text(
                                            text = "每行 $verticalColumnCount 列",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = Color.White,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = showAlbumSelector,
                        enter = fadeIn(tween(150)),
                        exit = fadeOut(tween(150)),
                    ) {
                        val albumListState = rememberLazyListState()
                        val albumCoverPx = with(density) { 48.dp.roundToPx().coerceIn(64, 200) }
                        LazyColumn(
                            state = albumListState,
                            contentPadding = PaddingValues(bottom = bottomBarHeightDp),
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MiuixTheme.colorScheme.surface)
                                .verticalScrollbar(albumListState),
                        ) {
                            items(
                                items = albums,
                                key = { it.bucketId ?: Long.MIN_VALUE },
                                contentType = { "album_row" },
                            ) { album ->
                                val isSelected = album.bucketId == currentAlbum.bucketId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedBucketId = album.bucketId
                                            showAlbumSelector = false
                                            scope.launch {
                                                horizontalListState.scrollToItem(0)
                                                verticalGridState.scrollToItem(0)
                                            }
                                        }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(PickerAlbumCoverShape)
                                            .background(MiuixTheme.colorScheme.surfaceContainer),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        val cover = album.coverUri
                                        if (cover != null) {
                                            val coverRequest = remember(context, cover, album.coverIsVideo, albumCoverPx) {
                                                val coverData: Any = if (album.coverIsVideo) {
                                                    LocalVideoThumbnail(cover)
                                                } else {
                                                    cover
                                                }
                                                ImageRequest.Builder(context)
                                                    .data(coverData)
                                                    .size(albumCoverPx, albumCoverPx)
                                                    .scale(Scale.FILL)
                                                    .precision(Precision.INEXACT)
                                                    .crossfade(false)
                                                    .build()
                                            }
                                            AsyncImage(
                                                model = coverRequest,
                                                contentDescription = album.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            Icon(
                                                imageVector = MiuixIcons.Image,
                                                contentDescription = null,
                                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = album.name,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MiuixTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val albumSubtitle = if (album.relativePath.isNotBlank()) {
                                            "${album.count} $albumCountUnit · ${album.relativePath}"
                                        } else {
                                            "${album.count} $albumCountUnit"
                                        }
                                        Text(
                                            text = albumSubtitle,
                                            fontSize = 12.sp,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            imageVector = MiuixIcons.Ok,
                                            contentDescription = "已选中",
                                            tint = MiuixTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 76.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Bottom action bar
            val hasImagesSelected = selectedItems.any { !it.isVideo }
            val hasVideosSelected = selectedItems.any { it.isVideo }
            val originalLabel: String
            val originalChecked: Boolean
            val originalBytes: Long
            val onToggleOriginal: () -> Unit
            if (isAllMediaMode && hasImagesSelected && hasVideosSelected) {
                originalLabel = "原图/视频"
                originalChecked = sendOriginalImages && sendOriginalVideos
                originalBytes = totalSelectedBytes
                onToggleOriginal = {
                    val next = !(sendOriginalImages && sendOriginalVideos)
                    sendOriginalImages = next
                    sendOriginalVideos = next
                }
            } else if (isVideoMode || (hasVideosSelected && !hasImagesSelected)) {
                originalLabel = "原视频"
                originalChecked = sendOriginalVideos
                originalBytes = totalSelectedVideoBytes
                onToggleOriginal = { sendOriginalVideos = !sendOriginalVideos }
            } else {
                originalLabel = "原图"
                originalChecked = sendOriginalImages
                originalBytes = totalSelectedImageBytes
                onToggleOriginal = { sendOriginalImages = !sendOriginalImages }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .graphicsLayer {
                        translationY = (halfHeightPx - sheetHeightPx.value).coerceAtLeast(0f)
                    }
                    .onSizeChanged { size ->
                        if (bottomBarHeightPx != size.height) {
                            bottomBarHeightPx = size.height
                        }
                    }
                    .background(surfaceColor)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .navigationBarsPadding(),
            ) {
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Row(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(CircleShape)
                                .background(
                                    if (originalChecked) {
                                        MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    } else {
                                        MiuixTheme.colorScheme.surfaceContainer
                                    },
                                )
                                .clickable(onClick = onToggleOriginal)
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = 1.5.dp,
                                        color = if (originalChecked) {
                                            MiuixTheme.colorScheme.primary
                                        } else {
                                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                                        },
                                        shape = CircleShape,
                                    )
                                    .background(
                                        if (originalChecked) MiuixTheme.colorScheme.primary else Color.Transparent,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (originalChecked) {
                                    Text(
                                        text = "✓",
                                        fontSize = 10.sp,
                                        lineHeight = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MiuixTheme.colorScheme.onPrimary,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            val sizeSuffix = if (originalChecked && originalBytes > 0L) {
                                " · ${formatStorageSize(originalBytes)}"
                            } else {
                                ""
                            }
                            Text(
                                text = "$originalLabel$sizeSuffix",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (originalChecked) {
                                    MiuixTheme.colorScheme.primary
                                } else {
                                    MiuixTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (showPreviewAndEdit && onEditSelected != null && hasImagesSelected) {
                            Box(
                                modifier = Modifier
                                    .height(36.dp)
                                    .clip(CircleShape)
                                    .background(MiuixTheme.colorScheme.surfaceContainer)
                                    .clickable {
                                        onEditSelected(
                                            selectedItems,
                                            sendOriginalImages,
                                            sendOriginalVideos,
                                        )
                                    }
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "编辑",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }

                        if (showPreviewAndEdit && onPreviewSelected != null && selectedItems.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .height(36.dp)
                                    .clip(CircleShape)
                                    .background(MiuixTheme.colorScheme.surfaceContainer)
                                    .clickable {
                                        onPreviewSelected(
                                            selectedItems,
                                            sendOriginalImages,
                                            sendOriginalVideos,
                                        )
                                    }
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "预览",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }

                        val sendEnabled = selectedItems.isNotEmpty()
                        Box(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(CircleShape)
                                .background(
                                    if (sendEnabled) {
                                        MiuixTheme.colorScheme.primary
                                    } else {
                                        MiuixTheme.colorScheme.surfaceContainer
                                    },
                                )
                                .clickable(enabled = sendEnabled) {
                                    onSendSelected(
                                        selectedItems,
                                        sendOriginalImages,
                                        sendOriginalVideos,
                                    )
                                }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (selectedItems.isNotEmpty()) {
                                    "$confirmButtonLabel (${selectedItems.size})"
                                } else {
                                    confirmButtonLabel
                                },
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (sendEnabled) {
                                    MiuixTheme.colorScheme.onPrimary
                                } else {
                                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                                },
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }

            // Floating unclipped swipe-up-to-send card overlay
            activeSwipeSendDrag?.let { drag ->
                if (drag.tileSizePx.width > 0 && drag.tileSizePx.height > 0) {
                    val cardWidthDp = with(density) { drag.tileSizePx.width.toDp() }
                    val cardHeightDp = with(density) { drag.tileSizePx.height.toDp() }
                    val cardShape = PickerDragCardShape
                    val dragRequest = remember(context, drag.image.uriString, drag.image.isVideo) {
                        val modelData: Any = if (drag.image.isVideo) {
                            LocalVideoThumbnail(drag.image.uri)
                        } else {
                            drag.image.uri
                        }
                        ImageRequest.Builder(context)
                            .data(modelData)
                            .size(360, 360)
                            .scale(Scale.FILL)
                            .precision(Precision.INEXACT)
                            .crossfade(false)
                            .build()
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset {
                                IntOffset(
                                    x = drag.originInContainer.x.roundToInt(),
                                    y = (drag.originInContainer.y + drag.offsetYPx).roundToInt(),
                                )
                            }
                            .size(width = cardWidthDp, height = cardHeightDp)
                            .graphicsLayer {
                                scaleX = 1.04f
                                scaleY = 1.04f
                            }
                            .clip(cardShape)
                            .border(
                                width = 2.dp,
                                color = if (drag.isTriggered) {
                                    MiuixTheme.colorScheme.primary
                                } else {
                                    Color.White.copy(alpha = 0.78f)
                                },
                                shape = cardShape,
                            )
                            .background(MiuixTheme.colorScheme.surfaceContainer),
                    ) {
                        AsyncImage(
                            model = dragRequest,
                            contentDescription = drag.image.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (drag.isTriggered) {
                                        MiuixTheme.colorScheme.primary
                                    } else {
                                        Color.Black.copy(alpha = 0.72f)
                                    },
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = if (drag.isTriggered) "↑ 松开发送" else "↑ 上滑发送",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (drag.isTriggered) {
                                    MiuixTheme.colorScheme.onPrimary
                                } else {
                                    Color.White
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraGridTile(
    onClick: () -> Unit,
    columnCount: Int = MIN_GALLERY_COLUMNS,
    modifier: Modifier = Modifier,
) {
    val tint = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val iconSize = when {
        columnCount <= 6 -> 28.dp
        columnCount <= 12 -> 18.dp
        else -> 12.dp
    }
    Box(
        modifier = modifier
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(
                modifier = Modifier
                    .size(iconSize)
                    .drawWithCache {
                        val stroke = Stroke(width = if (columnCount <= 12) 2.dp.toPx() else 1.dp.toPx())
                        val bodyTopLeft = Offset(size.width * 0.1f, size.height * 0.25f)
                        val bodySize = Size(size.width * 0.8f, size.height * 0.6f)
                        val bodyCorner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        val topTopLeft = Offset(size.width * 0.34f, size.height * 0.13f)
                        val topSize = Size(size.width * 0.32f, size.height * 0.12f)
                        val topCorner = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                        val lensRadius = size.minDimension * 0.17f
                        val lensCenter = Offset(size.width * 0.5f, size.height * 0.55f)
                        onDrawBehind {
                            drawRoundRect(
                                color = tint,
                                topLeft = bodyTopLeft,
                                size = bodySize,
                                cornerRadius = bodyCorner,
                                style = stroke,
                            )
                            drawRoundRect(
                                color = tint,
                                topLeft = topTopLeft,
                                size = topSize,
                                cornerRadius = topCorner,
                                style = stroke,
                            )
                            drawCircle(
                                color = tint,
                                radius = lensRadius,
                                center = lensCenter,
                                style = stroke,
                            )
                        }
                    },
            )
            if (columnCount <= 6) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "拍照",
                    fontSize = 12.sp,
                    color = tint,
                )
            }
        }
    }
}

@Composable
private fun GalleryImageTile(
    image: LocalGalleryImage,
    selectionNumber: Int?,
    columnCount: Int = MIN_GALLERY_COLUMNS,
    cornerShape: RoundedCornerShape = PickerTileSquareShape,
    modifier: Modifier = Modifier,
    innerGestureModifier: Modifier = Modifier,
    onSelectKey: (String) -> Unit,
) {
    val context = LocalContext.current
    val isSelected = selectionNumber != null
    val primaryColor = MiuixTheme.colorScheme.primary
    val decodeSizePx = when {
        columnCount <= 6 -> 300
        columnCount <= 12 -> 160
        columnCount <= 20 -> 96
        else -> 64
    }
    val imageRequest = remember(context, image.uriString, image.isVideo, decodeSizePx) {
        val modelData: Any = if (image.isVideo) {
            LocalVideoThumbnail(image.uri)
        } else {
            image.uri
        }
        ImageRequest.Builder(context)
            .data(modelData)
            .size(decodeSizePx, decodeSizePx)
            .scale(Scale.FILL)
            .precision(Precision.INEXACT)
            .crossfade(false)
            .build()
    }
    val onTileClick = remember(image.uriString, onSelectKey) {
        { onSelectKey(image.uriString) }
    }

    Box(
        modifier = modifier
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .then(
                if (isSelected) {
                    Modifier.border(
                        width = if (columnCount > 12) 1.5.dp else 2.dp,
                        color = primaryColor,
                        shape = cornerShape,
                    )
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onTileClick)
            .then(innerGestureModifier),
    ) {
        AsyncImage(
            model = imageRequest,
            contentDescription = image.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        if (isSelected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (columnCount > 12) {
                            primaryColor.copy(alpha = 0.28f)
                        } else {
                            Color.Black.copy(alpha = 0.22f)
                        },
                    ),
            )
        }

        if (columnCount <= 6) {
            if (image.isVideo && image.durationMs > 0L) {
                val formattedDuration = remember(image.durationMs) { formatVideoDuration(image.durationMs) }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(4.dp)
                        .clip(PickerBadgeShape)
                        .background(Color.Black.copy(alpha = 0.58f))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = formattedDuration,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            } else if (!image.isVideo && image.mimeType.equals("image/gif", ignoreCase = true)) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(4.dp)
                        .clip(PickerBadgeShape)
                        .background(Color.Black.copy(alpha = 0.56f))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = "GIF",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        }

        if (columnCount <= 12) {
            val badgeSize = if (columnCount <= 6) 22.dp else 14.dp
            val badgePadding = if (columnCount <= 6) 5.dp else 2.dp
            val badgeBorder = if (columnCount <= 6) 1.5.dp else 1.dp
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(badgePadding)
                    .size(badgeSize)
                    .clip(CircleShape)
                    .background(
                        if (isSelected) primaryColor else Color.Black.copy(alpha = 0.36f),
                    )
                    .border(
                        width = badgeBorder,
                        color = if (isSelected) primaryColor else Color.White.copy(alpha = 0.9f),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selectionNumber != null) {
                    Text(
                        text = selectionNumber.toString(),
                        fontSize = if (columnCount <= 6) 11.5.sp else 8.5.sp,
                        lineHeight = if (columnCount <= 6) 12.sp else 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = MiuixTheme.colorScheme.onPrimary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

private const val GALLERY_SCROLLBAR_STATE_HIDDEN = -1L
private const val GALLERY_SCROLLBAR_STATE_ACTIVE = -2L
private const val GALLERY_SCROLLBAR_HIDE_DELAY_MS = 1100L

private data class GalleryScrollbarMetrics(
    val canScroll: Boolean,
    val scrollProgress: Float,
    val viewportHeightPx: Float,
    val contentViewportHeightPx: Float,
    val contentHeightPx: Float,
    val avgRowHeightPx: Float,
    val totalGridItems: Int,
)

private data class GalleryThumbLayout(
    val trackTopPx: Float,
    val trackBottomPx: Float,
    val trackLengthPx: Float,
    val thumbTopPx: Float,
    val thumbLengthPx: Float,
)

@Composable
private fun GalleryFastScrollContainer(
    gridState: LazyGridState,
    mediaItems: List<LocalGalleryImage>,
    columnCount: Int,
    hasCameraTile: Boolean,
    bottomInsetDp: Dp,
    isPinching: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val touchSlopPx = LocalViewConfiguration.current.touchSlop
    val scope = rememberCoroutineScope()
    val cameraItemCount = if (hasCameraTile) 1 else 0

    val containerSizeState = remember { mutableStateOf(IntSize.Zero) }
    val isDraggingState = remember { mutableStateOf(false) }
    val dragProgressState = remember { mutableFloatStateOf(0f) }

    val overlayAlpha = remember(gridState) { Animatable(0f) }
    val rowMaxSizes = remember(gridState) { SparseIntArray() }

    val topInsetPx = with(density) { 8.dp.toPx() }
    val bottomPaddingPx = with(density) { (bottomInsetDp + 12.dp).toPx() }
    val minThumbLengthPx = with(density) { 44.dp.toPx() }
    val touchWidthPx = with(density) { 40.dp.toPx() }
    val thumbHitExtraPx = with(density) { 16.dp.toPx() }

    val latestTopInsetPx = rememberUpdatedState(topInsetPx)
    val latestBottomPaddingPx = rememberUpdatedState(bottomPaddingPx)
    val latestMinThumbLengthPx = rememberUpdatedState(minThumbLengthPx)
    val latestMediaItems = rememberUpdatedState(mediaItems)
    val latestColumnCount = rememberUpdatedState(columnCount)
    val latestCameraItemCount = rememberUpdatedState(cameraItemCount)
    val latestIsPinching = rememberUpdatedState(isPinching)

    val metricsState = remember(gridState) {
        derivedStateOf {
            val activeColumns = latestColumnCount.value
            val info = gridState.layoutInfo
            val visibleItems = info.visibleItemsInfo
            val totalItems = info.totalItemsCount
            val viewportHeight = info.viewportSize.height.toFloat()
            val contentViewportHeight = (info.viewportSize.height - info.beforeContentPadding - info.afterContentPadding)
                .coerceAtLeast(0)
                .toFloat()
            val canScroll = (gridState.canScrollForward || gridState.canScrollBackward) &&
                totalItems > 0 &&
                visibleItems.isNotEmpty() &&
                viewportHeight > 0f
            if (!canScroll) {
                return@derivedStateOf GalleryScrollbarMetrics(
                    canScroll = false,
                    scrollProgress = 0f,
                    viewportHeightPx = viewportHeight,
                    contentViewportHeightPx = contentViewportHeight,
                    contentHeightPx = viewportHeight,
                    avgRowHeightPx = 0f,
                    totalGridItems = totalItems,
                )
            }
            rowMaxSizes.clear()
            for (i in visibleItems.indices) {
                val item = visibleItems[i]
                val row = item.row
                val h = item.size.height
                val existingIdx = rowMaxSizes.indexOfKey(row)
                if (existingIdx < 0) {
                    rowMaxSizes.put(row, h)
                } else if (h > rowMaxSizes.valueAt(existingIdx)) {
                    rowMaxSizes.setValueAt(existingIdx, h)
                }
            }
            var sumRowHeights = 0
            val distinctRows = rowMaxSizes.size()
            for (i in 0 until distinctRows) {
                sumRowHeights += rowMaxSizes.valueAt(i)
            }
            val spacing = info.mainAxisItemSpacing
            val avgRowStep = if (distinctRows > 0) {
                (sumRowHeights.toFloat() / distinctRows) + spacing
            } else {
                0f
            }
            val safeCols = activeColumns.coerceAtLeast(1)
            val totalRows = ceil(totalItems.toFloat() / safeCols).toInt()
            val firstRow = gridState.firstVisibleItemIndex / safeCols
            val contentHeight = if (avgRowStep > 0f) {
                (totalRows * avgRowStep - spacing + info.beforeContentPadding + info.afterContentPadding)
                    .coerceAtLeast(viewportHeight + 1f)
            } else {
                viewportHeight + 1f
            }
            val maxScroll = (contentHeight - viewportHeight).coerceAtLeast(1f)
            val scrollOffset = (firstRow * avgRowStep + gridState.firstVisibleItemScrollOffset)
                .coerceIn(0f, maxScroll)
            GalleryScrollbarMetrics(
                canScroll = true,
                scrollProgress = (scrollOffset / maxScroll).coerceIn(0f, 1f),
                viewportHeightPx = viewportHeight,
                contentViewportHeightPx = contentViewportHeight,
                contentHeightPx = contentHeight,
                avgRowHeightPx = avgRowStep,
                totalGridItems = totalItems,
            )
        }
    }

    LaunchedEffect(gridState) {
        var lastKey: Long? = null
        var hideJob: Job? = null
        snapshotFlow {
            val metrics = metricsState.value
            val hasMedia = latestMediaItems.value.isNotEmpty()
            val pinching = latestIsPinching.value
            val dragging = isDraggingState.value
            if (!metrics.canScroll || !hasMedia || pinching) {
                GALLERY_SCROLLBAR_STATE_HIDDEN
            } else if (gridState.isScrollInProgress || dragging) {
                GALLERY_SCROLLBAR_STATE_ACTIVE
            } else {
                val packed = (gridState.firstVisibleItemIndex.toLong() shl 32) xor
                    (gridState.firstVisibleItemScrollOffset.toLong() and 0xffffffffL)
                packed and Long.MAX_VALUE
            }
        }.collect { token ->
            when (token) {
                GALLERY_SCROLLBAR_STATE_HIDDEN -> {
                    hideJob?.cancel()
                    hideJob = null
                    if (overlayAlpha.targetValue != 0f) {
                        launch {
                            overlayAlpha.animateTo(0f, tween(durationMillis = 200))
                        }
                    }
                }

                GALLERY_SCROLLBAR_STATE_ACTIVE -> {
                    hideJob?.cancel()
                    hideJob = null
                    if (overlayAlpha.targetValue != 1f) {
                        launch {
                            overlayAlpha.animateTo(1f, tween(durationMillis = 100))
                        }
                    }
                }

                else -> {
                    val prev = lastKey
                    lastKey = token
                    val moved = prev != null && prev != token
                    if (moved && overlayAlpha.targetValue != 1f) {
                        launch {
                            overlayAlpha.animateTo(1f, tween(durationMillis = 100))
                        }
                    }
                    if (moved || overlayAlpha.value > 0.005f || overlayAlpha.targetValue > 0.005f) {
                        hideJob?.cancel()
                        hideJob = launch {
                            delay(GALLERY_SCROLLBAR_HIDE_DELAY_MS)
                            overlayAlpha.animateTo(0f, tween(durationMillis = 300))
                        }
                    }
                }
            }
        }
    }

    val thumbLayoutState = remember(gridState) {
        derivedStateOf {
            val metrics = metricsState.value
            val trackTopPx = latestTopInsetPx.value
            val trackBottomPx = (containerSizeState.value.height.toFloat() - latestBottomPaddingPx.value)
                .coerceAtLeast(trackTopPx)
            val trackLengthPx = (trackBottomPx - trackTopPx).coerceAtLeast(0f)
            val minLenPx = latestMinThumbLengthPx.value
            val effectiveProgress = if (isDraggingState.value) dragProgressState.floatValue else metrics.scrollProgress
            val rawThumbLen = if (metrics.contentHeightPx > 0f) {
                trackLengthPx * (metrics.viewportHeightPx / metrics.contentHeightPx)
            } else {
                minLenPx
            }
            val thumbLengthPx = rawThumbLen.coerceIn(minLenPx.coerceAtMost(trackLengthPx), trackLengthPx)
            val availableTravelPx = (trackLengthPx - thumbLengthPx).coerceAtLeast(0f)
            val thumbTopPx = trackTopPx + availableTravelPx * effectiveProgress.coerceIn(0f, 1f)
            GalleryThumbLayout(
                trackTopPx = trackTopPx,
                trackBottomPx = trackBottomPx,
                trackLengthPx = trackLengthPx,
                thumbTopPx = thumbTopPx,
                thumbLengthPx = thumbLengthPx,
            )
        }
    }

    val activeDateLabelState = remember(gridState) {
        derivedStateOf {
            val items = latestMediaItems.value
            val camCount = latestCameraItemCount.value
            val metrics = metricsState.value
            if (items.isEmpty() || !metrics.canScroll) {
                return@derivedStateOf ""
            }
            val mediaIdx = if (isDraggingState.value) {
                (dragProgressState.floatValue.coerceIn(0f, 1f) * (items.size - 1))
                    .roundToInt()
                    .coerceIn(0, items.size - 1)
            } else if (!gridState.canScrollBackward) {
                0
            } else if (!gridState.canScrollForward) {
                items.size - 1
            } else {
                val layout = thumbLayoutState.value
                val thumbCenterYPx = layout.thumbTopPx + layout.thumbLengthPx * 0.5f
                val visibleItems = gridState.layoutInfo.visibleItemsInfo
                var bestIdx = -1
                var bestDistance = Float.POSITIVE_INFINITY
                for (i in visibleItems.indices) {
                    val item = visibleItems[i]
                    val candidateIdx = item.index - camCount
                    if (candidateIdx !in items.indices) continue
                    val itemTop = item.offset.y.toFloat()
                    val itemBottom = (item.offset.y + item.size.height.coerceAtLeast(0)).toFloat()
                    val distance = when {
                        thumbCenterYPx < itemTop -> itemTop - thumbCenterYPx
                        thumbCenterYPx > itemBottom -> thumbCenterYPx - itemBottom
                        else -> 0f
                    }
                    if (distance < bestDistance || (distance == bestDistance && (bestIdx < 0 || candidateIdx < bestIdx))) {
                        bestDistance = distance
                        bestIdx = candidateIdx
                    }
                }
                if (bestIdx >= 0) {
                    bestIdx
                } else {
                    (metrics.scrollProgress.coerceIn(0f, 1f) * (items.size - 1))
                        .roundToInt()
                        .coerceIn(0, items.size - 1)
                }
            }
            formatGalleryDateLabel(items[mediaIdx].effectiveDateSec)
        }
    }

    // Wrap content in the gesture ancestor so non-thumb touches always hit-test into LazyVerticalGrid.
    Box(
        modifier = modifier
            .onSizeChanged { size ->
                if (containerSizeState.value != size) {
                    containerSizeState.value = size
                }
            }
            .pointerInput(gridState, touchSlopPx, touchWidthPx, thumbHitExtraPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val initialLayout = thumbLayoutState.value
                    val inAlpha = overlayAlpha.value > 0.05f
                    val canDrag = inAlpha &&
                        !latestIsPinching.value &&
                        metricsState.value.canScroll &&
                        latestMediaItems.value.isNotEmpty() &&
                        initialLayout.trackBottomPx > initialLayout.trackTopPx
                    val inRightZone = down.position.x >= containerSizeState.value.width.toFloat() - touchWidthPx
                    val inThumbZone = down.position.y >= (initialLayout.thumbTopPx - thumbHitExtraPx) &&
                        down.position.y <= (initialLayout.thumbTopPx + initialLayout.thumbLengthPx + thumbHitExtraPx)
                    if (!canDrag || !inRightZone || !inThumbZone) {
                        return@awaitEachGesture
                    }

                    var locked = false
                    var grabOffsetPx = 0f
                    var scrollJob: Job? = null
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.count { it.pressed } > 1) {
                                break
                            }
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                                ?: break
                            if (!change.pressed) {
                                if (locked) {
                                    change.consume()
                                }
                                break
                            }
                            val dx = change.position.x - down.position.x
                            val dy = change.position.y - down.position.y
                            if (!locked) {
                                if (abs(dx) > touchSlopPx && abs(dx) > abs(dy)) {
                                    break
                                }
                                if (abs(dy) > touchSlopPx * 0.35f && abs(dy) >= abs(dx)) {
                                    locked = true
                                    isDraggingState.value = true
                                    val thumbCenter = initialLayout.thumbTopPx + initialLayout.thumbLengthPx * 0.5f
                                    grabOffsetPx = (down.position.y - thumbCenter)
                                        .coerceIn(-initialLayout.thumbLengthPx * 0.5f, initialLayout.thumbLengthPx * 0.5f)
                                }
                            }
                            if (locked) {
                                change.consume()
                                val currentLayout = thumbLayoutState.value
                                val availableTravel = (
                                    currentLayout.trackBottomPx -
                                        currentLayout.trackTopPx -
                                        currentLayout.thumbLengthPx
                                    ).coerceAtLeast(1f)
                                val nextCenter = change.position.y - grabOffsetPx
                                val nextProgress = (
                                    (nextCenter - currentLayout.thumbLengthPx * 0.5f - currentLayout.trackTopPx) /
                                        availableTravel
                                    ).coerceIn(0f, 1f)
                                dragProgressState.floatValue = nextProgress
                                val metrics = metricsState.value
                                val target = computeGalleryFastScrollTarget(
                                    progress = nextProgress,
                                    totalGridItems = metrics.totalGridItems,
                                    columns = latestColumnCount.value,
                                    viewportHeightPx = metrics.contentViewportHeightPx,
                                    avgRowHeightPx = metrics.avgRowHeightPx,
                                )
                                scrollJob?.cancel()
                                scrollJob = scope.launch {
                                    gridState.scrollToItem(target.gridIndex, target.scrollOffsetPx)
                                }
                            }
                        }
                    } finally {
                        if (locked) {
                            isDraggingState.value = false
                        }
                    }
                }
            },
    ) {
        content()
        GalleryFastScrollbarVisuals(
            overlayAlpha = overlayAlpha,
            metricsState = metricsState,
            thumbLayoutState = thumbLayoutState,
            activeDateLabelState = activeDateLabelState,
            isDraggingState = isDraggingState,
            hasMedia = mediaItems.isNotEmpty(),
        )
    }
}

@Composable
private fun BoxScope.GalleryFastScrollbarVisuals(
    overlayAlpha: Animatable<Float, *>,
    metricsState: State<GalleryScrollbarMetrics>,
    thumbLayoutState: State<GalleryThumbLayout>,
    activeDateLabelState: State<String>,
    isDraggingState: State<Boolean>,
    hasMedia: Boolean,
) {
    val visible = overlayAlpha.value > 0.005f && metricsState.value.canScroll && hasMedia
    if (!visible) return
    val layout = thumbLayoutState.value
    if (layout.trackLengthPx <= 0f) return

    val density = LocalDensity.current
    val isDark = LocalChatColors.current.isDark
    val primaryColor = MiuixTheme.colorScheme.primary
    val isDraggingThumb = isDraggingState.value
    var bubbleSize by remember { mutableStateOf(IntSize.Zero) }
    val estimatedBubbleHeightPx = with(density) { 28.dp.toPx() }
    val thumbWidthDp by animateDpAsState(
        targetValue = if (isDraggingThumb) 7.dp else 5.dp,
        animationSpec = tween(durationMillis = 120),
        label = "gallery_scrollbar_width",
    )
    val bubbleEndMarginDp by animateDpAsState(
        targetValue = if (isDraggingThumb) 24.dp else 16.dp,
        animationSpec = tween(durationMillis = 120),
        label = "gallery_date_pill_end",
    )

    val thumbHeightDp = with(density) { layout.thumbLengthPx.toDp() }
    val thumbCenterYPx = layout.thumbTopPx + layout.thumbLengthPx * 0.5f
    val dateLabel = activeDateLabelState.value
    val thumbColor = when {
        isDraggingThumb -> primaryColor
        isDark -> Color.White.copy(alpha = 0.72f)
        else -> Color.Black.copy(alpha = 0.48f)
    }
    val thumbBorderColor = when {
        isDraggingThumb -> Color.White.copy(alpha = 0.35f)
        isDark -> Color.Black.copy(alpha = 0.25f)
        else -> Color.White.copy(alpha = 0.45f)
    }

    if (dateLabel.isNotEmpty()) {
        val effectiveBubbleHeightPx = if (bubbleSize.height > 0) {
            bubbleSize.height.toFloat()
        } else {
            estimatedBubbleHeightPx
        }
        val maxBubbleTopPx = (layout.trackBottomPx - effectiveBubbleHeightPx).coerceAtLeast(layout.trackTopPx)
        val bubbleTopPx = (thumbCenterYPx - effectiveBubbleHeightPx * 0.5f)
            .coerceIn(layout.trackTopPx, maxBubbleTopPx)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = bubbleEndMarginDp)
                .offset { IntOffset(0, bubbleTopPx.roundToInt()) }
                .onSizeChanged { size ->
                    if (bubbleSize != size) {
                        bubbleSize = size
                    }
                }
                .graphicsLayer { alpha = overlayAlpha.value }
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.78f))
                .border(
                    width = 0.5.dp,
                    color = Color.White.copy(alpha = 0.16f),
                    shape = CircleShape,
                )
                .padding(horizontal = 11.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = dateLabel,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
            )
        }
    }

    Box(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(end = 3.dp)
            .offset { IntOffset(0, layout.thumbTopPx.roundToInt()) }
            .width(thumbWidthDp)
            .height(thumbHeightDp)
            .graphicsLayer { alpha = overlayAlpha.value }
            .clip(CircleShape)
            .background(thumbColor)
            .border(
                width = 0.5.dp,
                color = thumbBorderColor,
                shape = CircleShape,
            ),
    )
}

private fun LocalGalleryImage.toPendingPreviewItem(): PendingMediaPreviewItem {
    return PendingMediaPreviewItem(
        uri = uri,
        isVideo = isVideo,
        displayName = displayName,
        sizeBytes = sizeBytes,
        mimeType = mimeType,
        durationMs = durationMs,
    )
}
