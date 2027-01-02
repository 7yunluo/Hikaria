// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.chat

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.TooltipPlacement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.DEFAULT_FALLBACK_EMOJI_PANEL_WIDTH_DP
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_LOCAL_EMPTY
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_PACK_PREFIX
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_QQ_FACE
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_RECENT
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_ROAMING
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_SEARCH
import im.yunluo7.hikaria.data.LocalStickerEntry
import im.yunluo7.hikaria.data.LocalStickerPack
import im.yunluo7.hikaria.data.MAX_EMOJI_PANEL_HEIGHT_DP
import im.yunluo7.hikaria.data.MAX_EMOJI_PANEL_WIDTH_DP
import im.yunluo7.hikaria.data.MIN_EMOJI_PANEL_HEIGHT_DP
import im.yunluo7.hikaria.data.MIN_EMOJI_PANEL_WIDTH_DP
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.RecentStickerEntry
import im.yunluo7.hikaria.data.sanitizeEmojiPanelWidthDp
import im.yunluo7.hikaria.model.StickerItem
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.ui.animation.LocalDropletMorphContext
import im.yunluo7.hikaria.ui.components.DesktopCompactTextField
import im.yunluo7.hikaria.ui.components.DesktopHorizontalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.DesktopSearchField
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.LiuliContextMenuItem
import im.yunluo7.hikaria.ui.dialogs.DesktopModalDialog
import im.yunluo7.hikaria.ui.dialogs.DesktopSaveToStickerPackDialog
import im.yunluo7.hikaria.ui.liquid.GlassPanel
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.LocalMediaCache
import im.yunluo7.hikaria.ui.media.loadBundledQqFaceBitmapAsync
import im.yunluo7.hikaria.ui.media.loadBundledQqFaceBytes
import im.yunluo7.hikaria.ui.media.mediaFileIoDispatcher
import im.yunluo7.hikaria.ui.media.peekBundledQqFaceBitmap
import im.yunluo7.hikaria.ui.media.quantizeDecodeDimensionPx
import im.yunluo7.hikaria.ui.media.quantizeQqFaceDimensionPx
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.AddCircle
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.Paste
import top.yukonga.miuix.kmp.icon.extended.Pin
import top.yukonga.miuix.kmp.icon.extended.Recent
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.icon.extended.Send
import top.yukonga.miuix.kmp.icon.extended.Settings
import java.awt.Cursor
import java.io.File

private const val PAGE_QQ_FACE = 0
private const val PAGE_ROAMING_STAMPS = 1
private const val PAGE_RECENT_STICKERS = 2
private const val PAGE_STICKER_SEARCH = 3
private const val PAGE_LOCAL_START = 4
private const val STICKER_PANEL_THUMB_MAX_FRAMES = 60
private const val STICKER_PANEL_THUMB_MAX_BYTES = 3L * 1024L * 1024L
private const val STICKER_PANEL_ANIM_TICK_GRID_MS = 33L

internal fun shouldAutoCloseEmojiPanelAfterSend(isPinned: Boolean): Boolean = !isPinned

internal fun shouldAnimateStickerPanelPage(
    isPanelVisible: Boolean,
    currentPage: Int,
    targetPage: Int,
): Boolean = isPanelVisible && currentPage == targetPage

internal fun computeDesktopMaxEmojiPanelHeightDp(
    viewportHeightDp: Float,
    minHeightDp: Float = MIN_EMOJI_PANEL_HEIGHT_DP,
    absoluteMaxHeightDp: Float = MAX_EMOJI_PANEL_HEIGHT_DP,
): Float {
    val safeMax = absoluteMaxHeightDp.coerceAtLeast(minHeightDp)
    if (!viewportHeightDp.isFinite() || viewportHeightDp <= 0f) return safeMax
    return minOf(safeMax, viewportHeightDp - 48f).coerceAtLeast(minHeightDp)
}

internal fun computeDesktopMaxEmojiPanelWidthDp(
    viewportWidthDp: Float,
    horizontalInsetDp: Float = 20f,
): Float {
    if (!viewportWidthDp.isFinite() || viewportWidthDp <= 0f) return 0f
    return (viewportWidthDp - horizontalInsetDp).coerceAtLeast(0f)
}

internal fun resolveDesktopEmojiPanelWidthDp(
    preferredWidthDp: Float?,
    maxWidthDp: Float,
    minWidthDp: Float = MIN_EMOJI_PANEL_WIDTH_DP,
): Float? {
    if (maxWidthDp.isFinite() && maxWidthDp > 0f) {
        val effectiveMin = minOf(minWidthDp, maxWidthDp)
        return (preferredWidthDp ?: maxWidthDp).coerceIn(effectiveMin, maxWidthDp)
    }
    return sanitizeEmojiPanelWidthDp(preferredWidthDp)
}

internal fun applyDesktopEmojiPanelWidthDrag(
    currentPreferredWidthDp: Float?,
    deltaDp: Float,
    maxWidthDp: Float,
    minWidthDp: Float = MIN_EMOJI_PANEL_WIDTH_DP,
): Float {
    if (maxWidthDp.isFinite() && maxWidthDp > 0f) {
        val effectiveMin = minOf(minWidthDp, maxWidthDp)
        val base = (currentPreferredWidthDp ?: maxWidthDp).coerceIn(effectiveMin, maxWidthDp)
        return (base + deltaDp).coerceIn(effectiveMin, maxWidthDp)
    }
    val base = sanitizeEmojiPanelWidthDp(currentPreferredWidthDp) ?: DEFAULT_FALLBACK_EMOJI_PANEL_WIDTH_DP
    return (base + deltaDp).coerceIn(minWidthDp, MAX_EMOJI_PANEL_WIDTH_DP)
}

internal fun finalizeDesktopEmojiPanelWidthForPersistence(
    draggedWidthDp: Float?,
    maxWidthDp: Float,
    snapToFullWidthThresholdDp: Float = 4f,
): Float? {
    if (draggedWidthDp == null || !draggedWidthDp.isFinite()) return null
    if (maxWidthDp.isFinite() && maxWidthDp > 0f && draggedWidthDp >= maxWidthDp - snapToFullWidthThresholdDp) {
        return null
    }
    return sanitizeEmojiPanelWidthDp(draggedWidthDp)
}

internal fun resolveEmojiPanelPage(
    tabKey: String,
    localPacks: List<LocalStickerPack>,
): Int = when {
    tabKey == EMOJI_PANEL_TAB_QQ_FACE -> PAGE_QQ_FACE
    tabKey == EMOJI_PANEL_TAB_ROAMING -> PAGE_ROAMING_STAMPS
    tabKey == EMOJI_PANEL_TAB_RECENT -> PAGE_RECENT_STICKERS
    tabKey == EMOJI_PANEL_TAB_SEARCH -> PAGE_STICKER_SEARCH
    tabKey == EMOJI_PANEL_TAB_LOCAL_EMPTY -> PAGE_LOCAL_START
    tabKey.startsWith(EMOJI_PANEL_TAB_PACK_PREFIX) -> {
        val targetId = tabKey.removePrefix(EMOJI_PANEL_TAB_PACK_PREFIX)
        val idx = localPacks.indexOfFirst { it.id == targetId }
        if (idx >= 0) PAGE_LOCAL_START + idx else PAGE_QQ_FACE
    }
    else -> PAGE_QQ_FACE
}

internal fun encodeEmojiPanelTabKey(
    page: Int,
    localPacks: List<LocalStickerPack>,
): String = when (page) {
    PAGE_QQ_FACE -> EMOJI_PANEL_TAB_QQ_FACE
    PAGE_ROAMING_STAMPS -> EMOJI_PANEL_TAB_ROAMING
    PAGE_RECENT_STICKERS -> EMOJI_PANEL_TAB_RECENT
    PAGE_STICKER_SEARCH -> EMOJI_PANEL_TAB_SEARCH
    else -> if (localPacks.isEmpty()) {
        EMOJI_PANEL_TAB_LOCAL_EMPTY
    } else {
        val packIdx = (page - PAGE_LOCAL_START).coerceIn(0, localPacks.lastIndex)
        "$EMOJI_PANEL_TAB_PACK_PREFIX${localPacks[packIdx].id}"
    }
}

@Composable
internal fun ComposerBackspaceIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(20.dp),
) {
    val outline = remember { Path() }
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.085f
        val w = size.width
        val h = size.height
        outline.reset()
        outline.moveTo(w * 0.34f, h * 0.24f)
        outline.lineTo(w * 0.90f, h * 0.24f)
        outline.lineTo(w * 0.90f, h * 0.76f)
        outline.lineTo(w * 0.34f, h * 0.76f)
        outline.lineTo(w * 0.10f, h * 0.50f)
        outline.close()
        drawPath(
            path = outline,
            color = tint,
            style = Stroke(width = strokeWidth, join = StrokeJoin.Round, cap = StrokeCap.Round),
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.48f, h * 0.39f),
            end = Offset(w * 0.72f, h * 0.61f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.72f, h * 0.39f),
            end = Offset(w * 0.48f, h * 0.61f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
fun StickerPanel(
    store: AppStore,
    roomId: Long,
    onInsertFaceToken: (String) -> Unit,
    onBackspace: () -> Unit = {},
    onSendSuperEmoji: (Int) -> Unit = {},
    onAfterSendSticker: () -> Unit = {},
    onClose: () -> Unit,
    onPanelPress: () -> Unit = {},
    isVisible: Boolean = true,
    maxHeightDp: Float = MAX_EMOJI_PANEL_HEIGHT_DP,
    maxWidthDp: Float = 0f,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val scope = rememberCoroutineScope()
    val mediaCache = LocalMediaCache.current

    val stickerIndex = store.localStickerIndex
    val localPacks = stickerIndex.packs
    val localPageCount = localPacks.size.coerceAtLeast(1)
    val pageCount = PAGE_LOCAL_START + localPageCount

    val initialPage = remember {
        resolveEmojiPanelPage(stickerIndex.lastPanelTabKey, localPacks).coerceIn(0, pageCount - 1)
    }
    val pagerState = rememberPagerState(initialPage = initialPage) { pageCount }
    val tabRowState = rememberLazyListState()

    var faceQuery by remember { mutableStateOf("") }
    var stickerQuery by remember { mutableStateOf("") }
    var prevLocalPackCount by remember { mutableIntStateOf(localPacks.size) }
    var hasSyncedInitialTab by remember { mutableStateOf(false) }
    var lastReportedTabKey by remember { mutableStateOf(stickerIndex.lastPanelTabKey) }
    var isPickingImportSource by remember { mutableStateOf(false) }

    var showImportDialog by remember { mutableStateOf(false) }
    var importTargetPackId by remember { mutableStateOf<String?>(null) }
    var importPackNameInput by remember { mutableStateOf("") }

    var managingPackId by remember { mutableStateOf<String?>(null) }
    var renamePackInput by remember { mutableStateOf("") }

    var previewRemoteSticker by remember { mutableStateOf<StickerItem?>(null) }
    var pendingSaveRemoteSticker by remember { mutableStateOf<StickerItem?>(null) }
    var preferPrependOnSave by remember { mutableStateOf(true) }
    var previewLocalSticker by remember { mutableStateOf<Pair<LocalStickerPack, LocalStickerEntry>?>(null) }
    var showClearRecentDialog by remember { mutableStateOf(false) }

    val packsById = remember(localPacks) { localPacks.associateBy { it.id } }

    LaunchedEffect(isVisible) {
        if (isVisible) {
            delay(300L)
            store.refreshLocalStickers()
        }
    }
    val validRecentStickers = remember(stickerIndex.recentStickers, packsById) {
        stickerIndex.recentStickers.filter { entry ->
            when (entry) {
                is RecentStickerEntry.Remote -> entry.url.isNotBlank()
                is RecentStickerEntry.Local -> {
                    val pack = packsById[entry.packId]
                    val existsInPack = pack?.stickers?.any { it.id == entry.stickerId } == true
                    val file = store.resolveLocalStickerFile(entry.packId, entry.fileName)
                    existsInPack && file != null
                }
            }
        }
    }

    LaunchedEffect(pageCount) {
        if (pagerState.currentPage >= pageCount) {
            pagerState.scrollToPage((pageCount - 1).coerceAtLeast(0))
        }
    }

    LaunchedEffect(localPacks.size) {
        if (localPacks.size > prevLocalPackCount && localPacks.isNotEmpty()) {
            pagerState.animateScrollToPage(PAGE_LOCAL_START + localPacks.lastIndex)
        }
        prevLocalPackCount = localPacks.size
    }

    LaunchedEffect(isVisible, pagerState.currentPage, localPacks) {
        if (!isVisible) return@LaunchedEffect
        // Tab bar has a divider item at index 3, so local pack pages shift by +1.
        val tabIndex = (if (pagerState.currentPage >= PAGE_LOCAL_START) {
            pagerState.currentPage + 1
        } else {
            pagerState.currentPage
        }).coerceAtLeast(0)
        val layoutInfo = tabRowState.layoutInfo
        val visibleItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == tabIndex }
        val isFullyVisible = visibleItem != null &&
            visibleItem.offset >= layoutInfo.viewportStartOffset &&
            (visibleItem.offset + visibleItem.size) <= layoutInfo.viewportEndOffset
        if (!isFullyVisible) {
            if (!hasSyncedInitialTab) {
                tabRowState.scrollToItem(tabIndex)
            } else {
                tabRowState.animateScrollToItem(tabIndex)
            }
        }
        hasSyncedInitialTab = true
        val encoded = encodeEmojiPanelTabKey(pagerState.currentPage, localPacks)
        if (encoded != lastReportedTabKey) {
            lastReportedTabKey = encoded
            store.updateLastEmojiPanelTab(encoded)
        }
        if (pagerState.currentPage == PAGE_ROAMING_STAMPS &&
            store.roamingStamps.isEmpty() &&
            !store.isLoadingStamps
        ) {
            store.loadRoamingStamps()
        }
    }

    fun openImportDialog(targetPackId: String?) {
        importTargetPackId = targetPackId
        importPackNameInput = ""
        showImportDialog = true
    }

    fun copyRemoteSticker(url: String) {
        scope.launch {
            val bytes = withContext(mediaFileIoDispatcher) {
                if (url.startsWith("file://")) {
                    val path = DesktopPlatform.fileUriToPath(url) ?: url.removePrefix("file://")
                    File(path).takeIf { it.exists() && it.isFile }?.readBytes()
                } else {
                    val cached = mediaCache?.getCachedFileByUrl(url, touchAccess = true)
                    val resolved = cached ?: mediaCache?.downloadAndCache(
                        cacheKey = "sticker_copy_${url.hashCode()}",
                        roomId = roomId,
                        messageId = "sticker",
                        category = MediaCacheCategory.STICKERS,
                        url = url,
                    )?.getOrNull()
                    if (resolved != null && resolved.exists()) {
                        resolved.readBytes()
                    } else {
                        null
                    }
                }
            }
            val copied = bytes != null && withContext(mediaFileIoDispatcher) {
                DesktopPlatform.copyImageToClipboard(bytes)
            }
            store.emitLocalToast(if (copied) "已复制表情到剪贴板" else "复制表情失败")
        }
    }

    fun copyQqFace(faceId: Int) {
        scope.launch {
            val copied = withContext(Dispatchers.IO) {
                val bytes = loadBundledQqFaceBytes(faceId) ?: return@withContext false
                DesktopPlatform.copyImageToClipboard(bytes)
            }
            store.emitLocalToast(if (copied) "已复制表情到剪贴板" else "复制表情失败")
        }
    }

    fun copyLocalSticker(file: File?) {
        scope.launch {
            val copied = withContext(Dispatchers.IO) {
                val bytes = file?.takeIf { it.exists() && it.isFile }?.readBytes()
                    ?: return@withContext false
                DesktopPlatform.copyImageToClipboard(bytes)
            }
            store.emitLocalToast(if (copied) "已复制表情到剪贴板" else "复制表情失败")
        }
    }

    fun requestImportImages(targetPackId: String?, newPackName: String?) {
        if (isPickingImportSource || store.isImportingStickers) return
        isPickingImportSource = true
        scope.launch {
            try {
                val files = withContext(Dispatchers.IO) {
                    DesktopPlatform.pickOpenFiles(
                        title = "选择本地表情图片",
                        multiSelection = true,
                        extensions = listOf("png", "jpg", "jpeg", "webp", "gif"),
                    )
                }
                if (files.isNotEmpty()) {
                    store.importLocalStickerFiles(
                        files = files,
                        targetPackId = targetPackId,
                        newPackName = newPackName,
                    )
                }
            } finally {
                isPickingImportSource = false
            }
        }
    }

    fun requestImportZip(targetPackId: String?, newPackName: String?) {
        if (isPickingImportSource || store.isImportingStickers) return
        isPickingImportSource = true
        scope.launch {
            try {
                val zips = withContext(Dispatchers.IO) {
                    DesktopPlatform.pickOpenFiles(
                        title = "选择表情 ZIP 压缩包",
                        multiSelection = false,
                        extensions = listOf("zip"),
                    )
                }
                zips.firstOrNull()?.let { zipFile ->
                    store.importLocalStickerZip(
                        zipFile = zipFile,
                        targetPackId = targetPackId,
                        newPackName = newPackName,
                    )
                }
            } finally {
                isPickingImportSource = false
            }
        }
    }

    fun requestImportFolder(targetPackId: String?, newPackName: String?) {
        if (isPickingImportSource || store.isImportingStickers) return
        isPickingImportSource = true
        scope.launch {
            try {
                val dir = withContext(Dispatchers.IO) {
                    DesktopPlatform.pickDirectory("选择包含表情的文件夹")
                }
                if (dir != null) {
                    store.importLocalStickerDirectory(
                        dir = dir,
                        targetPackId = targetPackId,
                        newPackName = newPackName,
                    )
                }
            } finally {
                isPickingImportSource = false
            }
        }
    }

    fun requestImportFromClipboard(targetPackId: String?, newPackName: String?) {
        if (isPickingImportSource || store.isImportingStickers) return
        isPickingImportSource = true
        scope.launch {
            try {
                val (clipFiles, clipImage) = withContext(Dispatchers.IO) {
                    val files = DesktopPlatform.readClipboardFiles()
                    val img = if (files.isEmpty()) DesktopPlatform.readClipboardImage() else null
                    files to img
                }
                when {
                    clipFiles.size == 1 && clipFiles.first().extension.equals("zip", ignoreCase = true) -> {
                        store.importLocalStickerZip(
                            zipFile = clipFiles.first(),
                            targetPackId = targetPackId,
                            newPackName = newPackName,
                        )
                    }
                    clipFiles.isNotEmpty() -> {
                        store.importLocalStickerFiles(
                            files = clipFiles,
                            targetPackId = targetPackId,
                            newPackName = newPackName,
                        )
                    }
                    clipImage != null && clipImage.bytes.isNotEmpty() -> {
                        val resolvedNewPack = newPackName ?: if (targetPackId == null) "剪贴板表情" else null
                        store.saveImageToLocalStickers(
                            bytes = clipImage.bytes,
                            fileNameHint = "clipboard.${clipImage.extension.ifBlank { "png" }}",
                            mimeType = clipImage.mimeType,
                            targetPackId = targetPackId,
                            newPackName = resolvedNewPack,
                            prepend = false,
                        )
                    }
                    else -> {
                        store.emitLocalToast("剪贴板中没有可导入的表情图片")
                    }
                }
            } finally {
                isPickingImportSource = false
            }
        }
    }

    val currentRoomId by rememberUpdatedState(roomId)
    val currentOnClose by rememberUpdatedState(onClose)
    val currentOnSendSuperEmoji by rememberUpdatedState(onSendSuperEmoji)
    val currentOnAfterSendSticker by rememberUpdatedState(onAfterSendSticker)

    fun sendRemoteSticker(sticker: StickerItem) {
        val targetUrl = sticker.url.ifBlank { sticker.thumbnailUrl }
        val thumbUrl = sticker.thumbnailUrl.ifBlank { targetUrl }
        if (targetUrl.isNotBlank() && store.sendSticker(currentRoomId, targetUrl, thumbUrl)) {
            if (shouldAutoCloseEmojiPanelAfterSend(store.prefsState.emojiPanelPinned)) {
                currentOnClose()
            }
            currentOnAfterSendSticker()
        }
    }

    fun sendLocalSticker(pack: LocalStickerPack, entry: LocalStickerEntry) {
        if (store.sendLocalSticker(currentRoomId, pack.id, entry)) {
            if (shouldAutoCloseEmojiPanelAfterSend(store.prefsState.emojiPanelPinned)) {
                currentOnClose()
            }
            currentOnAfterSendSticker()
        }
    }

    val isEmojiPanelPinned = store.prefsState.emojiPanelPinned
    val toggleEmojiPanelPinned: () -> Unit = { store.toggleEmojiPanelPinned() }
    val dropletMorphState = LocalDropletMorphContext.current?.state
    // Defer heavy multi-frame animated GIF/WebP decoding & playback until the ~250ms droplet
    // opening animation settles so Frame 1..15 keep 100% of CPU/GPU budget (static first frame
    // still renders immediately with zero visual pop).
    val isPanelSettledOpen = if (dropletMorphState != null) {
        dropletMorphState.isOpen && dropletMorphState.isPanelSettled
    } else {
        isVisible
    }
    val importBusy = store.isImportingStickers || isPickingImportSource
    var panelHeightDp by remember { mutableFloatStateOf(store.prefsState.emojiPanelHeightDp) }
    LaunchedEffect(store.prefsState.emojiPanelHeightDp) {
        panelHeightDp = store.prefsState.emojiPanelHeightDp
    }
    val effectiveMaxHeightDp = maxHeightDp.coerceAtLeast(MIN_EMOJI_PANEL_HEIGHT_DP)
    val clampedHeightDp = panelHeightDp.coerceIn(MIN_EMOJI_PANEL_HEIGHT_DP, effectiveMaxHeightDp)
    var panelWidthDp by remember { mutableStateOf(store.prefsState.emojiPanelWidthDp) }
    LaunchedEffect(store.prefsState.emojiPanelWidthDp) {
        panelWidthDp = store.prefsState.emojiPanelWidthDp
    }
    val effectiveMaxWidthDp = if (maxWidthDp.isFinite() && maxWidthDp > 0f) maxWidthDp else 0f
    val resolvedWidthDp = resolveDesktopEmojiPanelWidthDp(
        preferredWidthDp = panelWidthDp,
        maxWidthDp = effectiveMaxWidthDp,
    )
    val widthModifier = if (panelWidthDp == null) {
        Modifier.fillMaxWidth()
    } else {
        Modifier.width((resolvedWidthDp ?: DEFAULT_FALLBACK_EMOJI_PANEL_WIDTH_DP).dp)
    }

    GlassPanel(
        elevated = true,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .then(widthModifier)
            .height(clampedHeightDp.dp)
            .onPointerEvent(PointerEventType.Press, PointerEventPass.Main) { onPanelPress() },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                DesktopEmojiPanelResizeHandle(
                    onDragDeltaDp = { deltaDp ->
                        val base = panelHeightDp.coerceIn(MIN_EMOJI_PANEL_HEIGHT_DP, effectiveMaxHeightDp)
                        panelHeightDp = (base + deltaDp).coerceIn(MIN_EMOJI_PANEL_HEIGHT_DP, effectiveMaxHeightDp)
                    },
                    onDragFinished = {
                        store.setEmojiPanelHeightDp(panelHeightDp)
                    },
                )
                HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { page ->
                val isPageActive = shouldAnimateStickerPanelPage(
                    isPanelVisible = isVisible && isPanelSettledOpen,
                    currentPage = pagerState.currentPage,
                    targetPage = page,
                )
                when (page) {
                    PAGE_QQ_FACE -> {
                        QqFacePage(
                            query = faceQuery,
                            onQueryChange = { faceQuery = it },
                            recentFaceIds = stickerIndex.recentFaceIds,
                            isPinned = isEmojiPanelPinned,
                            onTogglePinned = toggleEmojiPanelPinned,
                            onSelectFace = { faceId ->
                                store.recordRecentQqFace(faceId)
                                onInsertFaceToken("[Face: $faceId]")
                            },
                            onSendSuperEmoji = { currentOnSendSuperEmoji(it) },
                            onCopyFace = { copyQqFace(it) },
                        )
                    }

                    PAGE_ROAMING_STAMPS -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            PanelSectionHeader(
                                title = "收藏表情",
                                countText = "${store.roamingStamps.size} 张",
                                isPinned = isEmojiPanelPinned,
                                onTogglePinned = toggleEmojiPanelPinned,
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                RemoteStickerGridPage(
                                    items = store.roamingStamps,
                                    isBusy = store.isLoadingStamps,
                                    emptyHint = "暂无收藏表情，可点右下角刷新拉取",
                                    minCellSize = 68.dp,
                                    roomId = roomId,
                                    cachePrefix = "roam",
                                    messageIdTag = "roaming",
                                    isPageActive = isPageActive,
                                    onClickSticker = { sendRemoteSticker(it) },
                                    onPreviewSticker = { previewRemoteSticker = it },
                                    onCopySticker = { copyRemoteSticker(it.url.ifBlank { it.thumbnailUrl }) },
                                    onSaveSticker = { pendingSaveRemoteSticker = it },
                                )
                            }
                        }
                    }

                    PAGE_RECENT_STICKERS -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            PanelSectionHeader(
                                title = "最近使用",
                                countText = "${validRecentStickers.size} 个",
                                isPinned = isEmojiPanelPinned,
                                onTogglePinned = toggleEmojiPanelPinned,
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                RecentStickersPage(
                                    items = validRecentStickers,
                                    roomId = roomId,
                                    resolveLocalStickerFile = store::resolveLocalStickerFile,
                                    isPageActive = isPageActive,
                                    onClickRemote = { entry ->
                                        sendRemoteSticker(StickerItem(url = entry.url, thumbnailUrl = entry.thumbnailUrl))
                                    },
                                    onPreviewRemote = { entry ->
                                        previewRemoteSticker = StickerItem(url = entry.url, thumbnailUrl = entry.thumbnailUrl)
                                    },
                                    onCopyRemote = { entry ->
                                        copyRemoteSticker(entry.url.ifBlank { entry.thumbnailUrl })
                                    },
                                    onSaveRemote = { entry ->
                                        pendingSaveRemoteSticker = StickerItem(url = entry.url, thumbnailUrl = entry.thumbnailUrl)
                                    },
                                    onClickLocal = { entry ->
                                        val pack = packsById[entry.packId]
                                        val stickerEntry = pack?.stickers?.firstOrNull { it.id == entry.stickerId }
                                        if (pack != null && stickerEntry != null) {
                                            sendLocalSticker(pack, stickerEntry)
                                        }
                                    },
                                    onPreviewLocal = { entry ->
                                        val pack = packsById[entry.packId]
                                        val stickerEntry = pack?.stickers?.firstOrNull { it.id == entry.stickerId }
                                        if (pack != null && stickerEntry != null) {
                                            previewLocalSticker = pack to stickerEntry
                                        }
                                    },
                                    onCopyLocal = { entry ->
                                        copyLocalSticker(store.resolveLocalStickerFile(entry.packId, entry.fileName))
                                    },
                                    onRemoveRecent = { entry ->
                                        store.removeRecentSticker(entry.key)
                                    },
                                )
                            }
                        }
                    }

                    PAGE_STICKER_SEARCH -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                DesktopSearchField(
                                    query = stickerQuery,
                                    onQueryChange = { stickerQuery = it },
                                    placeholder = "输入关键词搜索 QQ 表情…",
                                    onSubmit = {
                                        if (!store.isSearchingStickers && stickerQuery.isNotBlank()) {
                                            store.searchStickers(stickerQuery)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    text = if (store.isSearchingStickers) "搜索中" else "搜索",
                                    enabled = !store.isSearchingStickers && stickerQuery.isNotBlank(),
                                    onClick = { store.searchStickers(stickerQuery) },
                                )
                                DesktopPinChipButton(
                                    pinned = isEmojiPanelPinned,
                                    onClick = toggleEmojiPanelPinned,
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                RemoteStickerGridPage(
                                    items = store.stickerSearchResults,
                                    isBusy = store.isSearchingStickers,
                                    emptyHint = "输入关键词后点击搜索（右键可预览或存到本地）",
                                    minCellSize = 78.dp,
                                    roomId = roomId,
                                    cachePrefix = "search",
                                    messageIdTag = "sticker_search",
                                    isPageActive = isPageActive,
                                    onClickSticker = { sendRemoteSticker(it) },
                                    onPreviewSticker = { previewRemoteSticker = it },
                                    onCopySticker = { copyRemoteSticker(it.url.ifBlank { it.thumbnailUrl }) },
                                    onSaveSticker = { pendingSaveRemoteSticker = it },
                                )
                            }
                        }
                    }

                    else -> {
                        if (localPacks.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                LocalLibraryEmptyOnboarding(
                                    isImporting = importBusy,
                                    onImportImages = { requestImportImages(null, null) },
                                    onImportZip = { requestImportZip(null, null) },
                                    onImportFolder = { requestImportFolder(null, null) },
                                    onImportClipboard = { requestImportFromClipboard(null, null) },
                                )
                                DesktopPinChipButton(
                                    pinned = isEmojiPanelPinned,
                                    onClick = toggleEmojiPanelPinned,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        } else {
                            val packIndex = (page - PAGE_LOCAL_START).coerceIn(0, localPacks.lastIndex)
                            val pack = localPacks[packIndex]
                            LocalStickerPackPage(
                                pack = pack,
                                roomId = roomId,
                                resolveLocalStickerFile = store::resolveLocalStickerFile,
                                isPageActive = isPageActive,
                                isPinned = isEmojiPanelPinned,
                                onTogglePinned = toggleEmojiPanelPinned,
                                onAddMore = { openImportDialog(pack.id) },
                                onManagePack = {
                                    renamePackInput = pack.name
                                    managingPackId = pack.id
                                },
                                onClickSticker = { entry -> sendLocalSticker(pack, entry) },
                                onPreviewSticker = { entry -> previewLocalSticker = pack to entry },
                                onCopySticker = { entry ->
                                    copyLocalSticker(store.resolveLocalStickerFile(pack.id, entry.fileName))
                                },
                                onDeleteSticker = { entry ->
                                    store.deleteLocalSticker(pack.id, entry.id)
                                },
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(liuli.hairline),
            )

            val density = LocalDensity.current
            val wheelStepPx = with(density) { 48.dp.toPx() }
            val arrowStepPx = with(density) { 140.dp.toPx() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (tabRowState.canScrollBackward) {
                    TabScrollArrowButton(
                        icon = MiuixIcons.ChevronBackward,
                        contentDescription = "向左滚动标签",
                        onClick = { scope.launch { tabRowState.animateScrollBy(-arrowStepPx) } },
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .onPointerEvent(PointerEventType.Scroll, PointerEventPass.Initial) { event ->
                            val firstChange = event.changes.firstOrNull() ?: return@onPointerEvent
                            val dx = firstChange.scrollDelta.x
                            val dy = firstChange.scrollDelta.y
                            val rawDelta = if (kotlin.math.abs(dx) > kotlin.math.abs(dy)) dx else dy
                            if (rawDelta != 0f) {
                                event.changes.forEach { it.consume() }
                                scope.launch { tabRowState.scrollBy(rawDelta * wheelStepPx) }
                            }
                        }
                        .pointerInput(tabRowState) {
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial,
                                )
                                // 触控事件交由 LazyRow 原生 Scrollable 处理（支持惯性滑行）
                                if (down.type != PointerType.Mouse) return@awaitEachGesture
                                var totalDx = 0f
                                var dragging = false
                                var prevX = down.position.x
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                        ?: break
                                    if (!change.pressed) {
                                        if (dragging) change.consume()
                                        break
                                    }
                                    val deltaX = change.position.x - prevX
                                    prevX = change.position.x
                                    totalDx += deltaX
                                    if (!dragging && kotlin.math.abs(totalDx) > viewConfiguration.touchSlop) {
                                        dragging = true
                                    }
                                    if (dragging) {
                                        change.consume()
                                        tabRowState.dispatchRawDelta(-deltaX)
                                    }
                                }
                            }
                        },
                ) {
                    val tabCoverMaxDimPx = quantizeDecodeDimensionPx(24f, LocalDensity.current.density, minPx = 48, maxPx = 96)
                    LazyRow(
                        state = tabRowState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                    item(key = "tab_qq_face", contentType = "tab_builtin") {
                        PanelTabButton(
                            selected = pagerState.currentPage == PAGE_QQ_FACE,
                            tooltip = "QQ 表情",
                            onClick = { scope.launch { pagerState.animateScrollToPage(PAGE_QQ_FACE) } },
                        ) { tint ->
                            ComposerSmileyIcon(tint = tint, modifier = Modifier.size(20.dp))
                        }
                    }
                    item(key = "tab_roaming", contentType = "tab_builtin") {
                        PanelTabButton(
                            selected = pagerState.currentPage == PAGE_ROAMING_STAMPS,
                            tooltip = "收藏表情",
                            onClick = { scope.launch { pagerState.animateScrollToPage(PAGE_ROAMING_STAMPS) } },
                        ) { tint ->
                            Icon(
                                imageVector = MiuixIcons.Favorites,
                                contentDescription = "收藏表情",
                                tint = tint,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    item(key = "tab_recent", contentType = "tab_builtin") {
                        PanelTabButton(
                            selected = pagerState.currentPage == PAGE_RECENT_STICKERS,
                            tooltip = "最近使用",
                            onClick = { scope.launch { pagerState.animateScrollToPage(PAGE_RECENT_STICKERS) } },
                        ) { tint ->
                            Icon(
                                imageVector = MiuixIcons.Recent,
                                contentDescription = "最近使用",
                                tint = tint,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    item(key = "tab_search", contentType = "tab_builtin") {
                        PanelTabButton(
                            selected = pagerState.currentPage == PAGE_STICKER_SEARCH,
                            tooltip = "搜图",
                            onClick = { scope.launch { pagerState.animateScrollToPage(PAGE_STICKER_SEARCH) } },
                        ) { tint ->
                            Icon(
                                imageVector = MiuixIcons.Search,
                                contentDescription = "搜图",
                                tint = tint,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    item(key = "tab_divider", contentType = "tab_divider") {
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 3.dp)
                                .width(1.dp)
                                .height(20.dp)
                                .background(liuli.hairline),
                        )
                    }
                    if (localPacks.isEmpty()) {
                        item(key = "tab_local_empty", contentType = "tab_builtin") {
                            PanelTabButton(
                                selected = pagerState.currentPage == PAGE_LOCAL_START,
                                tooltip = "本地表情库",
                                onClick = { scope.launch { pagerState.animateScrollToPage(PAGE_LOCAL_START) } },
                            ) { tint ->
                                Icon(
                                    imageVector = MiuixIcons.Folder,
                                    contentDescription = "本地表情库",
                                    tint = tint,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = localPacks,
                            key = { _, pack -> "tab_pack_${pack.id}" },
                            contentType = { _, _ -> "tab_pack" },
                        ) { idx, pack ->
                            val targetPage = PAGE_LOCAL_START + idx
                            val selected = pagerState.currentPage == targetPage
                            val firstEntry = pack.stickers.firstOrNull()
                            val coverFile = firstEntry?.let { first ->
                                store.resolveLocalStickerFile(pack.id, first.fileName)
                            }
                            PanelTabButton(
                                selected = selected,
                                tooltip = pack.name,
                                onClick = { scope.launch { pagerState.animateScrollToPage(targetPage) } },
                            ) { tint ->
                                var coverFailed by remember(coverFile) { mutableStateOf(coverFile == null) }
                                if (firstEntry != null && coverFile != null && !coverFailed) {
                                    CachedMediaImage(
                                        cacheKey = "local_tab_${pack.id}_${firstEntry.id}",
                                        roomId = 0L,
                                        messageId = firstEntry.id,
                                        category = MediaCacheCategory.STICKERS,
                                        url = "file://${coverFile.absolutePath}",
                                        mimeType = firstEntry.mimeType,
                                        contentDescription = pack.name,
                                        contentScale = ContentScale.Crop,
                                        animated = false,
                                        maxDimensionPx = tabCoverMaxDimPx,
                                        showLoadingSpinner = false,
                                        onError = { coverFailed = true },
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(RoundedCornerShape(6.dp)),
                                    )
                                } else {
                                    Icon(
                                        imageVector = MiuixIcons.Folder,
                                        contentDescription = pack.name,
                                        tint = tint,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                        }
                    }
                    item(key = "tab_import_add", contentType = "tab_builtin") {
                        PanelTabButton(
                            selected = false,
                            tooltip = "导入本地表情包",
                            onClick = { openImportDialog(targetPackId = null) },
                        ) { tint ->
                            Icon(
                                imageVector = MiuixIcons.AddCircle,
                                contentDescription = "导入本地表情包",
                                tint = tint,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    }
                    DesktopHorizontalScrollbarOverlay(
                        listState = tabRowState,
                        compact = true,
                        bottomPadding = 0.dp,
                        horizontalPadding = 2.dp,
                    )
                }

                if (tabRowState.canScrollForward) {
                    Spacer(modifier = Modifier.width(2.dp))
                    TabScrollArrowButton(
                        icon = MiuixIcons.ChevronForward,
                        contentDescription = "向右滚动标签",
                        onClick = { scope.launch { tabRowState.animateScrollBy(arrowStepPx) } },
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                when {
                    pagerState.currentPage == PAGE_QQ_FACE -> {
                        TabActionIconButton(
                            tooltip = "退格",
                            onClick = onBackspace,
                        ) {
                            ComposerBackspaceIcon(
                                tint = liuli.onGlass,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    pagerState.currentPage == PAGE_ROAMING_STAMPS -> {
                        TabActionIconButton(
                            tooltip = "刷新收藏表情",
                            onClick = { store.loadRoamingStamps(forceRefresh = true) },
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Refresh,
                                contentDescription = "刷新收藏表情",
                                tint = liuli.onGlass,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    pagerState.currentPage == PAGE_RECENT_STICKERS && validRecentStickers.isNotEmpty() -> {
                        TabActionIconButton(
                            tooltip = "清空最近使用",
                            onClick = { showClearRecentDialog = true },
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Delete,
                                contentDescription = "清空最近使用",
                                tint = liuli.onGlass,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    pagerState.currentPage >= PAGE_LOCAL_START && localPacks.isNotEmpty() -> {
                        val packIdx = (pagerState.currentPage - PAGE_LOCAL_START).coerceIn(0, localPacks.lastIndex)
                        val activePack = localPacks[packIdx]
                        TabActionIconButton(
                            tooltip = "管理表情包",
                            onClick = {
                                renamePackInput = activePack.name
                                managingPackId = activePack.id
                            },
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Settings,
                                contentDescription = "管理表情包",
                                tint = liuli.onGlass,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
            }
            DesktopEmojiPanelWidthResizeHandle(
                onDragDeltaDp = { deltaDp ->
                    panelWidthDp = applyDesktopEmojiPanelWidthDrag(panelWidthDp, deltaDp, effectiveMaxWidthDp)
                },
                onDragFinished = {
                    val persisted = finalizeDesktopEmojiPanelWidthForPersistence(panelWidthDp, effectiveMaxWidthDp)
                    panelWidthDp = persisted
                    store.setEmojiPanelWidthDp(persisted)
                },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(top = 18.dp),
            )
        }
    }

    if (showImportDialog) {
        val targetPack = importTargetPackId?.let { id -> localPacks.firstOrNull { it.id == id } }
        DesktopModalDialog(
            title = if (targetPack != null) "添加到「${targetPack.name}」" else "导入本地表情包",
            subtitle = if (targetPack != null) {
                "选择图片、ZIP 压缩包、本地目录或剪贴板内容追加到当前表情包"
            } else {
                "支持多选图片、ZIP 压缩包（如 TG/FunBox 导出包）、文件夹或剪贴板导入"
            },
            onDismiss = { showImportDialog = false },
            width = 430.dp,
            footer = {
                TextButton(text = "取消", onClick = { showImportDialog = false })
            },
        ) {
            if (targetPack == null) {
                DesktopCompactTextField(
                    value = importPackNameInput,
                    onValueChange = { importPackNameInput = it },
                    placeholder = "表情包名称（可选，留空自动命名）",
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
            val customName = importPackNameInput.trim().takeIf { it.isNotEmpty() }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ImportSourceOptionRow(
                    icon = MiuixIcons.Image,
                    title = "选择多张图片",
                    subtitle = "支持 PNG / JPG / WebP / GIF 动图",
                    enabled = !importBusy,
                    onClick = {
                        showImportDialog = false
                        requestImportImages(targetPack?.id, customName)
                    },
                )
                ImportSourceOptionRow(
                    icon = MiuixIcons.AddCircle,
                    title = "导入 ZIP 表情压缩包",
                    subtitle = "自动扫描包内图片并跳过无关文件",
                    enabled = !importBusy,
                    onClick = {
                        showImportDialog = false
                        requestImportZip(targetPack?.id, customName)
                    },
                )
                ImportSourceOptionRow(
                    icon = MiuixIcons.Folder,
                    title = "导入本地表情文件夹",
                    subtitle = "读取目录内的静态与动态表情图（含子目录）",
                    enabled = !importBusy,
                    onClick = {
                        showImportDialog = false
                        requestImportFolder(targetPack?.id, customName)
                    },
                )
                ImportSourceOptionRow(
                    icon = MiuixIcons.Paste,
                    title = "从剪贴板导入",
                    subtitle = "直接导入剪贴板中的图片或表情文件",
                    enabled = !importBusy,
                    onClick = {
                        showImportDialog = false
                        requestImportFromClipboard(targetPack?.id, customName)
                    },
                )
            }
        }
    }

    val activeManagePack = managingPackId?.let { id -> localPacks.firstOrNull { it.id == id } }
    if (activeManagePack != null) {
        val packIdx = localPacks.indexOfFirst { it.id == activeManagePack.id }
        DesktopModalDialog(
            title = "管理「${activeManagePack.name}」",
            subtitle = "共 ${activeManagePack.stickers.size} 个本地表情",
            onDismiss = { managingPackId = null },
            width = 410.dp,
            footer = {
                TextButton(
                    text = "删除表情包",
                    colors = ButtonDefaults.textButtonColors(textColor = Color(0xFFEF4444)),
                    onClick = {
                        store.deleteLocalStickerPack(activeManagePack.id)
                        managingPackId = null
                    },
                )
                Spacer(modifier = Modifier.weight(1f))
                TextButton(text = "关闭", onClick = { managingPackId = null })
                Spacer(modifier = Modifier.width(6.dp))
                TextButton(
                    text = "保存名称",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    enabled = activeManagePack.id.isNotEmpty() && renamePackInput.isNotBlank(),
                    onClick = {
                        store.renameLocalStickerPack(activeManagePack.id, renamePackInput)
                        managingPackId = null
                    },
                )
            },
        ) {
            if (activeManagePack.id.isNotEmpty()) {
                DesktopCompactTextField(
                    value = renamePackInput,
                    onValueChange = { renamePackInput = it },
                    placeholder = "表情包名称",
                    onSubmit = {
                        if (renamePackInput.isNotBlank()) {
                            store.renameLocalStickerPack(activeManagePack.id, renamePackInput)
                            managingPackId = null
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(10.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PanelActionPill(
                    label = "左移",
                    enabled = packIdx > 0,
                    onClick = {
                        store.moveLocalStickerPack(activeManagePack.id, -1)
                        scope.launch {
                            pagerState.animateScrollToPage((PAGE_LOCAL_START + packIdx - 1).coerceAtLeast(PAGE_LOCAL_START))
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) { tint ->
                    Icon(
                        imageVector = MiuixIcons.ChevronBackward,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(16.dp),
                    )
                }
                PanelActionPill(
                    label = "右移",
                    enabled = packIdx in 0 until localPacks.lastIndex,
                    onClick = {
                        store.moveLocalStickerPack(activeManagePack.id, 1)
                        scope.launch {
                            pagerState.animateScrollToPage(PAGE_LOCAL_START + packIdx + 1)
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) { tint ->
                    Icon(
                        imageVector = MiuixIcons.ChevronForward,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(16.dp),
                    )
                }
                PanelActionPill(
                    label = "添加表情",
                    enabled = true,
                    onClick = {
                        managingPackId = null
                        openImportDialog(activeManagePack.id)
                    },
                    modifier = Modifier.weight(1f),
                ) { tint ->
                    Icon(
                        imageVector = MiuixIcons.Add,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }

    previewRemoteSticker?.let { sticker ->
        val previewUrl = sticker.url.ifBlank { sticker.thumbnailUrl }
        DesktopModalDialog(
            title = "表情预览",
            onDismiss = { previewRemoteSticker = null },
            width = 340.dp,
            footer = {
                TextButton(text = "取消", onClick = { previewRemoteSticker = null })
                Spacer(modifier = Modifier.width(6.dp))
                TextButton(
                    text = "存到表情库",
                    onClick = {
                        pendingSaveRemoteSticker = sticker
                        previewRemoteSticker = null
                    },
                )
                Spacer(modifier = Modifier.width(6.dp))
                TextButton(
                    text = "发送",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        previewRemoteSticker = null
                        sendRemoteSticker(sticker)
                    },
                )
            },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp),
                contentAlignment = Alignment.Center,
            ) {
                val previewMaxDimPx = quantizeDecodeDimensionPx(132f, LocalDensity.current.density, minPx = 192, maxPx = 384)
                CachedMediaImage(
                    cacheKey = "preview_remote_${previewUrl.hashCode()}",
                    roomId = roomId,
                    messageId = "sticker_preview",
                    category = MediaCacheCategory.STICKERS,
                    url = previewUrl,
                    contentDescription = "表情预览",
                    contentScale = ContentScale.Fit,
                    animated = true,
                    maxDimensionPx = previewMaxDimPx,
                    spinnerSize = 28.dp,
                    modifier = Modifier.size(132.dp),
                )
            }
        }
    }

    pendingSaveRemoteSticker?.let { sticker ->
        val targetUrl = sticker.url.ifBlank { sticker.thumbnailUrl }
        DesktopSaveToStickerPackDialog(
            packs = localPacks,
            resolveStickerFile = store::resolveLocalStickerFile,
            initialPrepend = preferPrependOnSave,
            onSaveToPack = { packId, prepend ->
                preferPrependOnSave = prepend
                store.saveRemoteImageToLocalStickers(url = targetUrl, targetPackId = packId, prepend = prepend)
                pendingSaveRemoteSticker = null
            },
            onCreateAndSave = { packName, prepend ->
                preferPrependOnSave = prepend
                store.saveRemoteImageToLocalStickers(url = targetUrl, newPackName = packName, prepend = prepend)
                pendingSaveRemoteSticker = null
            },
            onDismiss = { pendingSaveRemoteSticker = null },
        )
    }

    previewLocalSticker?.let { (pack, entry) ->
        val file = store.resolveLocalStickerFile(pack.id, entry.fileName)
        DesktopModalDialog(
            title = pack.name,
            onDismiss = { previewLocalSticker = null },
            width = 340.dp,
            footer = {
                TextButton(
                    text = "移出表情包",
                    colors = ButtonDefaults.textButtonColors(textColor = Color(0xFFEF4444)),
                    onClick = {
                        store.deleteLocalSticker(pack.id, entry.id)
                        previewLocalSticker = null
                    },
                )
                Spacer(modifier = Modifier.weight(1f))
                TextButton(text = "取消", onClick = { previewLocalSticker = null })
                Spacer(modifier = Modifier.width(6.dp))
                TextButton(
                    text = "发送",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        previewLocalSticker = null
                        sendLocalSticker(pack, entry)
                    },
                )
            },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp),
                contentAlignment = Alignment.Center,
            ) {
                val previewMaxDimPx = quantizeDecodeDimensionPx(132f, LocalDensity.current.density, minPx = 192, maxPx = 384)
                var previewFailed by remember(file) { mutableStateOf(file == null) }
                if (file != null && !previewFailed) {
                    CachedMediaImage(
                        cacheKey = "preview_local_${pack.id}_${entry.id}",
                        roomId = roomId,
                        messageId = entry.id,
                        category = MediaCacheCategory.STICKERS,
                        url = "file://${file.absolutePath}",
                        mimeType = entry.mimeType,
                        contentDescription = entry.fileName,
                        contentScale = ContentScale.Fit,
                        animated = true,
                        maxDimensionPx = previewMaxDimPx,
                        showLoadingSpinner = false,
                        onError = { previewFailed = true },
                        modifier = Modifier.size(132.dp),
                    )
                } else {
                    Icon(
                        imageVector = MiuixIcons.Image,
                        contentDescription = null,
                        tint = liuli.onGlassSecondary,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
        }
    }

    if (showClearRecentDialog) {
        DesktopModalDialog(
            title = "清空最近使用",
            subtitle = "清空后不会删除收藏或本地表情包中的原图",
            onDismiss = { showClearRecentDialog = false },
            width = 340.dp,
            footer = {
                TextButton(text = "取消", onClick = { showClearRecentDialog = false })
                Spacer(modifier = Modifier.width(6.dp))
                TextButton(
                    text = "清空",
                    colors = ButtonDefaults.textButtonColors(textColor = Color(0xFFEF4444)),
                    onClick = {
                        store.clearRecentStickers()
                        showClearRecentDialog = false
                    },
                )
            },
        ) {
            Text(
                text = "确认清空「最近使用」表情记录吗？",
                fontSize = 13.sp,
                color = liuli.onGlassSecondary,
            )
        }
    }
}

internal fun resolveQqFaceCellTargetSizePx(
    iconSizeDp: Float,
    density: Float,
): Int = quantizeQqFaceDimensionPx(iconSizeDp, density)

/**
 * Binds a zero-recomposition [ChatScrollMotionState] to a sticker [LazyGridState] so animated
 * sticker thumbnails pause smoothly during fast wheel/drag scrolling and resume immediately on settle.
 */
@Composable
private fun rememberLazyGridScrollMotion(gridState: LazyGridState): ChatScrollMotionState {
    val scrollMotion = remember(gridState) { ChatScrollMotionState() }
    DisposableEffect(scrollMotion) {
        onDispose { scrollMotion.reset() }
    }
    LaunchedEffect(gridState, scrollMotion) {
        launch {
            var initialized = false
            var lastPos = -1L
            snapshotFlow {
                val idx = gridState.firstVisibleItemIndex.toLong()
                val off = gridState.firstVisibleItemScrollOffset.toLong()
                val inProgress = if (gridState.isScrollInProgress) 1L else 0L
                (idx shl 33) or ((off and 0xFFFF_FFFFL) shl 1) or inProgress
            }
                .distinctUntilChanged()
                .collect { packed ->
                    val scrolling = (packed and 1L) != 0L
                    val posOnly = packed ushr 1
                    scrollMotion.onScrollInProgressChanged(scrolling)
                    if (initialized && posOnly != lastPos) {
                        scrollMotion.onScrollActivity()
                    }
                    initialized = true
                    lastPos = posOnly
                }
        }
        scrollMotion.isScrollingFlow.collect { scrolling ->
            if (scrolling) {
                while (true) {
                    val remaining = scrollMotion.checkAndComputeRemainingSettleMs()
                    if (remaining <= 0L) break
                    delay(remaining)
                }
            }
        }
    }
    return scrollMotion
}

@Composable
private fun RecentStickersPage(
    items: List<RecentStickerEntry>,
    roomId: Long,
    resolveLocalStickerFile: (String, String) -> File?,
    isPageActive: Boolean,
    onClickRemote: (RecentStickerEntry.Remote) -> Unit,
    onPreviewRemote: (RecentStickerEntry.Remote) -> Unit,
    onCopyRemote: (RecentStickerEntry.Remote) -> Unit,
    onSaveRemote: (RecentStickerEntry.Remote) -> Unit,
    onClickLocal: (RecentStickerEntry.Local) -> Unit,
    onPreviewLocal: (RecentStickerEntry.Local) -> Unit,
    onCopyLocal: (RecentStickerEntry.Local) -> Unit,
    onRemoveRecent: (RecentStickerEntry) -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    if (items.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "暂无最近使用的表情，发送表情后会自动出现在这里",
                fontSize = 13.sp,
                color = liuli.onGlassSecondary,
            )
        }
    } else {
        val recentGridState = rememberLazyGridState()
        val recentScrollMotion = rememberLazyGridScrollMotion(recentGridState)
        val recentThumbMaxDimPx = quantizeDecodeDimensionPx(68f, LocalDensity.current.density, minPx = 96, maxPx = 256)
        Box(modifier = Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalChatScrollMotion provides recentScrollMotion) {
            LazyVerticalGrid(
                state = recentGridState,
                columns = GridCells.Adaptive(minSize = 68.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
            items(
                items = items,
                key = { it.key },
                contentType = { entry ->
                    when (entry) {
                        is RecentStickerEntry.Remote -> "recent_remote"
                        is RecentStickerEntry.Local -> "recent_local"
                    }
                },
            ) { entry ->
                when (entry) {
                    is RecentStickerEntry.Remote -> {
                        val displayUrl = entry.thumbnailUrl.ifBlank { entry.url }
                        ContextMenuArea(
                            items = {
                                listOf(
                                    LiuliContextMenuItem("预览表情", icon = MiuixIcons.Image) {
                                        onPreviewRemote(entry)
                                    },
                                    LiuliContextMenuItem("发送到当前会话", icon = MiuixIcons.Send) {
                                        onClickRemote(entry)
                                    },
                                    LiuliContextMenuItem("复制表情", icon = MiuixIcons.Copy) {
                                        onCopyRemote(entry)
                                    },
                                    LiuliContextMenuItem("存到表情库", icon = MiuixIcons.Favorites) {
                                        onSaveRemote(entry)
                                    },
                                    LiuliContextMenuItem(
                                        label = "从最近使用移除",
                                        icon = MiuixIcons.Delete,
                                        isDanger = true,
                                        dividerBefore = true,
                                    ) {
                                        onRemoveRecent(entry)
                                    },
                                )
                            },
                        ) {
                            Box(
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(liuli.hoverOverlay)
                                    .desktopInAppDraggable(
                                        enabled = true,
                                        key = "recent_remote_$displayUrl",
                                    ) {
                                        DesktopDragPayload.RemoteImage(
                                            url = entry.url.ifBlank { entry.thumbnailUrl },
                                            thumbnailUrl = displayUrl,
                                            isSticker = true,
                                            cacheKey = "recent_remote_${displayUrl.hashCode()}",
                                        )
                                    }
                                    .clickable { onClickRemote(entry) }
                                    .padding(4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CachedMediaImage(
                                    cacheKey = "recent_remote_${displayUrl.hashCode()}",
                                    roomId = roomId,
                                    messageId = "recent_sticker",
                                    category = MediaCacheCategory.STICKERS,
                                    url = displayUrl,
                                    contentDescription = "最近表情",
                                    contentScale = ContentScale.Fit,
                                    animated = isPageActive,
                                    maxDimensionPx = recentThumbMaxDimPx,
                                    maxAnimatedFrames = STICKER_PANEL_THUMB_MAX_FRAMES,
                                    maxAnimatedTotalBytes = STICKER_PANEL_THUMB_MAX_BYTES,
                                    animationTickGridMs = STICKER_PANEL_ANIM_TICK_GRID_MS,
                                    showLoadingSpinner = isPageActive,
                                    spinnerSize = 24.dp,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }

                    is RecentStickerEntry.Local -> {
                        val file = resolveLocalStickerFile(entry.packId, entry.fileName)
                        ContextMenuArea(
                            items = {
                                listOf(
                                    LiuliContextMenuItem("预览表情", icon = MiuixIcons.Image) {
                                        onPreviewLocal(entry)
                                    },
                                    LiuliContextMenuItem("发送", icon = MiuixIcons.Send) {
                                        onClickLocal(entry)
                                    },
                                    LiuliContextMenuItem("复制表情", icon = MiuixIcons.Copy) {
                                        onCopyLocal(entry)
                                    },
                                    LiuliContextMenuItem(
                                        label = "从最近使用移除",
                                        icon = MiuixIcons.Delete,
                                        isDanger = true,
                                        dividerBefore = true,
                                    ) {
                                        onRemoveRecent(entry)
                                    },
                                )
                            },
                        ) {
                            Box(
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(liuli.hoverOverlay)
                                    .desktopInAppDraggable(
                                        enabled = file != null,
                                        key = "recent_local_${entry.packId}_${entry.stickerId}",
                                    ) {
                                        file?.let {
                                            DesktopDragPayload.LocalFile(
                                                file = it,
                                                mimeType = entry.mimeType,
                                                displayName = entry.fileName,
                                                isSticker = true,
                                            )
                                        }
                                    }
                                    .clickable { onClickLocal(entry) }
                                    .padding(4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                var loadFailed by remember(file) { mutableStateOf(file == null) }
                                if (file != null && !loadFailed) {
                                    CachedMediaImage(
                                        cacheKey = "recent_local_${entry.packId}_${entry.stickerId}",
                                        roomId = roomId,
                                        messageId = entry.stickerId,
                                        category = MediaCacheCategory.STICKERS,
                                        url = "file://${file.absolutePath}",
                                        mimeType = entry.mimeType,
                                        contentDescription = entry.fileName,
                                        contentScale = ContentScale.Fit,
                                        animated = isPageActive,
                                        maxDimensionPx = recentThumbMaxDimPx,
                                        maxAnimatedFrames = STICKER_PANEL_THUMB_MAX_FRAMES,
                                        maxAnimatedTotalBytes = STICKER_PANEL_THUMB_MAX_BYTES,
                                        animationTickGridMs = STICKER_PANEL_ANIM_TICK_GRID_MS,
                                        showLoadingSpinner = false,
                                        onError = { loadFailed = true },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(
                                        imageVector = MiuixIcons.Image,
                                        contentDescription = null,
                                        tint = liuli.onGlassSecondary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
            }
            DesktopVerticalScrollbarOverlay(gridState = recentGridState, compact = true, endPadding = 6.dp)
        }
    }
}

@Composable
private fun QqFacePage(
    query: String,
    onQueryChange: (String) -> Unit,
    recentFaceIds: List<Int>,
    isPinned: Boolean,
    onTogglePinned: () -> Unit,
    onSelectFace: (Int) -> Unit,
    onSendSuperEmoji: (Int) -> Unit,
    onCopyFace: (Int) -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val allSortedIds = QqFaceCatalog.sortedAvailableAssetIds
    val superIds = QqFaceCatalog.superEmojiIds
    val remainingIds = QqFaceCatalog.remainingPickerIds
    val validRecent = remember(recentFaceIds) {
        recentFaceIds.filter { it in QqFaceCatalog.availableAssetIds }
    }
    val filteredIds = remember(query) {
        val clean = query.trim()
        if (clean.isEmpty()) {
            emptyList()
        } else {
            allSortedIds.filter { id ->
                QqFaceCatalog.displayName(id).contains(clean, ignoreCase = true) || id.toString() == clean
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DesktopSearchField(
                query = query,
                onQueryChange = onQueryChange,
                placeholder = "搜索 QQ 表情（支持名称或编号）…",
                modifier = Modifier.weight(1f),
            )
            DesktopPinChipButton(
                pinned = isPinned,
                onClick = onTogglePinned,
            )
        }
        val faceGridState = rememberLazyGridState()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            LazyVerticalGrid(
                state = faceGridState,
                columns = GridCells.Adaptive(minSize = 40.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
            if (query.isNotBlank()) {
                if (filteredIds.isEmpty()) {
                    item(key = "face_search_empty", span = { GridItemSpan(maxLineSpan) }, contentType = "face_empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "未找到匹配的 QQ 表情",
                                fontSize = 13.sp,
                                color = liuli.onGlassSecondary,
                            )
                        }
                    }
                } else {
                    items(filteredIds, key = { "search_$it" }, contentType = { "face_cell" }) { faceId ->
                        val isSuper = QqFaceCatalog.isSuperEmoji(faceId)
                        QqFaceCellWithMenu(
                            faceId = faceId,
                            iconSize = 28.dp,
                            showSuperDot = isSuper,
                            isSuper = isSuper,
                            onClick = { onSelectFace(faceId) },
                            onSelectFace = { onSelectFace(faceId) },
                            onSendSuperEmoji = { onSendSuperEmoji(faceId) },
                            onCopyFace = { onCopyFace(faceId) },
                        )
                    }
                }
            } else {
                if (validRecent.isNotEmpty()) {
                    item(key = "hdr_recent", span = { GridItemSpan(maxLineSpan) }, contentType = "face_header") {
                        FaceSectionTitle("最近使用")
                    }
                    items(validRecent, key = { "recent_$it" }, contentType = { "face_cell" }) { faceId ->
                        val isSuper = QqFaceCatalog.isSuperEmoji(faceId)
                        QqFaceCellWithMenu(
                            faceId = faceId,
                            iconSize = 28.dp,
                            showSuperDot = isSuper,
                            isSuper = isSuper,
                            onClick = { onSelectFace(faceId) },
                            onSelectFace = { onSelectFace(faceId) },
                            onSendSuperEmoji = { onSendSuperEmoji(faceId) },
                            onCopyFace = { onCopyFace(faceId) },
                        )
                    }
                }
                if (superIds.isNotEmpty()) {
                    item(key = "hdr_super", span = { GridItemSpan(maxLineSpan) }, contentType = "face_header") {
                        FaceSectionTitle(
                            title = "超级表情",
                            subtitle = "点击发送大表情 · 右键插入文本",
                        )
                    }
                    items(superIds, key = { "super_$it" }, contentType = { "face_super" }) { faceId ->
                        QqFaceCellWithMenu(
                            faceId = faceId,
                            iconSize = 30.dp,
                            showSuperDot = false,
                            isSuper = true,
                            onClick = { onSendSuperEmoji(faceId) },
                            onSelectFace = { onSelectFace(faceId) },
                            onSendSuperEmoji = { onSendSuperEmoji(faceId) },
                            onCopyFace = { onCopyFace(faceId) },
                        )
                    }
                }
                item(key = "hdr_common", span = { GridItemSpan(maxLineSpan) }, contentType = "face_header") {
                    FaceSectionTitle("经典表情")
                }
                items(QqFaceCatalog.commonPickerIds, key = { "common_$it" }, contentType = { "face_cell" }) { faceId ->
                    val isSuper = QqFaceCatalog.isSuperEmoji(faceId)
                    QqFaceCellWithMenu(
                        faceId = faceId,
                        iconSize = 28.dp,
                        showSuperDot = isSuper,
                        isSuper = isSuper,
                        onClick = { onSelectFace(faceId) },
                        onSelectFace = { onSelectFace(faceId) },
                        onSendSuperEmoji = { onSendSuperEmoji(faceId) },
                        onCopyFace = { onCopyFace(faceId) },
                    )
                }
                if (remainingIds.isNotEmpty()) {
                    item(key = "hdr_more", span = { GridItemSpan(maxLineSpan) }, contentType = "face_header") {
                        FaceSectionTitle("全部表情")
                    }
                    items(remainingIds, key = { "more_$it" }, contentType = { "face_cell" }) { faceId ->
                        val isSuper = QqFaceCatalog.isSuperEmoji(faceId)
                        QqFaceCellWithMenu(
                            faceId = faceId,
                            iconSize = 28.dp,
                            showSuperDot = false,
                            isSuper = isSuper,
                            onClick = { onSelectFace(faceId) },
                            onSelectFace = { onSelectFace(faceId) },
                            onSendSuperEmoji = { onSendSuperEmoji(faceId) },
                            onCopyFace = { onCopyFace(faceId) },
                        )
                    }
                }
            }
            }
            DesktopVerticalScrollbarOverlay(gridState = faceGridState, compact = true, endPadding = 6.dp)
        }
    }
}

@Composable
private fun FaceSectionTitle(
    title: String,
    subtitle: String? = null,
) {
    val liuli = LocalLiuliPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = liuli.onGlassSecondary,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                fontSize = 10.sp,
                color = liuli.onGlassSecondary.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun QqFaceCellWithMenu(
    faceId: Int,
    iconSize: Dp,
    showSuperDot: Boolean,
    isSuper: Boolean,
    onClick: () -> Unit,
    onSelectFace: () -> Unit,
    onSendSuperEmoji: () -> Unit,
    onCopyFace: () -> Unit,
) {
    val name = QqFaceCatalog.displayName(faceId)
    ContextMenuArea(
        items = {
            buildList {
                if (isSuper) {
                    add(
                        LiuliContextMenuItem("作为超级表情发送", icon = MiuixIcons.Send) {
                            onSendSuperEmoji()
                        },
                    )
                }
                add(
                    LiuliContextMenuItem("插入到输入框", icon = MiuixIcons.Add) {
                        onSelectFace()
                    },
                )
                add(
                    LiuliContextMenuItem("复制表情", icon = MiuixIcons.Copy) {
                        onCopyFace()
                    },
                )
            }
        },
    ) {
        QqFaceCell(
            faceId = faceId,
            name = name,
            iconSize = iconSize,
            showSuperDot = showSuperDot,
            onClick = onClick,
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun QqFaceCell(
    faceId: Int,
    name: String,
    iconSize: Dp,
    showSuperDot: Boolean = false,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val density = LocalDensity.current.density
    val targetSizePx = remember(iconSize, density) {
        resolveQqFaceCellTargetSizePx(iconSize.value, density)
    }
    var bmp by remember(faceId, targetSizePx) {
        mutableStateOf(peekBundledQqFaceBitmap(faceId, targetSizePx))
    }
    var loadAttempted by remember(faceId, targetSizePx) { mutableStateOf(bmp != null) }
    LaunchedEffect(faceId, targetSizePx) {
        if (bmp == null) {
            bmp = loadBundledQqFaceBitmapAsync(faceId, targetSizePx)
            loadAttempted = true
        }
    }
    var hovered by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (hovered) liuli.hoverOverlay else Color.Transparent)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .desktopInAppDraggable(
                enabled = true,
                key = "qq_face_$faceId",
            ) {
                DesktopDragPayload.FaceToken(
                    token = "[Face: $faceId]",
                    faceIds = listOf(faceId),
                    displayLabel = name,
                )
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val loadedBmp = bmp
        if (loadedBmp != null) {
            Image(
                bitmap = loadedBmp,
                contentDescription = name,
                filterQuality = FilterQuality.Medium,
                modifier = Modifier.size(iconSize),
            )
        } else if (loadAttempted) {
            Text(
                text = name.take(2),
                fontSize = 10.sp,
                color = liuli.onGlassSecondary,
            )
        } else {
            Spacer(modifier = Modifier.size(iconSize))
        }
        if (showSuperDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(liuli.brand.copy(alpha = 0.78f)),
            )
        }
    }
}

@Composable
private fun RemoteStickerGridPage(
    items: List<StickerItem>,
    isBusy: Boolean,
    emptyHint: String,
    minCellSize: Dp,
    roomId: Long,
    cachePrefix: String,
    messageIdTag: String,
    isPageActive: Boolean,
    onClickSticker: (StickerItem) -> Unit,
    onPreviewSticker: (StickerItem) -> Unit,
    onCopySticker: (StickerItem) -> Unit,
    onSaveSticker: (StickerItem) -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    if (items.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (isBusy) "正在加载表情…" else emptyHint,
                fontSize = 13.sp,
                color = liuli.onGlassSecondary,
            )
        }
    } else {
        val remoteGridState = rememberLazyGridState()
        val remoteScrollMotion = rememberLazyGridScrollMotion(remoteGridState)
        val remoteThumbMaxDimPx = quantizeDecodeDimensionPx(minCellSize.value, LocalDensity.current.density, minPx = 96, maxPx = 256)
        Box(modifier = Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalChatScrollMotion provides remoteScrollMotion) {
            LazyVerticalGrid(
                state = remoteGridState,
                columns = GridCells.Adaptive(minSize = minCellSize),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
            itemsIndexed(
                items = items,
                key = { idx, it -> "${idx}_${it.url.ifBlank { it.thumbnailUrl }}" },
                contentType = { _, _ -> "remote_sticker" },
            ) { _, sticker ->
                val displayUrl = sticker.thumbnailUrl.ifBlank { sticker.url }
                ContextMenuArea(
                    items = {
                        listOf(
                            LiuliContextMenuItem("预览表情", icon = MiuixIcons.Image) {
                                onPreviewSticker(sticker)
                            },
                            LiuliContextMenuItem("发送到当前会话", icon = MiuixIcons.Send) {
                                onClickSticker(sticker)
                            },
                            LiuliContextMenuItem("复制表情", icon = MiuixIcons.Copy) {
                                onCopySticker(sticker)
                            },
                            LiuliContextMenuItem("存到表情库", icon = MiuixIcons.Favorites) {
                                onSaveSticker(sticker)
                            },
                        )
                    },
                ) {
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(liuli.hoverOverlay)
                            .desktopInAppDraggable(
                                enabled = true,
                                key = "remote_${cachePrefix}_$displayUrl",
                            ) {
                                DesktopDragPayload.RemoteImage(
                                    url = sticker.url.ifBlank { sticker.thumbnailUrl },
                                    thumbnailUrl = displayUrl,
                                    isSticker = true,
                                    cacheKey = "${cachePrefix}_${displayUrl.hashCode()}",
                                )
                            }
                            .clickable { onClickSticker(sticker) }
                            .padding(4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CachedMediaImage(
                            cacheKey = "${cachePrefix}_${displayUrl.hashCode()}",
                            roomId = roomId,
                            messageId = messageIdTag,
                            category = MediaCacheCategory.STICKERS,
                            url = displayUrl,
                            contentDescription = "表情",
                            contentScale = ContentScale.Fit,
                            animated = isPageActive,
                            maxDimensionPx = remoteThumbMaxDimPx,
                            maxAnimatedFrames = STICKER_PANEL_THUMB_MAX_FRAMES,
                            maxAnimatedTotalBytes = STICKER_PANEL_THUMB_MAX_BYTES,
                            animationTickGridMs = STICKER_PANEL_ANIM_TICK_GRID_MS,
                            showLoadingSpinner = isPageActive,
                            spinnerSize = 24.dp,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
            }
            DesktopVerticalScrollbarOverlay(gridState = remoteGridState, compact = true, endPadding = 6.dp)
        }
    }
}

@Composable
private fun LocalLibraryEmptyOnboarding(
    isImporting: Boolean,
    onImportImages: () -> Unit,
    onImportZip: () -> Unit,
    onImportFolder: () -> Unit,
    onImportClipboard: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "本地表情库",
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = liuli.onGlass,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (isImporting) "正在导入本地表情，请稍候…" else "导入图片、ZIP 表情包或本地文件夹，即点即发",
            fontSize = 12.sp,
            color = liuli.onGlassSecondary,
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OnboardingImportButton(
                icon = MiuixIcons.Image,
                label = "导入图片",
                enabled = !isImporting,
                onClick = onImportImages,
                modifier = Modifier.weight(1f),
            )
            OnboardingImportButton(
                icon = MiuixIcons.AddCircle,
                label = "导入 ZIP",
                enabled = !isImporting,
                onClick = onImportZip,
                modifier = Modifier.weight(1f),
            )
            OnboardingImportButton(
                icon = MiuixIcons.Folder,
                label = "导入文件夹",
                enabled = !isImporting,
                onClick = onImportFolder,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        TextButton(
            text = "从剪贴板导入",
            enabled = !isImporting,
            onClick = onImportClipboard,
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun OnboardingImportButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    var hovered by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (hovered && enabled) liuli.hoverOverlay else liuli.surfaceCardSubtle)
            .border(0.5.dp, liuli.hairline, RoundedCornerShape(14.dp))
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = liuli.brand,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = liuli.onGlass,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LocalStickerPackPage(
    pack: LocalStickerPack,
    roomId: Long,
    resolveLocalStickerFile: (String, String) -> File?,
    isPageActive: Boolean,
    isPinned: Boolean,
    onTogglePinned: () -> Unit,
    onAddMore: () -> Unit,
    onManagePack: () -> Unit,
    onClickSticker: (LocalStickerEntry) -> Unit,
    onPreviewSticker: (LocalStickerEntry) -> Unit,
    onCopySticker: (LocalStickerEntry) -> Unit,
    onDeleteSticker: (LocalStickerEntry) -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = pack.name,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = liuli.onGlass,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${pack.stickers.size} 张",
                fontSize = 11.sp,
                color = liuli.onGlassSecondary,
            )
            Spacer(modifier = Modifier.width(8.dp))
            SmallPackChip(label = "+ 添加", onClick = onAddMore)
            Spacer(modifier = Modifier.width(6.dp))
            SmallPackChip(label = "管理", onClick = onManagePack)
            Spacer(modifier = Modifier.width(6.dp))
            DesktopPinChipButton(
                pinned = isPinned,
                onClick = onTogglePinned,
            )
        }
        if (pack.stickers.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "当前表情包还是空的",
                        fontSize = 13.sp,
                        color = liuli.onGlassSecondary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(
                        text = "添加表情图片",
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = onAddMore,
                    )
                }
            }
        } else {
            val localPackGridState = rememberLazyGridState()
            val localPackScrollMotion = rememberLazyGridScrollMotion(localPackGridState)
            val localThumbMaxDimPx = quantizeDecodeDimensionPx(68f, LocalDensity.current.density, minPx = 96, maxPx = 256)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                CompositionLocalProvider(LocalChatScrollMotion provides localPackScrollMotion) {
                LazyVerticalGrid(
                    state = localPackGridState,
                    columns = GridCells.Adaptive(minSize = 68.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                items(
                    items = pack.stickers,
                    key = { "${pack.id}_${it.id}" },
                    contentType = { "local_sticker" },
                ) { entry ->
                    val file = resolveLocalStickerFile(pack.id, entry.fileName)
                    ContextMenuArea(
                        items = {
                            listOf(
                                LiuliContextMenuItem("预览表情", icon = MiuixIcons.Image) {
                                    onPreviewSticker(entry)
                                },
                                LiuliContextMenuItem("发送", icon = MiuixIcons.Send) {
                                    onClickSticker(entry)
                                },
                                LiuliContextMenuItem("复制表情", icon = MiuixIcons.Copy) {
                                    onCopySticker(entry)
                                },
                                LiuliContextMenuItem(
                                    label = "移出表情包",
                                    icon = MiuixIcons.Delete,
                                    isDanger = true,
                                    dividerBefore = true,
                                ) {
                                    onDeleteSticker(entry)
                                },
                            )
                        },
                    ) {
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(liuli.hoverOverlay)
                                .desktopInAppDraggable(
                                    enabled = file != null,
                                    key = "local_${pack.id}_${entry.id}",
                                ) {
                                    file?.let {
                                        DesktopDragPayload.LocalFile(
                                            file = it,
                                            mimeType = entry.mimeType,
                                            displayName = entry.fileName,
                                            isSticker = true,
                                        )
                                    }
                                }
                                .clickable { onClickSticker(entry) }
                                .padding(4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            var loadFailed by remember(file) { mutableStateOf(file == null) }
                            if (file != null && !loadFailed) {
                                CachedMediaImage(
                                    cacheKey = "local_${pack.id}_${entry.id}",
                                    roomId = roomId,
                                    messageId = entry.id,
                                    category = MediaCacheCategory.STICKERS,
                                    url = "file://${file.absolutePath}",
                                    mimeType = entry.mimeType,
                                    contentDescription = entry.fileName,
                                    contentScale = ContentScale.Fit,
                                    animated = isPageActive,
                                    maxDimensionPx = localThumbMaxDimPx,
                                    maxAnimatedFrames = STICKER_PANEL_THUMB_MAX_FRAMES,
                                    maxAnimatedTotalBytes = STICKER_PANEL_THUMB_MAX_BYTES,
                                    animationTickGridMs = STICKER_PANEL_ANIM_TICK_GRID_MS,
                                    showLoadingSpinner = false,
                                    onError = { loadFailed = true },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(
                                    imageVector = MiuixIcons.Image,
                                    contentDescription = null,
                                    tint = liuli.onGlassSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
                }
                }
                DesktopVerticalScrollbarOverlay(gridState = localPackGridState, compact = true, endPadding = 6.dp)
            }
        }
    }
}

@Composable
private fun SmallPackChip(label: String, onClick: () -> Unit) {
    val liuli = LocalLiuliPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(liuli.hoverOverlay)
            .border(0.5.dp, liuli.hairline, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = liuli.onGlass,
        )
    }
}

@Composable
private fun PanelSectionHeader(
    title: String,
    countText: String,
    isPinned: Boolean,
    onTogglePinned: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = liuli.onGlass,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = countText,
            fontSize = 11.sp,
            color = liuli.onGlassSecondary,
        )
        Spacer(modifier = Modifier.width(8.dp))
        DesktopPinChipButton(
            pinned = isPinned,
            onClick = onTogglePinned,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun DesktopPinChipButton(
    pinned: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    var hovered by remember { mutableStateOf(false) }
    val bg = when {
        pinned -> liuli.brand.copy(alpha = 0.16f)
        hovered -> liuli.hoverOverlay.copy(alpha = liuli.hoverOverlay.alpha * 1.6f)
        else -> liuli.hoverOverlay
    }
    val borderColor = if (pinned) liuli.brand.copy(alpha = 0.35f) else liuli.hairline

    TooltipArea(
        tooltip = {
            GlassPanel(elevated = true, shape = RoundedCornerShape(8.dp)) {
                Text(
                    text = if (pinned) "取消固定面板" else "固定面板（发送表情后不关闭）",
                    fontSize = 11.sp,
                    color = liuli.onGlass,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        },
        delayMillis = 350,
        tooltipPlacement = TooltipPlacement.ComponentRect(
            anchor = Alignment.BottomEnd,
            alignment = Alignment.BottomStart,
            offset = DpOffset(0.dp, 6.dp),
        ),
    ) {
        Box(
            modifier = modifier
                .size(24.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(bg)
                .border(if (pinned) 1.dp else 0.5.dp, borderColor, RoundedCornerShape(10.dp))
                .onPointerEvent(PointerEventType.Enter) { hovered = true }
                .onPointerEvent(PointerEventType.Exit) { hovered = false }
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MiuixIcons.Pin,
                contentDescription = if (pinned) "取消固定面板" else "固定面板",
                tint = when {
                    pinned -> liuli.brand
                    hovered -> liuli.onGlass
                    else -> liuli.onGlassSecondary
                },
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun PanelTabButton(
    selected: Boolean,
    tooltip: String,
    onClick: () -> Unit,
    content: @Composable (tint: Color) -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var hovered by remember { mutableStateOf(false) }
    val bg = when {
        selected -> liuli.brand.copy(alpha = 0.16f)
        hovered -> liuli.hoverOverlay
        else -> Color.Transparent
    }
    val tint = if (selected) liuli.brand else liuli.onGlassSecondary

    TooltipArea(
        tooltip = {
            GlassPanel(elevated = true, shape = RoundedCornerShape(8.dp)) {
                Text(
                    text = tooltip,
                    fontSize = 11.sp,
                    color = liuli.onGlass,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        },
        delayMillis = 350,
        tooltipPlacement = TooltipPlacement.CursorPoint(alignment = Alignment.TopCenter),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(bg)
                .then(
                    if (selected) {
                        Modifier.border(
                            1.dp,
                            liuli.brand.copy(alpha = 0.30f),
                            RoundedCornerShape(10.dp),
                        )
                    } else {
                        Modifier
                    },
                )
                .onPointerEvent(PointerEventType.Enter) { hovered = true }
                .onPointerEvent(PointerEventType.Exit) { hovered = false }
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            content(tint)
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun TabScrollArrowButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var hovered by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .width(18.dp)
            .height(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (hovered) liuli.hoverOverlay else Color.Transparent)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (hovered) liuli.onGlass else liuli.onGlassSecondary,
            modifier = Modifier.size(14.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun TabActionIconButton(
    tooltip: String,
    active: Boolean = false,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var hovered by remember { mutableStateOf(false) }
    val bg = when {
        active -> liuli.brand.copy(alpha = 0.16f)
        hovered -> liuli.hoverOverlay
        else -> Color.Transparent
    }
    TooltipArea(
        tooltip = {
            GlassPanel(elevated = true, shape = RoundedCornerShape(8.dp)) {
                Text(
                    text = tooltip,
                    fontSize = 11.sp,
                    color = liuli.onGlass,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        },
        delayMillis = 350,
        tooltipPlacement = TooltipPlacement.CursorPoint(alignment = Alignment.TopCenter),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(bg)
                .then(
                    if (active) {
                        Modifier.border(
                            1.dp,
                            liuli.brand.copy(alpha = 0.30f),
                            RoundedCornerShape(10.dp),
                        )
                    } else {
                        Modifier
                    },
                )
                .onPointerEvent(PointerEventType.Enter) { hovered = true }
                .onPointerEvent(PointerEventType.Exit) { hovered = false }
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ImportSourceOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var hovered by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (hovered && enabled) liuli.hoverOverlay else liuli.surfaceCardSubtle)
            .border(0.5.dp, liuli.hairline, RoundedCornerShape(12.dp))
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(liuli.brand.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = liuli.brand,
                modifier = Modifier.size(19.dp),
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = liuli.onGlass,
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = liuli.onGlassSecondary,
            )
        }
    }
}

@Composable
private fun PanelActionPill(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable (tint: Color) -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val contentColor = if (enabled) liuli.onGlass else liuli.onGlassSecondary.copy(alpha = 0.55f)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (enabled) liuli.surfaceCardSubtle else liuli.surfaceCardSubtle.copy(alpha = 0.45f))
            .border(0.5.dp, liuli.hairline, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon(contentColor)
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            color = contentColor,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun DesktopEmojiPanelResizeHandle(
    onDragDeltaDp: (Float) -> Unit,
    onDragFinished: () -> Unit,
) {
    val density = LocalDensity.current
    val liuli = LocalLiuliPalette.current
    val currentOnDrag by rememberUpdatedState(onDragDeltaDp)
    val currentOnFinished by rememberUpdatedState(onDragFinished)
    var hovered by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(18.dp)
            .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.N_RESIZE_CURSOR)))
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = {
                        dragging = false
                        currentOnFinished()
                    },
                    onDragCancel = {
                        dragging = false
                        currentOnFinished()
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        val deltaDp = -with(density) { dragAmount.toDp().value }
                        currentOnDrag(deltaDp)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val pillColor = when {
            dragging -> liuli.brand
            hovered -> liuli.brand.copy(alpha = 0.72f)
            else -> liuli.onGlassSecondary.copy(alpha = 0.30f)
        }
        Box(
            modifier = Modifier
                .width(
                    when {
                        dragging -> 46.dp
                        hovered -> 42.dp
                        else -> 36.dp
                    },
                )
                .height(4.dp)
                .clip(CircleShape)
                .background(pillColor),
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun DesktopEmojiPanelWidthResizeHandle(
    onDragDeltaDp: (Float) -> Unit,
    onDragFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val currentOnDrag by rememberUpdatedState(onDragDeltaDp)
    val currentOnFinished by rememberUpdatedState(onDragFinished)

    Box(
        modifier = modifier
            .width(6.dp)
            .fillMaxHeight()
            .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR)))
            .pointerInput(Unit) {
                var didDrag = false
                detectHorizontalDragGestures(
                    onDragStart = { didDrag = false },
                    onDragEnd = {
                        if (didDrag) currentOnFinished()
                        didDrag = false
                    },
                    onDragCancel = {
                        if (didDrag) currentOnFinished()
                        didDrag = false
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val deltaDp = with(density) { dragAmount.toDp().value }
                        if (deltaDp != 0f) {
                            didDrag = true
                            currentOnDrag(deltaDp)
                        }
                    },
                )
            },
    )
}
