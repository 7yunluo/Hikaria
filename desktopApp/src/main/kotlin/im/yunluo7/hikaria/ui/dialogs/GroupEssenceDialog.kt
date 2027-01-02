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
import androidx.compose.foundation.shape.RoundedCornerShape
import im.yunluo7.hikaria.ui.components.SafeSelectionContainer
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.UserSearchMatcher
import im.yunluo7.hikaria.model.GroupEssenceMessage
import im.yunluo7.hikaria.model.GroupEssenceSegmentKind
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.protocol.QqWebAppCatalog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.DesktopSearchField
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.LiuliContextMenuItem
import im.yunluo7.hikaria.ui.media.BundledQqFace
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.quantizeDecodeDimensionPx
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Delete
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupEssenceDialog(
    roomId: Long,
    groupName: String,
    store: AppStore,
    onOpenImageViewer: (urls: List<String>, initialIndex: Int) -> Unit,
    onOpenUserProfile: (UserProfileTarget) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val scope = rememberCoroutineScope()
    val rawGroupId = abs(roomId)

    var items by remember(roomId) { mutableStateOf<List<GroupEssenceMessage>>(emptyList()) }
    var canManage by remember(roomId) { mutableStateOf(false) }
    var nextPageStart by remember(roomId) { mutableStateOf<Int?>(null) }
    var hasMore by remember(roomId) { mutableStateOf(false) }
    var isLoading by remember(roomId) { mutableStateOf(true) }
    var isLoadingMore by remember(roomId) { mutableStateOf(false) }
    var errorText by remember(roomId) { mutableStateOf<String?>(null) }
    var loadSeq by remember(roomId) { mutableIntStateOf(0) }
    var query by remember(roomId) { mutableStateOf("") }
    var removingTarget by remember(roomId) { mutableStateOf<GroupEssenceMessage?>(null) }
    var isRemoving by remember(roomId) { mutableStateOf(false) }

    suspend fun loadPage(pageStart: Int, append: Boolean) {
        val seq = ++loadSeq
        if (append) {
            isLoadingMore = true
        } else {
            isLoading = true
            errorText = null
        }
        val res = store.fetchGroupEssenceMessages(roomId, pageStart = pageStart, pageLimit = 20)
        if (seq != loadSeq) return
        if (append) isLoadingMore = false else isLoading = false

        res.onSuccess { page ->
            canManage = page.canManage
            nextPageStart = page.nextPageStart
            hasMore = page.hasMore
            items = if (append) {
                val merged = LinkedHashMap<String, GroupEssenceMessage>()
                items.forEach { merged[it.id] = it }
                page.items.forEach { if (!merged.containsKey(it.id)) merged[it.id] = it }
                merged.values.toList()
            } else {
                page.items
            }
        }.onFailure { err ->
            val msg = err.message ?: "加载群精华消息失败"
            if (append) {
                store.emitLocalToast(msg)
            } else {
                errorText = msg
            }
        }
    }

    LaunchedEffect(roomId) {
        store.loadGroupMembersIfNeeded(roomId)
        loadPage(pageStart = 0, append = false)
    }

    val friendRemarks = store.friendRemarksByUserId
    val roomMembers = store.groupMembersByRoom[roomId].orEmpty()
    val memberById = remember(roomMembers) { roomMembers.associateBy { it.userId } }
    val filteredItems = remember(items, query, friendRemarks, memberById) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            items
        } else {
            items.filter { item ->
                UserSearchMatcher.matchesSenderQuery(
                    senderId = item.senderUin,
                    senderName = item.senderNick,
                    query = q,
                    remarkByUserId = friendRemarks,
                    member = memberById[item.senderUin],
                    allowPinyin = false,
                ) ||
                    UserSearchMatcher.matchesSenderQuery(
                        senderId = item.addDigestUin,
                        senderName = item.addDigestNick,
                        query = q,
                        remarkByUserId = friendRemarks,
                        member = memberById[item.addDigestUin],
                        allowPinyin = false,
                    ) ||
                    buildEssencePlainText(item).lowercase().contains(q)
            }
        }
    }

    DesktopModalDialog(
        title = "群精华消息 · $groupName",
        subtitle = if (items.isNotEmpty()) "已加载 ${items.size} 条精华消息" else "查看与管理本群精华消息",
        onDismiss = onDismiss,
        width = 660.dp,
        maxHeight = 700.dp,
        headerActions = {
            TextButton(
                text = "刷新",
                enabled = !isLoading,
                onClick = { scope.launch { loadPage(pageStart = 0, append = false) } },
            )
            TextButton(
                text = "浏览器打开",
                onClick = {
                    val url = QqWebAppCatalog.groupEssence(rawGroupId).url
                    DesktopPlatform.openUrlInBrowser(url)
                    store.emitLocalToast("已在系统浏览器中打开群精华页面")
                },
            )
        },
    ) {
        DesktopSearchField(
            query = query,
            onQueryChange = { query = it },
            placeholder = "搜索精华消息内容 / 发送者",
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(10.dp))

        when {
            isLoading -> {
                Box(modifier = Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
                    Text("正在加载群精华消息…", fontSize = 13.sp, color = liuli.onGlassSecondary)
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
                        onClick = { scope.launch { loadPage(pageStart = 0, append = false) } },
                    )
                }
            }
            filteredItems.isEmpty() -> {
                Box(modifier = Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (query.isBlank()) "本群暂无精华消息" else "未找到匹配的精华消息",
                        fontSize = 13.sp,
                        color = liuli.onGlassSecondary,
                    )
                }
            }
            else -> {
                val essenceListState = rememberLazyListState()
                val density = LocalDensity.current.density
                val essencePhotoMaxDimPx = quantizeDecodeDimensionPx(136f, density, minPx = 160, maxPx = 320)
                val essenceCardThumbMaxDimPx = quantizeDecodeDimensionPx(44f, density, minPx = 64, maxPx = 144)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 520.dp),
                ) {
                    LazyColumn(
                        state = essenceListState,
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                    items(filteredItems, key = { it.id }, contentType = { "essence_item" }) { item ->
                        val plainText = remember(item) { buildEssencePlainText(item) }
                        val imageUrls = remember(item) {
                            item.segments.filter { it.kind == GroupEssenceSegmentKind.IMAGE && it.imageUrl.isNotBlank() }
                                .map { it.imageUrl }
                        }
                        val inlineSegs = remember(item) {
                            item.segments.filter {
                                it.kind == GroupEssenceSegmentKind.TEXT ||
                                    it.kind == GroupEssenceSegmentKind.FACE ||
                                    it.kind == GroupEssenceSegmentKind.FILE ||
                                    it.kind == GroupEssenceSegmentKind.UNKNOWN
                            }
                        }
                        val cardSegs = remember(item) {
                            item.segments.filter {
                                it.kind == GroupEssenceSegmentKind.SHARE || it.kind == GroupEssenceSegmentKind.VIDEO
                            }
                        }
                        val allowRemove = canManage || item.canRemove

                        ContextMenuArea(
                            items = {
                                buildList {
                                    if (plainText.isNotBlank()) {
                                        add(
                                            LiuliContextMenuItem("复制文本", icon = MiuixIcons.Copy) {
                                                DesktopPlatform.copyTextToClipboard(plainText)
                                                store.emitLocalToast("已复制精华消息文本")
                                            },
                                        )
                                    }
                                    if (allowRemove) {
                                        add(
                                            LiuliContextMenuItem("移出精华", icon = MiuixIcons.Delete, isDanger = true) {
                                                removingTarget = item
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
                                    .padding(14.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ChatAvatar(
                                        id = item.senderUin,
                                        name = item.senderNick,
                                        isGroup = false,
                                        size = 32.dp,
                                        onClick = {
                                            if (item.senderUin > 0L) {
                                                onOpenUserProfile(
                                                    UserProfileTarget(
                                                        userId = item.senderUin,
                                                        nameHint = item.senderNick,
                                                        sourceGroupId = roomId,
                                                    ),
                                                )
                                            }
                                        },
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.senderNick.ifBlank { item.senderUin.toString() },
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = liuli.onGlass,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = formatEssenceTime(item.senderTimeSec),
                                            fontSize = 11.sp,
                                            color = liuli.onGlassSecondary,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0xFFF59E0B).copy(alpha = 0.16f))
                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = "精华",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFFF59E0B),
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                if (inlineSegs.isNotEmpty()) {
                                    SafeSelectionContainer {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            inlineSegs.forEach { seg ->
                                                when (seg.kind) {
                                                    GroupEssenceSegmentKind.FACE -> {
                                                        val fid = seg.faceId
                                                        if (fid != null && fid in QqFaceCatalog.availableAssetIds) {
                                                            BundledQqFace(
                                                                faceId = fid,
                                                                contentDescription = seg.text.ifBlank { null },
                                                                animated = false,
                                                                targetSizeDp = 20.dp,
                                                                modifier = Modifier.size(20.dp),
                                                            )
                                                        } else {
                                                            Text(
                                                                text = seg.text.ifBlank { "[表情]" },
                                                                fontSize = 13.sp,
                                                                color = liuli.onGlass,
                                                            )
                                                        }
                                                    }
                                                    GroupEssenceSegmentKind.FILE -> {
                                                        Text(
                                                            text = "[文件] ${seg.title}",
                                                            fontSize = 13.sp,
                                                            color = liuli.brand,
                                                        )
                                                    }
                                                    else -> {
                                                        Text(
                                                            text = seg.text,
                                                            fontSize = 13.sp,
                                                            lineHeight = 19.sp,
                                                            color = liuli.onGlass,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                if (imageUrls.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        imageUrls.forEachIndexed { idx, imgUrl ->
                                            CachedMediaImage(
                                                cacheKey = "essence_${roomId}_${item.id}_$idx",
                                                roomId = roomId,
                                                messageId = item.id,
                                                category = MediaCacheCategory.PHOTOS,
                                                url = imgUrl,
                                                contentScale = ContentScale.Crop,
                                                animated = false,
                                                maxDimensionPx = essencePhotoMaxDimPx,
                                                spinnerSize = 24.dp,
                                                modifier = Modifier
                                                    .size(width = 136.dp, height = 96.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .border(1.dp, liuli.hairline, RoundedCornerShape(8.dp))
                                                    .clickable { onOpenImageViewer(imageUrls, idx) },
                                            )
                                        }
                                    }
                                }

                                cardSegs.forEach { seg ->
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(liuli.surfaceCardSubtle)
                                            .border(1.dp, liuli.hairline, RoundedCornerShape(8.dp))
                                            .clickable(enabled = seg.url.isNotBlank()) {
                                                DesktopPlatform.openUrlInBrowser(seg.url)
                                            }
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        if (seg.imageUrl.isNotBlank()) {
                                            CachedMediaImage(
                                                cacheKey = "essence_card_${roomId}_${item.id}_${seg.imageUrl.hashCode()}",
                                                roomId = roomId,
                                                messageId = item.id,
                                                category = MediaCacheCategory.PHOTOS,
                                                url = seg.imageUrl,
                                                contentScale = ContentScale.Crop,
                                                animated = false,
                                                maxDimensionPx = essenceCardThumbMaxDimPx,
                                                showLoadingSpinner = false,
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(RoundedCornerShape(6.dp)),
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (seg.kind == GroupEssenceSegmentKind.VIDEO) {
                                                    "▶ ${seg.title.ifBlank { "群视频" }}"
                                                } else {
                                                    seg.title.ifBlank { "分享链接" }
                                                },
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = liuli.onGlass,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (seg.summary.isNotBlank()) {
                                                Text(
                                                    text = seg.summary,
                                                    fontSize = 11.sp,
                                                    color = liuli.onGlassSecondary,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            if (seg.url.isNotBlank()) {
                                                Text(
                                                    text = seg.url,
                                                    fontSize = 10.5.sp,
                                                    color = liuli.brand,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    val opLabel = buildString {
                                        if (item.addDigestNick.isNotBlank()) {
                                            append("由 ${item.addDigestNick} 设为精华")
                                        } else {
                                            append("群精华消息")
                                        }
                                        if (item.addDigestTimeSec > 0L) {
                                            append(" · ${formatEssenceTime(item.addDigestTimeSec)}")
                                        }
                                    }
                                    Text(
                                        text = opLabel,
                                        fontSize = 11.sp,
                                        color = liuli.onGlassSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (plainText.isNotBlank()) {
                                            EssenceActionChip("复制") {
                                                DesktopPlatform.copyTextToClipboard(plainText)
                                                store.emitLocalToast("已复制精华消息文本")
                                            }
                                        }
                                        if (allowRemove) {
                                            EssenceActionChip("移出精华", destructive = true) {
                                                removingTarget = item
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (hasMore && nextPageStart != null && query.isBlank()) {
                        item(key = "load-more-essence") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                TextButton(
                                    text = if (isLoadingMore) "正在加载更多…" else "加载更多",
                                    enabled = !isLoadingMore,
                                    onClick = {
                                        val next = nextPageStart ?: return@TextButton
                                        scope.launch { loadPage(pageStart = next, append = true) }
                                    },
                                )
                            }
                        }
                    }
                    }
                    DesktopVerticalScrollbarOverlay(listState = essenceListState)
                }
            }
        }
    }

    val targetRemove = removingTarget
    if (targetRemove != null) {
        DesktopModalDialog(
            title = "移出群精华",
            subtitle = "确定将此条消息从群精华列表中移除吗？",
            onDismiss = { if (!isRemoving) removingTarget = null },
            width = 380.dp,
            footer = {
                TextButton(
                    text = "取消",
                    enabled = !isRemoving,
                    onClick = { removingTarget = null },
                )
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    text = if (isRemoving) "移出中…" else "确认移出",
                    enabled = !isRemoving,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        isRemoving = true
                        scope.launch {
                            store.setGroupEssence(
                                roomId = roomId,
                                messageId = targetRemove.id,
                                isSet = false,
                                msgSeq = targetRemove.msgSeq.takeIf { it > 0L },
                                msgRandom = targetRemove.msgRandom,
                            ).onSuccess {
                                items = items.filterNot { it.id == targetRemove.id }
                                removingTarget = null
                            }
                            isRemoving = false
                        }
                    },
                )
            },
        ) {
            Text(
                text = buildEssencePlainText(targetRemove).ifBlank { "[多媒体精华消息]" },
                fontSize = 13.sp,
                color = liuli.onGlassSecondary,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EssenceActionChip(
    label: String,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val bg = if (destructive) Color(0xFFFF596A).copy(alpha = 0.14f) else liuli.hoverOverlay
    val fg = if (destructive) Color(0xFFFF596A) else liuli.onGlass
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
        )
    }
}

private fun buildEssencePlainText(item: GroupEssenceMessage): String = buildString {
    item.segments.forEach { seg ->
        when (seg.kind) {
            GroupEssenceSegmentKind.TEXT -> append(seg.text)
            GroupEssenceSegmentKind.FACE -> append(seg.text.ifBlank { "[表情]" })
            GroupEssenceSegmentKind.IMAGE -> append("[图片]")
            GroupEssenceSegmentKind.SHARE -> {
                append(seg.title)
                if (seg.url.isNotBlank()) append(" (${seg.url})")
            }
            GroupEssenceSegmentKind.VIDEO -> append("[视频] ${seg.title}")
            GroupEssenceSegmentKind.FILE -> append("[文件] ${seg.title}")
            GroupEssenceSegmentKind.UNKNOWN -> append(seg.text)
        }
    }
}.trim()

private fun formatEssenceTime(sec: Long): String {
    if (sec <= 0L) return "时间未知"
    return formatDialogEpochMsYmdHm(sec * 1000L)
}
