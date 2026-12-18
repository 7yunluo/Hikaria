// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.model.GroupAnnouncement
import im.yunluo7.hikaria.model.GroupAnnouncementDraft
import im.yunluo7.hikaria.model.GroupAnnouncementImage
import im.yunluo7.hikaria.model.GroupAnnouncementSettings
import im.yunluo7.hikaria.platform.DesktopInputFocusBridge
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.platform.LocalHostAwtWindow
import im.yunluo7.hikaria.protocol.GroupAnnouncementClient
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.LiuliContextMenuItem
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.decodeStaticOrFirstFrame
import im.yunluo7.hikaria.ui.media.mediaDecodeDispatcher
import im.yunluo7.hikaria.ui.media.mediaFileIoDispatcher
import im.yunluo7.hikaria.ui.media.quantizeDecodeDimensionPx
import im.yunluo7.hikaria.ui.theme.LocalLiuliFontFamily
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Edit
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Pin
import top.yukonga.miuix.kmp.icon.extended.Unpin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupAnnouncementsDialog(
    roomId: Long,
    groupName: String,
    store: AppStore,
    onOpenImageViewer: (urls: List<String>, initialIndex: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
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
    var editorState by remember(roomId) { mutableStateOf<AnnouncementEditorTarget?>(null) }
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
            detailAnnouncement?.let { curDetail ->
                detailAnnouncement = announcements.firstOrNull { it.fid == curDetail.fid }
            }
        }.onFailure { err ->
            val msg = err.message ?: "加载群公告失败"
            if (append) {
                store.emitLocalToast(msg)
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
        DesktopPlatform.copyTextToClipboard(item.text)
        store.emitLocalToast("已复制公告内容")
    }

    fun togglePinned(item: GroupAnnouncement) {
        if (pinningFid != null) return
        pinningFid = item.fid
        scope.launch {
            val targetPinned = !item.pinned
            store.setGroupAnnouncementPinned(roomId, item.fid, targetPinned)
                .onSuccess {
                    store.emitLocalToast(if (targetPinned) "已置顶公告" else "已取消置顶")
                    loadPage(startIdx = -1, append = false)
                }
                .onFailure { err ->
                    store.emitLocalToast(err.message ?: "操作失败")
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
                    store.emitLocalToast("已确认收到公告")
                }
                .onFailure { err ->
                    store.emitLocalToast(err.message ?: "确认失败")
                }
            confirmingFid = null
        }
    }

    DesktopModalDialog(
        title = "群公告 · $groupName",
        subtitle = if (canEdit) "查看、发布、置顶、编辑或删除群公告" else "查看群公告与确认收到状态",
        onDismiss = onDismiss,
        width = 660.dp,
        maxHeight = 700.dp,
        headerActions = {
            TextButton(
                text = "刷新",
                enabled = !isLoading,
                onClick = { scope.launch { loadPage(startIdx = -1, append = false) } },
            )
            if (canEdit) {
                TextButton(
                    text = "发布公告",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = { editorState = AnnouncementEditorTarget(original = null) },
                )
            }
        },
    ) {
        when {
            isLoading -> {
                Box(modifier = Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
                    Text("正在加载群公告…", fontSize = 13.sp, color = liuli.onGlassSecondary)
                }
            }
            errorText != null -> {
                Column(
                    modifier = Modifier.fillMaxWidth().height(240.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(errorText.orEmpty(), fontSize = 13.sp, color = liuli.onGlassSecondary)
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
                    modifier = Modifier.fillMaxWidth().height(240.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text("暂无群公告", fontSize = 13.sp, color = liuli.onGlassSecondary)
                    if (canEdit) {
                        Spacer(modifier = Modifier.height(10.dp))
                        TextButton(
                            text = "发布第一条公告",
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = { editorState = AnnouncementEditorTarget(original = null) },
                        )
                    }
                }
            }
            else -> {
                val announcementsListState = rememberLazyListState()
                val cardThumbMaxDimPx = quantizeDecodeDimensionPx(148f, LocalDensity.current.density, minPx = 192, maxPx = 384)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 540.dp),
                ) {
                    LazyColumn(
                        state = announcementsListState,
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                    items(announcements, key = { it.fid }, contentType = { "announcement" }) { item ->
                        ContextMenuArea(
                            items = {
                                buildList {
                                    add(LiuliContextMenuItem("查看详情", icon = MiuixIcons.Info) { detailAnnouncement = item })
                                    add(LiuliContextMenuItem("复制内容", icon = MiuixIcons.Copy) { copyAnnouncement(item) })
                                    if (canEdit) {
                                        add(
                                            LiuliContextMenuItem("编辑公告", icon = MiuixIcons.Edit) {
                                                editorState = AnnouncementEditorTarget(original = item)
                                            },
                                        )
                                        add(
                                            LiuliContextMenuItem(
                                                label = if (item.pinned) "取消置顶" else "置顶公告",
                                                icon = if (item.pinned) MiuixIcons.Unpin else MiuixIcons.Pin,
                                            ) {
                                                togglePinned(item)
                                            },
                                        )
                                        add(
                                            LiuliContextMenuItem("删除公告", icon = MiuixIcons.Delete, isDanger = true) {
                                                deletingTarget = item
                                            },
                                        )
                                    }
                                }
                            },
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(liuli.surfaceCard)
                                    .border(1.dp, liuli.hairline, RoundedCornerShape(12.dp))
                                    .clickable { detailAnnouncement = item }
                                    .padding(14.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ChatAvatar(
                                        id = item.senderUin,
                                        name = item.senderName,
                                        isGroup = false,
                                        size = 32.dp,
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.senderName.ifBlank { item.senderUin.toString() },
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = liuli.onGlass,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = formatAnnouncementTime(item.publishTimeSec),
                                            fontSize = 11.sp,
                                            color = liuli.onGlassSecondary,
                                        )
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        if (item.pinned) {
                                            AnnouncementBadge("置顶", liuli.brand)
                                        }
                                        if (item.isNewMemberNotice) {
                                            AnnouncementBadge("入群须知", Color(0xFF4CAF50))
                                        }
                                        if (item.settings.confirmRequired) {
                                            AnnouncementBadge("需确认", Color(0xFFFF9800))
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Text(
                                    text = item.text,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    color = liuli.onGlass,
                                    maxLines = 6,
                                    overflow = TextOverflow.Ellipsis,
                                )

                                if (item.images.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        item.images.take(3).forEachIndexed { idx, img ->
                                            CachedMediaImage(
                                                cacheKey = "announce_${roomId}_${item.fid}_${img.id}",
                                                roomId = roomId,
                                                messageId = item.fid,
                                                category = MediaCacheCategory.PHOTOS,
                                                url = img.previewUrl,
                                                contentScale = ContentScale.Crop,
                                                animated = false,
                                                maxDimensionPx = cardThumbMaxDimPx,
                                                spinnerSize = 24.dp,
                                                modifier = Modifier
                                                    .size(width = 148.dp, height = 100.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .border(1.dp, liuli.hairline, RoundedCornerShape(8.dp))
                                                    .clickable {
                                                        onOpenImageViewer(item.images.map { it.originalUrl }, idx)
                                                    },
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "${item.readCount} 人已读",
                                        fontSize = 11.sp,
                                        color = liuli.onGlassSecondary,
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (item.settings.confirmRequired) {
                                            if (item.isRead) {
                                                AnnouncementBadge("已确认", Color(0xFF4CAF50))
                                            } else if (item.senderUin != selfUin) {
                                                InlineActionChip(
                                                    label = if (confirmingFid == item.fid) "确认中…" else "确认收到",
                                                    highlight = true,
                                                    enabled = confirmingFid == null,
                                                ) { confirmRead(item) }
                                            }
                                        }
                                        InlineActionChip("复制") { copyAnnouncement(item) }
                                        if (canEdit) {
                                            InlineActionChip(
                                                label = if (item.pinned) "取消置顶" else "置顶",
                                                enabled = pinningFid == null,
                                            ) { togglePinned(item) }
                                            InlineActionChip("编辑") {
                                                editorState = AnnouncementEditorTarget(original = item)
                                            }
                                            InlineActionChip("删除", destructive = true) {
                                                deletingTarget = item
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (hasMore && nextIndex != null) {
                        item(key = "load-more") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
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
                    DesktopVerticalScrollbarOverlay(listState = announcementsListState)
                }
            }
        }
    }

    val activeDetail = detailAnnouncement
    if (activeDetail != null) {
        DesktopModalDialog(
            title = "公告详情",
            subtitle = "${activeDetail.senderName.ifBlank { activeDetail.senderUin.toString() }} · ${formatAnnouncementTime(activeDetail.publishTimeSec)}",
            onDismiss = { detailAnnouncement = null },
            width = 560.dp,
            maxHeight = 660.dp,
            footer = {
                if (activeDetail.settings.confirmRequired && !activeDetail.isRead && activeDetail.senderUin != selfUin) {
                    TextButton(
                        text = if (confirmingFid == activeDetail.fid) "确认中…" else "确认收到",
                        enabled = confirmingFid == null,
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = { confirmRead(activeDetail) },
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                TextButton(text = "复制内容", onClick = { copyAnnouncement(activeDetail) })
                if (canEdit) {
                    Spacer(modifier = Modifier.width(6.dp))
                    TextButton(
                        text = if (activeDetail.pinned) "取消置顶" else "置顶",
                        enabled = pinningFid == null,
                        onClick = { togglePinned(activeDetail) },
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    TextButton(
                        text = "编辑",
                        onClick = {
                            detailAnnouncement = null
                            editorState = AnnouncementEditorTarget(original = activeDetail)
                        },
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    TextButton(
                        text = "删除",
                        onClick = {
                            detailAnnouncement = null
                            deletingTarget = activeDetail
                        },
                    )
                }
            },
        ) {
            val detailScrollState = rememberScrollState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(detailScrollState),
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (activeDetail.pinned) AnnouncementBadge("置顶", liuli.brand)
                    if (activeDetail.isNewMemberNotice) AnnouncementBadge("入群须知", Color(0xFF4CAF50))
                    if (activeDetail.settings.confirmRequired) {
                        AnnouncementBadge(
                            if (activeDetail.isRead) "已确认" else "需确认",
                            if (activeDetail.isRead) Color(0xFF4CAF50) else Color(0xFFFF9800),
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = "${activeDetail.readCount} 人已读",
                        fontSize = 11.sp,
                        color = liuli.onGlassSecondary,
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                SelectionContainer {
                    Text(
                        text = activeDetail.text,
                        fontSize = 14.sp,
                        lineHeight = 22.sp,
                        color = liuli.onGlass,
                    )
                }

                if (activeDetail.images.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        activeDetail.images.forEachIndexed { idx, img ->
                            val detailImgMaxDimPx = quantizeDecodeDimensionPx(480f, LocalDensity.current.density, minPx = 384, maxPx = 960)
                            CachedMediaImage(
                                cacheKey = "announce_${roomId}_${activeDetail.fid}_${img.id}",
                                roomId = roomId,
                                messageId = activeDetail.fid,
                                category = MediaCacheCategory.PHOTOS,
                                url = img.previewUrl,
                                contentScale = ContentScale.Fit,
                                maxDimensionPx = detailImgMaxDimPx,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 120.dp, max = 320.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.dp, liuli.hairline, RoundedCornerShape(10.dp))
                                    .clickable {
                                        onOpenImageViewer(activeDetail.images.map { it.originalUrl }, idx)
                                    },
                            )
                        }
                    }
                }
                }
                DesktopVerticalScrollbarOverlay(scrollState = detailScrollState)
            }
        }
    }

    val activeEditor = editorState
    if (activeEditor != null) {
        DesktopAnnouncementEditorDialog(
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
        DesktopModalDialog(
            title = "删除群公告",
            subtitle = "删除后群成员将无法继续查看此条公告，是否确认删除？",
            onDismiss = { if (!isDeleting) deletingTarget = null },
            width = 380.dp,
            footer = {
                TextButton(
                    text = "取消",
                    enabled = !isDeleting,
                    onClick = { deletingTarget = null },
                )
                Spacer(modifier = Modifier.width(8.dp))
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
                                    store.emitLocalToast("已删除群公告")
                                    loadPage(startIdx = -1, append = false)
                                }
                                .onFailure { err ->
                                    store.emitLocalToast(err.message ?: "删除群公告失败")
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
                color = liuli.onGlassSecondary,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private data class AnnouncementEditorTarget(
    val original: GroupAnnouncement?,
)

@Composable
private fun DesktopAnnouncementEditorDialog(
    roomId: Long,
    original: GroupAnnouncement?,
    store: AppStore,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val fontFamily = LocalLiuliFontFamily.current
    val scope = rememberCoroutineScope()
    val isEditing = original != null

    val textState = remember(original?.fid) {
        val initial = original?.text.orEmpty()
        TextFieldState(initialText = initial, initialSelection = TextRange(initial.length))
    }
    val textInput = textState.text.toString()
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
    val editorPreviewMaxDimPx = quantizeDecodeDimensionPx(360f, LocalDensity.current.density, minPx = 256, maxPx = 640)
    var newImageBitmap by remember(original?.fid) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(newImageBytes, editorPreviewMaxDimPx) {
        val bytes = newImageBytes
        if (bytes == null) {
            newImageBitmap = null
        } else {
            newImageBitmap = withContext(mediaDecodeDispatcher) {
                decodeStaticOrFirstFrame(bytes, maxDimensionPx = editorPreviewMaxDimPx)?.bitmap
            }
        }
    }

    var isSubmitting by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }

    DesktopModalDialog(
        title = if (isEditing) "编辑群公告" else "发布群公告",
        subtitle = if (isEditing) "修改正文、配图、入群须知或确认设置后将重新通知群成员" else "支持文本、配图及提醒/确认选项",
        onDismiss = { if (!isSubmitting) onDismiss() },
        width = 560.dp,
        maxHeight = 680.dp,
        footer = {
            TextButton(
                text = "取消",
                enabled = !isSubmitting,
                onClick = onDismiss,
            )
            Spacer(modifier = Modifier.width(8.dp))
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
                                store.emitLocalToast(if (isEditing) "已更新群公告" else "已发布群公告")
                                onSaved()
                            }
                            .onFailure { err ->
                                store.emitLocalToast(err.message ?: "发布群公告失败")
                            }
                        isSubmitting = false
                    }
                },
            )
        },
    ) {
        val editorScrollState = rememberScrollState()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 500.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(editorScrollState),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
            val fieldShape = RoundedCornerShape(10.dp)
            val borderColor = if (focused) liuli.brand.copy(alpha = 0.70f) else liuli.hairline
            val hostWindow = LocalHostAwtWindow.current
            val focusRequester = remember { FocusRequester() }
            var fieldBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
            LaunchedEffect(
                focused,
                textState.selection,
                textState.text.length,
                textState.composition,
                fieldBoundsInRoot,
                hostWindow,
            ) {
                if (!focused) return@LaunchedEffect
                withFrameNanos { }
                DesktopInputFocusBridge.syncFocusedFieldCaret(hostWindow, fieldBoundsInRoot)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp, max = 260.dp)
                    .clip(fieldShape)
                    .background(liuli.surfaceCardSubtle, fieldShape)
                    .border(1.dp, borderColor, fieldShape)
                    .pointerInput(focusRequester, hostWindow) {
                        detectTapGestures {
                            DesktopInputFocusBridge.ensureCanvasFocusedAndImeReady(hostWindow, fieldBoundsInRoot)
                            runCatching { focusRequester.requestFocus() }
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                contentAlignment = Alignment.TopStart,
            ) {
                if (textInput.isEmpty()) {
                    Text(
                        text = "请输入群公告内容…",
                        fontSize = 13.sp,
                        color = liuli.onGlassSecondary.copy(alpha = 0.60f),
                    )
                }
                BasicTextField(
                    state = textState,
                    textStyle = TextStyle(
                        color = liuli.onGlass,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        fontFamily = fontFamily,
                    ),
                    cursorBrush = SolidColor(liuli.brand),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp)
                        .focusRequester(focusRequester)
                        .onGloballyPositioned { fieldBoundsInRoot = it.boundsInRoot() }
                        .onFocusChanged { state ->
                            focused = state.isFocused
                            if (state.isFocused) {
                                DesktopInputFocusBridge.ensureCanvasFocusedAndImeReady(hostWindow, fieldBoundsInRoot)
                            }
                        },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "已输入 ${textInput.length} 字",
                    fontSize = 11.sp,
                    color = liuli.onGlassSecondary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val hasImage = newImageBytes != null || (!removedExistingImage && existingImage != null)
                    TextButton(
                        text = if (hasImage) "更换配图" else "添加配图",
                        enabled = !isSubmitting,
                        onClick = {
                            scope.launch {
                                val loaded = withContext(mediaFileIoDispatcher) {
                                    val picked = DesktopPlatform.pickOpenFiles("选择公告配图", multiSelection = false)
                                        .firstOrNull() ?: return@withContext null
                                    runCatching {
                                        if (picked.length() > GroupAnnouncementClient.MAX_IMAGE_BYTES) {
                                            error("公告配图不能超过 5 MB")
                                        }
                                        val bytes = picked.readBytes()
                                        if (bytes.size > GroupAnnouncementClient.MAX_IMAGE_BYTES) {
                                            error("公告配图不能超过 5 MB")
                                        }
                                        val (w, h) = SkiaImage.makeFromEncoded(bytes).use { skia ->
                                            skia.width to skia.height
                                        }
                                        Pair(picked.name, Triple(bytes, w, h))
                                    }
                                } ?: return@launch
                                loaded.onSuccess { (name, data) ->
                                    val (bytes, w, h) = data
                                    newImageBytes = bytes
                                    newImageName = name
                                    newImageWidth = w
                                    newImageHeight = h
                                    removedExistingImage = false
                                }.onFailure { err ->
                                    store.emitLocalToast(err.message ?: "读取或解析图片失败")
                                }
                            }
                        },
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

            val previewNewBitmap = newImageBitmap
            if (previewNewBitmap != null) {
                Image(
                    bitmap = previewNewBitmap,
                    contentDescription = "公告配图预览",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, liuli.hairline, RoundedCornerShape(10.dp)),
                )
            } else if (!removedExistingImage && existingImage != null) {
                CachedMediaImage(
                    cacheKey = "announce_${roomId}_${original?.fid.orEmpty()}_${existingImage.id}",
                    roomId = roomId,
                    messageId = original?.fid.orEmpty(),
                    category = MediaCacheCategory.PHOTOS,
                    url = existingImage.previewUrl,
                    contentScale = ContentScale.Fit,
                    animated = false,
                    maxDimensionPx = editorPreviewMaxDimPx,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, liuli.hairline, RoundedCornerShape(10.dp)),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(liuli.surfaceCard)
                    .border(1.dp, liuli.hairline, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnnouncementSwitchRow("置顶公告", pinned) { pinned = it }
                AnnouncementSwitchRow("设为新人入群须知", isNewMemberNotice) { isNewMemberNotice = it }
                AnnouncementSwitchRow("弹窗提醒群成员", tipWindowEnabled) { tipWindowEnabled = it }
                AnnouncementSwitchRow("需群成员确认收到", confirmRequired) { confirmRequired = it }
                AnnouncementSwitchRow("引导成员修改群昵称", isShowEditCard) { isShowEditCard = it }
            }
            }
            DesktopVerticalScrollbarOverlay(scrollState = editorScrollState)
        }
    }
}

@Composable
private fun AnnouncementSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val liuli = LocalLiuliPalette.current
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
            color = liuli.onGlass,
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun AnnouncementBadge(
    label: String,
    accent: Color,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(accent.copy(alpha = 0.16f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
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
private fun InlineActionChip(
    label: String,
    highlight: Boolean = false,
    destructive: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val bg = when {
        highlight -> liuli.brand.copy(alpha = 0.18f)
        destructive -> Color(0xFFFF596A).copy(alpha = 0.14f)
        else -> liuli.hoverOverlay
    }
    val fg = when {
        highlight -> liuli.brand
        destructive -> Color(0xFFFF596A)
        else -> liuli.onGlass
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
    return formatDialogEpochMsYmdHm(publishTimeSec * 1000L)
}
