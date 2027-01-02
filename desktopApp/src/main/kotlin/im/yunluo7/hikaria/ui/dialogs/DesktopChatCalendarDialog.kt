// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.protocol.ChatCalendarDayCell
import im.yunluo7.hikaria.protocol.ChatCalendarDayState
import im.yunluo7.hikaria.protocol.ChatCalendarDaySummary
import im.yunluo7.hikaria.protocol.ChatCalendarMonthModel
import im.yunluo7.hikaria.protocol.ChatCalendarPolicy
import im.yunluo7.hikaria.protocol.ChatDateFormatter
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.media.quantizeDecodeDimensionPx
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton

private val DesktopCalendarWeekdayShape = RoundedCornerShape(10.dp)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DesktopChatDateCalendarDialog(
    roomId: Long,
    roomName: String,
    initialFocusedEpochDay: Long?,
    store: AppStore,
    onJumpToMessage: (targetMessageId: String, targetEpochDay: Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val scope = rememberCoroutineScope()
    val todayEpochDay = remember(roomId) { ChatDateFormatter.epochDayOf(System.currentTimeMillis()) }

    var days by remember(roomId) { mutableStateOf<List<ChatCalendarDaySummary>>(emptyList()) }
    var isAuthoritative by remember(roomId) { mutableStateOf(false) }
    var isLoadingRemote by remember(roomId) { mutableStateOf(true) }
    var loadError by remember(roomId) { mutableStateOf<String?>(null) }
    var resolvingEpochDay by remember(roomId) { mutableStateOf<Long?>(null) }
    var hoveredCell by remember(roomId) { mutableStateOf<ChatCalendarDayCell?>(null) }
    var hasAutoScrolledToInitial by remember(roomId) { mutableStateOf(false) }

    LaunchedEffect(roomId) {
        isLoadingRemote = true
        loadError = null
        val localSnapshot = store.loadLocalMessageCalendarSnapshot(roomId)
        if (localSnapshot.isNotEmpty()) {
            days = localSnapshot
        }
        val remoteRes = store.fetchRoomMessageCalendar(roomId)
        days = remoteRes.days
        isAuthoritative = remoteRes.isAuthoritative
        loadError = remoteRes.error
        isLoadingRemote = false
    }

    val daysByEpochDay = remember(days) {
        HashMap<Long, ChatCalendarDaySummary>(days.size * 2).apply {
            for (d in days) put(d.epochDay, d)
        }
    }

    val months = remember(daysByEpochDay, isAuthoritative, todayEpochDay, initialFocusedEpochDay) {
        ChatCalendarPolicy.buildMonthsDescending(
            daysByEpochDay = daysByEpochDay,
            isAuthoritative = isAuthoritative,
            todayEpochDay = todayEpochDay,
            focusedEpochDay = initialFocusedEpochDay,
        )
    }

    val years = remember(months) { ChatCalendarPolicy.availableYears(months) }
    val listState = rememberLazyListState()

    val activeVisibleYear by remember(months, listState) {
        derivedStateOf {
            months.getOrNull(listState.firstVisibleItemIndex)?.year ?: years.firstOrNull()
        }
    }

    LaunchedEffect(months, isLoadingRemote, initialFocusedEpochDay) {
        if (hasAutoScrolledToInitial || months.isEmpty()) return@LaunchedEffect
        val targetDay = initialFocusedEpochDay
        if (targetDay != null) {
            val idx = ChatCalendarPolicy.findMonthIndexForEpochDay(months, targetDay)
            if (idx >= 0) {
                listState.scrollToItem(idx)
                if (!isLoadingRemote || idx > 0) {
                    hasAutoScrolledToInitial = true
                }
            } else if (!isLoadingRemote) {
                hasAutoScrolledToInitial = true
            }
        } else {
            hasAutoScrolledToInitial = true
        }
    }

    val subtitleText = remember(roomName, days.size, isLoadingRemote, isAuthoritative, loadError) {
        buildString {
            if (roomName.isNotBlank()) {
                append(roomName)
                append(" · ")
            }
            when {
                isLoadingRemote && days.isEmpty() -> append("正在加载日期索引…")
                isLoadingRemote -> append("已发现 ${days.size} 天 · 同步中…")
                days.isNotEmpty() && isAuthoritative -> append("共 ${days.size} 天有聊天记录")
                days.isNotEmpty() -> append("已索引 ${days.size} 天 · 可点击历史日期")
                loadError != null -> append(loadError)
                else -> append("暂无历史聊天记录")
            }
        }
    }

    val footerHint = remember(hoveredCell, resolvingEpochDay) {
        val resolving = resolvingEpochDay
        val hovered = hoveredCell
        when {
            resolving != null -> "正在定位 ${ChatDateFormatter.formatFullDate(resolving)} 的聊天记录…"
            hovered != null && hovered.summary != null -> {
                val count = hovered.summary!!.count
                "${ChatDateFormatter.formatFullDateWithWeekday(hovered.epochDay)} · $count 条消息"
            }
            hovered != null && hovered.state == ChatCalendarDayState.FALLBACK_TAPPABLE ->
                "${ChatDateFormatter.formatFullDateWithWeekday(hovered.epochDay)} · 点击查询当天记录"
            else -> "点击日期快速跳转至当天聊天记录"
        }
    }

    DesktopModalDialog(
        title = "按日期跳转",
        subtitle = subtitleText,
        onDismiss = onDismiss,
        width = 452.dp,
        maxHeight = 640.dp,
        headerActions = {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(liuli.brand.copy(alpha = 0.14f))
                    .border(0.6.dp, liuli.brand.copy(alpha = 0.35f), CircleShape)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable {
                        scope.launch { listState.animateScrollToItem(0) }
                    }
                    .padding(horizontal = 11.dp, vertical = 5.dp),
            ) {
                Text(
                    text = "今天",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = liuli.brand,
                    maxLines = 1,
                )
            }
        },
        footer = {
            Text(
                text = footerHint,
                fontSize = 12.sp,
                color = liuli.onGlassSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(text = "关闭", onClick = onDismiss)
        },
    ) {
        if (years.size > 1) {
            val yearScrollState = rememberScrollState()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(yearScrollState)
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                years.forEach { year ->
                    val selected = activeVisibleYear == year
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (selected) liuli.brand else liuli.hoverOverlay,
                            )
                            .border(
                                width = 0.6.dp,
                                color = if (selected) Color.Transparent else liuli.hairline,
                                shape = CircleShape,
                            )
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable {
                                val idx = ChatCalendarPolicy.findMonthIndexForYear(months, year)
                                if (idx >= 0) {
                                    scope.launch { listState.animateScrollToItem(idx) }
                                }
                            }
                            .padding(horizontal = 11.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "${year}年",
                            fontSize = 11.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) Color.White else liuli.onGlass,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // 固定星期栏（周一 -> 周日）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(DesktopCalendarWeekdayShape)
                .background(liuli.hoverOverlay.copy(alpha = 0.72f))
                .border(0.6.dp, liuli.hairline, DesktopCalendarWeekdayShape)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChatDateFormatter.WEEKDAY_SHORT_LABELS.forEachIndexed { colIndex, label ->
                val isWeekend = colIndex >= 5
                Text(
                    text = label,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isWeekend) liuli.brand.copy(alpha = 0.88f) else liuli.onGlassSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(400.dp),
        ) {
            if (isLoadingRemote && days.isEmpty() && isAuthoritative) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    MediaLoadingSpinner(
                        size = 30.dp,
                        strokeWidth = 2.5.dp,
                        showBackdrop = false,
                        ringColor = liuli.brand,
                        trackColor = liuli.brand.copy(alpha = 0.2f),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "正在整理按日期索引…",
                        fontSize = 12.5.sp,
                        color = liuli.onGlassSecondary,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    reverseLayout = true,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 10.dp, end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    items(
                        items = months,
                        key = { it.key },
                        contentType = { "calendar_month" },
                    ) { month ->
                        DesktopCalendarMonthSection(
                            roomId = roomId,
                            month = month,
                            resolvingEpochDay = resolvingEpochDay,
                            onHoverCell = { cell -> hoveredCell = cell },
                            onDayClick = { cell ->
                                if (!cell.isClickable || resolvingEpochDay != null) return@DesktopCalendarMonthSection
                                val knownId = cell.summary?.firstMessageId?.takeIf { it.isNotBlank() }
                                if (knownId != null) {
                                    onDismiss()
                                    onJumpToMessage(knownId, cell.epochDay)
                                } else {
                                    resolvingEpochDay = cell.epochDay
                                    scope.launch {
                                        val resolvedId = store.resolveFirstMessageIdForDate(
                                            roomId = roomId,
                                            targetEpochDay = cell.epochDay,
                                            knownFirstMessageId = null,
                                        )
                                        resolvingEpochDay = null
                                        if (!resolvedId.isNullOrBlank()) {
                                            onDismiss()
                                            onJumpToMessage(resolvedId, cell.epochDay)
                                        } else {
                                            store.emitLocalToast(
                                                "${ChatDateFormatter.formatFullDate(cell.epochDay)} 暂无聊天记录",
                                            )
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
                DesktopVerticalScrollbarOverlay(
                    listState = listState,
                    reverseLayout = true,
                )
            }
        }
    }
}

@Composable
private fun DesktopCalendarMonthSection(
    roomId: Long,
    month: ChatCalendarMonthModel,
    resolvingEpochDay: Long?,
    onHoverCell: (ChatCalendarDayCell?) -> Unit,
    onDayClick: (ChatCalendarDayCell) -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = month.headerLabel,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = liuli.onGlass,
            )
            if (month.activeDayCount > 0) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${month.activeDayCount}天",
                    fontSize = 11.sp,
                    color = liuli.onGlassSecondary,
                )
            }
        }

        val totalSlots = month.leadingEmptyCells + month.days.size
        val rows = month.rowCount
        for (row in 0 until rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (col in 0 until 7) {
                    val slot = row * 7 + col
                    val dayIdx = slot - month.leadingEmptyCells
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (slot < totalSlots && dayIdx in month.days.indices) {
                            val cell = month.days[dayIdx]
                            DesktopCalendarDayCellView(
                                roomId = roomId,
                                cell = cell,
                                isResolving = resolvingEpochDay == cell.epochDay,
                                onHoverChanged = { hovered ->
                                    if (hovered) onHoverCell(cell) else onHoverCell(null)
                                },
                                onClick = { onDayClick(cell) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun DesktopCalendarDayCellView(
    roomId: Long,
    cell: ChatCalendarDayCell,
    isResolving: Boolean,
    onHoverChanged: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var hovered by remember(cell.epochDay) { mutableStateOf(false) }
    val summary = cell.summary
    val previewUrl = summary?.previewImageUrl?.takeIf { it.isNotBlank() }

    val focusRingModifier = when {
        cell.isFocused -> Modifier
            .border(2.dp, liuli.brand, CircleShape)
            .padding(2.5.dp)
        hovered && cell.isClickable -> Modifier
            .border(1.25.dp, liuli.brand.copy(alpha = 0.65f), CircleShape)
            .padding(1.5.dp)
        cell.isToday && cell.state != ChatCalendarDayState.ACTIVE_WITH_MEDIA ->
            Modifier.border(1.25.dp, liuli.brand.copy(alpha = 0.72f), CircleShape)
        else -> Modifier
    }

    val interactiveModifier = if (cell.isClickable) {
        Modifier
            .pointerHoverIcon(PointerIcon.Hand)
            .onPointerEvent(PointerEventType.Enter) {
                hovered = true
                onHoverChanged(true)
            }
            .onPointerEvent(PointerEventType.Exit) {
                hovered = false
                onHoverChanged(false)
            }
            .clickable(onClick = onClick)
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .then(interactiveModifier)
            .then(focusRingModifier),
        contentAlignment = Alignment.Center,
    ) {
        when (cell.state) {
            ChatCalendarDayState.ACTIVE_WITH_MEDIA -> {
                if (previewUrl != null) {
                    val previewMsgId = summary.previewMessageId?.takeIf { it.isNotBlank() } ?: summary.firstMessageId
                    val previewFile = remember(previewUrl, summary.previewFileId) {
                        MessageFile(
                            type = "image/jpeg",
                            url = previewUrl,
                            fid = summary.previewFileId,
                        )
                    }
                    val cacheKey = remember(roomId, previewMsgId, previewFile) {
                        MediaCacheKey.forMessageFile(roomId, previewMsgId, previewFile)
                    }
                    // Preserve short-edge sharpness for ContentScale.Crop on non-square (16:9 / 9:20) photos.
                    val cellThumbMaxDimPx = quantizeDecodeDimensionPx(
                        targetDp = 96f,
                        density = LocalDensity.current.density,
                        minPx = 96,
                        maxPx = 192,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(liuli.hoverOverlay),
                        contentAlignment = Alignment.Center,
                    ) {
                        CachedMediaImage(
                            cacheKey = cacheKey,
                            roomId = roomId,
                            messageId = previewMsgId,
                            category = MediaCacheCategory.PHOTOS,
                            url = previewUrl,
                            mimeType = "image/jpeg",
                            preferThumbnail = true,
                            contentDescription = ChatDateFormatter.formatFullDate(cell.epochDay),
                            contentScale = ContentScale.Crop,
                            animated = false,
                            maxDimensionPx = cellThumbMaxDimPx,
                            showLoadingSpinner = false,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = if (hovered) 0.24f else 0.36f)),
                        )
                        if (isResolving) {
                            MediaLoadingSpinner(
                                size = 18.dp,
                                strokeWidth = 2.dp,
                                showBackdrop = false,
                                ringColor = Color.White,
                                trackColor = Color.White.copy(alpha = 0.28f),
                            )
                        } else {
                            Text(
                                text = cell.dayOfMonth.toString(),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            ChatCalendarDayState.ACTIVE_TEXT_ONLY -> {
                val fillBg = when {
                    cell.isFocused -> liuli.brand
                    hovered -> liuli.brand.copy(alpha = 0.22f)
                    else -> liuli.brand.copy(alpha = 0.13f)
                }
                val textColor = when {
                    cell.isFocused -> Color.White
                    cell.isToday -> liuli.brand
                    else -> liuli.onGlass
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(fillBg),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isResolving) {
                        MediaLoadingSpinner(
                            size = 18.dp,
                            strokeWidth = 2.dp,
                            showBackdrop = false,
                            ringColor = textColor,
                            trackColor = textColor.copy(alpha = 0.25f),
                        )
                    } else {
                        Text(
                            text = cell.dayOfMonth.toString(),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = textColor,
                            maxLines = 1,
                        )
                        if (!cell.isFocused) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 5.dp)
                                    .size(3.5.dp)
                                    .clip(CircleShape)
                                    .background(liuli.brand.copy(alpha = 0.78f)),
                            )
                        }
                    }
                }
            }

            ChatCalendarDayState.FALLBACK_TAPPABLE -> {
                val fillBg = when {
                    cell.isFocused -> liuli.brand
                    hovered -> liuli.hoverOverlay
                    else -> Color.Transparent
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(fillBg),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isResolving) {
                        MediaLoadingSpinner(
                            size = 18.dp,
                            strokeWidth = 2.dp,
                            showBackdrop = false,
                            ringColor = liuli.brand,
                            trackColor = liuli.brand.copy(alpha = 0.25f),
                        )
                    } else {
                        Text(
                            text = cell.dayOfMonth.toString(),
                            fontSize = 14.sp,
                            fontWeight = if (cell.isToday || cell.isFocused) FontWeight.SemiBold else FontWeight.Normal,
                            color = when {
                                cell.isFocused -> Color.White
                                cell.isToday -> liuli.brand
                                else -> liuli.onGlass
                            },
                            maxLines = 1,
                        )
                    }
                }
            }

            ChatCalendarDayState.DISABLED,
            ChatCalendarDayState.FUTURE,
            -> {
                Text(
                    text = cell.dayOfMonth.toString(),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Normal,
                    color = liuli.onGlass,
                    maxLines = 1,
                    modifier = Modifier.alpha(0.26f),
                )
            }
        }
    }
}
