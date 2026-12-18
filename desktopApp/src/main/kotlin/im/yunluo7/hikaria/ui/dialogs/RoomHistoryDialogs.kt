// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.LocalStickerPack
import im.yunluo7.hikaria.data.MediaCacheCategory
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
import im.yunluo7.hikaria.ui.components.DesktopCompactTextField
import im.yunluo7.hikaria.ui.components.DesktopHorizontalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.LocalLoadOriginalImagesByDefault
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.media.RoomMediaGridEntry
import im.yunluo7.hikaria.ui.media.RoomMediaWallPaginationState
import im.yunluo7.hikaria.ui.media.buildRoomMediaGridEntries
import im.yunluo7.hikaria.ui.media.computeRoomMediaWallLayout
import im.yunluo7.hikaria.ui.media.formatRoomMediaTileDate
import im.yunluo7.hikaria.ui.media.isAnimatedMediaFile
import im.yunluo7.hikaria.ui.media.mergeRoomMediaMessages
import im.yunluo7.hikaria.ui.media.quantizeDecodeDimensionPx
import im.yunluo7.hikaria.ui.media.reduceRoomMediaWallPageSuccess
import im.yunluo7.hikaria.ui.media.shouldAutoLoadNextRoomMediaPage
import im.yunluo7.hikaria.ui.theme.LocalChatTextDisplayOptions
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import im.yunluo7.hikaria.ui.theme.LocalShowMessageSeconds
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File

enum class DesktopRoomMediaWallMode {
    ALL,
    PHOTOS,
    STICKERS,
}

private data class DesktopGalleryImageItem(
    val message: Message,
    val file: MessageFile,
)

private fun matchesDesktopRoomMediaWallMode(
    roomId: Long,
    msg: Message,
    file: MessageFile,
    mode: DesktopRoomMediaWallMode,
): Boolean {
    if (!file.isImage || file.url.isBlank()) return false
    val effectiveRoomId = msg.roomId.takeIf { it != 0L } ?: roomId
    val isSticker = MessageVisualClassifier.isMessageFileSticker(
        msg,
        file,
        MediaCacheKey.forMessageFile(effectiveRoomId, msg.id, file),
    )
    return when (mode) {
        DesktopRoomMediaWallMode.ALL -> true
        DesktopRoomMediaWallMode.PHOTOS -> !isSticker
        DesktopRoomMediaWallMode.STICKERS -> isSticker
    }
}

private fun countMatchingDesktopRoomMediaFiles(
    roomId: Long,
    msg: Message,
    mode: DesktopRoomMediaWallMode,
): Int = msg.files.count { file -> matchesDesktopRoomMediaWallMode(roomId, msg, file, mode) }

@Composable
fun DesktopRoomMediaGalleryDialog(
    roomId: Long,
    store: AppStore,
    roomName: String = "",
    fallbackMessages: List<Message> = emptyList(),
    onOpenImageViewer: (urls: List<String>, initialIndex: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val parentDensity = LocalDensity.current
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }

    var activeMode by remember(roomId) { mutableStateOf(DesktopRoomMediaWallMode.ALL) }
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
                countMatchingItems = { msg -> countMatchingDesktopRoomMediaFiles(roomId, msg, currentActiveMode) },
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

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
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
                .filter { file -> matchesDesktopRoomMediaWallMode(roomId, msg, file, activeMode) }
                .map { file -> DesktopGalleryImageItem(msg, file) }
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

    val modeUnit = when (activeMode) {
        DesktopRoomMediaWallMode.PHOTOS -> "张图片"
        DesktopRoomMediaWallMode.STICKERS -> "个表情"
        DesktopRoomMediaWallMode.ALL -> "项媒体"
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

    fun selectMode(modeOption: DesktopRoomMediaWallMode) {
        if (activeMode == modeOption) return
        activeMode = modeOption
        paginationState = paginationState.resetAutoFillPause()
        scope.launch {
            mediaGridState.scrollToItem(0)
        }
    }

    val shape = RoundedCornerShape(16.dp)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        CompositionLocalProvider(LocalDensity provides parentDensity) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
                    .pointerInput(onDismiss) {
                        detectTapGestures(onTap = { onDismiss() })
                    },
                contentAlignment = Alignment.Center,
            ) {
                val outerPadding = if (maxWidth < 720.dp || maxHeight < 560.dp) 10.dp else 18.dp
                val isWideHeader = (maxWidth - outerPadding * 2) >= 640.dp

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(outerPadding)
                        .focusRequester(focusRequester)
                        .focusable()
                        .dropShadow(
                            shape = shape,
                            shadow = Shadow(
                                radius = 20.dp,
                                color = Color.Black,
                                alpha = (liuli.shadowAlpha * 1.15f).coerceIn(0.18f, 0.72f),
                            ),
                        )
                        .clip(shape)
                        .background(liuli.dialogSurface, shape)
                        .border(1.dp, liuli.hairline, shape)
                        .pointerInput(Unit) {
                            detectTapGestures { /* absorb clicks inside surface */ }
                        }
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                                onDismiss()
                                true
                            } else {
                                false
                            }
                        },
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "会话图片墙",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = liuli.onGlass,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = summaryText,
                                        fontSize = 12.sp,
                                        color = liuli.onGlassSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                if (isWideHeader) {
                                    DesktopMediaWallModeStrip(
                                        activeMode = activeMode,
                                        onSelectMode = { selectMode(it) },
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(liuli.hoverOverlay)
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
                                        tint = if (isLoading) {
                                            liuli.onGlassSecondary.copy(alpha = 0.4f)
                                        } else {
                                            liuli.onGlassSecondary
                                        },
                                        modifier = Modifier.size(16.dp),
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(liuli.hoverOverlay)
                                        .clickable(onClick = onDismiss),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = MiuixIcons.Close,
                                        contentDescription = "关闭",
                                        tint = liuli.onGlassSecondary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }

                            if (!isWideHeader) {
                                Spacer(modifier = Modifier.height(10.dp))
                                DesktopMediaWallModeStrip(
                                    activeMode = activeMode,
                                    onSelectMode = { selectMode(it) },
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(liuli.hairline),
                        )

                        BoxWithConstraints(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        ) {
                            val layoutMetrics = remember(maxWidth, activeMode) {
                                computeRoomMediaWallLayout(
                                    availableWidthDp = maxWidth.value,
                                    isStickerMode = activeMode == DesktopRoomMediaWallMode.STICKERS,
                                )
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

                            val isSearchingEmptyFilter = mediaItems.isEmpty() && (
                                !paginationState.hasCompletedInitialLoad ||
                                    isLoading ||
                                    (paginationState.hasMore && !paginationState.isAutoFillPaused && errorText == null)
                                )

                            when {
                                isSearchingEmptyFilter -> {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        MediaLoadingSpinner(
                                            size = 34.dp,
                                            strokeWidth = 2.5.dp,
                                            showBackdrop = false,
                                            ringColor = liuli.brand,
                                            trackColor = liuli.brand.copy(alpha = 0.2f),
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = when (activeMode) {
                                                DesktopRoomMediaWallMode.STICKERS -> "正在加载历史表情…"
                                                DesktopRoomMediaWallMode.PHOTOS -> "正在加载历史图片…"
                                                DesktopRoomMediaWallMode.ALL -> "正在加载会话媒体…"
                                            },
                                            fontSize = 13.sp,
                                            color = liuli.onGlassSecondary,
                                        )
                                    }
                                }

                                mediaItems.isEmpty() -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        val emptyMessage = when {
                                            errorText != null -> errorText!!
                                            paginationState.hasMore && paginationState.isAutoFillPaused ->
                                                "近期记录中暂未找到匹配的$modeUnit"
                                            activeMode == DesktopRoomMediaWallMode.STICKERS -> "当前会话暂无历史表情记录"
                                            else -> "当前会话暂无历史图片记录"
                                        }
                                        Text(
                                            text = emptyMessage,
                                            fontSize = 13.sp,
                                            color = if (errorText != null) MiuixTheme.colorScheme.error else liuli.onGlassSecondary,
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
                                    val tileWidthDp = ((maxWidth.value - layoutMetrics.horizontalPaddingDp * 2f - 6f -
                                        layoutMetrics.spacingDp * (layoutMetrics.columns - 1)) /
                                        layoutMetrics.columns.coerceAtLeast(1)).coerceAtLeast(64f)
                                    val tileMaxDimPx = quantizeDecodeDimensionPx(
                                        targetDp = tileWidthDp,
                                        density = LocalDensity.current.density,
                                        minPx = 128,
                                        maxPx = 512,
                                    )

                                    Box(modifier = Modifier.fillMaxSize()) {
                                        LazyVerticalGrid(
                                            state = mediaGridState,
                                            columns = GridCells.Fixed(layoutMetrics.columns),
                                            modifier = Modifier.fillMaxSize(),
                                            contentPadding = PaddingValues(
                                                start = layoutMetrics.horizontalPaddingDp.dp,
                                                end = (layoutMetrics.horizontalPaddingDp + 6f).dp,
                                                top = 12.dp,
                                                bottom = 20.dp,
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
                                                                    start = 2.dp,
                                                                    end = 2.dp,
                                                                    top = if (isFirstSection) 0.dp else 14.dp,
                                                                    bottom = 4.dp,
                                                                ),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                        ) {
                                                            Text(
                                                                text = entry.title,
                                                                fontSize = 13.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = liuli.onGlass,
                                                            )
                                                            Text(
                                                                text = "${entry.itemCount} $modeUnit",
                                                                fontSize = 11.sp,
                                                                color = liuli.onGlassSecondary,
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
                                                        val hoverInteraction = remember { MutableInteractionSource() }
                                                        val isHovered by hoverInteraction.collectIsHoveredAsState()

                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .aspectRatio(1f)
                                                                .clip(tileCorner)
                                                                .background(liuli.surfaceCardSubtle)
                                                                .border(
                                                                    width = if (isHovered) 1.5.dp else 0.5.dp,
                                                                    color = if (isHovered) liuli.brand else liuli.hairline,
                                                                    shape = tileCorner,
                                                                )
                                                                .hoverable(hoverInteraction)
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
                                                                    val urls = (if (filtered.isNotEmpty()) filtered else listOf(item))
                                                                        .map { it.file.url }
                                                                    onOpenImageViewer(urls, targetIdx)
                                                                },
                                                        ) {
                                                            CachedMediaImage(
                                                                cacheKey = cacheKey,
                                                                roomId = effectiveRoomId,
                                                                messageId = msg.id,
                                                                category = MediaCacheKey.categoryForFile(file),
                                                                url = file.url,
                                                                suggestedName = file.name,
                                                                mimeType = file.type,
                                                                preferThumbnail = !isSticker && QqImageUrlPolicy.shouldUseThumbnail(
                                                                    url = file.url,
                                                                    category = MediaCacheKey.categoryForFile(file),
                                                                    mimeType = file.type,
                                                                    fileName = file.name,
                                                                    loadOriginalByDefault = loadOriginalByDefault,
                                                                    width = file.width,
                                                                    height = file.height,
                                                                ),
                                                                contentDescription = file.name ?: if (isSticker) "表情" else "图片",
                                                                contentScale = if (isSticker) ContentScale.Fit else ContentScale.Crop,
                                                                animated = false,
                                                                maxDimensionPx = tileMaxDimPx,
                                                                spinnerSize = 24.dp,
                                                                onDecoded = { decodedW, decodedH, isAnim ->
                                                                    if (decodedW > 0 && decodedH > 0) {
                                                                        val existingMeta = MediaVisualMetaCache.get(cacheKey, file.url)
                                                                        val mergedAnim = existingMeta?.isAnimated == true || isAnim
                                                                        val classifiedKind = MessageVisualClassifier.classifyMessageFile(
                                                                            file = file,
                                                                            decodedWidth = decodedW,
                                                                            decodedHeight = decodedH,
                                                                            isAnimated = mergedAnim,
                                                                        )
                                                                        val mergedSticker = isSticker ||
                                                                            existingMeta?.isSticker == true ||
                                                                            classifiedKind == ImageVisualKind.STICKER
                                                                        if (existingMeta == null ||
                                                                            existingMeta.width != decodedW ||
                                                                            existingMeta.height != decodedH ||
                                                                            existingMeta.isAnimated != mergedAnim ||
                                                                            existingMeta.isSticker != mergedSticker
                                                                        ) {
                                                                            MediaVisualMetaCache.put(
                                                                                cacheKey = cacheKey,
                                                                                url = file.url,
                                                                                meta = DecodedMediaMeta(
                                                                                    width = decodedW,
                                                                                    height = decodedH,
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
                                                                                decodedWidth = decodedW,
                                                                                decodedHeight = decodedH,
                                                                            )
                                                                            decodedClassificationEpoch += 1
                                                                        } else if (mergedAnim && !isAnimated) {
                                                                            decodedClassificationEpoch += 1
                                                                        }
                                                                    }
                                                                },
                                                                modifier = Modifier
                                                                    .fillMaxSize()
                                                                    .then(if (isSticker) Modifier.padding(6.dp) else Modifier),
                                                            )

                                                            if (isAnimated) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .align(Alignment.TopEnd)
                                                                        .padding(5.dp)
                                                                        .clip(RoundedCornerShape(4.dp))
                                                                        .background(Color.Black.copy(alpha = 0.58f))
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

                                                            if (isHovered) {
                                                                val dateLabel = remember(msg.time, msg.date) {
                                                                    formatRoomMediaTileDate(msg.time, msg.date)
                                                                }
                                                                val senderLabel = msg.username.trim()
                                                                val caption = listOf(senderLabel, dateLabel)
                                                                    .filter { it.isNotBlank() }
                                                                    .joinToString(" · ")
                                                                if (caption.isNotBlank()) {
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .align(Alignment.BottomCenter)
                                                                            .fillMaxWidth()
                                                                            .background(
                                                                                Brush.verticalGradient(
                                                                                    listOf(
                                                                                        Color.Transparent,
                                                                                        Color.Black.copy(alpha = 0.72f),
                                                                                    ),
                                                                                ),
                                                                            )
                                                                            .padding(
                                                                                start = 6.dp,
                                                                                end = 6.dp,
                                                                                top = 12.dp,
                                                                                bottom = 5.dp,
                                                                            ),
                                                                    ) {
                                                                        Text(
                                                                            text = caption,
                                                                            fontSize = 10.sp,
                                                                            color = Color.White,
                                                                            maxLines = 1,
                                                                            overflow = TextOverflow.Ellipsis,
                                                                        )
                                                                    }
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
                                                                    ringColor = liuli.brand,
                                                                    trackColor = liuli.brand.copy(alpha = 0.2f),
                                                                )
                                                                Text(
                                                                    text = "正在加载更早记录…",
                                                                    fontSize = 12.sp,
                                                                    color = liuli.onGlassSecondary,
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
                                                                    color = MiuixTheme.colorScheme.error,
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
                                                                color = liuli.onGlassSecondary.copy(alpha = 0.78f),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        DesktopVerticalScrollbarOverlay(gridState = mediaGridState)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopMediaWallModeStrip(
    activeMode: DesktopRoomMediaWallMode,
    onSelectMode: (DesktopRoomMediaWallMode) -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(liuli.hoverOverlay)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(
            DesktopRoomMediaWallMode.ALL to "全部",
            DesktopRoomMediaWallMode.PHOTOS to "图片",
            DesktopRoomMediaWallMode.STICKERS to "表情",
        ).forEach { (modeOption, label) ->
            val selected = activeMode == modeOption
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) liuli.brand else Color.Transparent)
                    .clickable { onSelectMode(modeOption) }
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) liuli.onBrand else liuli.onGlass,
                )
            }
        }
    }
}

@Composable
fun DesktopSenderMessagesDialog(
    roomId: Long,
    senderId: Long,
    senderName: String,
    store: AppStore,
    onLocateMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val scope = rememberCoroutineScope()
    val messages = remember(roomId, senderId) { mutableStateListOf<Message>() }
    var isLoading by remember(roomId, senderId) { mutableStateOf(false) }
    var hasMore by remember(roomId, senderId) { mutableStateOf(true) }
    var errorText by remember(roomId, senderId) { mutableStateOf<String?>(null) }

    suspend fun loadPage(offset: Int, reset: Boolean) {
        if (isLoading) return
        isLoading = true
        errorText = null
        val res = store.fetchRoomMessagesBySender(roomId, senderId, offset)
        isLoading = false
        res.onSuccess { fetched ->
            if (reset) messages.clear()
            val existing = messages.mapTo(HashSet()) { it.id }
            messages.addAll(fetched.filterNot { it.id in existing })
            hasMore = fetched.size >= 20
        }.onFailure { err ->
            errorText = err.message ?: "查询发言记录失败"
        }
    }

    LaunchedEffect(roomId, senderId) {
        loadPage(offset = 0, reset = true)
    }

    DesktopModalDialog(
        title = "${senderName.ifBlank { senderId.toString() }} 的发言记录",
        subtitle = "点击消息可定位到聊天上下文",
        onDismiss = onDismiss,
        width = 500.dp,
        maxHeight = 580.dp,
        footer = {
            TextButton(
                text = "关闭",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = onDismiss,
            )
        },
    ) {
        if (errorText != null) {
            Text(
                text = errorText!!,
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.error,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        if (messages.isEmpty() && !isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "暂无该成员的历史发言记录",
                    fontSize = 13.sp,
                    color = liuli.onGlassSecondary,
                )
            }
        } else {
            val senderListState = rememberLazyListState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp),
            ) {
                LazyColumn(
                    state = senderListState,
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                items(
                    items = messages,
                    key = { it.id },
                    contentType = { "sender_message" },
                ) { msg ->
                    val textOptions = LocalChatTextDisplayOptions.current
                    val preview = remember(msg.id, msg.content, msg.code, msg.isMarkdown, msg.files, textOptions) {
                        MessageTextPostProcessor.processPlainPreviewText(
                            MessageFormatter.toPlainPreviewText(msg.content, msg.code, isMarkdown = msg.isMarkdown),
                            textOptions,
                        )
                            .trim()
                            .ifBlank {
                                when {
                                    msg.files.any { it.isImage } -> MessageFormatter.formatImageFilesPreview(
                                        msg.files.filter { it.isImage },
                                    )
                                    msg.files.any { it.isAudio } -> "[语音]"
                                    msg.files.isNotEmpty() -> "[文件]"
                                    else -> "[消息]"
                                }
                            }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(liuli.surfaceCardSubtle)
                            .border(0.5.dp, liuli.hairline, RoundedCornerShape(10.dp))
                            .clickable {
                                onLocateMessage(msg.id)
                                onDismiss()
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        val showSeconds = LocalShowMessageSeconds.current
                        val formattedTime = remember(msg.id, msg.timestamp, msg.time, showSeconds) {
                            MessageFormatter.formatMessageTimestamp(msg, showSeconds)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = msg.date.ifBlank { formattedTime },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = liuli.brand,
                            )
                            Text(
                                text = formattedTime,
                                fontSize = 11.sp,
                                color = liuli.onGlassSecondary,
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = preview,
                            fontSize = 13.sp,
                            color = liuli.onGlass,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (hasMore) {
                    item(key = "sender_load_more", contentType = "footer") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            TextButton(
                                text = if (isLoading) "加载中…" else "加载更早发言",
                                enabled = !isLoading,
                                onClick = {
                                    scope.launch { loadPage(offset = messages.size, reset = false) }
                                },
                            )
                        }
                    }
                }
                }
                DesktopVerticalScrollbarOverlay(listState = senderListState)
            }
        }
    }
}

@Composable
fun DesktopCardSourceDialog(
    rawCode: String,
    onCopy: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val pretty = remember(rawCode) { MessageFormatter.formatCardSourcePretty(rawCode) }
    DesktopModalDialog(
        title = "卡片源码",
        subtitle = "JSON / XML 原始内容",
        onDismiss = onDismiss,
        width = 560.dp,
        maxHeight = 600.dp,
        footer = {
            TextButton(
                text = "复制源码",
                onClick = { onCopy(pretty) },
            )
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
                text = "关闭",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = onDismiss,
            )
        },
    ) {
        val vScrollState = rememberScrollState()
        val hScrollState = rememberScrollState()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 160.dp, max = 440.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(liuli.surfaceCardSubtle)
                .border(0.5.dp, liuli.hairline, RoundedCornerShape(10.dp)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(vScrollState)
                    .horizontalScroll(hScrollState)
                    .padding(12.dp),
            ) {
                Text(
                    text = pretty,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    color = liuli.onGlass,
                )
            }
            DesktopVerticalScrollbarOverlay(scrollState = vScrollState, compact = true)
            DesktopHorizontalScrollbarOverlay(scrollState = hScrollState, compact = true)
        }
    }
}

@Composable
fun DesktopSaveToStickerPackDialog(
    packs: List<LocalStickerPack>,
    resolveStickerFile: (String, String) -> File?,
    initialPrepend: Boolean = true,
    onSaveToPack: (packId: String, prepend: Boolean) -> Unit,
    onCreateAndSave: (packName: String, prepend: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var prependToHead by remember { mutableStateOf(initialPrepend) }
    var showCreateNewPack by remember(packs.isEmpty()) { mutableStateOf(packs.isEmpty()) }
    var newPackNameInput by remember { mutableStateOf("") }

    DesktopModalDialog(
        title = "存到表情库",
        subtitle = "选择要保存到的本地表情包合集",
        onDismiss = onDismiss,
        width = 420.dp,
        maxHeight = 560.dp,
        footer = {
            if (showCreateNewPack) {
                if (packs.isNotEmpty()) {
                    TextButton(text = "返回选择", onClick = { showCreateNewPack = false })
                    Spacer(modifier = Modifier.width(8.dp))
                }
                TextButton(text = "取消", onClick = onDismiss)
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    text = "新建并保存",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = { onCreateAndSave(newPackNameInput.trim().ifEmpty { "默认收藏" }, prependToHead) },
                )
            } else {
                TextButton(text = "新建表情包", onClick = { showCreateNewPack = true })
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(text = "取消", onClick = onDismiss)
            }
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(liuli.surfaceCardSubtle)
                .border(0.5.dp, liuli.hairline, RoundedCornerShape(10.dp))
                .clickable { prependToHead = !prependToHead }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "存到头部",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = liuli.onGlass,
                )
                Text(
                    text = "开启后新加的表情会排在合集最前面",
                    fontSize = 11.sp,
                    color = liuli.onGlassSecondary,
                )
            }
            Text(
                text = if (prependToHead) "已开启" else "已关闭",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (prependToHead) liuli.brand else liuli.onGlassSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (prependToHead) liuli.brand.copy(alpha = 0.14f) else liuli.hoverOverlay)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (showCreateNewPack) {
            DesktopCompactTextField(
                value = newPackNameInput,
                onValueChange = { newPackNameInput = it },
                placeholder = "新表情包名称（默认：默认收藏）",
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            val packListState = rememberLazyListState()
            val packCoverMaxDimPx = quantizeDecodeDimensionPx(34f, LocalDensity.current.density, minPx = 64, maxPx = 128)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp),
            ) {
                LazyColumn(
                    state = packListState,
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                items(
                    items = packs,
                    key = { it.id },
                    contentType = { "sticker_pack" },
                ) { pack ->
                    val coverFile = pack.stickers.firstOrNull()?.let { first ->
                        resolveStickerFile(pack.id, first.fileName)
                    }
                    var coverFailed by remember(pack.id, coverFile?.absolutePath) { mutableStateOf(coverFile == null) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(liuli.surfaceCardSubtle)
                            .border(0.5.dp, liuli.hairline, RoundedCornerShape(10.dp))
                            .clickable { onSaveToPack(pack.id, prependToHead) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(liuli.hoverOverlay),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (coverFile != null && !coverFailed) {
                                CachedMediaImage(
                                    cacheKey = "pack_cover_${pack.id}_${coverFile.name}",
                                    roomId = 0L,
                                    messageId = "",
                                    category = MediaCacheCategory.STICKERS,
                                    url = "file://${coverFile.absolutePath}",
                                    contentScale = ContentScale.Fit,
                                    animated = false,
                                    maxDimensionPx = packCoverMaxDimPx,
                                    showLoadingSpinner = false,
                                    onError = { coverFailed = true },
                                    modifier = Modifier.fillMaxSize().padding(3.dp),
                                )
                            } else {
                                Text(
                                    text = pack.name.take(1).ifBlank { "包" },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = liuli.brand,
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pack.name,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = liuli.onGlass,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${pack.stickers.size} 张表情",
                                fontSize = 11.sp,
                                color = liuli.onGlassSecondary,
                            )
                        }
                    }
                }
                }
                DesktopVerticalScrollbarOverlay(listState = packListState)
            }
        }
    }
}
