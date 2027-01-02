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
import androidx.compose.foundation.lazy.itemsIndexed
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
import im.yunluo7.hikaria.data.UserSearchMatcher
import im.yunluo7.hikaria.model.GroupEssenceMessage
import im.yunluo7.hikaria.model.GroupEssenceSegmentKind
import im.yunluo7.hikaria.model.QqWebAppTarget
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.protocol.QqWebAppCatalog
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.ResilientStaticImageDecoder
import im.yunluo7.hikaria.ui.media.resolvePhysicalDecodePx
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun GroupEssenceDialog(
    roomId: Long,
    groupName: String,
    store: AppStore,
    onPreviewImage: (urls: List<String>, initialIndex: Int) -> Unit,
    onOpenUserProfile: (UserProfileTarget) -> Unit,
    onOpenWebApp: (QqWebAppTarget) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val facePx = resolvePhysicalDecodePx(20f, density.density)
    val essenceImgWpx = resolvePhysicalDecodePx(112f, density.density)
    val essenceImgHpx = resolvePhysicalDecodePx(84f, density.density)
    val cardThumbPx = resolvePhysicalDecodePx(40f, density.density)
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
            items = mergeUniquePageItems(
                existing = items,
                incoming = page.items,
                append = append,
                idSelector = { it.id },
            )
        }.onFailure { err ->
            val msg = err.message ?: "加载群精华消息失败"
            if (append) {
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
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
        if (q.isEmpty()) items
        else items.filter { item ->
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
                buildAndroidEssencePlainText(item).lowercase().contains(q)
        }
    }

    fun copyPlainText(text: String) {
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cb?.setPrimaryClip(ClipData.newPlainText("essence", text))
        Toast.makeText(context, "已复制精华消息文本", Toast.LENGTH_SHORT).show()
    }

    CenteredDialog(
        show = true,
        title = "群精华消息 · $groupName",
        summary = if (items.isNotEmpty()) "已加载 ${items.size} 条精华消息" else "查看与管理本群精华消息",
        onDismissRequest = onDismiss,
        footer = {
            TextButton(text = "关闭", colors = ButtonDefaults.textButtonColorsPrimary(), onClick = onDismiss)
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                text = "刷新",
                enabled = !isLoading,
                onClick = { scope.launch { loadPage(0, false) } },
            )
            TextButton(
                text = "网页版",
                onClick = {
                    onDismiss()
                    onOpenWebApp(QqWebAppCatalog.groupEssence(rawGroupId))
                },
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        TextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            label = "搜索精华消息内容 / 发送者",
            useLabelAsPlaceholder = true,
            singleLine = true,
        )

        Spacer(modifier = Modifier.height(10.dp))

        when {
            isLoading -> {
                Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    Text("正在加载群精华消息…", fontSize = 13.sp, color = MiuixTheme.colorScheme.onBackgroundVariant)
                }
            }
            errorText != null -> {
                Column(
                    modifier = Modifier.fillMaxWidth().height(190.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(errorText.orEmpty(), fontSize = 13.sp, color = MiuixTheme.colorScheme.onBackgroundVariant)
                    Spacer(modifier = Modifier.height(10.dp))
                    TextButton(
                        text = "重试",
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = { scope.launch { loadPage(0, false) } },
                    )
                }
            }
            filteredItems.isEmpty() -> {
                Box(modifier = Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (query.isBlank()) "本群暂无精华消息" else "未找到匹配的精华消息",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                }
            }
            else -> {
                val essenceListState = rememberLazyListState()
                LazyColumn(
                    state = essenceListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 460.dp)
                        .verticalScrollbar(essenceListState, compact = true),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(
                        items = filteredItems,
                        key = { idx, item -> item.id.ifBlank { "essence_blank_$idx" } },
                    ) { _, item ->
                        val plainText = remember(item) { buildAndroidEssencePlainText(item) }
                        val imageUrls = remember(item) {
                            item.segments.filter { it.kind == GroupEssenceSegmentKind.IMAGE && it.imageUrl.isNotBlank() }
                                .map { it.imageUrl }
                        }
                        val allowRemove = canManage || item.canRemove

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                                .border(0.5.dp, MiuixTheme.colorScheme.dividerLine, RoundedCornerShape(12.dp))
                                .combinedClickable(
                                    onClick = {},
                                    onLongClick = { if (plainText.isNotBlank()) copyPlainText(plainText) },
                                )
                                .padding(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ChatAvatar(
                                    id = item.senderUin,
                                    name = item.senderNick,
                                    isGroup = false,
                                    size = 30.dp,
                                    modifier = Modifier.clickable(enabled = item.senderUin > 0L) {
                                        onOpenUserProfile(
                                            UserProfileTarget(
                                                userId = item.senderUin,
                                                nameHint = item.senderNick,
                                                sourceGroupId = roomId,
                                            ),
                                        )
                                    },
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.senderNick.ifBlank { item.senderUin.toString() },
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = formatAndroidEssenceTime(item.senderTimeSec),
                                        fontSize = 11.sp,
                                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFFF59E0B).copy(alpha = 0.16f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Text("精华", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFF59E0B))
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            val inlineSegs = item.segments.filter {
                                it.kind == GroupEssenceSegmentKind.TEXT ||
                                    it.kind == GroupEssenceSegmentKind.FACE ||
                                    it.kind == GroupEssenceSegmentKind.FILE ||
                                    it.kind == GroupEssenceSegmentKind.UNKNOWN
                            }
                            if (inlineSegs.isNotEmpty()) {
                                SafeSelectionContainer {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        inlineSegs.forEach { seg ->
                                            when (seg.kind) {
                                                GroupEssenceSegmentKind.FACE -> {
                                                    val assetUri = seg.faceId?.let { QqFaceCatalog.assetUri(it) }
                                                    if (assetUri != null) {
                                                        val faceRequest = remember(context, assetUri, facePx) {
                                                            ImageRequest.Builder(context)
                                                                .data(assetUri)
                                                                .size(facePx, facePx)
                                                                .scale(Scale.FIT)
                                                                .precision(Precision.INEXACT)
                                                                .decoderFactory(ResilientStaticImageDecoder.Factory.SharedFactory)
                                                                .build()
                                                        }
                                                        AsyncImage(
                                                            model = faceRequest,
                                                            contentDescription = seg.text.ifBlank { null },
                                                            modifier = Modifier.size(20.dp),
                                                        )
                                                    } else {
                                                        Text(
                                                            text = seg.text.ifBlank { "[表情]" },
                                                            fontSize = 13.sp,
                                                            color = MiuixTheme.colorScheme.onSurface,
                                                        )
                                                    }
                                                }
                                                GroupEssenceSegmentKind.FILE -> {
                                                    Text(
                                                        text = "[文件] ${seg.title}",
                                                        fontSize = 13.sp,
                                                        color = MiuixTheme.colorScheme.primary,
                                                    )
                                                }
                                                else -> {
                                                    Text(
                                                        text = seg.text,
                                                        fontSize = 13.sp,
                                                        lineHeight = 19.sp,
                                                        color = MiuixTheme.colorScheme.onSurface,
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
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    imageUrls.forEachIndexed { idx, imgUrl ->
                                        val essenceImgRequest = remember(
                                            context,
                                            roomId,
                                            item.id,
                                            idx,
                                            imgUrl,
                                            essenceImgWpx,
                                            essenceImgHpx,
                                        ) {
                                            ImageRequest.Builder(context)
                                                .data(
                                                    CachedMediaImage(
                                                        cacheKey = "essence_${roomId}_${item.id}_$idx",
                                                        roomId = roomId,
                                                        messageId = item.id,
                                                        category = MediaCacheCategory.PHOTOS,
                                                        url = imgUrl,
                                                        preferThumbnail = true,
                                                    ),
                                                )
                                                .size(essenceImgWpx, essenceImgHpx)
                                                .scale(Scale.FILL)
                                                .precision(Precision.INEXACT)
                                                .build()
                                        }
                                        AsyncImage(
                                            model = essenceImgRequest,
                                            contentDescription = "精华消息图片",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(width = 112.dp, height = 84.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .border(0.5.dp, MiuixTheme.colorScheme.dividerLine, RoundedCornerShape(8.dp))
                                                .clickable { onPreviewImage(imageUrls, idx) },
                                        )
                                    }
                                }
                            }

                            val cardSegs = item.segments.filter {
                                it.kind == GroupEssenceSegmentKind.SHARE || it.kind == GroupEssenceSegmentKind.VIDEO
                            }
                            cardSegs.forEach { seg ->
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MiuixTheme.colorScheme.surface)
                                        .border(0.5.dp, MiuixTheme.colorScheme.dividerLine, RoundedCornerShape(8.dp))
                                        .clickable(enabled = seg.url.isNotBlank()) {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(seg.url)))
                                            }.onFailure {
                                                Toast.makeText(context, "无法打开链接", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (seg.imageUrl.isNotBlank()) {
                                        val cardImgHash = seg.imageUrl.hashCode()
                                        val cardThumbRequest = remember(
                                            context,
                                            roomId,
                                            item.id,
                                            seg.imageUrl,
                                            cardImgHash,
                                            cardThumbPx,
                                        ) {
                                            ImageRequest.Builder(context)
                                                .data(
                                                    CachedMediaImage(
                                                        cacheKey = "essence_card_${roomId}_${item.id}_$cardImgHash",
                                                        roomId = roomId,
                                                        messageId = item.id,
                                                        category = MediaCacheCategory.PHOTOS,
                                                        url = seg.imageUrl,
                                                    ),
                                                )
                                                .size(cardThumbPx, cardThumbPx)
                                                .scale(Scale.FILL)
                                                .precision(Precision.INEXACT)
                                                .decoderFactory(ResilientStaticImageDecoder.Factory.SharedFactory)
                                                .build()
                                        }
                                        AsyncImage(
                                            model = cardThumbRequest,
                                            contentDescription = seg.title.ifBlank { null },
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (seg.kind == GroupEssenceSegmentKind.VIDEO) "▶ ${seg.title}" else seg.title,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MiuixTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (seg.url.isNotBlank()) {
                                            Text(
                                                text = seg.url,
                                                fontSize = 10.5.sp,
                                                color = MiuixTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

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
                                }
                                Text(
                                    text = opLabel,
                                    fontSize = 11.sp,
                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (plainText.isNotBlank()) {
                                        EssenceChip("复制") { copyPlainText(plainText) }
                                    }
                                    if (allowRemove) {
                                        EssenceChip("移出精华", destructive = true) {
                                            removingTarget = item
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (hasMore && nextPageStart != null && query.isBlank()) {
                        item(key = "load-more-essence") {
                            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                                TextButton(
                                    text = if (isLoadingMore) "正在加载更多…" else "加载更多",
                                    enabled = !isLoadingMore,
                                    onClick = {
                                        val next = nextPageStart ?: return@TextButton
                                        scope.launch { loadPage(next, true) }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val targetRemove = removingTarget
    if (targetRemove != null) {
        CenteredDialog(
            show = true,
            title = "移出群精华",
            summary = "确定将此条消息从群精华列表中移除吗？",
            onDismissRequest = { if (!isRemoving) removingTarget = null },
            scrollableBody = true,
            footer = {
                TextButton(
                    text = "取消",
                    enabled = !isRemoving,
                    onClick = { removingTarget = null },
                )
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
                text = buildAndroidEssencePlainText(targetRemove).ifBlank { "[多媒体精华消息]" },
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EssenceChip(
    label: String,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val bg = if (destructive) Color(0xFFFF596A).copy(alpha = 0.14f) else MiuixTheme.colorScheme.surfaceContainerHighest
    val fg = if (destructive) Color(0xFFFF596A) else MiuixTheme.colorScheme.onSurface
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(text = label, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = fg)
    }
}

private fun buildAndroidEssencePlainText(item: GroupEssenceMessage): String = buildString {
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

private fun formatAndroidEssenceTime(sec: Long): String {
    if (sec <= 0L) return "时间未知"
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(sec * 1000L))
}
