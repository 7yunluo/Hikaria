// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheManager
import im.yunluo7.hikaria.model.GroupAlbum
import im.yunluo7.hikaria.model.GroupAlbumPhoto
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import im.yunluo7.hikaria.protocol.QqWebAppCatalog
import im.yunluo7.hikaria.ui.components.DesktopCompactTextField
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.LiuliContextMenuItem
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.quantizeDecodeDimensionPx
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.Image
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlin.math.abs

@Composable
fun GroupAlbumDialog(
    roomId: Long,
    groupName: String,
    store: AppStore,
    onOpenImageViewer: (urls: List<String>, initialIndex: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val scope = rememberCoroutineScope()
    val rawGroupId = abs(roomId)
    val selfUin = store.selfAccount?.uin ?: 0L
    val members = store.groupMembersByRoom[roomId].orEmpty()
    val selfRole = remember(members, selfUin) { GroupManagementPolicy.resolveSelfRole(members, selfUin) }
    val isAdmin = selfRole.rank >= GroupRoleRank.ADMIN.rank

    val downloadClient = remember {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }
    DisposableEffect(downloadClient) {
        onDispose {
            runCatching { downloadClient.dispatcher.cancelAll() }
            runCatching { downloadClient.connectionPool.evictAll() }
            runCatching { downloadClient.dispatcher.executorService.shutdown() }
        }
    }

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
            albums = if (append) {
                val merged = LinkedHashMap<String, GroupAlbum>()
                albums.forEach { merged[it.id] = it }
                page.items.forEach { if (!merged.containsKey(it.id)) merged[it.id] = it }
                merged.values.toList()
            } else {
                page.items
            }
        }.onFailure { err ->
            val msg = err.message ?: "加载群相册失败"
            if (append) store.emitLocalToast(msg) else albumError = msg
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
            photos = if (append) {
                val merged = LinkedHashMap<String, GroupAlbumPhoto>()
                photos.forEach { merged[it.id] = it }
                page.items.forEach { if (!merged.containsKey(it.id)) merged[it.id] = it }
                merged.values.toList()
            } else {
                page.items
            }
        }.onFailure { err ->
            val msg = err.message ?: "加载相册照片失败"
            if (append) store.emitLocalToast(msg) else photoError = msg
        }
    }

    fun savePhotoToDisk(photo: GroupAlbumPhoto) {
        val url = photo.originalUrl.ifBlank { photo.previewUrl }
        if (url.isBlank()) return
        scope.launch {
            store.emitLocalToast("正在下载原图…")
            val bytesRes = withContext(Dispatchers.IO) {
                runCatching {
                    fun executeRequest(targetUrl: String): Response {
                        val reqBuilder = Request.Builder()
                            .url(targetUrl)
                            .header("User-Agent", MediaCacheManager.BROWSER_USER_AGENT)
                            .header("Accept", "image/webp,image/apng,image/png,image/jpeg,image/*,*/*;q=0.8")
                            .get()
                        QqImageUrlPolicy.resolveImageReferer(targetUrl)?.let { referer ->
                            reqBuilder.header("Referer", referer)
                        }
                        return downloadClient.newCall(reqBuilder.build()).execute()
                    }
                    val resp = try {
                        executeRequest(url)
                    } catch (sslErr: SSLException) {
                        val fallbackUrl = QqImageUrlPolicy.toHttpFallbackOnSslError(url) ?: throw sslErr
                        executeRequest(fallbackUrl)
                    }
                    resp.use { r ->
                        if (!r.isSuccessful) error("HTTP ${r.code}")
                        r.body?.bytes() ?: error("空响应")
                    }
                }
            }
            bytesRes.onSuccess { bytes ->
                val defaultName = photo.name.trim().ifBlank { "group_album_${photo.id}.jpg" }
                    .let { if (it.contains('.')) it else "$it.jpg" }
                DesktopPlatform.saveBytesToFile(defaultName, bytes)
                    .onSuccess { file -> store.emitLocalToast("已保存至 ${file.name}") }
                    .onFailure { err ->
                        if (err.message != "已取消保存") {
                            store.emitLocalToast(err.message ?: "保存照片失败")
                        }
                    }
            }.onFailure { err ->
                store.emitLocalToast(err.message ?: "下载原图失败")
            }
        }
    }

    LaunchedEffect(roomId) {
        store.loadGroupMembersIfNeeded(roomId)
        loadAlbums(start = 0, append = false)
    }

    val activeAlbum = selectedAlbum
    DesktopModalDialog(
        title = if (activeAlbum == null) "群相册 · $groupName" else "群相册 · ${activeAlbum.name}",
        subtitle = if (activeAlbum == null) {
            if (albums.isNotEmpty()) "共 ${albums.size} 个群相册" else "浏览与管理 QQ 群相册"
        } else {
            "共 ${activeAlbum.photoCount.coerceAtLeast(photos.size)} 张照片${if (activeAlbum.description.isNotBlank()) " · ${activeAlbum.description}" else ""}"
        },
        onDismiss = onDismiss,
        width = 720.dp,
        maxHeight = 720.dp,
        headerActions = {
            if (activeAlbum != null) {
                TextButton(
                    text = "返回相册列表",
                    onClick = {
                        selectedAlbum = null
                        photos = emptyList()
                        photoError = null
                    },
                )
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
                text = "浏览器打开",
                onClick = {
                    DesktopPlatform.openUrlInBrowser(QqWebAppCatalog.groupAlbum(rawGroupId).url)
                    store.emitLocalToast("已在系统浏览器中打开群相册页面")
                },
            )
        },
    ) {
        if (activeAlbum == null) {
            when {
                isLoadingAlbums -> {
                    Box(modifier = Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
                        Text("正在加载群相册…", fontSize = 13.sp, color = liuli.onGlassSecondary)
                    }
                }
                albumError != null -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().height(240.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(albumError.orEmpty(), fontSize = 13.sp, color = liuli.onGlassSecondary)
                        Spacer(modifier = Modifier.height(10.dp))
                        TextButton(
                            text = "重试",
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = { scope.launch { loadAlbums(0, false) } },
                        )
                    }
                }
                albums.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                        Text("本群暂无相册", fontSize = 13.sp, color = liuli.onGlassSecondary)
                    }
                }
                else -> {
                    val albumGridState = rememberLazyGridState()
                    val albumCoverMaxDimPx = quantizeDecodeDimensionPx(180f, LocalDensity.current.density, minPx = 192, maxPx = 384)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 560.dp),
                    ) {
                        LazyVerticalGrid(
                            state = albumGridState,
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(2.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                        items(albums, key = { it.id }, contentType = { "album_card" }) { album ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(liuli.surfaceCard)
                                    .border(1.dp, liuli.hairline, RoundedCornerShape(12.dp))
                                    .clickable {
                                        selectedAlbum = album
                                        scope.launch { loadPhotos(album, 0, "", false) }
                                    },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1.35f)
                                        .background(liuli.surfaceCardSubtle),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (album.coverUrl.isNotBlank()) {
                                        val coverHash = album.coverUrl.hashCode().toUInt().toString(16)
                                        CachedMediaImage(
                                            cacheKey = "album_cover_${roomId}_${album.id}_$coverHash",
                                            roomId = roomId,
                                            messageId = album.id,
                                            category = MediaCacheCategory.PHOTOS,
                                            url = album.coverUrl,
                                            contentScale = ContentScale.Crop,
                                            animated = false,
                                            maxDimensionPx = albumCoverMaxDimPx,
                                            spinnerSize = 24.dp,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = MiuixIcons.Image,
                                            contentDescription = null,
                                            tint = liuli.onGlassSecondary.copy(alpha = 0.5f),
                                            modifier = Modifier.size(30.dp),
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(6.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color.Black.copy(alpha = 0.55f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = "${album.photoCount} 张",
                                            fontSize = 10.sp,
                                            color = Color.White,
                                        )
                                    }
                                }
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = album.name,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = liuli.onGlass,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val sub = album.description.ifBlank {
                                        val time = formatAlbumTime(album.modifyTimeSec.takeIf { it > 0L } ?: album.createTimeSec)
                                        if (album.creatorName.isNotBlank()) "${album.creatorName} · $time" else time
                                    }
                                    Text(
                                        text = sub,
                                        fontSize = 11.sp,
                                        color = liuli.onGlassSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        if (albumHasMore && albumNextStart != null) {
                            item(span = { GridItemSpan(3) }, key = "load-more-albums", contentType = "footer") {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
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
                        DesktopVerticalScrollbarOverlay(gridState = albumGridState)
                    }
                }
            }
        } else {
            when {
                isLoadingPhotos -> {
                    Box(modifier = Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
                        Text("正在加载相册照片…", fontSize = 13.sp, color = liuli.onGlassSecondary)
                    }
                }
                photoError != null -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().height(240.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(photoError.orEmpty(), fontSize = 13.sp, color = liuli.onGlassSecondary)
                        Spacer(modifier = Modifier.height(10.dp))
                        TextButton(
                            text = "重试",
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = { scope.launch { loadPhotos(activeAlbum, 0, "", false) } },
                        )
                    }
                }
                photos.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                        Text("该相册暂无照片", fontSize = 13.sp, color = liuli.onGlassSecondary)
                    }
                }
                else -> {
                    val currentPhotos = photos
                    val viewerUrls = remember(currentPhotos) {
                        currentPhotos.map { it.originalUrl.ifBlank { it.previewUrl } }
                    }
                    val photoGridState = rememberLazyGridState()
                    val photoThumbMaxDimPx = quantizeDecodeDimensionPx(140f, LocalDensity.current.density, minPx = 160, maxPx = 320)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 560.dp),
                    ) {
                        LazyVerticalGrid(
                            state = photoGridState,
                            columns = GridCells.Fixed(4),
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                        itemsIndexed(
                            items = currentPhotos,
                            key = { _, p -> p.id },
                            contentType = { _, _ -> "album_photo" },
                        ) { idx, photo ->
                            val canDelete = isAdmin || (selfUin > 0L && photo.uploaderUin == selfUin)
                            ContextMenuArea(
                                items = {
                                    buildList {
                                        add(
                                            LiuliContextMenuItem("查看原图", icon = MiuixIcons.Image) {
                                                if (photo.isVideo && photo.videoUrl.isNotBlank()) {
                                                    DesktopPlatform.openUrlInBrowser(photo.videoUrl)
                                                } else {
                                                    onOpenImageViewer(viewerUrls, idx)
                                                }
                                            },
                                        )
                                        add(
                                            LiuliContextMenuItem("保存图片", icon = MiuixIcons.Download) {
                                                savePhotoToDisk(photo)
                                            },
                                        )
                                        add(
                                            LiuliContextMenuItem("复制图片链接", icon = MiuixIcons.Copy) {
                                                val link = photo.originalUrl.ifBlank { photo.previewUrl }
                                                DesktopPlatform.copyTextToClipboard(link)
                                                store.emitLocalToast("已复制图片链接")
                                            },
                                        )
                                        if (canDelete) {
                                            add(
                                                LiuliContextMenuItem("删除照片", icon = MiuixIcons.Delete, isDanger = true) {
                                                    deletingPhoto = photo
                                                },
                                            )
                                        }
                                    }
                                },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(liuli.surfaceCardSubtle)
                                        .border(1.dp, liuli.hairline, RoundedCornerShape(10.dp))
                                        .clickable {
                                            if (photo.isVideo && photo.videoUrl.isNotBlank()) {
                                                DesktopPlatform.openUrlInBrowser(photo.videoUrl)
                                            } else {
                                                onOpenImageViewer(viewerUrls, idx)
                                            }
                                        },
                                ) {
                                    val photoUrl = photo.previewUrl.ifBlank { photo.originalUrl }
                                    if (photoUrl.isNotBlank()) {
                                        val photoHash = photoUrl.hashCode().toUInt().toString(16)
                                        CachedMediaImage(
                                            cacheKey = "album_photo_${roomId}_${activeAlbum.id}_${photo.id}_$photoHash",
                                            roomId = roomId,
                                            messageId = photo.id,
                                            category = MediaCacheCategory.PHOTOS,
                                            url = photoUrl,
                                            contentScale = ContentScale.Crop,
                                            animated = false,
                                            maxDimensionPx = photoThumbMaxDimPx,
                                            spinnerSize = 24.dp,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = MiuixIcons.Image,
                                            contentDescription = null,
                                            tint = liuli.onGlassSecondary.copy(alpha = 0.5f),
                                            modifier = Modifier
                                                .align(Alignment.Center)
                                                .size(28.dp),
                                        )
                                    }
                                    if (photo.isVideo) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(6.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color.Black.copy(alpha = 0.65f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            Text("视频", fontSize = 10.sp, color = Color.White)
                                        }
                                    }
                                    val caption = photo.uploaderName.ifBlank { photo.name }
                                    if (caption.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .fillMaxWidth()
                                                .background(Color.Black.copy(alpha = 0.45f))
                                                .padding(horizontal = 6.dp, vertical = 3.dp),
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

                        if (photoHasMore && photoNextStart != null) {
                            item(span = { GridItemSpan(4) }, key = "load-more-photos", contentType = "footer") {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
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
                        DesktopVerticalScrollbarOverlay(gridState = photoGridState)
                    }
                }
            }
        }
    }

    if (showCreateAlbumDialog) {
        DesktopModalDialog(
            title = "新建群相册",
            subtitle = "创建一个新的群相册分类",
            onDismiss = { if (!isCreatingAlbum) showCreateAlbumDialog = false },
            width = 400.dp,
            footer = {
                TextButton(
                    text = "取消",
                    enabled = !isCreatingAlbum,
                    onClick = { showCreateAlbumDialog = false },
                )
                Spacer(modifier = Modifier.width(8.dp))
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
                                    store.emitLocalToast("已新建群相册")
                                    loadAlbums(0, false)
                                }
                                .onFailure { err ->
                                    store.emitLocalToast(err.message ?: "新建群相册失败")
                                }
                            isCreatingAlbum = false
                        }
                    },
                )
            },
        ) {
            DesktopCompactTextField(
                value = newAlbumName,
                onValueChange = { newAlbumName = it },
                placeholder = "相册名称",
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            DesktopCompactTextField(
                value = newAlbumDesc,
                onValueChange = { newAlbumDesc = it },
                placeholder = "相册简介（可选）",
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    val targetDel = deletingPhoto
    if (targetDel != null && activeAlbum != null) {
        DesktopModalDialog(
            title = "删除群相册照片",
            subtitle = "删除后无法恢复，是否确认删除此照片？",
            onDismiss = { if (!isDeletingPhoto) deletingPhoto = null },
            width = 360.dp,
            footer = {
                TextButton(
                    text = "取消",
                    enabled = !isDeletingPhoto,
                    onClick = { deletingPhoto = null },
                )
                Spacer(modifier = Modifier.width(8.dp))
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
                                    store.emitLocalToast("已删除照片")
                                }
                                .onFailure { err ->
                                    store.emitLocalToast(err.message ?: "删除照片失败")
                                }
                            isDeletingPhoto = false
                        }
                    },
                )
            },
        ) {
            Text(
                text = targetDel.name.ifBlank { targetDel.id },
                fontSize = 12.5.sp,
                color = liuli.onGlassSecondary,
            )
        }
    }
}

private fun formatAlbumTime(sec: Long): String {
    if (sec <= 0L) return "更新于未知时间"
    return formatDialogEpochMsYmd(sec * 1000L)
}
