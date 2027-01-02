// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.BitmapFactory
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import im.yunluo7.hikaria.ui.components.SafeSelectionContainer
import androidx.compose.foundation.verticalScroll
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
import im.yunluo7.hikaria.data.readBoundedBytesOrThrow
import im.yunluo7.hikaria.model.GroupAnnouncement
import im.yunluo7.hikaria.model.GroupAnnouncementDraft
import im.yunluo7.hikaria.model.GroupAnnouncementImage
import im.yunluo7.hikaria.model.GroupAnnouncementSettings
import im.yunluo7.hikaria.protocol.GroupAnnouncementClient
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.GlassSwitch
import im.yunluo7.hikaria.ui.components.GroupDivider
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.ResilientStaticImageDecoder
import im.yunluo7.hikaria.ui.media.resolvePhysicalDecodePx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun GroupAnnouncementsDialog(
    roomId: Long,
    groupName: String,
    store: AppStore,
    onPreviewImage: (urls: List<String>, initialIndex: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val selfUin = store.selfAccount?.uin ?: 0L

    var announcements by remember(roomId) { mutableStateOf<List<GroupAnnouncement>>(emptyList()) }
    var canEdit by remember(roomId) { mutableStateOf(false) }
    var nextIndex by remember(roomId) { mutableStateOf<Int?>(null) }
    var hasMore by remember(roomId) { mutableStateOf(false) }
    var isLoading by remember(roomId) { mutableStateOf(true) }
    var isLoadingMore by remember(roomId) { mutableStateOf(false) }
    var errorText by remember(roomId) { mutableStateOf<String?>(null) }
    var loadSeq by remember(roomId) { mutableIntStateOf(0) }

    var detailAnnouncement by remember(roomId) { mutableStateOf<GroupAnnouncement?>(null) }
    var actionAnnouncement by remember(roomId) { mutableStateOf<GroupAnnouncement?>(null) }
    var editorState by remember(roomId) { mutableStateOf<AndroidAnnouncementEditorTarget?>(null) }
    var deletingTarget by remember(roomId) { mutableStateOf<GroupAnnouncement?>(null) }
    var confirmingFid by remember(roomId) { mutableStateOf<String?>(null) }
    var pinningFid by remember(roomId) { mutableStateOf<String?>(null) }
    var isDeleting by remember(roomId) { mutableStateOf(false) }

    suspend fun loadPage(startIdx: Int, append: Boolean) {
        val seq = ++loadSeq
        if (append) {
            isLoadingMore = true
        } else {
            isLoading = true
            errorText = null
        }
        val res = store.fetchGroupAnnouncements(roomId, startIndex = startIdx, pageSize = 20)
        if (seq != loadSeq) return
        if (append) isLoadingMore = false else isLoading = false

        res.onSuccess { page ->
            canEdit = page.canEdit
            nextIndex = page.nextIndex
            hasMore = page.hasMore
            announcements = if (append) {
                val merged = LinkedHashMap<String, GroupAnnouncement>()
                announcements.forEach { merged[it.fid] = it }
                page.items.forEach { if (!merged.containsKey(it.fid)) merged[it.fid] = it }
                merged.values.sortedWith(
                    compareByDescending<GroupAnnouncement> { it.pinned }
                        .thenByDescending { it.publishTimeSec },
                )
            } else {
                page.items
            }
            detailAnnouncement?.let { cur ->
                detailAnnouncement = announcements.firstOrNull { it.fid == cur.fid }
            }
        }.onFailure { err ->
            val msg = err.message ?: "加载群公告失败"
            if (append) {
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            } else {
                errorText = msg
            }
        }
    }

    LaunchedEffect(roomId) {
        store.loadGroupMembersIfNeeded(roomId)
        loadPage(startIdx = -1, append = false)
    }

    fun copyAnnouncement(item: GroupAnnouncement) {
        context.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("群公告", item.text))
        Toast.makeText(context, "已复制公告内容", Toast.LENGTH_SHORT).show()
    }

    fun togglePinned(item: GroupAnnouncement) {
        if (pinningFid != null) return
        pinningFid = item.fid
        scope.launch {
            val targetPinned = !item.pinned
            store.setGroupAnnouncementPinned(roomId, item.fid, targetPinned)
                .onSuccess {
                    Toast.makeText(context, if (targetPinned) "已置顶公告" else "已取消置顶", Toast.LENGTH_SHORT).show()
                    loadPage(startIdx = -1, append = false)
                }
                .onFailure { err ->
                    Toast.makeText(context, err.message ?: "操作失败", Toast.LENGTH_SHORT).show()
                }
            pinningFid = null
        }
    }

    fun confirmRead(item: GroupAnnouncement) {
        if (confirmingFid != null) return
        confirmingFid = item.fid
        scope.launch {
            store.confirmGroupAnnouncementRead(roomId, item.fid)
                .onSuccess {
                    val updated = item.copy(isRead = true, readCount = item.readCount + 1)
                    announcements = announcements.map { if (it.fid == item.fid) updated else it }
                    if (detailAnnouncement?.fid == item.fid) {
                        detailAnnouncement = updated
                    }
                    Toast.makeText(context, "已确认收到公告", Toast.LENGTH_SHORT).show()
                }
                .onFailure { err ->
                    Toast.makeText(context, err.message ?: "确认失败", Toast.LENGTH_SHORT).show()
                }
            confirmingFid = null
        }
    }

    CenteredDialog(
        show = true,
        title = "群公告 · $groupName",
        summary = if (canEdit) "点击查看详情，长按管理公告" else "点击公告可查看完整内容与确认收到",
        onDismissRequest = onDismiss,
        footer = {
            TextButton(text = "关闭", onClick = onDismiss)
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                text = "刷新",
                enabled = !isLoading,
                onClick = { scope.launch { loadPage(startIdx = -1, append = false) } },
            )
            if (canEdit) {
                Spacer(modifier = Modifier.width(6.dp))
                TextButton(
                    text = "发布公告",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = { editorState = AndroidAnnouncementEditorTarget(original = null) },
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        when {
            isLoading -> {
                Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = "正在加载群公告…",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                }
            }
            errorText != null -> {
                Column(
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = errorText.orEmpty(),
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    TextButton(
                        text = "重试",
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = { scope.launch { loadPage(startIdx = -1, append = false) } },
                    )
                }
            }
            announcements.isEmpty() -> {
                Column(
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "暂无群公告",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                    if (canEdit) {
                        Spacer(modifier = Modifier.height(10.dp))
                        TextButton(
                            text = "发布第一条公告",
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = { editorState = AndroidAnnouncementEditorTarget(original = null) },
                        )
                    }
                }
            }
            else -> {
                val announcementsListState = rememberLazyListState()
                LazyColumn(
                    state = announcementsListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 420.dp)
                        .verticalScrollbar(announcementsListState, compact = true),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(announcements, key = { it.fid }) { item ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                                .border(
                                    1.dp,
                                    MiuixTheme.colorScheme.outline.copy(alpha = 0.25f),
                                    RoundedCornerShape(12.dp),
                                )
                                .combinedClickable(
                                    onClick = { detailAnnouncement = item },
                                    onLongClick = { actionAnnouncement = item },
                                )
                                .padding(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ChatAvatar(
                                    id = item.senderUin,
                                    name = item.senderName,
                                    isGroup = false,
                                    size = 30.dp,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.senderName.ifBlank { item.senderUin.toString() },
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = formatAnnouncementTime(item.publishTimeSec),
                                        fontSize = 11.sp,
                                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (item.pinned) AndroidAnnouncementBadge("置顶", MiuixTheme.colorScheme.primary)
                                    if (item.isNewMemberNotice) AndroidAnnouncementBadge("入群须知", Color(0xFF4CAF50))
                                    if (item.settings.confirmRequired) AndroidAnnouncementBadge("需确认", Color(0xFFFF9800))
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = item.text,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                color = MiuixTheme.colorScheme.onSurface,
                                maxLines = 5,
                                overflow = TextOverflow.Ellipsis,
                            )

                            if (item.images.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                val listThumbWpx = resolvePhysicalDecodePx(112f, density.density)
                                val listThumbHpx = resolvePhysicalDecodePx(80f, density.density)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    item.images.take(3).forEachIndexed { idx, img ->
                                        val thumbRequest = remember(
                                            context,
                                            roomId,
                                            item.fid,
                                            img.id,
                                            img.previewUrl,
                                            listThumbWpx,
                                            listThumbHpx,
                                        ) {
                                            ImageRequest.Builder(context)
                                                .data(
                                                    CachedMediaImage(
                                                        cacheKey = "announce_${roomId}_${item.fid}_${img.id}",
                                                        roomId = roomId,
                                                        messageId = item.fid,
                                                        category = MediaCacheCategory.PHOTOS,
                                                        url = img.previewUrl,
                                                    ),
                                                )
                                                .size(listThumbWpx, listThumbHpx)
                                                .scale(Scale.FILL)
                                                .precision(Precision.INEXACT)
                                                .decoderFactory(ResilientStaticImageDecoder.Factory.SharedFactory)
                                                .build()
                                        }
                                        AsyncImage(
                                            model = thumbRequest,
                                            contentDescription = "公告配图",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(width = 112.dp, height = 80.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    onPreviewImage(item.images.map { it.originalUrl }, idx)
                                                },
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${item.readCount} 人已读",
                                    fontSize = 11.sp,
                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (item.settings.confirmRequired) {
                                        if (item.isRead) {
                                            AndroidAnnouncementBadge("已确认", Color(0xFF4CAF50))
                                        } else if (item.senderUin != selfUin) {
                                            AndroidInlineChip(
                                                label = if (confirmingFid == item.fid) "确认中…" else "确认收到",
                                                highlight = true,
                                                enabled = confirmingFid == null,
                                            ) { confirmRead(item) }
                                        }
                                    }
                                    if (canEdit) {
                                        AndroidInlineChip("编辑") {
                                            editorState = AndroidAnnouncementEditorTarget(original = item)
                                        }
                                        AndroidInlineChip("删除", destructive = true) {
                                            deletingTarget = item
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (hasMore && nextIndex != null) {
                        item(key = "load-more") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                TextButton(
                                    text = if (isLoadingMore) "正在加载更多…" else "加载更多",
                                    enabled = !isLoadingMore,
                                    onClick = {
                                        val idx = nextIndex ?: return@TextButton
                                        scope.launch { loadPage(startIdx = idx, append = true) }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val activeDetail = detailAnnouncement
    if (activeDetail != null) {
        CenteredDialog(
            show = true,
            title = "公告详情",
            summary = "${activeDetail.senderName.ifBlank { activeDetail.senderUin.toString() }} · ${formatAnnouncementTime(activeDetail.publishTimeSec)}",
            onDismissRequest = { detailAnnouncement = null },
            scrollableBody = true,
            footer = {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (activeDetail.settings.confirmRequired && !activeDetail.isRead && activeDetail.senderUin != selfUin) {
                        TextButton(
                            text = if (confirmingFid == activeDetail.fid) "确认中…" else "确认收到",
                            enabled = confirmingFid == null,
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = { confirmRead(activeDetail) },
                        )
                    }
                    TextButton(text = "复制内容", onClick = { copyAnnouncement(activeDetail) })
                    if (canEdit) {
                        TextButton(
                            text = if (activeDetail.pinned) "取消置顶" else "置顶",
                            enabled = pinningFid == null,
                            onClick = { togglePinned(activeDetail) },
                        )
                        TextButton(
                            text = "编辑",
                            onClick = {
                                detailAnnouncement = null
                                editorState = AndroidAnnouncementEditorTarget(original = activeDetail)
                            },
                        )
                        TextButton(
                            text = "删除",
                            onClick = {
                                detailAnnouncement = null
                                deletingTarget = activeDetail
                            },
                        )
                    }
                    TextButton(text = "关闭", onClick = { detailAnnouncement = null })
                }
            },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (activeDetail.pinned) AndroidAnnouncementBadge("置顶", MiuixTheme.colorScheme.primary)
                if (activeDetail.isNewMemberNotice) AndroidAnnouncementBadge("入群须知", Color(0xFF4CAF50))
                if (activeDetail.settings.confirmRequired) {
                    AndroidAnnouncementBadge(
                        if (activeDetail.isRead) "已确认" else "需确认",
                        if (activeDetail.isRead) Color(0xFF4CAF50) else Color(0xFFFF9800),
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "${activeDetail.readCount} 人已读",
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            SafeSelectionContainer {
                Text(
                    text = activeDetail.text,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    color = MiuixTheme.colorScheme.onSurface,
                )
            }

            if (activeDetail.images.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val detailMaxWpx = resolvePhysicalDecodePx(maxWidth.value, density.density)
                    val detailMaxHpx = resolvePhysicalDecodePx(280f, density.density)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        activeDetail.images.forEachIndexed { idx, img ->
                            val detailRequest = remember(
                                context,
                                roomId,
                                activeDetail.fid,
                                img.id,
                                img.previewUrl,
                                detailMaxWpx,
                                detailMaxHpx,
                            ) {
                                ImageRequest.Builder(context)
                                    .data(
                                        CachedMediaImage(
                                            cacheKey = "announce_${roomId}_${activeDetail.fid}_${img.id}",
                                            roomId = roomId,
                                            messageId = activeDetail.fid,
                                            category = MediaCacheCategory.PHOTOS,
                                            url = img.previewUrl,
                                        ),
                                    )
                                    .size(detailMaxWpx, detailMaxHpx)
                                    .scale(Scale.FIT)
                                    .precision(Precision.INEXACT)
                                    .build()
                            }
                            AsyncImage(
                                model = detailRequest,
                                contentDescription = "公告配图",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 120.dp, max = 280.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onPreviewImage(activeDetail.images.map { it.originalUrl }, idx)
                                    },
                            )
                        }
                    }
                }
            }
        }
    }

    val activeMenuTarget = actionAnnouncement
    if (activeMenuTarget != null) {
        CenteredDialog(
            show = true,
            title = "公告操作",
            summary = activeMenuTarget.text.take(60),
            onDismissRequest = { actionAnnouncement = null },
            scrollableBody = true,
            footer = {
                TextButton(text = "取消", onClick = { actionAnnouncement = null })
            },
        ) {
            BasicComponent(
                title = "查看详情",
                onClick = {
                    actionAnnouncement = null
                    detailAnnouncement = activeMenuTarget
                },
            )
            GroupDivider()
            BasicComponent(
                title = "复制内容",
                onClick = {
                    actionAnnouncement = null
                    copyAnnouncement(activeMenuTarget)
                },
            )
            if (activeMenuTarget.settings.confirmRequired && !activeMenuTarget.isRead && activeMenuTarget.senderUin != selfUin) {
                GroupDivider()
                BasicComponent(
                    title = "确认收到",
                    onClick = {
                        actionAnnouncement = null
                        confirmRead(activeMenuTarget)
                    },
                )
            }
            if (canEdit) {
                GroupDivider()
                BasicComponent(
                    title = "编辑公告",
                    onClick = {
                        actionAnnouncement = null
                        editorState = AndroidAnnouncementEditorTarget(original = activeMenuTarget)
                    },
                )
                GroupDivider()
                BasicComponent(
                    title = if (activeMenuTarget.pinned) "取消置顶" else "置顶公告",
                    onClick = {
                        actionAnnouncement = null
                        togglePinned(activeMenuTarget)
                    },
                )
                GroupDivider()
                BasicComponent(
                    title = "删除公告",
                    onClick = {
                        actionAnnouncement = null
                        deletingTarget = activeMenuTarget
                    },
                )
            }
        }
    }

    val activeEditor = editorState
    if (activeEditor != null) {
        AndroidAnnouncementEditorDialog(
            roomId = roomId,
            original = activeEditor.original,
            store = store,
            onDismiss = { editorState = null },
            onSaved = {
                editorState = null
                scope.launch { loadPage(startIdx = -1, append = false) }
            },
        )
    }

    val targetDelete = deletingTarget
    if (targetDelete != null) {
        CenteredDialog(
            show = true,
            title = "删除群公告",
            summary = "删除后群成员将无法继续查看此条公告，是否确认删除？",
            onDismissRequest = { if (!isDeleting) deletingTarget = null },
            scrollableBody = true,
            footer = {
                TextButton(
                    text = "取消",
                    enabled = !isDeleting,
                    onClick = { deletingTarget = null },
                )
                TextButton(
                    text = if (isDeleting) "删除中…" else "删除",
                    enabled = !isDeleting,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        isDeleting = true
                        scope.launch {
                            store.deleteGroupAnnouncement(roomId, targetDelete.fid)
                                .onSuccess {
                                    deletingTarget = null
                                    Toast.makeText(context, "已删除群公告", Toast.LENGTH_SHORT).show()
                                    loadPage(startIdx = -1, append = false)
                                }
                                .onFailure { err ->
                                    Toast.makeText(context, err.message ?: "删除群公告失败", Toast.LENGTH_SHORT).show()
                                }
                            isDeleting = false
                        }
                    },
                )
            },
        ) {
            Text(
                text = targetDelete.text,
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private data class AndroidAnnouncementEditorTarget(
    val original: GroupAnnouncement?,
)

@Composable
private fun AndroidAnnouncementEditorDialog(
    roomId: Long,
    original: GroupAnnouncement?,
    store: AppStore,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val isEditing = original != null

    var textInput by remember(original?.fid) { mutableStateOf(original?.text.orEmpty()) }
    var pinned by remember(original?.fid) { mutableStateOf(original?.pinned ?: false) }
    var isNewMemberNotice by remember(original?.fid) { mutableStateOf(original?.isNewMemberNotice ?: false) }
    var tipWindowEnabled by remember(original?.fid) { mutableStateOf((original?.settings?.tipWindowType ?: 1) > 0) }
    var confirmRequired by remember(original?.fid) { mutableStateOf(original?.settings?.confirmRequired ?: true) }
    var isShowEditCard by remember(original?.fid) { mutableStateOf(original?.settings?.isShowEditCard ?: false) }

    val existingImage: GroupAnnouncementImage? = remember(original?.fid) { original?.images?.firstOrNull() }
    var removedExistingImage by remember(original?.fid) { mutableStateOf(false) }
    var newImageBytes by remember(original?.fid) { mutableStateOf<ByteArray?>(null) }
    var newImageName by remember(original?.fid) { mutableStateOf<String?>(null) }
    var newImageWidth by remember(original?.fid) { mutableIntStateOf(0) }
    var newImageHeight by remember(original?.fid) { mutableIntStateOf(0) }
    var isSubmitting by remember { mutableStateOf(false) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val fileName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { cursor ->
                            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
                        }?.takeIf { it.isNotBlank() } ?: "announce.jpg"
                    val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                        readBoundedBytesOrThrow(
                            stream,
                            GroupAnnouncementClient.MAX_IMAGE_BYTES.toLong(),
                            "公告配图不能超过 5 MB",
                        )
                    } ?: error("无法读取图片内容")
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    Triple(fileName, bytes, opts.outWidth.coerceAtLeast(0) to opts.outHeight.coerceAtLeast(0))
                }
            }
            loaded.onSuccess { (name, bytes, dims) ->
                newImageName = name
                newImageBytes = bytes
                newImageWidth = dims.first
                newImageHeight = dims.second
                removedExistingImage = false
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "读取图片失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    CenteredDialog(
        show = true,
        title = if (isEditing) "编辑群公告" else "发布群公告",
        summary = if (isEditing) "修改正文、配图、入群须知或确认设置后将重新通知群成员" else "支持正文、配图与公告提醒设置",
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        scrollableBody = true,
        footer = {
            TextButton(
                text = "取消",
                enabled = !isSubmitting,
                onClick = onDismiss,
            )
            TextButton(
                text = if (isSubmitting) "提交中…" else if (isEditing) "保存" else "发布",
                enabled = !isSubmitting && textInput.isNotBlank(),
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = {
                    val draft = GroupAnnouncementDraft(
                        fid = original?.fid,
                        text = textInput,
                        pinned = pinned,
                        isNewMemberNotice = isNewMemberNotice,
                        settings = GroupAnnouncementSettings(
                            isShowEditCard = isShowEditCard,
                            tipWindowType = if (tipWindowEnabled) 1 else 0,
                            confirmRequired = confirmRequired,
                        ),
                        existingImage = existingImage,
                        removedExistingImage = removedExistingImage,
                        newImageBytes = newImageBytes,
                        newImageName = newImageName,
                        newImageWidth = newImageWidth,
                        newImageHeight = newImageHeight,
                    )
                    isSubmitting = true
                    scope.launch {
                        store.saveGroupAnnouncement(roomId, draft, original)
                            .onSuccess {
                                Toast.makeText(context, if (isEditing) "已更新群公告" else "已发布群公告", Toast.LENGTH_SHORT).show()
                                onSaved()
                            }
                            .onFailure { err ->
                                Toast.makeText(context, err.message ?: "发布群公告失败", Toast.LENGTH_SHORT).show()
                            }
                        isSubmitting = false
                    }
                },
            )
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TextField(
                value = textInput,
                onValueChange = { textInput = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 220.dp),
                label = "公告内容",
                useLabelAsPlaceholder = true,
                singleLine = false,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "已输入 ${textInput.length} 字",
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val hasImage = newImageBytes != null || (!removedExistingImage && existingImage != null)
                    TextButton(
                        text = if (hasImage) "更换配图" else "添加配图",
                        enabled = !isSubmitting,
                        onClick = { imagePickerLauncher.launch("image/*") },
                    )
                    if (hasImage) {
                        TextButton(
                            text = "移除配图",
                            enabled = !isSubmitting,
                            onClick = {
                                newImageBytes = null
                                newImageName = null
                                newImageWidth = 0
                                newImageHeight = 0
                                removedExistingImage = true
                            },
                        )
                    }
                }
            }

            val localNewBytes = newImageBytes
            if (localNewBytes != null || (!removedExistingImage && existingImage != null)) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val previewMaxWpx = resolvePhysicalDecodePx(maxWidth.value, density.density)
                    val previewMaxHpx = resolvePhysicalDecodePx(160f, density.density)
                    if (localNewBytes != null) {
                        val previewRequest = remember(context, localNewBytes, previewMaxWpx, previewMaxHpx) {
                            ImageRequest.Builder(context)
                                .data(localNewBytes)
                                .size(previewMaxWpx, previewMaxHpx)
                                .scale(Scale.FIT)
                                .precision(Precision.INEXACT)
                                .decoderFactory(ResilientStaticImageDecoder.Factory.SharedFactory)
                                .build()
                        }
                        AsyncImage(
                            model = previewRequest,
                            contentDescription = "公告配图预览",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 160.dp)
                                .clip(RoundedCornerShape(10.dp)),
                        )
                    } else if (!removedExistingImage && existingImage != null) {
                        val existingFid = original?.fid.orEmpty()
                        val previewRequest = remember(
                            context,
                            roomId,
                            existingFid,
                            existingImage.id,
                            existingImage.previewUrl,
                            previewMaxWpx,
                            previewMaxHpx,
                        ) {
                            ImageRequest.Builder(context)
                                .data(
                                    CachedMediaImage(
                                        cacheKey = "announce_${roomId}_${existingFid}_${existingImage.id}",
                                        roomId = roomId,
                                        messageId = existingFid,
                                        category = MediaCacheCategory.PHOTOS,
                                        url = existingImage.previewUrl,
                                    ),
                                )
                                .size(previewMaxWpx, previewMaxHpx)
                                .scale(Scale.FIT)
                                .precision(Precision.INEXACT)
                                .decoderFactory(ResilientStaticImageDecoder.Factory.SharedFactory)
                                .build()
                        }
                        AsyncImage(
                            model = previewRequest,
                            contentDescription = "公告配图预览",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 160.dp)
                                .clip(RoundedCornerShape(10.dp)),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AndroidAnnouncementSwitchRow("置顶公告", pinned) { pinned = it }
                AndroidAnnouncementSwitchRow("设为新人入群须知", isNewMemberNotice) { isNewMemberNotice = it }
                AndroidAnnouncementSwitchRow("弹窗提醒群成员", tipWindowEnabled) { tipWindowEnabled = it }
                AndroidAnnouncementSwitchRow("需群成员确认收到", confirmRequired) { confirmRequired = it }
                AndroidAnnouncementSwitchRow("引导成员修改群昵称", isShowEditCard) { isShowEditCard = it }
            }
        }
    }
}

@Composable
private fun AndroidAnnouncementSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = MiuixTheme.colorScheme.onSurface,
        )
        GlassSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun AndroidAnnouncementBadge(
    label: String,
    accent: Color,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(accent.copy(alpha = 0.16f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = accent,
        )
    }
}

@Composable
private fun AndroidInlineChip(
    label: String,
    highlight: Boolean = false,
    destructive: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val bg = when {
        highlight -> MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)
        destructive -> Color(0xFFFF596A).copy(alpha = 0.14f)
        else -> MiuixTheme.colorScheme.surfaceContainerHighest
    }
    val fg = when {
        highlight -> MiuixTheme.colorScheme.primary
        destructive -> Color(0xFFFF596A)
        else -> MiuixTheme.colorScheme.onSurface
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = if (enabled) fg else fg.copy(alpha = 0.45f),
        )
    }
}

private fun formatAnnouncementTime(publishTimeSec: Long): String {
    if (publishTimeSec <= 0L) return "时间未知"
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(publishTimeSec * 1000L))
}
