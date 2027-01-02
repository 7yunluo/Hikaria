// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.graphics.drawable.Animatable as PlatformAnimatable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.DrawableImage
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Scale
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.protocol.DecodedMediaMeta
import im.yunluo7.hikaria.protocol.ImageVisualKind
import im.yunluo7.hikaria.protocol.MediaVisualMetaCache
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import im.yunluo7.hikaria.ui.components.BackButton
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.CompactChatTopBar
import im.yunluo7.hikaria.ui.components.glassPillSurface
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.media.RoomMediaGridEntry
import im.yunluo7.hikaria.ui.media.RoomMediaWallPaginationState
import im.yunluo7.hikaria.ui.media.buildRoomMediaGridEntries
import im.yunluo7.hikaria.ui.media.computeRoomMediaWallLayout
import im.yunluo7.hikaria.ui.media.isAnimatedMediaFile
import im.yunluo7.hikaria.ui.media.mergeRoomMediaMessages
import im.yunluo7.hikaria.ui.media.reduceRoomMediaWallPageSuccess
import im.yunluo7.hikaria.ui.media.resolveGridTilePhysicalPx
import im.yunluo7.hikaria.ui.media.shouldAutoLoadNextRoomMediaPage
import im.yunluo7.hikaria.ui.theme.DialogSystemBarAppearance
import im.yunluo7.hikaria.ui.theme.LocalBackdropBlurSupported
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import im.yunluo7.hikaria.ui.theme.LocalChatTextDisplayOptions
import im.yunluo7.hikaria.ui.theme.LocalIsOnWifiNetwork
import im.yunluo7.hikaria.ui.theme.LocalLoadOriginalImagesByDefault
import im.yunluo7.hikaria.ui.theme.LocalShowMessageSeconds
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme

enum class RoomMediaWallMode {
    ALL,
    PHOTOS,
    STICKERS,
}

private fun matchesRoomMediaWallMode(
    roomId: Long,
    msg: Message,
    file: MessageFile,
    mode: RoomMediaWallMode,
): Boolean {
    if (!file.isImage || file.url.isBlank()) return false
    val effectiveRoomId = msg.roomId.takeIf { it != 0L } ?: roomId
    val isSticker = MessageVisualClassifier.isMessageFileSticker(
        msg,
        file,
        MediaCacheKey.forMessageFile(effectiveRoomId, msg.id, file),
    )
    return when (mode) {
        RoomMediaWallMode.ALL -> true
        RoomMediaWallMode.PHOTOS -> !isSticker
        RoomMediaWallMode.STICKERS -> isSticker
    }
}

private fun countMatchingRoomMediaFiles(
    roomId: Long,
    msg: Message,
    mode: RoomMediaWallMode,
): Int = msg.files.count { file -> matchesRoomMediaWallMode(roomId, msg, file, mode) }

@Composable
fun RoomMediaGalleryDialog(
    roomId: Long,
    store: AppStore,
    initialMode: RoomMediaWallMode = RoomMediaWallMode.ALL,
    roomName: String = "",
    fallbackMessages: List<Message> = emptyList(),
    onPreviewMedia: (items: List<GalleryImageItem>, index: Int, isSticker: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val parentInsets = WindowInsets.statusBars
        .union(WindowInsets.navigationBars)
        .union(WindowInsets.displayCutout)

    var activeMode by remember(roomId) { mutableStateOf(initialMode) }
    LaunchedEffect(initialMode) {
        activeMode = initialMode
    }

    var paginationState by remember(roomId) { mutableStateOf(RoomMediaWallPaginationState()) }
    var isLoading by remember(roomId) { mutableStateOf(false) }
    var errorText by remember(roomId) { mutableStateOf<String?>(null) }
    var loadGeneration by remember(roomId) { mutableIntStateOf(0) }
    var decodedClassificationEpoch by remember(roomId) { mutableIntStateOf(0) }
    val currentActiveMode by rememberUpdatedState(activeMode)
    val mediaGridState = rememberLazyGridState()

    suspend fun loadPage(reset: Boolean) {
        if (!reset && (isLoading || !paginationState.hasMore)) return
        if (reset) {
            loadGeneration += 1
        }
        val requestGeneration = loadGeneration
        val offset = if (reset) 0 else paginationState.nextServerOffset
        isLoading = true
        errorText = null
        val res = store.fetchRoomImageMessages(roomId, offset)
        if (requestGeneration != loadGeneration) return
        isLoading = false
        res.onSuccess { fetched ->
            paginationState = reduceRoomMediaWallPageSuccess(
                previous = paginationState,
                fetchedPage = fetched,
                reset = reset,
                countMatchingItems = { msg -> countMatchingRoomMediaFiles(roomId, msg, currentActiveMode) },
            )
        }.onFailure { err ->
            errorText = err.message ?: "加载图片记录失败"
            if (reset) {
                paginationState = paginationState.copy(hasCompletedInitialLoad = true)
            }
        }
    }

    LaunchedEffect(roomId) {
        loadPage(reset = true)
    }

    val mergedMessages = remember(paginationState.fetchedMessages, fallbackMessages) {
        mergeRoomMediaMessages(
            fetchedMessages = paginationState.fetchedMessages,
            fallbackMessages = fallbackMessages,
        )
    }

    val mediaItems = remember(mergedMessages, activeMode, roomId, decodedClassificationEpoch) {
        mergedMessages.flatMap { msg ->
            msg.files
                .filter { file -> matchesRoomMediaWallMode(roomId, msg, file, activeMode) }
                .map { file -> GalleryImageItem(msg, file) }
        }
    }

    val gridEntries = remember(mediaItems) {
        buildRoomMediaGridEntries(
            items = mediaItems,
            timeSelector = { it.message.time },
            itemKeySelector = { idx, item ->
                "${item.message.id}-${item.file.fid ?: item.file.url}-${item.file.order ?: 0}-$idx"
            },
        )
    }

    val titleText = when (activeMode) {
        RoomMediaWallMode.PHOTOS -> "会话图片墙"
        RoomMediaWallMode.STICKERS -> "最近表情"
        RoomMediaWallMode.ALL -> "会话图片墙"
    }
    val modeUnit = when (activeMode) {
        RoomMediaWallMode.PHOTOS -> "张图片"
        RoomMediaWallMode.STICKERS -> "个表情"
        RoomMediaWallMode.ALL -> "项媒体"
    }
    val summaryText = buildString {
        if (roomName.isNotBlank()) {
            append(roomName)
            append(" · ")
        }
        when {
            !paginationState.hasCompletedInitialLoad && mediaItems.isEmpty() -> append("正在加载…")
            paginationState.hasMore -> {
                append("已加载 ${mediaItems.size} $modeUnit")
                if (isLoading) append(" · 加载中…")
            }
            else -> append("共 ${mediaItems.size} $modeUnit · 已加载全部")
        }
    }

    fun selectMode(modeOption: RoomMediaWallMode) {
        if (activeMode == modeOption) return
        activeMode = modeOption
        paginationState = paginationState.resetAutoFillPause()
        scope.launch {
            mediaGridState.scrollToItem(0)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val isDark = LocalChatColors.current.isDark
        DialogSystemBarAppearance(
            darkStatusBar = isDark,
            darkNavigationBar = isDark,
        )

        BackHandler(onBack = onDismiss)

        val pageBg = MiuixTheme.colorScheme.background
        val blurSupported = LocalBackdropBlurSupported.current
        val backdrop: LayerBackdrop? = if (blurSupported) {
            rememberLayerBackdrop {
                drawRect(pageBg)
                drawContent()
            }
        } else {
            null
        }

        val topInset = parentInsets.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()
        val bottomInset = parentInsets.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()
        val startInset = parentInsets.only(WindowInsetsSides.Start).asPaddingValues().calculateStartPadding(layoutDirection)
        val endInset = parentInsets.only(WindowInsetsSides.End).asPaddingValues().calculateEndPadding(layoutDirection)

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(pageBg),
        ) {
            val effectiveWidthDp = (maxWidth - startInset - endInset).value
            val layoutMetrics = remember(effectiveWidthDp, activeMode) {
                computeRoomMediaWallLayout(
                    availableWidthDp = effectiveWidthDp,
                    isStickerMode = activeMode == RoomMediaWallMode.STICKERS,
                )
            }
            val tilePx = remember(effectiveWidthDp, layoutMetrics, density.density) {
                resolveGridTilePhysicalPx(
                    availableWidthDp = effectiveWidthDp,
                    columns = layoutMetrics.columns,
                    horizontalPaddingDp = layoutMetrics.horizontalPaddingDp.toFloat(),
                    spacingDp = layoutMetrics.spacingDp.toFloat(),
                    density = density.density,
                )
            }

            var headerHeightPx by remember { mutableIntStateOf(0) }
            val fallbackHeaderHeight = topInset + if (layoutMetrics.isWideHeader) 68.dp else 112.dp
            val gridTopPadding = if (headerHeightPx > 0) {
                with(density) { headerHeightPx.toDp() }
            } else {
                fallbackHeaderHeight
            }

            val latestPagination by rememberUpdatedState(paginationState)
            val latestIsLoading by rememberUpdatedState(isLoading)
            val latestHasError by rememberUpdatedState(errorText != null)
            val latestMediaCount by rememberUpdatedState(mediaItems.size)
            val latestPrefetchAhead by rememberUpdatedState(layoutMetrics.prefetchAheadItems)

            // Auto-fill when active filter has 0 visible items yet (grid not yet composed).
            LaunchedEffect(
                roomId,
                activeMode,
                paginationState.hasCompletedInitialLoad,
                paginationState.hasMore,
                paginationState.isAutoFillPaused,
                paginationState.nextServerOffset,
                mediaItems.size,
                isLoading,
                errorText,
            ) {
                if (mediaItems.isEmpty() && shouldAutoLoadNextRoomMediaPage(
                        hasCompletedInitialLoad = paginationState.hasCompletedInitialLoad,
                        isLoading = isLoading,
                        hasMore = paginationState.hasMore,
                        hasError = errorText != null,
                        autoFillPaused = paginationState.isAutoFillPaused,
                        visibleMediaCount = 0,
                        totalGridItemsCount = 0,
                        lastVisibleGridItemIndex = -1,
                        canScrollForward = false,
                        prefetchAheadItems = layoutMetrics.prefetchAheadItems,
                    )
                ) {
                    loadPage(reset = false)
                }
            }

            // Dynamic pagination driven by viewport underfill & scroll-near-bottom prefetch.
            LaunchedEffect(mediaGridState, roomId, activeMode) {
                snapshotFlow {
                    val info = mediaGridState.layoutInfo
                    val state = latestPagination
                    val shouldLoad = shouldAutoLoadNextRoomMediaPage(
                        hasCompletedInitialLoad = state.hasCompletedInitialLoad,
                        isLoading = latestIsLoading,
                        hasMore = state.hasMore,
                        hasError = latestHasError,
                        autoFillPaused = state.isAutoFillPaused,
                        visibleMediaCount = latestMediaCount,
                        totalGridItemsCount = info.totalItemsCount,
                        lastVisibleGridItemIndex = info.visibleItemsInfo.lastOrNull()?.index ?: -1,
                        canScrollForward = mediaGridState.canScrollForward,
                        prefetchAheadItems = latestPrefetchAhead,
                    )
                    if (shouldLoad) {
                        state.nextServerOffset to state.consecutiveEmptyFilterPages
                    } else {
                        null
                    }
                }.collect { token ->
                    if (token != null) {
                        loadPage(reset = false)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(pageBg)
                    .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier),
            ) {
                val isSearchingEmptyFilter = mediaItems.isEmpty() && (
                    !paginationState.hasCompletedInitialLoad ||
                        isLoading ||
                        (paginationState.hasMore && !paginationState.isAutoFillPaused && errorText == null)
                    )

                when {
                    isSearchingEmptyFilter -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = gridTopPadding, bottom = bottomInset + 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            MediaLoadingSpinner(
                                size = 34.dp,
                                strokeWidth = 2.5.dp,
                                showBackdrop = false,
                                ringColor = MiuixTheme.colorScheme.primary,
                                trackColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.2f),
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = when (activeMode) {
                                    RoomMediaWallMode.STICKERS -> "正在加载历史表情…"
                                    RoomMediaWallMode.PHOTOS -> "正在加载历史图片…"
                                    RoomMediaWallMode.ALL -> "正在加载会话媒体…"
                                },
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        }
                    }

                    mediaItems.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(
                                    start = startInset + 24.dp,
                                    end = endInset + 24.dp,
                                    top = gridTopPadding,
                                    bottom = bottomInset + 24.dp,
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            val emptyMessage = when {
                                errorText != null -> errorText!!
                                paginationState.hasMore && paginationState.isAutoFillPaused ->
                                    "近期记录中暂未找到匹配的$modeUnit"
                                activeMode == RoomMediaWallMode.STICKERS -> "当前会话暂无历史表情记录"
                                else -> "当前会话暂无历史图片记录"
                            }
                            Text(
                                text = emptyMessage,
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            when {
                                errorText != null -> {
                                    TextButton(
                                        text = "重新加载",
                                        colors = ButtonDefaults.textButtonColorsPrimary(),
                                        onClick = {
                                            scope.launch {
                                                loadPage(reset = paginationState.fetchedMessages.isEmpty())
                                            }
                                        },
                                    )
                                }
                                paginationState.hasMore && paginationState.isAutoFillPaused -> {
                                    TextButton(
                                        text = "继续向更早记录查找",
                                        colors = ButtonDefaults.textButtonColorsPrimary(),
                                        onClick = {
                                            paginationState = paginationState.resetAutoFillPause()
                                            scope.launch { loadPage(reset = false) }
                                        },
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        val spacing = layoutMetrics.spacingDp.dp
                        val tileCorner = RoundedCornerShape(layoutMetrics.cornerRadiusDp.dp)
                        val loadOriginalByDefault = LocalLoadOriginalImagesByDefault.current
                        val isOnWifi = LocalIsOnWifiNetwork.current

                        LazyVerticalGrid(
                            state = mediaGridState,
                            columns = GridCells.Fixed(layoutMetrics.columns),
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScrollbar(
                                    state = mediaGridState,
                                    compact = false,
                                    verticalPadding = gridTopPadding.coerceAtLeast(16.dp),
                                ),
                            contentPadding = PaddingValues(
                                start = startInset + layoutMetrics.horizontalPaddingDp.dp,
                                end = endInset + layoutMetrics.horizontalPaddingDp.dp,
                                top = gridTopPadding + 4.dp,
                                bottom = bottomInset + 20.dp,
                            ),
                            horizontalArrangement = Arrangement.spacedBy(spacing),
                            verticalArrangement = Arrangement.spacedBy(spacing),
                        ) {
                            items(
                                items = gridEntries,
                                key = { it.key },
                                span = { entry ->
                                    when (entry) {
                                        is RoomMediaGridEntry.Header -> GridItemSpan(maxLineSpan)
                                        is RoomMediaGridEntry.Media -> GridItemSpan(1)
                                    }
                                },
                                contentType = { entry ->
                                    when (entry) {
                                        is RoomMediaGridEntry.Header -> "header"
                                        is RoomMediaGridEntry.Media -> "media"
                                    }
                                },
                            ) { entry ->
                                when (entry) {
                                    is RoomMediaGridEntry.Header -> {
                                        val isFirstSection = gridEntries.firstOrNull()?.key == entry.key
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(
                                                    start = 4.dp,
                                                    end = 4.dp,
                                                    top = if (isFirstSection) 4.dp else 14.dp,
                                                    bottom = 4.dp,
                                                ),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = entry.title,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MiuixTheme.colorScheme.onBackground,
                                            )
                                            Text(
                                                text = "${entry.itemCount} $modeUnit",
                                                fontSize = 11.sp,
                                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                                            )
                                        }
                                    }

                                    is RoomMediaGridEntry.Media -> {
                                        val item = entry.item
                                        val msg = item.message
                                        val file = item.file
                                        val effectiveRoomId = msg.roomId.takeIf { it != 0L } ?: roomId
                                        val cacheKey = MediaCacheKey.forMessageFile(effectiveRoomId, msg.id, file)
                                        val isSticker = MessageVisualClassifier.isMessageFileSticker(msg, file, cacheKey)
                                        val isAnimated = isAnimatedMediaFile(file, cacheKey)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f)
                                                .clip(tileCorner)
                                                .background(
                                                    if (isSticker) {
                                                        MiuixTheme.colorScheme.surfaceContainer
                                                    } else {
                                                        MiuixTheme.colorScheme.surfaceContainerHigh
                                                    },
                                                )
                                                .clickable {
                                                    val filtered = mediaItems.filter { candidate ->
                                                        val candRoomId = candidate.message.roomId.takeIf { it != 0L } ?: roomId
                                                        MessageVisualClassifier.isMessageFileSticker(
                                                            candidate.message,
                                                            candidate.file,
                                                            MediaCacheKey.forMessageFile(
                                                                candRoomId,
                                                                candidate.message.id,
                                                                candidate.file,
                                                            ),
                                                        ) == isSticker
                                                    }
                                                    val targetIdx = filtered.indexOfFirst {
                                                        it.message.id == msg.id &&
                                                            it.file.fid == file.fid &&
                                                            it.file.url == file.url &&
                                                            it.file.order == file.order
                                                    }.coerceAtLeast(0)
                                                    onPreviewMedia(filtered.ifEmpty { listOf(item) }, targetIdx, isSticker)
                                                },
                                        ) {
                                            var thumbLoading by remember(msg.id, file.url) { mutableStateOf(false) }
                                            val autoGifLimit = QqImageUrlPolicy.effectiveAutoDownloadGifMaxBytes(
                                                loadOriginalByDefault = loadOriginalByDefault,
                                                isOnWifi = isOnWifi,
                                            )
                                            val preferThumb = !isSticker && QqImageUrlPolicy.shouldUseThumbnail(
                                                url = file.url,
                                                category = MediaCacheKey.categoryForFile(file),
                                                mimeType = file.type,
                                                fileName = file.name,
                                                loadOriginalByDefault = loadOriginalByDefault,
                                                width = file.width,
                                                height = file.height,
                                                fileSizeBytes = file.size,
                                                maxAutoDownloadGifBytes = autoGifLimit,
                                            )
                                            val fileCategory = MediaCacheKey.categoryForFile(file)
                                            val autoGifLimitArg = if (isSticker || !preferThumb) autoGifLimit else null
                                            val tileRequest = remember(
                                                context,
                                                cacheKey,
                                                effectiveRoomId,
                                                msg.id,
                                                fileCategory,
                                                file.url,
                                                file.name,
                                                file.type,
                                                preferThumb,
                                                autoGifLimitArg,
                                                file.size,
                                                tilePx,
                                                isSticker,
                                            ) {
                                                ImageRequest.Builder(context)
                                                    .data(
                                                        CachedMediaImage(
                                                            cacheKey = cacheKey,
                                                            roomId = effectiveRoomId,
                                                            messageId = msg.id,
                                                            category = fileCategory,
                                                            url = file.url,
                                                            fileName = file.name,
                                                            mimeType = file.type,
                                                            preferThumbnail = preferThumb,
                                                            autoDownloadGifMaxBytes = autoGifLimitArg,
                                                            fileSizeBytes = file.size,
                                                        ),
                                                    )
                                                    .size(tilePx, tilePx)
                                                    .scale(if (isSticker) Scale.FIT else Scale.FILL)
                                                    .precision(Precision.INEXACT)
                                                    .build()
                                            }
                                            AsyncImage(
                                                model = tileRequest,
                                                contentDescription = file.name ?: if (isSticker) "表情" else "图片",
                                                contentScale = if (isSticker) ContentScale.Fit else ContentScale.Crop,
                                                onLoading = { thumbLoading = true },
                                                onSuccess = { state ->
                                                    thumbLoading = false
                                                    val loadedImage = state.result.image
                                                    val decodedW = loadedImage.width.takeIf { it > 0 }
                                                    val decodedH = loadedImage.height.takeIf { it > 0 }
                                                    val isAnim = (loadedImage as? DrawableImage)?.drawable is PlatformAnimatable
                                                    if (decodedW != null && decodedH != null) {
                                                        val existingMeta = MediaVisualMetaCache.get(cacheKey, file.url)
                                                        val effectiveW = if (state.result.isSampled) {
                                                            existingMeta?.width ?: file.width?.takeIf { it > 0 } ?: decodedW
                                                        } else {
                                                            decodedW
                                                        }
                                                        val effectiveH = if (state.result.isSampled) {
                                                            existingMeta?.height ?: file.height?.takeIf { it > 0 } ?: decodedH
                                                        } else {
                                                            decodedH
                                                        }
                                                        val mergedAnim = existingMeta?.isAnimated == true || isAnim
                                                        val classifiedKind = MessageVisualClassifier.classifyMessageFile(
                                                            file = file,
                                                            decodedWidth = effectiveW,
                                                            decodedHeight = effectiveH,
                                                            isAnimated = mergedAnim,
                                                        )
                                                        val mergedSticker = isSticker ||
                                                            existingMeta?.isSticker == true ||
                                                            classifiedKind == ImageVisualKind.STICKER
                                                        if (existingMeta == null ||
                                                            existingMeta.width != effectiveW ||
                                                            existingMeta.height != effectiveH ||
                                                            existingMeta.isAnimated != mergedAnim ||
                                                            existingMeta.isSticker != mergedSticker
                                                        ) {
                                                            MediaVisualMetaCache.put(
                                                                cacheKey = cacheKey,
                                                                url = file.url,
                                                                meta = DecodedMediaMeta(
                                                                    width = effectiveW,
                                                                    height = effectiveH,
                                                                    isAnimated = mergedAnim,
                                                                    isSticker = mergedSticker,
                                                                ),
                                                            )
                                                        }
                                                        if (mergedSticker && !isSticker) {
                                                            store.markMessageFileAsSticker(
                                                                roomId = effectiveRoomId,
                                                                message = msg,
                                                                file = file,
                                                                decodedWidth = effectiveW,
                                                                decodedHeight = effectiveH,
                                                            )
                                                            decodedClassificationEpoch += 1
                                                        } else if (mergedAnim && !isAnimated) {
                                                            decodedClassificationEpoch += 1
                                                        }
                                                    }
                                                },
                                                onError = { thumbLoading = false },
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .then(if (isSticker) Modifier.padding(6.dp) else Modifier),
                                            )
                                            if (thumbLoading) {
                                                MediaLoadingSpinner(
                                                    size = 24.dp,
                                                    strokeWidth = 2.dp,
                                                    modifier = Modifier.align(Alignment.Center),
                                                )
                                            }
                                            if (isAnimated) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.BottomEnd)
                                                        .padding(4.dp)
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(Color.Black.copy(alpha = 0.56f))
                                                        .padding(horizontal = 4.dp, vertical = 1.dp),
                                                ) {
                                                    Text(
                                                        text = "GIF",
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = Color.White,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            item(
                                key = "footer-status",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "footer",
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 14.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    when {
                                        isLoading -> {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                MediaLoadingSpinner(
                                                    size = 18.dp,
                                                    strokeWidth = 2.dp,
                                                    showBackdrop = false,
                                                    ringColor = MiuixTheme.colorScheme.primary,
                                                    trackColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.2f),
                                                )
                                                Text(
                                                    text = "正在加载更早记录…",
                                                    fontSize = 12.sp,
                                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                                )
                                            }
                                        }
                                        errorText != null -> {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Text(
                                                    text = errorText!!,
                                                    fontSize = 12.sp,
                                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                TextButton(
                                                    text = "重试",
                                                    colors = ButtonDefaults.textButtonColorsPrimary(),
                                                    onClick = { scope.launch { loadPage(reset = false) } },
                                                )
                                            }
                                        }
                                        paginationState.hasMore && paginationState.isAutoFillPaused -> {
                                            TextButton(
                                                text = "近期暂无更多$modeUnit · 继续向更早查找",
                                                onClick = {
                                                    paginationState = paginationState.resetAutoFillPause()
                                                    scope.launch { loadPage(reset = false) }
                                                },
                                            )
                                        }
                                        !paginationState.hasMore -> {
                                            Text(
                                                text = "— 已加载全部 ${mediaItems.size} $modeUnit —",
                                                fontSize = 11.sp,
                                                color = MiuixTheme.colorScheme.onBackgroundVariant.copy(alpha = 0.72f),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .onSizeChanged { headerHeightPx = it.height },
            ) {
                CompactChatTopBar(
                    insets = parentInsets,
                    backdrop = backdrop,
                    edgeFadeBackdrop = null,
                    edgeFadeColor = pageBg,
                    navigationIcon = {
                        BackButton(
                            onClick = onDismiss,
                            backdrop = backdrop,
                        )
                    },
                    actions = {
                        if (layoutMetrics.isWideHeader) {
                            AndroidMediaWallModeStrip(
                                activeMode = activeMode,
                                onSelectMode = { selectMode(it) },
                                compact = true,
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable(enabled = !isLoading) {
                                    paginationState = paginationState.resetAutoFillPause()
                                    scope.launch {
                                        loadPage(reset = true)
                                        mediaGridState.scrollToItem(0)
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Refresh,
                                contentDescription = "刷新",
                                modifier = Modifier.size(19.dp),
                                tint = if (isLoading) {
                                    MiuixTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                                } else {
                                    MiuixTheme.colorScheme.onSurface
                                },
                            )
                        }
                    },
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp),
                    ) {
                        Text(
                            text = titleText,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = summaryText,
                            fontSize = 11.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (!layoutMetrics.isWideHeader) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = startInset + 12.dp,
                                end = endInset + 12.dp,
                                bottom = 6.dp,
                            ),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Row(
                            modifier = Modifier
                                .glassPillSurface(
                                    shape = RoundedCornerShape(percent = 50),
                                    backdrop = backdrop,
                                )
                                .clip(RoundedCornerShape(percent = 50))
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AndroidMediaWallModeStrip(
                                activeMode = activeMode,
                                onSelectMode = { selectMode(it) },
                                compact = false,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AndroidMediaWallModeStrip(
    activeMode: RoomMediaWallMode,
    onSelectMode: (RoomMediaWallMode) -> Unit,
    compact: Boolean,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(
            RoomMediaWallMode.ALL to "全部",
            RoomMediaWallMode.PHOTOS to "图片",
            RoomMediaWallMode.STICKERS to "表情",
        ).forEach { (modeOption, label) ->
            val selected = activeMode == modeOption
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(percent = 50))
                    .background(
                        if (selected) MiuixTheme.colorScheme.primaryContainer
                        else Color.Transparent,
                    )
                    .clickable { onSelectMode(modeOption) }
                    .padding(
                        horizontal = if (compact) 11.dp else 14.dp,
                        vertical = if (compact) 5.dp else 6.dp,
                    ),
            ) {
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

