// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.CacheSizeLimit
import im.yunluo7.hikaria.data.KeepMediaPeriod
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.RoomStorageUsage
import im.yunluo7.hikaria.data.StorageUsageSummary
import im.yunluo7.hikaria.data.formatStorageSize
import im.yunluo7.hikaria.ui.components.BackButton
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.CollapsibleTopBar
import im.yunluo7.hikaria.ui.components.GlassSwitchPreference
import im.yunluo7.hikaria.ui.components.GroupDivider
import im.yunluo7.hikaria.ui.components.GroupedListRowContainer
import im.yunluo7.hikaria.ui.components.SectionGroup
import im.yunluo7.hikaria.ui.components.SettingIcon
import im.yunluo7.hikaria.ui.components.TitleCollapse
import im.yunluo7.hikaria.ui.components.ValueText
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.theme.LocalBackdropBlurSupported
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.File
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StorageUsageScreen(
    store: AppStore,
    insets: WindowInsets,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(Unit) {
        store.refreshStorageUsage()
    }

    val summary = store.storageUsage
    val isCalculating = store.isCalculatingStorage
    val prefs = store.prefsState
    val pageBg = MiuixTheme.colorScheme.background
    val backdrop = if (LocalBackdropBlurSupported.current) {
        rememberLayerBackdrop {
            drawRect(pageBg)
            drawContent()
        }
    } else {
        null
    }
    val collapse = remember { TitleCollapse() }
    val bottomInset = insets.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()

    val selectedCategories = remember {
        mutableStateMapOf<MediaCacheCategory, Boolean>().apply {
            MediaCacheCategory.entries.forEach { put(it, true) }
        }
    }

    var inspectingRoom by remember { mutableStateOf<RoomStorageUsage?>(null) }
    var showConfirmClearDb by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = insets,
        topBar = {
            CollapsibleTopBar(
                insets = insets,
                title = "存储与缓存",
                collapse = collapse,
                backdrop = backdrop,
                navigationIcon = {
                    BackButton(onClick = onBack, backdrop = backdrop)
                },
                actions = {
                    IconButton(
                        onClick = { store.refreshStorageUsage() },
                        enabled = !isCalculating,
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Refresh,
                            contentDescription = "刷新存储统计",
                            tint = MiuixTheme.colorScheme.onBackground,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                },
            )
        },
        containerColor = pageBg,
    ) { padding ->
        val topPadding = padding.calculateTopPadding()
        val chosenCategories = MediaCacheCategory.entries.filter { cat ->
            selectedCategories[cat] == true && (summary?.byCategory?.get(cat)?.bytes ?: 0L) > 0L
        }.toSet()
        val selectedBytes = chosenCategories.sumOf { cat ->
            summary?.byCategory?.get(cat)?.bytes ?: 0L
        }

        val storageListState = rememberLazyListState()
        LazyColumn(
            state = storageListState,
            modifier = Modifier
                .fillMaxSize()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                .nestedScroll(collapse.connection)
                .verticalScrollbar(storageListState),
            contentPadding = PaddingValues(top = topPadding + 6.dp, bottom = bottomInset + 28.dp),
        ) {
            item(key = "overview_donut") {
                SectionGroup(title = "缓存空间分布") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        StorageDonutChart(
                            summary = summary,
                            isCalculating = isCalculating,
                        )
                        Spacer(modifier = Modifier.height(16.dp))

                        MediaCacheCategory.entries.forEachIndexed { index, cat ->
                            val info = summary?.byCategory?.get(cat)
                            val bytes = info?.bytes ?: 0L
                            val count = info?.fileCount ?: 0
                            val checked = selectedCategories[cat] ?: true
                            if (index > 0) {
                                GroupDivider()
                            }
                            CategoryToggleRow(
                                category = cat,
                                bytes = bytes,
                                fileCount = count,
                                checked = checked,
                                onToggle = { selectedCategories[cat] = !checked },
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        val canClear = selectedBytes > 0L && !isCalculating
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (canClear) MiuixTheme.colorScheme.primary
                                    else MiuixTheme.colorScheme.surfaceContainerHighest,
                                )
                                .clickable(enabled = canClear) {
                                    store.clearMediaCacheByCategories(chosenCategories)
                                }
                                .padding(vertical = 13.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (selectedBytes > 0L) {
                                    "清理所选缓存 (${formatStorageSize(selectedBytes)})"
                                } else {
                                    "暂无可清理的媒体缓存"
                                },
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (canClear) {
                                    MiuixTheme.colorScheme.onPrimary
                                } else {
                                    MiuixTheme.colorScheme.onBackgroundVariant
                                },
                            )
                        }
                    }
                }
            }

            item(key = "image_loading_policy") {
                SectionGroup(title = "图片加载") {
                    GlassSwitchPreference(
                        title = "默认加载原图",
                        summary = "关闭时列表与看图优先加载缩略图以节省流量和内存，大图页可点击「查看原图」按需加载",
                        startAction = { SettingIcon(MiuixIcons.Image) },
                        checked = prefs.loadOriginalImagesByDefault,
                        onCheckedChange = store::setLoadOriginalImagesByDefault,
                    )
                }
            }

            item(key = "retention_policy") {
                SectionGroup(
                    title = "自动清理策略",
                    hint = "按最近访问时间自动淘汰",
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "自动移除未访问的缓存媒体",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        SegmentedSelector(
                            options = KeepMediaPeriod.entries.map { it.label },
                            selectedIndex = KeepMediaPeriod.entries.indexOf(prefs.keepMediaPeriod).coerceAtLeast(0),
                            onSelect = { idx ->
                                KeepMediaPeriod.entries.getOrNull(idx)?.let(store::setKeepMediaPeriod)
                            },
                        )
                        Text(
                            text = "超过设定时间未查看的图片、视频、语音和文件会自动从本地清理；需要时仍可从 Bridge 重新拉取。",
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                    }
                    GroupDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "最大缓存空间上限",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CacheSizeLimit.entries.forEach { limit ->
                                val selected = prefs.maxCacheSize == limit
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (selected) MiuixTheme.colorScheme.primary
                                            else MiuixTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
                                        )
                                        .clickable { store.setMaxCacheSize(limit) }
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = limit.label,
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) {
                                            MiuixTheme.colorScheme.onPrimary
                                        } else {
                                            MiuixTheme.colorScheme.onSurface
                                        },
                                    )
                                }
                            }
                        }
                        Text(
                            text = "当本地缓存超出上限时，将按 LRU 顺序自动释放最久未访问的文件。",
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                    }
                }
            }

            val byRoom = summary?.byRoom.orEmpty()
            if (byRoom.isNotEmpty()) {
                item(key = "by_room_header", contentType = "section_header") {
                    SmallTitle(text = "按会话查看缓存 (${byRoom.size})")
                }
                itemsIndexed(
                    items = byRoom,
                    key = { _, r -> "storage_room_${r.roomId}" },
                    contentType = { _, _ -> "storage_room_row" },
                ) { index, roomUsage ->
                    GroupedListRowContainer(
                        isFirst = index == 0,
                        isLast = index == byRoom.lastIndex,
                    ) {
                        RoomStorageRow(
                            usage = roomUsage,
                            onClick = { inspectingRoom = roomUsage },
                        )
                    }
                }
            }

            item(key = "database_section") {
                val dbStats = summary?.databaseStats
                val dbSummary = if (dbStats != null) {
                    "已缓存 ${dbStats.messageCount} 条消息 · ${dbStats.roomCount} 个会话"
                } else {
                    "用于离线浏览与本地历史搜索的 SQLite 数据库"
                }
                SectionGroup(title = "本地消息数据库") {
                    BasicComponent(
                        title = "聊天记录与元数据",
                        summary = dbSummary,
                        startAction = { SettingIcon(MiuixIcons.File) },
                        endActions = {
                            ValueText(dbStats?.let { formatStorageSize(it.dbBytes) } ?: "—")
                        },
                    )
                    GroupDivider()
                    BasicComponent(
                        title = "清理本地消息数据库",
                        summary = "仅清空已缓存的消息文本与会话列表，不影响图片等媒体文件",
                        endActions = { ValueText("清理") },
                        onClick = { showConfirmClearDb = true },
                    )
                }
            }
        }
    }

    inspectingRoom?.let { roomUsage ->
        val roomSelected = remember(roomUsage.roomId) {
            mutableStateMapOf<MediaCacheCategory, Boolean>().apply {
                roomUsage.byCategory.keys.forEach { put(it, true) }
            }
        }
        val chosen = roomUsage.byCategory.keys.filter { roomSelected[it] == true }.toSet()
        val chosenBytes = chosen.sumOf { roomUsage.byCategory[it]?.bytes ?: 0L }

        CenteredDialog(
            show = true,
            title = roomUsage.roomName,
            summary = "共占用 ${formatStorageSize(roomUsage.totalBytes)} (${roomUsage.fileCount} 项缓存)",
            onDismissRequest = { inspectingRoom = null },
        ) {
            roomUsage.byCategory.entries
                .sortedByDescending { it.value.bytes }
                .forEachIndexed { index, (cat, info) ->
                    if (index > 0) GroupDivider()
                    val checked = roomSelected[cat] ?: true
                    CategoryToggleRow(
                        category = cat,
                        bytes = info.bytes,
                        fileCount = info.fileCount,
                        checked = checked,
                        onToggle = { roomSelected[cat] = !checked },
                    )
                }
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(text = "取消", onClick = { inspectingRoom = null })
                TextButton(
                    text = if (chosenBytes > 0L) "清理 (${formatStorageSize(chosenBytes)})" else "清理",
                    enabled = chosenBytes > 0L,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        store.clearRoomMediaCache(roomUsage.roomId, chosen)
                        inspectingRoom = null
                    },
                )
            }
        }
    }

    if (showConfirmClearDb) {
        CenteredDialog(
            show = true,
            title = "清理本地消息数据库？",
            summary = "将清空本地存储的历史聊天记录与会话快照，重新连接 Bridge 后可再次同步。",
            onDismissRequest = { showConfirmClearDb = false },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(text = "取消", onClick = { showConfirmClearDb = false })
                TextButton(
                    text = "确定清理",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        showConfirmClearDb = false
                        store.clearLocalDatabase()
                    },
                )
            }
        }
    }
}

@Composable
private fun StorageDonutChart(
    summary: StorageUsageSummary?,
    isCalculating: Boolean,
) {
    val totalBytes = summary?.totalMediaBytes ?: 0L
    val segments = remember(summary) {
        if (summary == null || summary.totalMediaBytes <= 0L) {
            emptyList()
        } else {
            MediaCacheCategory.entries.mapNotNull { cat ->
                val info = summary.byCategory[cat]
                if (info != null && info.bytes > 0L) {
                    Color(cat.colorArgb) to (info.bytes.toFloat() / summary.totalMediaBytes.toFloat())
                } else {
                    null
                }
            }
        }
    }
    val sweepFraction by animateFloatAsState(
        targetValue = if (segments.isEmpty()) 0f else 1f,
        animationSpec = tween(durationMillis = 480),
        label = "donutSweep",
    )
    val trackColor = MiuixTheme.colorScheme.surfaceContainerHighest

    Box(
        modifier = Modifier.size(164.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 18.dp.toPx()
            val stroke = Stroke(width = strokePx, cap = StrokeCap.Butt)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = stroke,
            )
            if (segments.isNotEmpty()) {
                var startAngle = -90f
                val gapDeg = if (segments.size > 1) 2.5f else 0f
                val totalArc = 360f * sweepFraction
                for ((color, ratio) in segments) {
                    val rawSweep = ratio * totalArc
                    val sweep = (rawSweep - gapDeg).coerceAtLeast(1.5f)
                    drawArc(
                        color = color,
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        style = stroke,
                    )
                    startAngle += rawSweep
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (isCalculating && summary == null) "计算中…" else formatStorageSize(totalBytes),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = if (isCalculating) "正在扫描缓存" else "媒体缓存总计",
                fontSize = 11.sp,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
            )
        }
    }
}

@Composable
private fun CategoryToggleRow(
    category: MediaCacheCategory,
    bytes: Long,
    fileCount: Int,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(Color(category.colorArgb)),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = category.label,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = if (fileCount > 0) "$fileCount 项缓存" else "暂无缓存",
                fontSize = 11.sp,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
            )
        }
        ValueText(formatStorageSize(bytes))
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(
                    if (checked) MiuixTheme.colorScheme.primary
                    else Color.Transparent,
                )
                .border(
                    width = 1.5.dp,
                    color = if (checked) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.dividerLine,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    imageVector = MiuixIcons.Ok,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

@Composable
private fun RoomStorageRow(
    usage: RoomStorageUsage,
    onClick: () -> Unit,
) {
    val breakdown = remember(usage.byCategory) {
        usage.byCategory.entries
            .filter { it.value.fileCount > 0 }
            .sortedByDescending { it.value.bytes }
            .take(3)
            .joinToString(" · ") { (cat, info) -> "${info.fileCount} ${cat.label}" }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChatAvatar(
            id = usage.roomId,
            name = usage.roomName,
            isGroup = usage.isGroup,
            size = 38.dp,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = usage.roomName,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (breakdown.isNotEmpty()) {
                Text(
                    text = breakdown,
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        ValueText(formatStorageSize(usage.totalBytes))
    }
}
