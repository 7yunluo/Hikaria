// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Scale
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.model.GroupAlbum
import im.yunluo7.hikaria.model.GroupAlbumPhoto
import im.yunluo7.hikaria.model.QqWebAppTarget
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.protocol.QqWebAppCatalog
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.GroupDivider
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.ResilientStaticImageDecoder
import im.yunluo7.hikaria.ui.media.resolveGridTilePhysicalPx
import im.yunluo7.hikaria.ui.media.saveImageUrlToGallery
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GroupAlbumDialog(
    roomId: Long,
    groupName: String,
    store: AppStore,
    onPreviewImage: (urls: List<String>, initialIndex: Int) -> Unit,
    onOpenWebApp: (QqWebAppTarget) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val rawGroupId = abs(roomId)
    val selfUin = store.selfAccount?.uin ?: 0L
    val members = store.groupMembersByRoom[roomId].orEmpty()
    val selfRole = remember(members, selfUin) { GroupManagementPolicy.resolveSelfRole(members, selfUin) }
    val isAdmin = selfRole.rank >= GroupRoleRank.ADMIN.rank

    var albums by remember(roomId) { mutableStateOf<List<GroupAlbum>>(emptyList()) }
    var albumNextStart by remember(roomId) { mutableStateOf<Int?>(null) }
    var albumHasMore by remember(roomId) { mutableStateOf(false) }
    var isLoadingAlbums by remember(roomId) { mutableStateOf(true) }
    var isLoadingMoreAlbums by remember(roomId) { mutableStateOf(false) }
    var albumError by remember(roomId) { mutableStateOf<String?>(null) }
    var albumLoadSeq by remember(roomId) { mutableIntStateOf(0) }

    var selectedAlbum by remember(roomId) { mutableStateOf<GroupAlbum?>(null) }
    var photos by remember(roomId) { mutableStateOf<List<GroupAlbumPhoto>>(emptyList()) }
    var photoNextStart by remember(roomId) { mutableStateOf<Int?>(null) }
    var photoAttachInfo by remember(roomId) { mutableStateOf("") }
    var photoHasMore by remember(roomId) { mutableStateOf(false) }
    var isLoadingPhotos by remember(roomId) { mutableStateOf(false) }
    var isLoadingMorePhotos by remember(roomId) { mutableStateOf(false) }
    var photoError by remember(roomId) { mutableStateOf<String?>(null) }
    var photoLoadSeq by remember(roomId) { mutableIntStateOf(0) }

    var showCreateAlbumDialog by remember(roomId) { mutableStateOf(false) }
    var newAlbumName by remember(roomId) { mutableStateOf("") }
    var newAlbumDesc by remember(roomId) { mutableStateOf("") }
    var isCreatingAlbum by remember(roomId) { mutableStateOf(false) }

    var actionPhoto by remember(roomId) { mutableStateOf<Pair<Int, GroupAlbumPhoto>?>(null) }
    var deletingPhoto by remember(roomId) { mutableStateOf<GroupAlbumPhoto?>(null) }
    var isDeletingPhoto by remember(roomId) { mutableStateOf(false) }

    suspend fun loadAlbums(start: Int, append: Boolean) {
        val seq = ++albumLoadSeq
        if (append) isLoadingMoreAlbums = true else {
            isLoadingAlbums = true
            albumError = null
        }
        val res = store.fetchGroupAlbums(roomId, start = start, num = 40)
        if (seq != albumLoadSeq) return
        if (append) isLoadingMoreAlbums = false else isLoadingAlbums = false

        res.onSuccess { page ->
            albumNextStart = page.nextStart
            albumHasMore = page.hasMore
            albums = mergeUniquePageItems(
                existing = albums,
                incoming = page.items,
                append = append,
                idSelector = { it.id },
            )
        }.onFailure { err ->
            val msg = err.message ?: "加载群相册失败"
            if (append) Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() else albumError = msg
        }
    }

    suspend fun loadPhotos(album: GroupAlbum, start: Int, attach: String, append: Boolean) {
        val seq = ++photoLoadSeq
        if (append) isLoadingMorePhotos = true else {
            isLoadingPhotos = true
            photoError = null
        }
        val res = store.fetchGroupAlbumPhotos(
            roomId = roomId,
            albumId = album.id,
            start = start,
            num = 60,
            attachInfo = attach,
        )
        if (seq != photoLoadSeq) return
        if (append) isLoadingMorePhotos = false else isLoadingPhotos = false

        res.onSuccess { page ->
            photoNextStart = page.nextStart
            photoAttachInfo = page.attachInfo
            photoHasMore = page.hasMore
            photos = mergeUniquePageItems(
                existing = photos,
                incoming = page.items,
                append = append,
                idSelector = { it.id },
            )
        }.onFailure { err ->
            val msg = err.message ?: "加载相册照片失败"
            if (append) Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() else photoError = msg
        }
    }

    LaunchedEffect(roomId) {
        store.loadGroupMembersIfNeeded(roomId)
        loadAlbums(0, false)
    }

    val activeAlbum = selectedAlbum
    CenteredDialog(
        show = true,
        title = if (activeAlbum == null) "群相册 · $groupName" else "群相册 · ${activeAlbum.name}",
        summary = if (activeAlbum == null) {
            if (albums.isNotEmpty()) "共 ${albums.size} 个群相册" else "浏览与管理 QQ 群相册"
        } else {
            "共 ${activeAlbum.photoCount.coerceAtLeast(photos.size)} 张照片"
        },
        onDismissRequest = onDismiss,
        footer = {
            if (activeAlbum != null) {
                TextButton(
                    text = "返回列表",
                    onClick = {
                        selectedAlbum = null
                        photos = emptyList()
                        photoError = null
                    },
                )
                Spacer(modifier = Modifier.weight(1f))
            }
            TextButton(text = "关闭", colors = ButtonDefaults.textButtonColorsPrimary(), onClick = onDismiss)
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (activeAlbum != null) {
                TextButton(
                    text = "刷新",
                    enabled = !isLoadingPhotos,
                    onClick = { scope.launch { loadPhotos(activeAlbum, 0, "", false) } },
                )
            } else {
                TextButton(
                    text = "刷新",
                    enabled = !isLoadingAlbums,
                    onClick = { scope.launch { loadAlbums(0, false) } },
                )
                TextButton(
                    text = "新建相册",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        newAlbumName = ""
                        newAlbumDesc = ""
                        showCreateAlbumDialog = true
                    },
                )
            }
            TextButton(
                text = "网页版",
                onClick = {
                    onDismiss()
                    onOpenWebApp(QqWebAppCatalog.groupAlbum(rawGroupId))
                },
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (activeAlbum == null) {
            when {
                isLoadingAlbums -> {
                    Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                        Text("正在加载群相册…", fontSize = 13.sp, color = MiuixTheme.colorScheme.onBackgroundVariant)
                    }
                }
                albumError != null -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().height(190.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(albumError.orEmpty(), fontSize = 13.sp, color = MiuixTheme.colorScheme.onBackgroundVariant)
                        Spacer(modifier = Modifier.height(10.dp))
                        TextButton(
                            text = "重试",
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = { scope.launch { loadAlbums(0, false) } },
                        )
                    }
                }
                albums.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                        Text("本群暂无相册", fontSize = 13.sp, color = MiuixTheme.colorScheme.onBackgroundVariant)
                    }
                }
                else -> {
                    val albumGridState = rememberLazyGridState()
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                    ) {
                        val coverWidthPx = remember(maxWidth, density.density) {
                            resolveGridTilePhysicalPx(
                                availableWidthDp = maxWidth.value,
                                columns = 2,
                                horizontalPaddingDp = 2f,
                                spacingDp = 8f,
                                density = density.density,
                            )
                        }
                        val coverHeightPx = remember(coverWidthPx) {
                            (coverWidthPx / 1.3f).roundToInt().coerceAtLeast(1)
                        }
                        LazyVerticalGrid(
                            state = albumGridState,
                            columns = GridCells.Fixed(2),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 460.dp)
                                .verticalScrollbar(albumGridState, compact = true),
                            contentPadding = PaddingValues(2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            itemsIndexed(
                                items = albums,
                                key = { idx, album -> album.id.ifBlank { "album_blank_$idx" } },
                            ) { _, album ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                                        .border(0.5.dp, MiuixTheme.colorScheme.dividerLine, RoundedCornerShape(12.dp))
                                        .clickable {
                                            selectedAlbum = album
                                            scope.launch { loadPhotos(album, 0, "", false) }
                                        },
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1.3f)
                                            .background(MiuixTheme.colorScheme.surface),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (album.coverUrl.isNotBlank()) {
                                            val coverHash = album.coverUrl.hashCode().toUInt().toString(16)
                                            val coverRequest = remember(
                                                context,
                                                roomId,
                                                album.id,
                                                album.coverUrl,
                                                coverHash,
                                                coverWidthPx,
                                                coverHeightPx,
                                            ) {
                                                ImageRequest.Builder(context)
                                                    .data(
                                                        CachedMediaImage(
                                                            cacheKey = "album_cover_${roomId}_${album.id}_$coverHash",
                                                            roomId = roomId,
                                                            messageId = album.id,
                                                            category = MediaCacheCategory.PHOTOS,
                                                            url = album.coverUrl,
                                                        ),
                                                    )
                                                    .size(coverWidthPx, coverHeightPx)
                                                    .scale(Scale.FILL)
                                                    .precision(Precision.INEXACT)
                                                    .decoderFactory(ResilientStaticImageDecoder.Factory.SharedFactory)
                                                    .build()
                                            }
                                            AsyncImage(
                                                model = coverRequest,
                                                contentDescription = album.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            Text("暂无封面", fontSize = 11.sp, color = MiuixTheme.colorScheme.onBackgroundVariant)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(6.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color.Black.copy(alpha = 0.55f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            Text("${album.photoCount} 张", fontSize = 10.sp, color = Color.White)
                                        }
                                    }
                                    Column(modifier = Modifier.padding(9.dp)) {
                                        Text(
                                            text = album.name,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MiuixTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val sub = album.description.ifBlank {
                                            val time = formatAndroidAlbumTime(album.modifyTimeSec.takeIf { it > 0L } ?: album.createTimeSec)
                                            if (album.creatorName.isNotBlank()) "${album.creatorName} · $time" else time
                                        }
                                        Text(
                                            text = sub,
                                            fontSize = 11.sp,
                                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }

                            if (albumHasMore && albumNextStart != null) {
                                item(span = { GridItemSpan(2) }, key = "load-more-albums") {
                                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                                        TextButton(
                                            text = if (isLoadingMoreAlbums) "正在加载更多…" else "加载更多相册",
                                            enabled = !isLoadingMoreAlbums,
                                            onClick = {
                                                val next = albumNextStart ?: return@TextButton
                                                scope.launch { loadAlbums(next, true) }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            when {
                isLoadingPhotos -> {
                    Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                        Text("正在加载相册照片…", fontSize = 13.sp, color = MiuixTheme.colorScheme.onBackgroundVariant)
                    }
                }
                photoError != null -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().height(190.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(photoError.orEmpty(), fontSize = 13.sp, color = MiuixTheme.colorScheme.onBackgroundVariant)
                        Spacer(modifier = Modifier.height(10.dp))
                        TextButton(
                            text = "重试",
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = { scope.launch { loadPhotos(activeAlbum, 0, "", false) } },
                        )
                    }
                }
                photos.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                        Text("该相册暂无照片", fontSize = 13.sp, color = MiuixTheme.colorScheme.onBackgroundVariant)
                    }
                }
                else -> {
                    val currentPhotos = photos
                    val viewerUrls = remember(currentPhotos) {
                        currentPhotos.map { it.originalUrl.ifBlank { it.previewUrl } }
                    }
                    val photoGridState = rememberLazyGridState()
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                    ) {
                        val photoTilePx = remember(maxWidth, density.density) {
                            resolveGridTilePhysicalPx(
                                availableWidthDp = maxWidth.value,
                                columns = 3,
                                horizontalPaddingDp = 2f,
                                spacingDp = 6f,
                                density = density.density,
                            )
                        }
                        LazyVerticalGrid(
                            state = photoGridState,
                            columns = GridCells.Fixed(3),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 460.dp)
                                .verticalScrollbar(photoGridState, compact = true),
                            contentPadding = PaddingValues(2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            itemsIndexed(
                                items = currentPhotos,
                                key = { idx, p -> p.id.ifBlank { "photo_blank_$idx" } },
                            ) { idx, photo ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MiuixTheme.colorScheme.surface)
                                        .border(0.5.dp, MiuixTheme.colorScheme.dividerLine, RoundedCornerShape(10.dp))
                                        .combinedClickable(
                                            onClick = {
                                                if (photo.isVideo && photo.videoUrl.isNotBlank()) {
                                                    runCatching {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(photo.videoUrl)))
                                                    }.onFailure {
                                                        Toast.makeText(context, "无法播放该视频", Toast.LENGTH_SHORT).show()
                                                    }
                                                } else {
                                                    onPreviewImage(viewerUrls, idx)
                                                }
                                            },
                                            onLongClick = { actionPhoto = idx to photo },
                                        ),
                                ) {
                                    val photoUrl = photo.previewUrl.ifBlank { photo.originalUrl }
                                    if (photoUrl.isNotBlank()) {
                                        val photoHash = photoUrl.hashCode().toUInt().toString(16)
                                        val photoRequest = remember(
                                            context,
                                            roomId,
                                            activeAlbum.id,
                                            photo.id,
                                            photoUrl,
                                            photoHash,
                                            photoTilePx,
                                        ) {
                                            ImageRequest.Builder(context)
                                                .data(
                                                    CachedMediaImage(
                                                        cacheKey = "album_photo_${roomId}_${activeAlbum.id}_${photo.id}_$photoHash",
                                                        roomId = roomId,
                                                        messageId = photo.id,
                                                        category = MediaCacheCategory.PHOTOS,
                                                        url = photoUrl,
                                                    ),
                                                )
                                                .size(photoTilePx, photoTilePx)
                                                .scale(Scale.FILL)
                                                .precision(Precision.INEXACT)
                                                .decoderFactory(ResilientStaticImageDecoder.Factory.SharedFactory)
                                                .build()
                                        }
                                        AsyncImage(
                                            model = photoRequest,
                                            contentDescription = photo.name.ifBlank { "群相册照片" },
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Text(
                                            text = "暂无图片",
                                            fontSize = 11.sp,
                                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                                            modifier = Modifier.align(Alignment.Center),
                                        )
                                    }
                                    if (photo.isVideo) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(Color.Black.copy(alpha = 0.65f))
                                                .padding(horizontal = 5.dp, vertical = 2.dp),
                                        ) {
                                            Text("视频", fontSize = 9.5.sp, color = Color.White)
                                        }
                                    }
                                }
                            }

                            if (photoHasMore && photoNextStart != null) {
                                item(span = { GridItemSpan(3) }, key = "load-more-photos") {
                                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                                        TextButton(
                                            text = if (isLoadingMorePhotos) "正在加载更多…" else "加载更多照片",
                                            enabled = !isLoadingMorePhotos,
                                            onClick = {
                                                val next = photoNextStart ?: return@TextButton
                                                scope.launch { loadPhotos(activeAlbum, next, photoAttachInfo, true) }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val activeAction = actionPhoto
    if (activeAction != null && activeAlbum != null) {
        val (idx, photo) = activeAction
        val canDelete = isAdmin || (selfUin > 0L && photo.uploaderUin == selfUin)
        val viewerUrls = remember(photos) { photos.map { it.originalUrl.ifBlank { it.previewUrl } } }
        CenteredDialog(
            show = true,
            title = photo.name.ifBlank { "相册照片" },
            summary = if (photo.uploaderName.isNotBlank()) "上传者：${photo.uploaderName}" else null,
            onDismissRequest = { actionPhoto = null },
            scrollableBody = true,
            footer = {
                TextButton(text = "取消", onClick = { actionPhoto = null })
            },
        ) {
            BasicComponent(
                title = "查看大图",
                onClick = {
                    actionPhoto = null
                    onPreviewImage(viewerUrls, idx)
                },
            )
            GroupDivider()
            BasicComponent(
                title = "保存到相册",
                onClick = {
                    actionPhoto = null
                    val url = photo.originalUrl.ifBlank { photo.previewUrl }
                    scope.launch {
                        val res = saveImageUrlToGallery(context, url, photo.name, null)
                        val msg = res.fold(
                            onSuccess = { "已保存到相册" },
                            onFailure = { it.message ?: "保存失败" },
                        )
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                },
            )
            GroupDivider()
            BasicComponent(
                title = "复制图片链接",
                onClick = {
                    actionPhoto = null
                    val link = photo.originalUrl.ifBlank { photo.previewUrl }
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cb?.setPrimaryClip(ClipData.newPlainText("photo_url", link))
                    Toast.makeText(context, "已复制图片链接", Toast.LENGTH_SHORT).show()
                },
            )
            if (canDelete) {
                GroupDivider()
                BasicComponent(
                    title = "删除照片",
                    onClick = {
                        actionPhoto = null
                        deletingPhoto = photo
                    },
                )
            }
        }
    }

    if (showCreateAlbumDialog) {
        CenteredDialog(
            show = true,
            title = "新建群相册",
            onDismissRequest = { if (!isCreatingAlbum) showCreateAlbumDialog = false },
            scrollableBody = true,
            footer = {
                TextButton(text = "取消", enabled = !isCreatingAlbum, onClick = { showCreateAlbumDialog = false })
                TextButton(
                    text = if (isCreatingAlbum) "创建中…" else "创建",
                    enabled = !isCreatingAlbum && newAlbumName.isNotBlank(),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        isCreatingAlbum = true
                        scope.launch {
                            store.createGroupAlbum(roomId, newAlbumName, newAlbumDesc)
                                .onSuccess {
                                    showCreateAlbumDialog = false
                                    Toast.makeText(context, "已新建群相册", Toast.LENGTH_SHORT).show()
                                    loadAlbums(0, false)
                                }
                                .onFailure { err ->
                                    Toast.makeText(context, err.message ?: "新建相册失败", Toast.LENGTH_SHORT).show()
                                }
                            isCreatingAlbum = false
                        }
                    },
                )
            },
        ) {
            TextField(
                value = newAlbumName,
                onValueChange = { newAlbumName = it },
                modifier = Modifier.fillMaxWidth(),
                label = "相册名称",
                useLabelAsPlaceholder = true,
                singleLine = true,
            )
            Spacer(modifier = Modifier.height(8.dp))
            TextField(
                value = newAlbumDesc,
                onValueChange = { newAlbumDesc = it },
                modifier = Modifier.fillMaxWidth(),
                label = "相册简介（可选）",
                useLabelAsPlaceholder = true,
                singleLine = true,
            )
        }
    }

    val targetDel = deletingPhoto
    if (targetDel != null && activeAlbum != null) {
        CenteredDialog(
            show = true,
            title = "删除群相册照片",
            summary = "删除后无法恢复，是否确认删除此照片？",
            onDismissRequest = { if (!isDeletingPhoto) deletingPhoto = null },
            footer = {
                TextButton(text = "取消", enabled = !isDeletingPhoto, onClick = { deletingPhoto = null })
                TextButton(
                    text = if (isDeletingPhoto) "删除中…" else "确认删除",
                    enabled = !isDeletingPhoto,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        isDeletingPhoto = true
                        scope.launch {
                            store.deleteGroupAlbumPhoto(roomId, activeAlbum.id, targetDel)
                                .onSuccess {
                                    photos = photos.filterNot { it.id == targetDel.id }
                                    deletingPhoto = null
                                    Toast.makeText(context, "已删除照片", Toast.LENGTH_SHORT).show()
                                }
                                .onFailure { err ->
                                    Toast.makeText(context, err.message ?: "删除照片失败", Toast.LENGTH_SHORT).show()
                                }
                            isDeletingPhoto = false
                        }
                    },
                )
            },
        )
    }
}

private fun formatAndroidAlbumTime(sec: Long): String {
    if (sec <= 0L) return "更新于未知时间"
    return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(sec * 1000L))
}

internal fun <T> mergeUniquePageItems(
    existing: List<T>,
    incoming: List<T>,
    append: Boolean,
    idSelector: (T) -> String,
): List<T> {
    val capacity = (if (append) existing.size else 0) + incoming.size
    if (capacity == 0) return emptyList()
    val result = ArrayList<T>(capacity)
    val seen = HashSet<String>(capacity)
    if (append) {
        for (item in existing) {
            val id = idSelector(item)
            if (id.isBlank() || seen.add(id)) {
                result.add(item)
            }
        }
    }
    for (item in incoming) {
        val id = idSelector(item)
        if (id.isBlank() || seen.add(id)) {
            result.add(item)
        }
    }
    return result
}
