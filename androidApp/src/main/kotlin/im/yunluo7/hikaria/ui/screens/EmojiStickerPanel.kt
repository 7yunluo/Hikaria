// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.graphics.drawable.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.DrawableImage
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.transitionFactory
import coil3.size.Precision
import coil3.size.Scale
import coil3.transition.Transition
import im.yunluo7.hikaria.data.DEFAULT_EMOJI_PANEL_HEIGHT_DP
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_LOCAL_EMPTY
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_PACK_PREFIX
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_QQ_FACE
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_RECENT
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_ROAMING
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_SEARCH
import im.yunluo7.hikaria.data.LocalStickerEntry
import im.yunluo7.hikaria.data.LocalStickerPack
import im.yunluo7.hikaria.data.MAX_EMOJI_PANEL_HEIGHT_DP
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.ui.components.horizontalScrollbar
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.data.MIN_EMOJI_PANEL_HEIGHT_DP
import im.yunluo7.hikaria.data.RecentStickerEntry
import im.yunluo7.hikaria.model.StickerItem
import im.yunluo7.hikaria.protocol.DecodedMediaMeta
import im.yunluo7.hikaria.protocol.MediaVisualMetaCache
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.ComposerGlassSurface
import im.yunluo7.hikaria.ui.components.GlassSwitch
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.ResilientStaticImageDecoder
import im.yunluo7.hikaria.ui.theme.LocalAnimationsActive
import im.yunluo7.hikaria.ui.theme.LocalIsOnWifiNetwork
import im.yunluo7.hikaria.ui.theme.LocalLoadOriginalImagesByDefault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.AddCircle
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.Pin
import top.yukonga.miuix.kmp.icon.extended.Recent
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File
import java.util.concurrent.ConcurrentHashMap

private const val PAGE_QQ_FACE = 0
private const val PAGE_ROAMING_STAMPS = 1
private const val PAGE_RECENT_STICKERS = 2
private const val PAGE_STICKER_SEARCH = 3
private const val PAGE_LOCAL_START = 4

internal const val EMOJI_PANEL_HEIGHT_DP = 310
internal const val EMOJI_PANEL_BOTTOM_PADDING_DP = 8
internal const val EMOJI_PANEL_CORNER_RADIUS_DP = 24
private const val MAX_PICKER_STICKER_DECODE_PX = 240
private const val MAX_PREVIEW_STICKER_DECODE_PX = 360
private val StickerCellShape = RoundedCornerShape(10.dp)
private val EmojiStickerPanelShape = RoundedCornerShape(EMOJI_PANEL_CORNER_RADIUS_DP.dp)
private val FaceCellShape = RoundedCornerShape(8.dp)
private val TabCoverShape = RoundedCornerShape(6.dp)
private val PanelDialogRowShape = RoundedCornerShape(12.dp)

internal fun shouldAutoCloseEmojiPanelAfterSend(isPinned: Boolean): Boolean = !isPinned

internal fun shouldAnimateStickerPanelPage(
    isPanelVisible: Boolean,
    currentPage: Int,
    targetPage: Int,
): Boolean = isPanelVisible && currentPage == targetPage

internal fun computeEffectiveMaxEmojiPanelHeightDp(
    containerHeightDp: Float,
    topReservedDp: Float,
    composerBarDp: Float,
    bottomInsetDp: Float,
    minHeightDp: Float = MIN_EMOJI_PANEL_HEIGHT_DP,
    absoluteMaxHeightDp: Float = MAX_EMOJI_PANEL_HEIGHT_DP,
): Float {
    val safeMax = absoluteMaxHeightDp.coerceAtLeast(minHeightDp)
    if (!containerHeightDp.isFinite() || containerHeightDp <= 0f) return safeMax
    val availableByChrome = containerHeightDp - topReservedDp - composerBarDp - bottomInsetDp - 140f
    val availableByRatio = containerHeightDp * 0.62f
    return minOf(safeMax, availableByChrome, availableByRatio).coerceAtLeast(minHeightDp)
}

internal object QqFaceThumbnailPrewarmer {
    private val warmedKeys = ConcurrentHashMap.newKeySet<String>()

    fun clearWarmedKeys() {
        warmedKeys.clear()
    }

    suspend fun prewarmIfNeeded(
        context: android.content.Context,
        regularIconPx: Int,
        superIconPx: Int,
        recentFaceIds: List<Int>,
    ) {
        val regPx = regularIconPx.coerceAtLeast(1)
        val supPx = superIconPx.coerceAtLeast(1)
        val key = "${regPx}x$supPx"
        if (!warmedKeys.add(key)) return

        val appContext = context.applicationContext
        val recentTargets = recentFaceIds
            .asSequence()
            .filter { it in QqFaceCatalog.availableAssetIds }
            .distinct()
            .take(21)
            .map { it to regPx }
        val superTargets = QqFaceCatalog.superEmojiIds
            .asSequence()
            .take(48)
            .map { it to supPx }
        val commonTargets = QqFaceCatalog.commonPickerIds
            .asSequence()
            .take(24)
            .map { it to regPx }

        val targets = (recentTargets + superTargets + commonTargets)
            .distinctBy { (id, px) -> "${id}_$px" }
            .toList()

        withContext(Dispatchers.IO) {
            val loader = SingletonImageLoader.get(appContext)
            val semaphore = Semaphore(4)
            coroutineScope {
                for ((faceId, px) in targets) {
                    val uri = QqFaceCatalog.assetUri(faceId) ?: continue
                    launch {
                        semaphore.withPermit {
                            val req = ImageRequest.Builder(appContext)
                                .data(uri)
                                .size(px, px)
                                .scale(Scale.FIT)
                                .precision(Precision.INEXACT)
                                .decoderFactory(ResilientStaticImageDecoder.Factory.SharedBitmapFactoryDecoderFactory)
                                .crossfade(false)
                                .memoryCacheKey("qq_face_${faceId}_$px")
                                .build()
                            runCatching { loader.execute(req) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberQqFaceImageRequest(
    data: Any?,
    sizePx: Int,
    memoryCacheKey: String? = null,
): ImageRequest? {
    val context = LocalContext.current
    val resolvedPx = sizePx.coerceAtLeast(1)
    return remember(context, data, resolvedPx, memoryCacheKey) {
        data?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(resolvedPx, resolvedPx)
                .scale(Scale.FIT)
                .precision(Precision.INEXACT)
                .decoderFactory(ResilientStaticImageDecoder.Factory.SharedBitmapFactoryDecoderFactory)
                .crossfade(false)
                .apply {
                    if (!memoryCacheKey.isNullOrBlank()) {
                        memoryCacheKey(memoryCacheKey)
                    }
                }
                .build()
        }
    }
}

@Composable
private fun rememberStaticPickerImageRequest(
    data: Any?,
    sizePx: Int,
    memoryCacheKey: String? = null,
): ImageRequest? {
    val context = LocalContext.current
    val resolvedPx = sizePx.coerceAtLeast(1)
    return remember(context, data, resolvedPx, memoryCacheKey) {
        data?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(resolvedPx, resolvedPx)
                .scale(Scale.FIT)
                .precision(Precision.INEXACT)
                .decoderFactory(ResilientStaticImageDecoder.Factory.SharedFactory)
                .transitionFactory(Transition.Factory.NONE)
                .crossfade(false)
                .apply {
                    if (!memoryCacheKey.isNullOrBlank()) {
                        memoryCacheKey(memoryCacheKey)
                    }
                }
                .build()
        }
    }
}

private fun buildCachedRemoteStickerData(
    url: String,
    thumbnailUrl: String = "",
    autoDownloadGifMaxBytes: Long? = QqImageUrlPolicy.MAX_AUTO_DOWNLOAD_GIF_BYTES,
): Any {
    val primaryUrl = url.trim().ifBlank { thumbnailUrl.trim() }
    if (primaryUrl.isEmpty() ||
        primaryUrl.startsWith("file://", ignoreCase = true) ||
        primaryUrl.startsWith("content://", ignoreCase = true) ||
        primaryUrl.startsWith("data:", ignoreCase = true)
    ) {
        return primaryUrl
    }
    val fallbackThumb = thumbnailUrl.trim().takeIf { it.isNotEmpty() && it != primaryUrl }
    return CachedMediaImage(
        cacheKey = MediaCacheKey.forSticker(primaryUrl),
        roomId = 0L,
        messageId = "",
        category = MediaCacheCategory.STICKERS,
        url = primaryUrl,
        mimeType = QqImageUrlPolicy.inferImageMimeFromUrl(primaryUrl, fallback = "image/jpeg"),
        preferThumbnail = false,
        autoDownloadGifMaxBytes = autoDownloadGifMaxBytes,
        probeOriginalForGif = false,
        fallbackThumbnailUrl = fallbackThumb,
    )
}

@Composable
private fun rememberStickerImageRequest(
    data: Any?,
    resetKey: Any? = data,
    sizePx: Int,
    maxDecodePx: Int = MAX_PICKER_STICKER_DECODE_PX,
): ImageRequest? {
    val context = LocalContext.current
    val resolvedPx = sizePx.coerceIn(1, maxDecodePx.coerceAtLeast(1))
    return remember(context, data, resetKey, resolvedPx) {
        data?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(resolvedPx, resolvedPx)
                .scale(Scale.FIT)
                .precision(Precision.INEXACT)
                .transitionFactory(Transition.Factory.NONE)
                .crossfade(false)
                .build()
        }
    }
}

@Composable
private fun StickerPanelMediaImage(
    data: Any?,
    resetKey: Any? = data,
    contentDescription: String?,
    sizePx: Int,
    maxDecodePx: Int = MAX_PICKER_STICKER_DECODE_PX,
    isAnimatingAllowed: Boolean,
    fallbackIconSize: Dp = 20.dp,
    onSuccess: ((coil3.Image, Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val animationsActive = LocalAnimationsActive.current
    var lifecycleStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> lifecycleStarted = true
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> lifecycleStarted = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val shouldPlay = isAnimatingAllowed && animationsActive && lifecycleStarted
    val currentShouldPlay by rememberUpdatedState(shouldPlay)
    val request = rememberStickerImageRequest(
        data = data,
        resetKey = resetKey,
        sizePx = sizePx,
        maxDecodePx = maxDecodePx,
    )
    var loadFailed by remember(data, resetKey) { mutableStateOf(data == null) }
    var animatedDrawable by remember(request, resetKey) { mutableStateOf<Animatable?>(null) }

    LaunchedEffect(animatedDrawable, shouldPlay) {
        val drawable = animatedDrawable ?: return@LaunchedEffect
        if (shouldPlay) {
            if (!drawable.isRunning) drawable.start()
        } else {
            if (drawable.isRunning) drawable.stop()
        }
    }

    DisposableEffect(animatedDrawable) {
        val drawable = animatedDrawable
        onDispose {
            if (drawable != null && drawable.isRunning) {
                drawable.stop()
            }
        }
    }

    if (request != null && !loadFailed) {
        AsyncImage(
            model = request,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            onLoading = {
                animatedDrawable = null
            },
            onSuccess = { state ->
                val img = state.result.image
                val anim = (img as? DrawableImage)?.drawable as? Animatable
                animatedDrawable = anim
                if (anim != null) {
                    if (currentShouldPlay) {
                        if (!anim.isRunning) anim.start()
                    } else {
                        if (anim.isRunning) anim.stop()
                    }
                }
                onSuccess?.invoke(img, anim != null)
            },
            onError = {
                animatedDrawable = null
                loadFailed = true
            },
            modifier = modifier.then(
                if (animatedDrawable != null) Modifier.graphicsLayer() else Modifier,
            ),
        )
    } else {
        Icon(
            imageVector = MiuixIcons.Image,
            contentDescription = contentDescription,
            tint = MiuixTheme.colorScheme.onBackgroundVariant,
            modifier = Modifier.size(fallbackIconSize),
        )
    }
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
internal fun ComposerSmileyIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(22.dp),
) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.085f
        val r = (size.minDimension - strokeWidth) / 2f
        val cx = size.width / 2f
        val cy = size.height / 2f
        drawCircle(
            color = tint,
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = strokeWidth),
        )
        val eyeRadius = size.minDimension * 0.07f
        val eyeOffsetX = r * 0.36f
        val eyeOffsetY = r * 0.22f
        drawCircle(color = tint, radius = eyeRadius, center = Offset(cx - eyeOffsetX, cy - eyeOffsetY))
        drawCircle(color = tint, radius = eyeRadius, center = Offset(cx + eyeOffsetX, cy - eyeOffsetY))
        val smileWidth = r * 0.92f
        val smileHeight = r * 0.72f
        drawArc(
            color = tint,
            startAngle = 20f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(cx - smileWidth / 2f, cy - smileHeight * 0.25f),
            size = Size(smileWidth, smileHeight),
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
        )
    }
}

@Composable
internal fun ComposerKeyboardIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(22.dp),
) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.085f
        val left = size.width * 0.10f
        val top = size.height * 0.22f
        val width = size.width * 0.80f
        val height = size.height * 0.56f
        drawRoundRect(
            color = tint,
            topLeft = Offset(left, top),
            size = Size(width, height),
            cornerRadius = CornerRadius(size.minDimension * 0.14f, size.minDimension * 0.14f),
            style = Stroke(width = strokeWidth),
        )
        val keySize = size.minDimension * 0.09f
        val row1Y = top + height * 0.28f
        val row2Y = top + height * 0.52f
        for (i in 0 until 4) {
            val kx = left + width * (0.20f + i * 0.20f) - keySize / 2f
            drawRect(color = tint, topLeft = Offset(kx, row1Y), size = Size(keySize, keySize))
        }
        for (i in 0 until 3) {
            val kx = left + width * (0.28f + i * 0.22f) - keySize / 2f
            drawRect(color = tint, topLeft = Offset(kx, row2Y), size = Size(keySize, keySize))
        }
        drawLine(
            color = tint,
            start = Offset(left + width * 0.28f, top + height * 0.78f),
            end = Offset(left + width * 0.72f, top + height * 0.78f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
internal fun ComposerBackspaceIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(20.dp),
) {
    Spacer(
        modifier = modifier.drawWithCache {
            val strokeWidth = size.minDimension * 0.085f
            val w = size.width
            val h = size.height
            val outline = Path().apply {
                moveTo(w * 0.34f, h * 0.24f)
                lineTo(w * 0.90f, h * 0.24f)
                lineTo(w * 0.90f, h * 0.76f)
                lineTo(w * 0.34f, h * 0.76f)
                lineTo(w * 0.10f, h * 0.50f)
                close()
            }
            val outlineStroke = Stroke(width = strokeWidth, join = StrokeJoin.Round, cap = StrokeCap.Round)
            onDrawBehind {
                drawPath(
                    path = outline,
                    color = tint,
                    style = outlineStroke,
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
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun EmojiStickerPanel(
    recentFaceIds: List<Int>,
    recentStickers: List<RecentStickerEntry> = emptyList(),
    roamingStamps: List<StickerItem>,
    isLoadingStamps: Boolean,
    stickerSearchResults: List<StickerItem>,
    isSearchingStickers: Boolean,
    localPacks: List<LocalStickerPack>,
    isImportingLocalStickers: Boolean,
    resolveLocalStickerFile: (String, String) -> File?,
    initialTabKey: String = EMOJI_PANEL_TAB_QQ_FACE,
    isVisible: Boolean = true,
    backdrop: LayerBackdrop? = null,
    panelHeightDp: Float = DEFAULT_EMOJI_PANEL_HEIGHT_DP,
    minHeightDp: Float = MIN_EMOJI_PANEL_HEIGHT_DP,
    maxHeightDp: Float = MAX_EMOJI_PANEL_HEIGHT_DP,
    onResizeHeightDeltaDp: (Float) -> Unit = {},
    onResizeHeightFinished: () -> Unit = {},
    isPinned: Boolean = false,
    onTogglePinned: () -> Unit = {},
    onEnsureRoamingStampsLoaded: () -> Unit = {},
    onTabChanged: (String) -> Unit = {},
    onSelectQqFace: (Int) -> Unit,
    onSendSuperEmoji: (Int) -> Unit = {},
    onBackspace: () -> Unit,
    onRefreshStamps: () -> Unit,
    onSearchStickers: (String) -> Unit,
    onSendSticker: (StickerItem) -> Unit,
    onSaveRemoteStickerToLocal: (StickerItem, targetPackId: String?, newPackName: String?, prepend: Boolean) -> Unit,
    onSendLocalSticker: (LocalStickerPack, LocalStickerEntry) -> Unit,
    onDeleteLocalSticker: (String, String) -> Unit,
    onRemoveRecentSticker: (String) -> Unit = {},
    onClearRecentStickers: () -> Unit = {},
    onRequestImportImages: (targetPackId: String?, newPackName: String?) -> Unit,
    onRequestImportZip: (targetPackId: String?, newPackName: String?) -> Unit,
    onRequestImportFolder: (targetPackId: String?, newPackName: String?) -> Unit,
    onRenameLocalPack: (String, String) -> Unit,
    onMoveLocalPack: (String, Int) -> Unit,
    onDeleteLocalPack: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val tabCoverPx = with(density) { 24.dp.roundToPx().coerceAtLeast(1) }
    val previewStickerPx = with(density) { 132.dp.roundToPx().coerceAtLeast(1) }
    val localPageCount = localPacks.size.coerceAtLeast(1)
    val pageCount = PAGE_LOCAL_START + localPageCount
    val initialPage = remember(pageCount) {
        resolveEmojiPanelPage(initialTabKey, localPacks).coerceIn(0, pageCount - 1)
    }
    val pagerState = rememberPagerState(initialPage = initialPage) { pageCount }
    val currentPage by remember { derivedStateOf { pagerState.currentPage } }
    val tabRowState = rememberLazyListState()

    var faceQuery by remember { mutableStateOf("") }
    var stickerQuery by remember { mutableStateOf("") }
    var prevLocalPackCount by remember { mutableIntStateOf(localPacks.size) }
    var hasSyncedInitialTab by remember { mutableStateOf(false) }
    var lastReportedTabKey by remember { mutableStateOf(initialTabKey) }

    var showImportDialog by remember { mutableStateOf(false) }
    var importTargetPackId by remember { mutableStateOf<String?>(null) }
    var importPackNameInput by remember { mutableStateOf("") }

    var managingPackId by remember { mutableStateOf<String?>(null) }
    var renamePackInput by remember { mutableStateOf("") }

    var previewRemoteSticker by remember { mutableStateOf<StickerItem?>(null) }
    var pendingSaveRemoteSticker by remember { mutableStateOf<StickerItem?>(null) }
    var preferPrependOnSave by remember { mutableStateOf(true) }
    var previewLocalSticker by remember { mutableStateOf<Pair<LocalStickerPack, LocalStickerEntry>?>(null) }
    var previewRecentSticker by remember { mutableStateOf<RecentStickerEntry?>(null) }
    var showClearRecentDialog by remember { mutableStateOf(false) }

    val packsById = remember(localPacks) { localPacks.associateBy { it.id } }
    val validRecentStickers = remember(recentStickers, packsById) {
        recentStickers.filter { entry ->
            when (entry) {
                is RecentStickerEntry.Remote -> entry.url.isNotBlank()
                is RecentStickerEntry.Local -> {
                    val pack = packsById[entry.packId]
                    val existsInPack = pack?.stickers?.any { it.id == entry.stickerId } == true
                    val file = resolveLocalStickerFile(entry.packId, entry.fileName)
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

    LaunchedEffect(isVisible, currentPage, localPacks) {
        if (!isVisible) return@LaunchedEffect
        val tabIndex = (if (currentPage >= PAGE_LOCAL_START) {
            currentPage + 1
        } else {
            currentPage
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
        val encoded = encodeEmojiPanelTabKey(currentPage, localPacks)
        if (encoded != lastReportedTabKey) {
            lastReportedTabKey = encoded
            onTabChanged(encoded)
        }
        if (currentPage == PAGE_ROAMING_STAMPS &&
            roamingStamps.isEmpty() &&
            !isLoadingStamps
        ) {
            onEnsureRoamingStampsLoaded()
        }
    }

    fun openImportDialog(targetPackId: String?) {
        importTargetPackId = targetPackId
        importPackNameInput = ""
        showImportDialog = true
    }

    val effectiveMaxHeight = maxHeightDp.coerceAtLeast(minHeightDp)
    val effectivePanelHeightDp = panelHeightDp.coerceIn(minHeightDp, effectiveMaxHeight)

    ComposerGlassSurface(
        shape = EmojiStickerPanelShape,
        backdrop = backdrop,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = EMOJI_PANEL_BOTTOM_PADDING_DP.dp),
    ) {
        CompositionLocalProvider(LocalContentColor provides MiuixTheme.colorScheme.onSurface) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(effectivePanelHeightDp.dp),
            ) {
            EmojiPanelResizeHandle(
                onDragDeltaDp = onResizeHeightDeltaDp,
                onDragFinished = onResizeHeightFinished,
            )
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { page ->
                val isPageActive = shouldAnimateStickerPanelPage(isVisible, currentPage, page)
                when (page) {
                    PAGE_QQ_FACE -> {
                        QqFacePage(
                            query = faceQuery,
                            onQueryChange = { faceQuery = it },
                            recentFaceIds = recentFaceIds,
                            isPinned = isPinned,
                            onTogglePinned = onTogglePinned,
                            onSelectFace = onSelectQqFace,
                            onSendSuperEmoji = onSendSuperEmoji,
                        )
                    }

                    PAGE_ROAMING_STAMPS -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            PanelSectionHeader(
                                title = "收藏表情",
                                countText = "${roamingStamps.size} 张",
                                isPinned = isPinned,
                                onTogglePinned = onTogglePinned,
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                RemoteStickerGridPage(
                                    items = roamingStamps,
                                    isBusy = isLoadingStamps,
                                    emptyHint = "暂无收藏表情，可点右下角刷新拉取",
                                    minCellSize = 68.dp,
                                    isPageActive = isPageActive,
                                    onTapSticker = onSendSticker,
                                    onLongPressSticker = { previewRemoteSticker = it },
                                )
                            }
                        }
                    }

                    PAGE_RECENT_STICKERS -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            PanelSectionHeader(
                                title = "最近使用",
                                countText = "${validRecentStickers.size} 个",
                                isPinned = isPinned,
                                onTogglePinned = onTogglePinned,
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                RecentStickersPage(
                                    items = validRecentStickers,
                                    resolveLocalStickerFile = resolveLocalStickerFile,
                                    isPageActive = isPageActive,
                                    onTapRemote = { entry ->
                                        onSendSticker(StickerItem(url = entry.url, thumbnailUrl = entry.thumbnailUrl))
                                    },
                                    onTapLocal = { entry ->
                                        val pack = packsById[entry.packId]
                                        val stickerEntry = pack?.stickers?.firstOrNull { it.id == entry.stickerId }
                                        if (pack != null && stickerEntry != null) {
                                            onSendLocalSticker(pack, stickerEntry)
                                        }
                                    },
                                    onLongPressEntry = { previewRecentSticker = it },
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
                                StickerSearchHeader(
                                    query = stickerQuery,
                                    placeholder = "输入关键词搜索 QQ 表情…",
                                    onQueryChange = { stickerQuery = it },
                                    onClear = { stickerQuery = "" },
                                    modifier = Modifier.weight(1f),
                                    trailing = {
                                        TextButton(
                                            text = if (isSearchingStickers) "搜索中" else "搜索",
                                            enabled = !isSearchingStickers && stickerQuery.isNotBlank(),
                                            onClick = { onSearchStickers(stickerQuery) },
                                        )
                                    },
                                    onSubmit = {
                                        if (!isSearchingStickers && stickerQuery.isNotBlank()) {
                                            onSearchStickers(stickerQuery)
                                        }
                                    },
                                )
                                AndroidPinChipButton(
                                    pinned = isPinned,
                                    onClick = onTogglePinned,
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                RemoteStickerGridPage(
                                    items = stickerSearchResults,
                                    isBusy = isSearchingStickers,
                                    emptyHint = "输入关键词后点击搜索（长按可存到本地）",
                                    minCellSize = 78.dp,
                                    isPageActive = isPageActive,
                                    onTapSticker = onSendSticker,
                                    onLongPressSticker = { previewRemoteSticker = it },
                                )
                            }
                        }
                    }

                    else -> {
                        if (localPacks.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                LocalLibraryEmptyOnboarding(
                                    isImporting = isImportingLocalStickers,
                                    onImportImages = { onRequestImportImages(null, null) },
                                    onImportZip = { onRequestImportZip(null, null) },
                                    onImportFolder = { onRequestImportFolder(null, null) },
                                )
                                AndroidPinChipButton(
                                    pinned = isPinned,
                                    onClick = onTogglePinned,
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
                                resolveLocalStickerFile = resolveLocalStickerFile,
                                isPageActive = isPageActive,
                                isPinned = isPinned,
                                onTogglePinned = onTogglePinned,
                                onAddMore = { openImportDialog(pack.id) },
                                onManagePack = {
                                    renamePackInput = pack.name
                                    managingPackId = pack.id
                                },
                                onTapSticker = { entry -> onSendLocalSticker(pack, entry) },
                                onLongPressSticker = { entry -> previewLocalSticker = pack to entry },
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.45f)),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LazyRow(
                    state = tabRowState,
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScrollbar(tabRowState, compact = true, bottomPadding = 0.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    item(key = "tab_qq_face", contentType = "tab_icon") {
                        PanelTabButton(
                            selected = currentPage == PAGE_QQ_FACE,
                            onClick = { scope.launch { pagerState.animateScrollToPage(PAGE_QQ_FACE) } },
                        ) { tint ->
                            ComposerSmileyIcon(tint = tint, modifier = Modifier.size(20.dp))
                        }
                    }
                    item(key = "tab_roaming", contentType = "tab_icon") {
                        PanelTabButton(
                            selected = currentPage == PAGE_ROAMING_STAMPS,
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
                    item(key = "tab_recent", contentType = "tab_icon") {
                        PanelTabButton(
                            selected = currentPage == PAGE_RECENT_STICKERS,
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
                    item(key = "tab_search", contentType = "tab_icon") {
                        PanelTabButton(
                            selected = currentPage == PAGE_STICKER_SEARCH,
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
                                .background(MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.55f)),
                        )
                    }
                    if (localPacks.isEmpty()) {
                        item(key = "tab_local_empty", contentType = "tab_icon") {
                            PanelTabButton(
                                selected = currentPage == PAGE_LOCAL_START,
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
                            val selected = currentPage == targetPage
                            val firstEntry = pack.stickers.firstOrNull()
                            val coverFile = remember(pack.id, firstEntry?.fileName) {
                                firstEntry?.let { first ->
                                    resolveLocalStickerFile(pack.id, first.fileName)
                                }
                            }
                            PanelTabButton(
                                selected = selected,
                                onClick = { scope.launch { pagerState.animateScrollToPage(targetPage) } },
                            ) { tint ->
                                var coverFailed by remember(coverFile, firstEntry?.addedAt) {
                                    mutableStateOf(coverFile == null)
                                }
                                val coverReq = rememberStaticPickerImageRequest(
                                    data = coverFile,
                                    sizePx = tabCoverPx,
                                )
                                if (coverReq != null && !coverFailed) {
                                    AsyncImage(
                                        model = coverReq,
                                        contentDescription = pack.name,
                                        contentScale = ContentScale.Crop,
                                        onError = { coverFailed = true },
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(TabCoverShape),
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
                    item(key = "tab_import_add", contentType = "tab_icon") {
                        PanelTabButton(
                            selected = false,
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

                Spacer(modifier = Modifier.width(4.dp))

                when {
                    currentPage == PAGE_QQ_FACE -> {
                        IconButton(
                            onClick = onBackspace,
                            modifier = Modifier.size(36.dp),
                        ) {
                            ComposerBackspaceIcon(
                                tint = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    currentPage == PAGE_ROAMING_STAMPS -> {
                        IconButton(
                            onClick = onRefreshStamps,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Refresh,
                                contentDescription = "刷新收藏表情",
                                tint = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }

                    currentPage == PAGE_RECENT_STICKERS && validRecentStickers.isNotEmpty() -> {
                        IconButton(
                            onClick = { showClearRecentDialog = true },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Delete,
                                contentDescription = "清空最近使用",
                                tint = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }

                    currentPage >= PAGE_LOCAL_START && localPacks.isNotEmpty() -> {
                        val packIdx = (currentPage - PAGE_LOCAL_START).coerceIn(0, localPacks.lastIndex)
                        val activePack = localPacks[packIdx]
                        IconButton(
                            onClick = {
                                renamePackInput = activePack.name
                                managingPackId = activePack.id
                            },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Settings,
                                contentDescription = "管理表情包",
                                tint = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        }
        }
    }

    if (showImportDialog) {
        val targetPack = importTargetPackId?.let { id -> localPacks.firstOrNull { it.id == id } }
        CenteredDialog(
            show = true,
            title = if (targetPack != null) "添加到「${targetPack.name}」" else "导入本地表情包",
            summary = if (targetPack != null) {
                "选择图片、ZIP 压缩包或本地目录追加到当前表情包"
            } else {
                "支持多选图片、ZIP 压缩包或文件夹一键导入"
            },
            onDismissRequest = { showImportDialog = false },
            scrollableBody = true,
            footer = {
                TextButton(text = "取消", onClick = { showImportDialog = false })
            },
        ) {
            if (targetPack == null) {
                TextField(
                    value = importPackNameInput,
                    onValueChange = { importPackNameInput = it },
                    label = "表情包名称（可选，留空自动命名）",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
            val customName = importPackNameInput.trim().takeIf { it.isNotEmpty() }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ImportSourceOptionRow(
                    icon = MiuixIcons.Image,
                    title = "从相册 / 文件选择多张图片",
                    subtitle = "支持 PNG / JPG / WebP / GIF 动图",
                    enabled = !isImportingLocalStickers,
                    onClick = {
                        showImportDialog = false
                        onRequestImportImages(targetPack?.id, customName)
                    },
                )
                ImportSourceOptionRow(
                    icon = MiuixIcons.AddCircle,
                    title = "导入 ZIP 表情压缩包",
                    subtitle = "自动扫描包内图片并跳过无关文件",
                    enabled = !isImportingLocalStickers,
                    onClick = {
                        showImportDialog = false
                        onRequestImportZip(targetPack?.id, customName)
                    },
                )
                ImportSourceOptionRow(
                    icon = MiuixIcons.Folder,
                    title = "导入本地表情文件夹",
                    subtitle = "读取目录内的静态与动态表情图",
                    enabled = !isImportingLocalStickers,
                    onClick = {
                        showImportDialog = false
                        onRequestImportFolder(targetPack?.id, customName)
                    },
                )
            }
        }
    }

    val activeManagePack = managingPackId?.let { id -> localPacks.firstOrNull { it.id == id } }
    if (activeManagePack != null) {
        val packIdx = localPacks.indexOfFirst { it.id == activeManagePack.id }
        CenteredDialog(
            show = true,
            title = "管理「${activeManagePack.name}」",
            summary = "共 ${activeManagePack.stickers.size} 个本地表情",
            onDismissRequest = { managingPackId = null },
            scrollableBody = true,
            footer = {
                TextButton(
                    text = "删除",
                    onClick = {
                        onDeleteLocalPack(activeManagePack.id)
                        managingPackId = null
                    },
                )
                Spacer(modifier = Modifier.weight(1f))
                TextButton(text = "关闭", onClick = { managingPackId = null })
                TextButton(
                    text = "保存",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    enabled = activeManagePack.id.isNotEmpty() && renamePackInput.isNotBlank(),
                    onClick = {
                        onRenameLocalPack(activeManagePack.id, renamePackInput)
                        managingPackId = null
                    },
                )
            },
        ) {
            TextField(
                value = renamePackInput,
                onValueChange = { renamePackInput = it },
                label = "表情包名称",
                enabled = activeManagePack.id.isNotEmpty(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PanelActionPill(
                    label = "左移",
                    enabled = packIdx > 0,
                    onClick = { onMoveLocalPack(activeManagePack.id, -1) },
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
                    onClick = { onMoveLocalPack(activeManagePack.id, 1) },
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
        CenteredDialog(
            show = true,
            title = "表情预览",
            onDismissRequest = { previewRemoteSticker = null },
            scrollableBody = true,
            footer = {
                TextButton(text = "取消", onClick = { previewRemoteSticker = null })
                TextButton(
                    text = "存到表情库",
                    onClick = {
                        pendingSaveRemoteSticker = sticker
                        previewRemoteSticker = null
                    },
                )
                TextButton(
                    text = "发送",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        onSendSticker(sticker)
                        previewRemoteSticker = null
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
                StickerPanelMediaImage(
                    data = buildCachedRemoteStickerData(
                        url = sticker.url,
                        thumbnailUrl = sticker.thumbnailUrl,
                        autoDownloadGifMaxBytes = null,
                    ),
                    contentDescription = "表情预览",
                    sizePx = previewStickerPx,
                    maxDecodePx = MAX_PREVIEW_STICKER_DECODE_PX,
                    isAnimatingAllowed = true,
                    fallbackIconSize = 32.dp,
                    modifier = Modifier.size(132.dp),
                )
            }
        }
    }

    pendingSaveRemoteSticker?.let { sticker ->
        SaveToLocalStickerPackDialog(
            packs = localPacks,
            resolveLocalStickerFile = resolveLocalStickerFile,
            initialPrepend = preferPrependOnSave,
            onSelectPack = { packId, prepend ->
                preferPrependOnSave = prepend
                onSaveRemoteStickerToLocal(sticker, packId, null, prepend)
                pendingSaveRemoteSticker = null
            },
            onCreatePackAndSave = { packName, prepend ->
                preferPrependOnSave = prepend
                onSaveRemoteStickerToLocal(sticker, null, packName, prepend)
                pendingSaveRemoteSticker = null
            },
            onDismiss = { pendingSaveRemoteSticker = null },
        )
    }

    previewLocalSticker?.let { (pack, entry) ->
        val file = resolveLocalStickerFile(pack.id, entry.fileName)
        CenteredDialog(
            show = true,
            title = pack.name,
            onDismissRequest = { previewLocalSticker = null },
            scrollableBody = true,
            footer = {
                TextButton(
                    text = "移出",
                    onClick = {
                        onDeleteLocalSticker(pack.id, entry.id)
                        previewLocalSticker = null
                    },
                )
                Spacer(modifier = Modifier.weight(1f))
                TextButton(text = "取消", onClick = { previewLocalSticker = null })
                TextButton(
                    text = "发送",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        onSendLocalSticker(pack, entry)
                        previewLocalSticker = null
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
                StickerPanelMediaImage(
                    data = file,
                    resetKey = entry.id to entry.addedAt,
                    contentDescription = entry.fileName,
                    sizePx = previewStickerPx,
                    maxDecodePx = MAX_PREVIEW_STICKER_DECODE_PX,
                    isAnimatingAllowed = true,
                    fallbackIconSize = 32.dp,
                    modifier = Modifier.size(132.dp),
                )
            }
        }
    }

    previewRecentSticker?.let { entry ->
        when (entry) {
            is RecentStickerEntry.Remote -> {
                CenteredDialog(
                    show = true,
                    title = "最近使用的表情",
                    onDismissRequest = { previewRecentSticker = null },
                    scrollableBody = true,
                    footer = {
                        TextButton(
                            text = "移出",
                            onClick = {
                                onRemoveRecentSticker(entry.key)
                                previewRecentSticker = null
                            },
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        TextButton(
                            text = "存表情库",
                            onClick = {
                                pendingSaveRemoteSticker = StickerItem(
                                    url = entry.url,
                                    thumbnailUrl = entry.thumbnailUrl,
                                )
                                previewRecentSticker = null
                            },
                        )
                        TextButton(
                            text = "发送",
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = {
                                onSendSticker(StickerItem(url = entry.url, thumbnailUrl = entry.thumbnailUrl))
                                previewRecentSticker = null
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
                        StickerPanelMediaImage(
                            data = buildCachedRemoteStickerData(
                                url = entry.url,
                                thumbnailUrl = entry.thumbnailUrl,
                                autoDownloadGifMaxBytes = null,
                            ),
                            contentDescription = "表情预览",
                            sizePx = previewStickerPx,
                            maxDecodePx = MAX_PREVIEW_STICKER_DECODE_PX,
                            isAnimatingAllowed = true,
                            fallbackIconSize = 32.dp,
                            modifier = Modifier.size(132.dp),
                        )
                    }
                }
            }

            is RecentStickerEntry.Local -> {
                val pack = packsById[entry.packId]
                val stickerEntry = pack?.stickers?.firstOrNull { it.id == entry.stickerId }
                val file = resolveLocalStickerFile(entry.packId, entry.fileName)
                CenteredDialog(
                    show = true,
                    title = pack?.name ?: "最近使用的表情",
                    onDismissRequest = { previewRecentSticker = null },
                    scrollableBody = true,
                    footer = {
                        TextButton(
                            text = "移出",
                            onClick = {
                                onRemoveRecentSticker(entry.key)
                                previewRecentSticker = null
                            },
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        TextButton(text = "取消", onClick = { previewRecentSticker = null })
                        TextButton(
                            text = "发送",
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            enabled = pack != null && stickerEntry != null,
                            onClick = {
                                if (pack != null && stickerEntry != null) {
                                    onSendLocalSticker(pack, stickerEntry)
                                }
                                previewRecentSticker = null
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
                        val addedAt = stickerEntry?.addedAt ?: entry.usedAt
                        StickerPanelMediaImage(
                            data = file,
                            resetKey = entry.stickerId to addedAt,
                            contentDescription = entry.fileName,
                            sizePx = previewStickerPx,
                            maxDecodePx = MAX_PREVIEW_STICKER_DECODE_PX,
                            isAnimatingAllowed = true,
                            fallbackIconSize = 32.dp,
                            modifier = Modifier.size(132.dp),
                        )
                    }
                }
            }
        }
    }

    if (showClearRecentDialog) {
        CenteredDialog(
            show = true,
            title = "清空最近使用",
            summary = "清空后不会删除收藏或本地表情包中的原图",
            onDismissRequest = { showClearRecentDialog = false },
            footer = {
                TextButton(text = "取消", onClick = { showClearRecentDialog = false })
                TextButton(
                    text = "清空",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        onClearRecentStickers()
                        showClearRecentDialog = false
                    },
                )
            },
        )
    }
}

@Composable
private fun EmojiPanelResizeHandle(
    onDragDeltaDp: (Float) -> Unit,
    onDragFinished: () -> Unit,
) {
    val density = LocalDensity.current
    val currentOnDrag by rememberUpdatedState(onDragDeltaDp)
    val currentOnFinished by rememberUpdatedState(onDragFinished)
    var isDragging by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { isDragging = true },
                    onDragEnd = {
                        isDragging = false
                        currentOnFinished()
                    },
                    onDragCancel = {
                        isDragging = false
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
        Box(
            modifier = Modifier
                .width(if (isDragging) 44.dp else 36.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(
                    if (isDragging) {
                        MiuixTheme.colorScheme.primary.copy(alpha = 0.72f)
                    } else {
                        MiuixTheme.colorScheme.onBackgroundVariant.copy(alpha = 0.28f)
                    },
                ),
        )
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
) {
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
            StickerSearchHeader(
                query = query,
                placeholder = "搜索 QQ 表情（支持名称或编号）…",
                onQueryChange = onQueryChange,
                onClear = { onQueryChange("") },
                modifier = Modifier.weight(1f),
            )
            AndroidPinChipButton(
                pinned = isPinned,
                onClick = onTogglePinned,
            )
        }
        val faceGridState = rememberLazyGridState()
        LazyVerticalGrid(
            state = faceGridState,
            columns = GridCells.Adaptive(minSize = 40.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScrollbar(faceGridState, compact = true),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (query.isNotBlank()) {
                if (filteredIds.isEmpty()) {
                    item(key = "face_search_empty", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "未找到匹配的 QQ 表情",
                                fontSize = 13.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        }
                    }
                } else {
                    items(filteredIds, key = { "search_$it" }, contentType = { "face_cell" }) { faceId ->
                        val isSuper = QqFaceCatalog.isSuperEmoji(faceId)
                        QqFaceCell(
                            faceId = faceId,
                            iconSize = 28.dp,
                            showSuperDot = isSuper,
                            onClick = { onSelectFace(faceId) },
                            onLongClick = if (isSuper) ({ onSendSuperEmoji(faceId) }) else null,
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
                        QqFaceCell(
                            faceId = faceId,
                            iconSize = 28.dp,
                            showSuperDot = isSuper,
                            onClick = { onSelectFace(faceId) },
                            onLongClick = if (isSuper) ({ onSendSuperEmoji(faceId) }) else null,
                        )
                    }
                }
                if (superIds.isNotEmpty()) {
                    item(key = "hdr_super", span = { GridItemSpan(maxLineSpan) }, contentType = "face_header") {
                        FaceSectionTitle(
                            title = "超级表情",
                            subtitle = "点击发送大表情 · 长按插入文本",
                        )
                    }
                    items(superIds, key = { "super_$it" }, contentType = { "super_face_cell" }) { faceId ->
                        QqFaceCell(
                            faceId = faceId,
                            iconSize = 30.dp,
                            showSuperDot = false,
                            onClick = { onSendSuperEmoji(faceId) },
                            onLongClick = { onSelectFace(faceId) },
                        )
                    }
                }
                item(key = "hdr_common", span = { GridItemSpan(maxLineSpan) }, contentType = "face_header") {
                    FaceSectionTitle("经典表情")
                }
                items(QqFaceCatalog.commonPickerIds, key = { "common_$it" }, contentType = { "face_cell" }) { faceId ->
                    val isSuper = QqFaceCatalog.isSuperEmoji(faceId)
                    QqFaceCell(
                        faceId = faceId,
                        iconSize = 28.dp,
                        showSuperDot = isSuper,
                        onClick = { onSelectFace(faceId) },
                        onLongClick = if (isSuper) ({ onSendSuperEmoji(faceId) }) else null,
                    )
                }
                if (remainingIds.isNotEmpty()) {
                    item(key = "hdr_more", span = { GridItemSpan(maxLineSpan) }, contentType = "face_header") {
                        FaceSectionTitle("全部表情")
                    }
                    items(remainingIds, key = { "more_$it" }, contentType = { "face_cell" }) { faceId ->
                        QqFaceCell(
                            faceId = faceId,
                            iconSize = 28.dp,
                            showSuperDot = false,
                            onClick = { onSelectFace(faceId) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FaceSectionTitle(
    title: String,
    subtitle: String? = null,
) {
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
            color = MiuixTheme.colorScheme.onBackgroundVariant,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                fontSize = 10.sp,
                color = MiuixTheme.colorScheme.onBackgroundVariant.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QqFaceCell(
    faceId: Int,
    iconSize: Dp,
    showSuperDot: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val density = LocalDensity.current
    val iconPx = with(density) { iconSize.roundToPx().coerceAtLeast(1) }
    val uri = QqFaceCatalog.assetUri(faceId)
    val staticReq = rememberQqFaceImageRequest(
        data = uri,
        sizePx = iconPx,
        memoryCacheKey = "qq_face_${faceId}_$iconPx",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(FaceCellShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (staticReq != null) {
            AsyncImage(
                model = staticReq,
                contentDescription = QqFaceCatalog.displayName(faceId),
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(iconSize),
            )
        }
        if (showSuperDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.72f)),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentStickersPage(
    items: List<RecentStickerEntry>,
    resolveLocalStickerFile: (String, String) -> File?,
    isPageActive: Boolean,
    onTapRemote: (RecentStickerEntry.Remote) -> Unit,
    onTapLocal: (RecentStickerEntry.Local) -> Unit,
    onLongPressEntry: (RecentStickerEntry) -> Unit,
) {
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
                color = MiuixTheme.colorScheme.onBackgroundVariant,
            )
        }
    } else {
        val density = LocalDensity.current
        val thumbPx = with(density) { 96.dp.roundToPx().coerceAtLeast(1) }
        val loadOriginalByDefault = LocalLoadOriginalImagesByDefault.current
        val isOnWifi = LocalIsOnWifiNetwork.current
        val gifAutoLimit = QqImageUrlPolicy.effectiveAutoDownloadGifMaxBytes(
            loadOriginalByDefault = loadOriginalByDefault,
            isOnWifi = isOnWifi,
        )
        val recentGridState = rememberLazyGridState()
        LazyVerticalGrid(
            state = recentGridState,
            columns = GridCells.Adaptive(minSize = 68.dp),
            modifier = Modifier
                .fillMaxSize()
                .verticalScrollbar(recentGridState, compact = true),
            contentPadding = PaddingValues(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(
                items = items,
                key = { it.key },
                contentType = { if (it is RecentStickerEntry.Remote) "recent_remote" else "recent_local" },
            ) { entry ->
                when (entry) {
                    is RecentStickerEntry.Remote -> {
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(StickerCellShape)
                                .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.065f))
                                .combinedClickable(
                                    onClick = { onTapRemote(entry) },
                                    onLongClick = { onLongPressEntry(entry) },
                                )
                                .padding(4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            StickerPanelMediaImage(
                                data = buildCachedRemoteStickerData(
                                    url = entry.url,
                                    thumbnailUrl = entry.thumbnailUrl,
                                    autoDownloadGifMaxBytes = gifAutoLimit,
                                ),
                                contentDescription = "最近表情",
                                sizePx = thumbPx,
                                isAnimatingAllowed = isPageActive,
                                onSuccess = { img, isAnimated ->
                                    if (img.width > 0 && img.height > 0) {
                                        val existingMeta = MediaVisualMetaCache.get(null, entry.url)
                                            ?: MediaVisualMetaCache.get(null, entry.thumbnailUrl)
                                        val meta = DecodedMediaMeta(
                                            width = img.width,
                                            height = img.height,
                                            isAnimated = existingMeta?.isAnimated == true || isAnimated,
                                            isSticker = true,
                                        )
                                        MediaVisualMetaCache.put(null, entry.url, meta)
                                        MediaVisualMetaCache.put(null, entry.thumbnailUrl, meta)
                                    }
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    is RecentStickerEntry.Local -> {
                        val file = remember(entry.packId, entry.fileName) {
                            resolveLocalStickerFile(entry.packId, entry.fileName)
                        }
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(StickerCellShape)
                                .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.065f))
                                .combinedClickable(
                                    onClick = { onTapLocal(entry) },
                                    onLongClick = { onLongPressEntry(entry) },
                                )
                                .padding(4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            StickerPanelMediaImage(
                                data = file,
                                resetKey = entry.stickerId to entry.usedAt,
                                contentDescription = entry.fileName,
                                sizePx = thumbPx,
                                isAnimatingAllowed = isPageActive,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RemoteStickerGridPage(
    items: List<StickerItem>,
    isBusy: Boolean,
    emptyHint: String,
    minCellSize: Dp,
    isPageActive: Boolean,
    onTapSticker: (StickerItem) -> Unit,
    onLongPressSticker: (StickerItem) -> Unit,
) {
    if (items.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (isBusy) "正在加载表情…" else emptyHint,
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
            )
        }
    } else {
        val density = LocalDensity.current
        val thumbPx = with(density) { 96.dp.roundToPx().coerceAtLeast(1) }
        val loadOriginalByDefault = LocalLoadOriginalImagesByDefault.current
        val isOnWifi = LocalIsOnWifiNetwork.current
        val gifAutoLimit = QqImageUrlPolicy.effectiveAutoDownloadGifMaxBytes(
            loadOriginalByDefault = loadOriginalByDefault,
            isOnWifi = isOnWifi,
        )
        val remoteGridState = rememberLazyGridState()
        LazyVerticalGrid(
            state = remoteGridState,
            columns = GridCells.Adaptive(minSize = minCellSize),
            modifier = Modifier
                .fillMaxSize()
                .verticalScrollbar(remoteGridState, compact = true),
            contentPadding = PaddingValues(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(
                items = items,
                key = { idx, it -> "${idx}_${it.url.ifBlank { it.thumbnailUrl }}" },
                contentType = { _, _ -> "remote_sticker" },
            ) { _, sticker ->
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(StickerCellShape)
                        .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.065f))
                        .combinedClickable(
                            onClick = { onTapSticker(sticker) },
                            onLongClick = { onLongPressSticker(sticker) },
                        )
                        .padding(4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    StickerPanelMediaImage(
                        data = buildCachedRemoteStickerData(
                            url = sticker.url,
                            thumbnailUrl = sticker.thumbnailUrl,
                            autoDownloadGifMaxBytes = gifAutoLimit,
                        ),
                        contentDescription = "表情",
                        sizePx = thumbPx,
                        isAnimatingAllowed = isPageActive,
                        onSuccess = { img, isAnimated ->
                            if (img.width > 0 && img.height > 0) {
                                val existingMeta = MediaVisualMetaCache.get(null, sticker.url)
                                    ?: MediaVisualMetaCache.get(null, sticker.thumbnailUrl)
                                val meta = DecodedMediaMeta(
                                    width = img.width,
                                    height = img.height,
                                    isAnimated = existingMeta?.isAnimated == true || isAnimated,
                                    isSticker = true,
                                )
                                MediaVisualMetaCache.put(null, sticker.url, meta)
                                MediaVisualMetaCache.put(null, sticker.thumbnailUrl, meta)
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalLibraryEmptyOnboarding(
    isImporting: Boolean,
    onImportImages: () -> Unit,
    onImportZip: () -> Unit,
    onImportFolder: () -> Unit,
) {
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
            color = MiuixTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (isImporting) "正在导入本地表情，请稍候…" else "导入图片、ZIP 表情包或本地文件夹，即点即发",
            fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onBackgroundVariant,
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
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
    }
}

@Composable
private fun OnboardingImportButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MiuixTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LocalStickerPackPage(
    pack: LocalStickerPack,
    resolveLocalStickerFile: (String, String) -> File?,
    isPageActive: Boolean,
    isPinned: Boolean,
    onTogglePinned: () -> Unit,
    onAddMore: () -> Unit,
    onManagePack: () -> Unit,
    onTapSticker: (LocalStickerEntry) -> Unit,
    onLongPressSticker: (LocalStickerEntry) -> Unit,
) {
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
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${pack.stickers.size} 张",
                fontSize = 11.sp,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
            )
            Spacer(modifier = Modifier.width(8.dp))
            SmallPackChip(label = "+ 添加", onClick = onAddMore)
            Spacer(modifier = Modifier.width(6.dp))
            SmallPackChip(label = "管理", onClick = onManagePack)
            Spacer(modifier = Modifier.width(6.dp))
            AndroidPinChipButton(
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
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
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
            val density = LocalDensity.current
            val thumbPx = with(density) { 96.dp.roundToPx().coerceAtLeast(1) }
            val localGridState = rememberLazyGridState()
            LazyVerticalGrid(
                state = localGridState,
                columns = GridCells.Adaptive(minSize = 68.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScrollbar(localGridState, compact = true),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(
                    items = pack.stickers,
                    key = { "${pack.id}_${it.id}" },
                    contentType = { "local_sticker" },
                ) { entry ->
                    val file = remember(pack.id, entry.fileName) {
                        resolveLocalStickerFile(pack.id, entry.fileName)
                    }
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(StickerCellShape)
                            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.065f))
                            .combinedClickable(
                                onClick = { onTapSticker(entry) },
                                onLongClick = { onLongPressSticker(entry) },
                            )
                            .padding(4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        StickerPanelMediaImage(
                            data = file,
                            resetKey = entry.id to entry.addedAt,
                            contentDescription = entry.fileName,
                            sizePx = thumbPx,
                            isAnimatingAllowed = isPageActive,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallPackChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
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
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = countText,
            fontSize = 11.sp,
            color = MiuixTheme.colorScheme.onBackgroundVariant,
        )
        Spacer(modifier = Modifier.width(8.dp))
        AndroidPinChipButton(
            pinned = isPinned,
            onClick = onTogglePinned,
        )
    }
}

@Composable
private fun AndroidPinChipButton(
    pinned: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(26.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (pinned) {
                    MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)
                } else {
                    MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                },
            )
            .then(
                if (pinned) {
                    Modifier.border(
                        1.dp,
                        MiuixTheme.colorScheme.primary.copy(alpha = 0.25f),
                        RoundedCornerShape(10.dp),
                    )
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = MiuixIcons.Pin,
            contentDescription = if (pinned) "取消固定面板" else "固定面板",
            tint = if (pinned) {
                MiuixTheme.colorScheme.primary
            } else {
                MiuixTheme.colorScheme.onBackgroundVariant
            },
            modifier = Modifier.size(14.dp),
        )
    }
}

@Composable
private fun StickerSearchHeader(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    onSubmit: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = MiuixIcons.Search,
            contentDescription = null,
            tint = MiuixTheme.colorScheme.onBackgroundVariant,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = MiuixTheme.textStyles.body2.copy(color = MiuixTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(
                imeAction = if (onSubmit != null) ImeAction.Search else ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onSearch = { onSubmit?.invoke() },
            ),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                inner()
            },
        )
        if (query.isNotEmpty()) {
            IconButton(
                onClick = onClear,
                modifier = Modifier.size(26.dp),
            ) {
                Icon(
                    imageVector = MiuixIcons.Close,
                    contentDescription = "清除",
                    tint = MiuixTheme.colorScheme.onBackgroundVariant,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
private fun PanelTabButton(
    selected: Boolean,
    onClick: () -> Unit,
    content: @Composable (tint: Color) -> Unit,
) {
    val bg = if (selected) MiuixTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent
    val tint = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onBackgroundVariant
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .then(
                if (selected) {
                    Modifier.border(
                        1.dp,
                        MiuixTheme.colorScheme.primary.copy(alpha = 0.25f),
                        RoundedCornerShape(10.dp),
                    )
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content(tint)
    }
}

@Composable
private fun ImportSourceOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.primary,
                modifier = Modifier.size(19.dp),
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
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
    val contentColor = if (enabled) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.onBackgroundVariant
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (enabled) MiuixTheme.colorScheme.surfaceContainerHigh
                else MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.45f),
            )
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

@Composable
internal fun SaveToLocalStickerPackDialog(
    packs: List<LocalStickerPack>,
    resolveLocalStickerFile: (String, String) -> File?,
    initialPrepend: Boolean = true,
    onSelectPack: (packId: String, prepend: Boolean) -> Unit,
    onCreatePackAndSave: (packName: String, prepend: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var prependToHead by remember { mutableStateOf(initialPrepend) }
    var showCreateNewPack by remember(packs.isEmpty()) { mutableStateOf(packs.isEmpty()) }
    var newPackNameInput by remember { mutableStateOf("") }

    CenteredDialog(
        show = true,
        title = "存到表情库",
        summary = "选择要保存到的表情包合集",
        onDismissRequest = onDismiss,
        footer = {
            if (showCreateNewPack) {
                TextButton(text = "取消", onClick = onDismiss)
                TextButton(
                    text = "新建并保存",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        val cleanName = newPackNameInput.trim().ifEmpty { "默认收藏" }
                        onCreatePackAndSave(cleanName, prependToHead)
                    },
                )
            } else {
                TextButton(
                    text = "+ 新建表情包",
                    onClick = { showCreateNewPack = true },
                )
                Spacer(modifier = Modifier.weight(1f))
                TextButton(text = "取消", onClick = onDismiss)
            }
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                .clickable { prependToHead = !prependToHead }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "存到头部",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Text(
                    text = "开启后新加的表情会排在合集最前面",
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            GlassSwitch(
                checked = prependToHead,
                onCheckedChange = { prependToHead = it },
            )
        }

        if (packs.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            val density = LocalDensity.current
            val coverPx = with(density) { 36.dp.roundToPx().coerceAtLeast(1) }
            val packsListState = rememberLazyListState()
            LazyColumn(
                state = packsListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 260.dp)
                    .verticalScrollbar(packsListState, compact = true),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(packs, key = { it.id }, contentType = { "save_pack_row" }) { pack ->
                    val firstEntry = pack.stickers.firstOrNull()
                    val coverFile = remember(pack.id, firstEntry?.fileName) {
                        firstEntry?.let { first ->
                            resolveLocalStickerFile(pack.id, first.fileName)
                        }
                    }
                    val coverReq = rememberStaticPickerImageRequest(
                        data = coverFile,
                        sizePx = coverPx,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(PanelDialogRowShape)
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                            .clickable { onSelectPack(pack.id, prependToHead) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MiuixTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            var coverFailed by remember(coverFile, firstEntry?.addedAt) {
                                mutableStateOf(coverFile == null)
                            }
                            if (coverReq != null && !coverFailed) {
                                AsyncImage(
                                    model = coverReq,
                                    contentDescription = pack.name,
                                    contentScale = ContentScale.Crop,
                                    onError = { coverFailed = true },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(
                                    imageVector = MiuixIcons.Folder,
                                    contentDescription = pack.name,
                                    tint = MiuixTheme.colorScheme.onBackgroundVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = pack.name,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${pack.stickers.size} 张",
                            fontSize = 11.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                    }
                }
            }
        }

        if (showCreateNewPack) {
            Spacer(modifier = Modifier.height(10.dp))
            TextField(
                value = newPackNameInput,
                onValueChange = { newPackNameInput = it },
                label = "新表情包名称（默认：默认收藏）",
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

