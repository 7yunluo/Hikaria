// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Scale
import im.yunluo7.hikaria.data.formatStorageSize
import im.yunluo7.hikaria.protocol.OutgoingMediaPolicy
import im.yunluo7.hikaria.ui.components.horizontalScrollbar
import im.yunluo7.hikaria.ui.media.OutgoingImageOptimizer
import im.yunluo7.hikaria.ui.media.PhotoEditState
import im.yunluo7.hikaria.ui.media.PhotoEditorMath
import im.yunluo7.hikaria.ui.media.PhotoEditorTab
import im.yunluo7.hikaria.ui.media.VideoLocalMeta
import im.yunluo7.hikaria.ui.theme.DialogSystemBarAppearance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File

private val PreviewVideoCardShape = RoundedCornerShape(16.dp)
private val PreviewThumbShape = RoundedCornerShape(10.dp)
private val PreviewCaptionShape = RoundedCornerShape(18.dp)

data class PendingMediaPreviewItem(
    val uri: Uri,
    val isVideo: Boolean,
    val displayName: String = "",
    val sizeBytes: Long = 0L,
    val mimeType: String = "",
    val durationMs: Long = 0L,
    val cleanupFile: File? = null,
    val sourceUri: Uri = uri,
    val sourceCleanupFile: File? = cleanupFile,
    val editedFile: File? = null,
    val editState: PhotoEditState? = null,
) {
    val isEdited: Boolean
        get() = editState?.hasEdits == true

    fun activeUriCleanupFile(): File? = PhotoEditorMath.activeUriCleanupFile(sourceCleanupFile, editedFile)

    fun unusedSourceCleanupFile(): File? = PhotoEditorMath.unusedSourceCleanupFile(sourceCleanupFile, editedFile)

    fun allCleanupFiles(): List<File> = PhotoEditorMath.allCleanupFiles(cleanupFile, sourceCleanupFile, editedFile)
}

internal fun buildPendingMediaPreviewItem(
    context: Context,
    uri: Uri,
    isVideo: Boolean,
    cleanupFile: File? = null,
): PendingMediaPreviewItem {
    val (queriedName, queriedSize) = queryDisplayNameAndSize(context, uri)
    val effectiveSize = if (queriedSize > 0L) {
        queriedSize
    } else {
        cleanupFile?.takeIf { it.exists() }?.length()
            ?: runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
            }.getOrNull()?.takeIf { it > 0L }
            ?: 0L
    }
    val rawMime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
    val effectiveMime = if (isVideo) {
        OutgoingMediaPolicy.normalizeVideoMimeType(rawMime, queriedName)
    } else {
        rawMime.ifBlank { "image/jpeg" }
    }
    return PendingMediaPreviewItem(
        uri = uri,
        isVideo = isVideo,
        displayName = queriedName,
        sizeBytes = effectiveSize,
        mimeType = effectiveMime,
        cleanupFile = cleanupFile,
    )
}

@Composable
fun MediaSendPreviewDialog(
    items: List<PendingMediaPreviewItem>,
    initialCaption: String,
    initialPage: Int = 0,
    sendOriginalImages: Boolean,
    sendOriginalVideos: Boolean,
    initialEditorTab: PhotoEditorTab? = null,
    onCaptionChange: ((String) -> Unit)? = null,
    onToggleSendOriginalImages: (Boolean) -> Unit,
    onToggleSendOriginalVideos: (Boolean) -> Unit,
    onUpdateItemAt: ((Int, PendingMediaPreviewItem) -> Unit)? = null,
    onRemoveAt: (Int) -> Unit,
    onAddMoreImages: () -> Unit,
    onConfirmSend: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    if (items.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val previewMaxEdgePx = remember(context) {
        val dm = context.resources.displayMetrics
        maxOf(dm.widthPixels, dm.heightPixels).coerceIn(1080, 1920)
    }
    val stripThumbPx = with(density) { 54.dp.roundToPx().coerceIn(64, 240) }
    var captionText by remember { mutableStateOf(initialCaption) }
    val clampedInitialPage = initialPage.coerceIn(0, items.lastIndex)
    val pagerState = rememberPagerState(initialPage = clampedInitialPage, pageCount = { items.size })
    val videoMetaMap = remember { mutableStateMapOf<Uri, VideoLocalMeta>() }
    var previewPlayingItem by remember { mutableStateOf<PendingMediaPreviewItem?>(null) }
    val initialItemIsVideo = items[clampedInitialPage].isVideo
    var activeEditorTab by remember {
        mutableStateOf(if (!initialItemIsVideo) initialEditorTab else null)
    }

    LaunchedEffect(items.size) {
        if (items.isNotEmpty() && pagerState.currentPage >= items.size) {
            pagerState.scrollToPage(items.lastIndex)
        }
    }

    LaunchedEffect(items) {
        val activeVideoUris = items.asSequence().filter { it.isVideo }.map { it.uri }.toHashSet()
        videoMetaMap.keys.retainAll(activeVideoUris)
        items.filter { it.isVideo && !videoMetaMap.containsKey(it.uri) }.forEach { videoItem ->
            val meta = withContext(Dispatchers.IO) {
                OutgoingImageOptimizer.probeVideoMeta(context, videoItem.uri)
            }
            videoMetaMap[videoItem.uri] = meta
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            videoMetaMap.clear()
        }
    }

    val allVideos = remember(items) { items.all { it.isVideo } }
    val totalImageBytes = remember(items) {
        items.filter { !it.isVideo }.sumOf { it.sizeBytes.coerceAtLeast(0L) }
    }
    val totalVideoBytes = remember(items) {
        items.filter { it.isVideo }.sumOf { it.sizeBytes.coerceAtLeast(0L) }
    }
    val activeVideoLimit = if (sendOriginalVideos) {
        OutgoingMediaPolicy.MAX_VIDEO_UPLOAD_BYTES
    } else {
        OutgoingMediaPolicy.MAX_COMPRESS_INPUT_VIDEO_BYTES
    }
    val hasOversizedVideo = remember(items, activeVideoLimit) {
        items.any { it.isVideo && it.sizeBytes > activeVideoLimit }
    }
    val currentPage = pagerState.currentPage.coerceIn(0, items.lastIndex)
    val currentItem = items[currentPage]

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        DialogSystemBarAppearance(
            darkStatusBar = true,
            darkNavigationBar = true,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0B0C10))
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = MiuixIcons.Back,
                        contentDescription = "取消",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            allVideos && items.size > 1 -> "发送视频 ${currentPage + 1} / ${items.size}"
                            allVideos -> "发送视频"
                            else -> "${currentPage + 1} / ${items.size}"
                        },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                    if (currentItem.displayName.isNotBlank()) {
                        Text(
                            text = currentItem.displayName,
                            fontSize = 11.5.sp,
                            color = Color.White.copy(alpha = 0.64f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(onClick = { onRemoveAt(currentPage) }) {
                    Icon(
                        imageVector = MiuixIcons.Delete,
                        contentDescription = "移除此项",
                        tint = Color(0xFFFF7B7B),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Main pager area
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { page ->
                val item = items[page]
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (item.isVideo) {
                        val meta = videoMetaMap[item.uri]
                        val isOversized = item.sizeBytes > activeVideoLimit
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(PreviewVideoCardShape)
                                .background(Color(0xFF151820)),
                            contentAlignment = Alignment.Center,
                        ) {
                            val bmp = meta?.thumbnail
                            if (bmp != null) {
                                val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                                Image(
                                    bitmap = imageBitmap,
                                    contentDescription = item.displayName,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Text(
                                    text = "正在加载视频预览…",
                                    fontSize = 13.sp,
                                    color = Color.White.copy(alpha = 0.65f),
                                )
                            }

                            // Play video locally button (in-app ExoPlayer viewer)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Color.Black.copy(alpha = 0.56f))
                                    .clickable {
                                        previewPlayingItem = item
                                    }
                                    .padding(horizontal = 18.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = "▶ 试看视频",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                )
                            }

                            // Bottom metadata pill
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .background(Color.Black.copy(alpha = 0.58f))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                val parts = buildList {
                                    if (meta != null && meta.width > 0 && meta.height > 0) {
                                        add("${meta.width}×${meta.height}")
                                    }
                                    if (meta != null && meta.durationMs > 0L) {
                                        add(OutgoingMediaPolicy.formatDurationClock(meta.durationMs))
                                    }
                                    if (item.sizeBytes > 0L) {
                                        add(formatStorageSize(item.sizeBytes))
                                    }
                                    add(if (sendOriginalVideos) "原视频直传" else "720p 压缩发送")
                                }
                                Text(
                                    text = parts.joinToString(" · ").ifBlank { "视频文件" },
                                    fontSize = 12.5.sp,
                                    color = Color.White,
                                )
                                if (isOversized) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = if (sendOriginalVideos) {
                                            "超过 100 MB 原视频上限，请取消勾选「原视频」压缩发送或移除"
                                        } else {
                                            "超过 500 MB 压缩处理上限，请移除后重试"
                                        },
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color(0xFFFF7B7B),
                                    )
                                }
                            }
                        }
                    } else {
                        val previewRequest = remember(context, item.uri, previewMaxEdgePx) {
                            ImageRequest.Builder(context)
                                .data(item.uri)
                                .size(previewMaxEdgePx, previewMaxEdgePx)
                                .scale(Scale.FIT)
                                .precision(Precision.INEXACT)
                                .crossfade(true)
                                .build()
                        }
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            AsyncImage(
                                model = previewRequest,
                                contentDescription = item.displayName.ifBlank { "图片预览" },
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (item.isEdited) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(6.dp)
                                        .clip(CircleShape)
                                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.85f))
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = "已编辑",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MiuixTheme.colorScheme.onPrimary,
                                    )
                                }
                            }
                            if (item.sizeBytes > 0L) {
                                val overOrig = sendOriginalImages && item.sizeBytes > OutgoingMediaPolicy.ORIGINAL_IMAGE_MAX_BYTES
                                val sizeHint = if (overOrig) {
                                    "${formatStorageSize(item.sizeBytes)} · 超28MB将压缩"
                                } else {
                                    formatStorageSize(item.sizeBytes)
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(6.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.56f))
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = sizeHint,
                                        fontSize = 11.sp,
                                        color = if (overOrig) Color(0xFFFFD166) else Color.White,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Thumbnail strip
            if (items.size > 1 || items.any { !it.isVideo } || items.size < OutgoingMediaPolicy.MAX_PREVIEW_IMAGES) {
                val thumbRowState = rememberLazyListState()
                LazyRow(
                    state = thumbRowState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .horizontalScrollbar(thumbRowState, compact = true, bottomPadding = 0.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    itemsIndexed(
                        items = items,
                        key = { idx, it -> "${idx}_${it.uri}" },
                        contentType = { _, it -> if (it.isVideo) "video_thumb" else "image_thumb" },
                    ) { idx, item ->
                        val selected = idx == currentPage
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(PreviewThumbShape)
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) MiuixTheme.colorScheme.primary else Color.White.copy(alpha = 0.24f),
                                    shape = PreviewThumbShape,
                                )
                                .background(Color(0xFF1A1D26))
                                .clickable {
                                    scope.launch { pagerState.animateScrollToPage(idx) }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (item.isVideo) {
                                val thumb = videoMetaMap[item.uri]?.thumbnail
                                if (thumb != null) {
                                    val thumbBitmap = remember(thumb) { thumb.asImageBitmap() }
                                    Image(
                                        bitmap = thumbBitmap,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.56f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(text = "▶", fontSize = 10.sp, color = Color.White)
                                }
                            } else {
                                val thumbRequest = remember(context, item.uri, stripThumbPx) {
                                    ImageRequest.Builder(context)
                                        .data(item.uri)
                                        .size(stripThumbPx, stripThumbPx)
                                        .scale(Scale.FILL)
                                        .precision(Precision.INEXACT)
                                        .crossfade(false)
                                        .build()
                                }
                                AsyncImage(
                                    model = thumbRequest,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                if (item.isEdited) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(3.dp)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(MiuixTheme.colorScheme.primary),
                                    )
                                }
                            }
                        }
                    }
                    if (items.size < OutgoingMediaPolicy.MAX_PREVIEW_IMAGES) {
                        item(key = "add_more_images", contentType = "add_more") {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(PreviewThumbShape)
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .border(1.dp, Color.White.copy(alpha = 0.28f), PreviewThumbShape)
                                    .clickable(onClick = onAddMoreImages),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = MiuixIcons.Add,
                                    contentDescription = "继续添加",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (onUpdateItemAt != null && !currentItem.isVideo) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val editState = currentItem.editState
                    PhotoEditorTab.entries.forEach { tab ->
                        val hasTabEdit = when (tab) {
                            PhotoEditorTab.CROP -> editState?.hasCropEdits == true
                            PhotoEditorTab.DRAW -> editState?.hasDrawEdits == true
                            PhotoEditorTab.TEXT -> editState?.hasTextEdits == true
                            PhotoEditorTab.ADJUST -> editState?.hasAdjustEdits == true
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(
                                    if (hasTabEdit) MiuixTheme.colorScheme.primary.copy(alpha = 0.24f)
                                    else Color.White.copy(alpha = 0.10f),
                                )
                                .clickable { activeEditorTab = tab }
                                .padding(vertical = 7.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = tab.label,
                                fontSize = 12.5.sp,
                                fontWeight = if (hasTabEdit) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (hasTabEdit) MiuixTheme.colorScheme.primary else Color.White,
                            )
                            if (hasTabEdit) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(MiuixTheme.colorScheme.primary),
                                )
                            }
                        }
                    }
                }
            }

            // Caption input bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .clip(PreviewCaptionShape)
                    .background(Color.White.copy(alpha = 0.10f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                BasicTextField(
                    value = captionText,
                    onValueChange = {
                        captionText = it
                        onCaptionChange?.invoke(it)
                    },
                    maxLines = 3,
                    textStyle = MiuixTheme.textStyles.body2.copy(color = Color.White, fontSize = 14.sp),
                    cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        if (captionText.isEmpty()) {
                            Text(
                                text = "添加附带消息（可选）…",
                                fontSize = 14.sp,
                                color = Color.White.copy(alpha = 0.45f),
                            )
                        }
                        inner()
                    },
                )
            }

            // Bottom control bar: original toggle / total size + send button
            val currentIsVideo = currentItem.isVideo
            val currentOriginalChecked = if (currentIsVideo) sendOriginalVideos else sendOriginalImages
            val currentTypeBytes = if (currentIsVideo) totalVideoBytes else totalImageBytes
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
                            if (currentOriginalChecked) MiuixTheme.colorScheme.primary.copy(alpha = 0.24f)
                            else Color.White.copy(alpha = 0.10f),
                        )
                        .clickable {
                            if (currentIsVideo) {
                                onToggleSendOriginalVideos(!sendOriginalVideos)
                            } else {
                                onToggleSendOriginalImages(!sendOriginalImages)
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .border(
                                width = 1.5.dp,
                                color = if (currentOriginalChecked) MiuixTheme.colorScheme.primary else Color.White.copy(alpha = 0.7f),
                                shape = CircleShape,
                            )
                            .background(
                                if (currentOriginalChecked) MiuixTheme.colorScheme.primary else Color.Transparent,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (currentOriginalChecked) {
                            Text(
                                text = "✓",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MiuixTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    val sizeSuffix = if (currentOriginalChecked && currentTypeBytes > 0L) {
                        " · ${formatStorageSize(currentTypeBytes)}"
                    } else {
                        ""
                    }
                    Text(
                        text = "${if (currentIsVideo) "原视频" else "原图"}$sizeSuffix",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (currentOriginalChecked) MiuixTheme.colorScheme.primary else Color.White,
                    )
                }

                val sendEnabled = items.isNotEmpty() && !hasOversizedVideo
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (sendEnabled) MiuixTheme.colorScheme.primary
                            else Color.White.copy(alpha = 0.18f),
                        )
                        .clickable(enabled = sendEnabled) { onConfirmSend(captionText) }
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "发送 (${items.size})",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (sendEnabled) MiuixTheme.colorScheme.onPrimary else Color.White.copy(alpha = 0.5f),
                    )
                }
            }
        }
    }

    previewPlayingItem?.let { previewItem ->
        VideoPlayerDialog(
            title = previewItem.displayName.ifBlank { "试看视频" },
            videoUrl = previewItem.uri.toString(),
            onDismiss = { previewPlayingItem = null },
        )
    }

    val editorTab = activeEditorTab
    if (editorTab != null && !currentItem.isVideo && onUpdateItemAt != null) {
        val editingIndex = currentPage
        val targetItem = currentItem
        val isGif = targetItem.mimeType.equals("image/gif", ignoreCase = true) ||
            (!targetItem.isEdited && targetItem.uri.toString().endsWith(".gif", ignoreCase = true))
        PhotoEditorDialog(
            sourceUri = targetItem.sourceUri,
            isGif = isGif,
            sendOriginal = sendOriginalImages,
            initialEditState = targetItem.editState ?: PhotoEditState(),
            initialTab = editorTab,
            onConfirm = { exportResult, updatedState ->
                if (exportResult != null && updatedState.hasEdits) {
                    val updatedItem = targetItem.copy(
                        uri = exportResult.uri,
                        sizeBytes = exportResult.sizeBytes,
                        mimeType = exportResult.mimeType,
                        cleanupFile = exportResult.file,
                        editedFile = exportResult.file,
                        editState = updatedState,
                    )
                    onUpdateItemAt(editingIndex, updatedItem)
                } else {
                    scope.launch {
                        val restored = withContext(Dispatchers.IO) {
                            buildPendingMediaPreviewItem(
                                context = context,
                                uri = targetItem.sourceUri,
                                isVideo = false,
                                cleanupFile = targetItem.sourceCleanupFile,
                            )
                        }
                        onUpdateItemAt(editingIndex, restored)
                    }
                }
                activeEditorTab = null
            },
            onDismiss = { activeEditorTab = null },
        )
    }
}
