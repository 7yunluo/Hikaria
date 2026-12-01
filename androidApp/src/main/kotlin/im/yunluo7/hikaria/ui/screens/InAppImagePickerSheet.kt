// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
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
import im.yunluo7.hikaria.data.formatStorageSize
import im.yunluo7.hikaria.protocol.OutgoingMediaPolicy
import im.yunluo7.hikaria.ui.components.horizontalScrollbar
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.media.GalleryAccessLevel
import im.yunluo7.hikaria.ui.media.LocalGalleryImage
import im.yunluo7.hikaria.ui.media.LocalVideoThumbnail
import im.yunluo7.hikaria.ui.media.MIN_GALLERY_COLUMNS
import im.yunluo7.hikaria.ui.media.PickerMediaType
import im.yunluo7.hikaria.ui.media.PickerSheetDetent
import im.yunluo7.hikaria.ui.media.buildAlbumsFromImages
import im.yunluo7.hikaria.ui.media.checkGalleryAccessLevel
import im.yunluo7.hikaria.ui.media.computePinchedColumnCount
import im.yunluo7.hikaria.ui.media.filterImagesByAlbum
import im.yunluo7.hikaria.ui.media.formatVideoDuration
import im.yunluo7.hikaria.ui.media.loadLocalGalleryMedia
import im.yunluo7.hikaria.ui.media.requiredGalleryPermissions
import im.yunluo7.hikaria.ui.media.resolveSheetSnapTarget
import im.yunluo7.hikaria.ui.media.toggleImageSelection
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
import kotlin.math.roundToInt

@Composable
fun InAppImagePickerSheet(
    mediaType: PickerMediaType = PickerMediaType.IMAGES,
    maxItems: Int = OutgoingMediaPolicy.MAX_PREVIEW_IMAGES,
    initialCaption: String = "",
    initialSendOriginal: Boolean = false,
    confirmButtonLabel: String = "发送",
    showCaptionAndPreview: Boolean = true,
    onSendSelected: (items: List<PendingMediaPreviewItem>, sendOriginal: Boolean, caption: String) -> Unit,
    onPreviewSelected: ((items: List<PendingMediaPreviewItem>, sendOriginal: Boolean, caption: String) -> Unit)? = null,
    onEditSelected: ((items: List<PendingMediaPreviewItem>, sendOriginal: Boolean, caption: String) -> Unit)? = null,
    onTakePhoto: (() -> Unit)? = null,
    onFallbackSystemPicker: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val isVideoMode = mediaType == PickerMediaType.VIDEOS
    val allAlbumName = if (isVideoMode) "全部视频" else "全部照片"

    var accessLevel by remember(mediaType) { mutableStateOf(checkGalleryAccessLevel(context, mediaType)) }
    var hasRequestedPermission by remember(mediaType) { mutableStateOf(false) }
    var reloadTrigger by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var allImages by remember { mutableStateOf<List<LocalGalleryImage>>(emptyList()) }
    var selectedBucketId by remember { mutableStateOf<Long?>(null) }
    var showAlbumSelector by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    var sendOriginal by remember(initialSendOriginal) {
        mutableStateOf(initialSendOriginal)
    }
    var captionText by remember(initialCaption) { mutableStateOf(initialCaption) }
    var isDismissing by remember { mutableStateOf(false) }

    val albums = remember(allImages, allAlbumName) {
        buildAlbumsFromImages(allImages, allAlbumName = allAlbumName)
    }
    val currentAlbum = remember(albums, selectedBucketId) {
        albums.firstOrNull { it.bucketId == selectedBucketId } ?: albums.first()
    }
    val visibleImages = remember(allImages, selectedBucketId) {
        filterImagesByAlbum(allImages, selectedBucketId)
    }
    val imagesById = remember(allImages) { allImages.associateBy { it.id } }
    val selectedImages = remember(selectedIds, imagesById) {
        selectedIds.mapNotNull { imagesById[it] }
    }
    val totalSelectedBytes = remember(selectedImages) {
        selectedImages.sumOf { it.sizeBytes.coerceAtLeast(0L) }
    }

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

    LaunchedEffect(accessLevel, reloadTrigger, mediaType) {
        if (accessLevel != GalleryAccessLevel.DENIED) {
            isLoading = true
            val loaded = loadLocalGalleryMedia(context, mediaType)
            allImages = loaded
            val validIds = loaded.map { it.id }.toHashSet()
            selectedIds = selectedIds.filter { it in validIds }
            isLoading = false
        } else {
            allImages = emptyList()
        }
    }

    Dialog(
        onDismissRequest = {
            if (showAlbumSelector) {
                showAlbumSelector = false
            } else {
                onDismiss()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val fullHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val minHalfPx = with(density) { 320.dp.toPx() }
            val halfHeightPx = (fullHeightPx * 0.56f).coerceIn(
                minHalfPx.coerceAtMost(fullHeightPx * 0.72f),
                fullHeightPx * 0.72f,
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
                    onDismiss()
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
            val horizontalGridState = rememberLazyGridState()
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
                        val radiusPx = maxCornerPx * (1f - fraction)
                        shape = RoundedCornerShape(
                            topStart = radiusPx,
                            topEnd = radiusPx,
                        )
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

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { dismissSheet() }) {
                            Icon(
                                imageVector = MiuixIcons.Close,
                                contentDescription = "关闭",
                                tint = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MiuixTheme.colorScheme.surfaceContainer)
                                    .clickable(enabled = accessLevel != GalleryAccessLevel.DENIED) {
                                        showAlbumSelector = !showAlbumSelector
                                    }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = currentAlbum.name,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (accessLevel != GalleryAccessLevel.DENIED) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (showAlbumSelector) "▴" else "▾",
                                        fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MiuixTheme.colorScheme.surfaceContainer)
                                .clickable {
                                    snapTo(if (isExpanded) PickerSheetDetent.HALF else PickerSheetDetent.FULL)
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (isExpanded) "半屏" else "全屏",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurface,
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
                            text = "当前仅可访问已选${if (isVideoMode) "视频" else "照片"}",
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

                // Content body: permission empty state, album overlay, half-screen horizontal grid, or full-screen pinch-zoom vertical grid
                val minVisibleContentPx = with(density) { 120.dp.toPx() }
                val visibleContentHeightPx = (sheetHeightPx.value - contentTopInSheetPx - bottomBarHeightPx)
                    .coerceAtLeast(minVisibleContentPx)
                val visibleContentHeightDp = with(density) { visibleContentHeightPx.toDp() }
                val takePhotoHandler = if (!isVideoMode && selectedBucketId == null) onTakePhoto else null
                val currentColumnsState = rememberUpdatedState(verticalColumnCount)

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
                                    text = "需要${if (isVideoMode) "视频" else "相册"}访问权限以在应用内快速选${if (isVideoMode) "视频" else "图"}",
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
                                    text = "正在加载${if (isVideoMode) "视频" else "相册"}…",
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
                                    text = "当前相册暂无${if (isVideoMode) "视频" else "图片"}",
                                    fontSize = 13.5.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }

                        !isExpanded -> {
                            val horizontalRows = if (visibleContentHeightDp >= 260.dp) 2 else 1
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(visibleContentHeightDp)
                                    .align(Alignment.TopStart),
                            ) {
                                LazyHorizontalGrid(
                                    rows = GridCells.Fixed(horizontalRows),
                                    state = horizontalGridState,
                                    contentPadding = PaddingValues(2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .horizontalScrollbar(horizontalGridState, compact = true),
                                ) {
                                    if (takePhotoHandler != null) {
                                        item(key = "camera_tile", contentType = "camera_tile") {
                                            CameraGridTile(
                                                onClick = takePhotoHandler,
                                                columnCount = MIN_GALLERY_COLUMNS,
                                                modifier = Modifier
                                                    .fillMaxHeight()
                                                    .aspectRatio(1f),
                                            )
                                        }
                                    }

                                    items(
                                        items = visibleImages,
                                        key = { it.id },
                                        contentType = { "gallery_image" },
                                    ) { image ->
                                        val selectionIndex = selectedIds.indexOf(image.id)
                                        GalleryImageTile(
                                            image = image,
                                            selectionNumber = if (selectionIndex >= 0) selectionIndex + 1 else null,
                                            columnCount = MIN_GALLERY_COLUMNS,
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .aspectRatio(1f),
                                            onClick = {
                                                val updated = toggleImageSelection(
                                                    selectedIds = selectedIds,
                                                    targetId = image.id,
                                                    maxItems = maxItems,
                                                )
                                                if (updated.size == selectedIds.size && image.id !in selectedIds) {
                                                    Toast.makeText(
                                                        context,
                                                        "最多选择 $maxItems ${if (isVideoMode) "个视频" else "张图片"}",
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                } else {
                                                    selectedIds = updated
                                                }
                                            },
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
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScrollbar(verticalGridState),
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
                                        key = { it.id },
                                        contentType = { "gallery_image" },
                                    ) { image ->
                                        val selectionIndex = selectedIds.indexOf(image.id)
                                        GalleryImageTile(
                                            image = image,
                                            selectionNumber = if (selectionIndex >= 0) selectionIndex + 1 else null,
                                            columnCount = verticalColumnCount,
                                            modifier = Modifier.aspectRatio(1f),
                                            onClick = {
                                                val updated = toggleImageSelection(
                                                    selectedIds = selectedIds,
                                                    targetId = image.id,
                                                    maxItems = maxItems,
                                                )
                                                if (updated.size == selectedIds.size && image.id !in selectedIds) {
                                                    Toast.makeText(
                                                        context,
                                                        "最多选择 $maxItems ${if (isVideoMode) "个视频" else "张图片"}",
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                } else {
                                                    selectedIds = updated
                                                }
                                            },
                                        )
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
                            ) { album ->
                                val isSelected = album.bucketId == currentAlbum.bucketId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedBucketId = album.bucketId
                                            showAlbumSelector = false
                                            scope.launch {
                                                horizontalGridState.scrollToItem(0)
                                                verticalGridState.scrollToItem(0)
                                            }
                                        }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MiuixTheme.colorScheme.surfaceContainer),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        val cover = album.coverUri
                                        if (cover != null) {
                                            val coverRequest = remember(context, cover, isVideoMode) {
                                                val coverData: Any = if (isVideoMode) {
                                                    LocalVideoThumbnail(cover)
                                                } else {
                                                    cover
                                                }
                                                ImageRequest.Builder(context)
                                                    .data(coverData)
                                                    .size(200)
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
                                        Text(
                                            text = "${album.count} ${if (isVideoMode) "个" else "张"}",
                                            fontSize = 12.sp,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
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
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                    HorizontalDivider()
                    AnimatedVisibility(visible = showCaptionAndPreview && selectedImages.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainer)
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                        ) {
                            BasicTextField(
                                value = captionText,
                                onValueChange = { captionText = it },
                                maxLines = 3,
                                textStyle = MiuixTheme.textStyles.body2.copy(
                                    color = MiuixTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                ),
                                cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxWidth(),
                                decorationBox = { inner ->
                                    if (captionText.isEmpty()) {
                                        Text(
                                            text = "添加附带消息（可选）…",
                                            fontSize = 14.sp,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                    }
                                    inner()
                                },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (sendOriginal) {
                                        MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    } else {
                                        MiuixTheme.colorScheme.surfaceContainer
                                    },
                                )
                                .clickable { sendOriginal = !sendOriginal }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = 1.5.dp,
                                        color = if (sendOriginal) {
                                            MiuixTheme.colorScheme.primary
                                        } else {
                                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                                        },
                                        shape = CircleShape,
                                    )
                                    .background(
                                        if (sendOriginal) MiuixTheme.colorScheme.primary else Color.Transparent,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (sendOriginal) {
                                    Text(
                                        text = "✓",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MiuixTheme.colorScheme.onPrimary,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            val sizeSuffix = if (sendOriginal && totalSelectedBytes > 0L) {
                                " · ${formatStorageSize(totalSelectedBytes)}"
                            } else {
                                ""
                            }
                            Text(
                                text = "${if (isVideoMode) "原视频" else "原图"}$sizeSuffix",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (sendOriginal) {
                                    MiuixTheme.colorScheme.primary
                                } else {
                                    MiuixTheme.colorScheme.onSurface
                                },
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (!isVideoMode && showCaptionAndPreview && onEditSelected != null && selectedImages.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(MiuixTheme.colorScheme.surfaceContainer)
                                        .clickable {
                                            onEditSelected(
                                                selectedImages.toPendingPreviewItems(),
                                                sendOriginal,
                                                captionText,
                                            )
                                        }
                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "编辑",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MiuixTheme.colorScheme.onSurface,
                                    )
                                }
                            }

                            if (showCaptionAndPreview && onPreviewSelected != null && selectedImages.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(MiuixTheme.colorScheme.surfaceContainer)
                                        .clickable {
                                            onPreviewSelected(
                                                selectedImages.toPendingPreviewItems(),
                                                sendOriginal,
                                                captionText,
                                            )
                                        }
                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "预览",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MiuixTheme.colorScheme.onSurface,
                                    )
                                }
                            }

                            val sendEnabled = selectedImages.isNotEmpty()
                            Box(
                                modifier = Modifier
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
                                            selectedImages.toPendingPreviewItems(),
                                            sendOriginal,
                                            captionText,
                                        )
                                    }
                                    .padding(horizontal = 18.dp, vertical = 9.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (selectedImages.isNotEmpty()) {
                                        "$confirmButtonLabel (${selectedImages.size})"
                                    } else {
                                        confirmButtonLabel
                                    },
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (sendEnabled) {
                                        MiuixTheme.colorScheme.onPrimary
                                    } else {
                                        MiuixTheme.colorScheme.onSurfaceVariantSummary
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
            Canvas(modifier = Modifier.size(iconSize)) {
                val stroke = Stroke(width = if (columnCount <= 12) 2.dp.toPx() else 1.dp.toPx())
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(size.width * 0.1f, size.height * 0.25f),
                    size = Size(size.width * 0.8f, size.height * 0.6f),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    style = stroke,
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(size.width * 0.34f, size.height * 0.13f),
                    size = Size(size.width * 0.32f, size.height * 0.12f),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                    style = stroke,
                )
                drawCircle(
                    color = tint,
                    radius = size.minDimension * 0.17f,
                    center = Offset(size.width * 0.5f, size.height * 0.55f),
                    style = stroke,
                )
            }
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
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val isSelected = selectionNumber != null
    val primaryColor = MiuixTheme.colorScheme.primary
    val decodeSizePx = when {
        columnCount <= 6 -> 300
        columnCount <= 12 -> 160
        else -> 96
    }
    val imageRequest = remember(context, image.uriString, image.isVideo, decodeSizePx) {
        val modelData: Any = if (image.isVideo) {
            LocalVideoThumbnail(image.uri)
        } else {
            image.uri
        }
        ImageRequest.Builder(context)
            .data(modelData)
            .size(decodeSizePx)
            .crossfade(false)
            .build()
    }

    Box(
        modifier = modifier
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .then(
                if (isSelected) {
                    Modifier.border(
                        width = if (columnCount > 12) 1.5.dp else 2.dp,
                        color = primaryColor,
                    )
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onClick),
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
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.58f))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = formatVideoDuration(image.durationMs),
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
                        .clip(RoundedCornerShape(4.dp))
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
                        fontWeight = FontWeight.Bold,
                        color = MiuixTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
    }
}

private fun List<LocalGalleryImage>.toPendingPreviewItems(): List<PendingMediaPreviewItem> {
    return map { item ->
        PendingMediaPreviewItem(
            uri = item.uri,
            isVideo = item.isVideo,
            displayName = item.displayName,
            sizeBytes = item.sizeBytes,
            mimeType = item.mimeType,
        )
    }
}
