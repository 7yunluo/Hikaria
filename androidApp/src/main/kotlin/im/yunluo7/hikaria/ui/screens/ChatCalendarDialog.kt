// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Scale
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
import im.yunluo7.hikaria.ui.components.BackButton
import im.yunluo7.hikaria.ui.components.CompactChatTopBar
import im.yunluo7.hikaria.ui.components.glassPillSurface
import im.yunluo7.hikaria.ui.components.horizontalScrollbar
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.media.ResilientStaticImageDecoder
import im.yunluo7.hikaria.ui.media.resolvePhysicalDecodePx
import im.yunluo7.hikaria.ui.theme.DialogSystemBarAppearance
import im.yunluo7.hikaria.ui.theme.LocalBackdropBlurSupported
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val CalendarWeekdayBarShape = RoundedCornerShape(18.dp)

@Composable
fun ChatDateCalendarDialog(
    roomId: Long,
    roomName: String,
    initialFocusedEpochDay: Long?,
    store: AppStore,
    onJumpToMessage: (targetMessageId: String, targetEpochDay: Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val parentInsets = WindowInsets.statusBars
        .union(WindowInsets.navigationBars)
        .union(WindowInsets.displayCutout)

    val todayEpochDay = remember(roomId) { ChatDateFormatter.epochDayOf(System.currentTimeMillis()) }
    var days by remember(roomId) { mutableStateOf<List<ChatCalendarDaySummary>>(emptyList()) }
    var isAuthoritative by remember(roomId) { mutableStateOf(false) }
    var isLoadingRemote by remember(roomId) { mutableStateOf(true) }
    var loadError by remember(roomId) { mutableStateOf<String?>(null) }
    var resolvingEpochDay by remember(roomId) { mutableStateOf<Long?>(null) }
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
            val firstIdx = listState.firstVisibleItemIndex
            months.getOrNull(firstIdx)?.year ?: years.firstOrNull()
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
                days.isNotEmpty() -> append("已索引 ${days.size} 天 · 可点选历史日期")
                loadError != null -> append(loadError)
                else -> append("暂无历史聊天记录")
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val isDark = LocalChatColors.current.isDark
        DialogSystemBarAppearance(
            darkStatusBar = isDark,
            darkNavigationBar = isDark,
        )

        BackHandler(onBack = onDismiss)

        val pageBg = MiuixTheme.colorScheme.background
        val blurSupported = LocalBackdropBlurSupported.current
        val backdrop: LayerBackdrop? = if (blurSupported) {
            rememberLayerBackdrop {
                drawRect(pageBg)
                drawContent()
            }
        } else {
            null
        }

        val topInset = parentInsets.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()
        val bottomInset = parentInsets.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()
        val startInset = parentInsets.only(WindowInsetsSides.Start).asPaddingValues().calculateStartPadding(layoutDirection)
        val endInset = parentInsets.only(WindowInsetsSides.End).asPaddingValues().calculateEndPadding(layoutDirection)

        var headerHeightPx by remember { mutableIntStateOf(0) }
        val listTopPadding = if (headerHeightPx > 0) {
            with(density) { headerHeightPx.toDp() }
        } else {
            topInset + if (years.size > 1) 144.dp else 108.dp
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(pageBg),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(pageBg)
                    .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier),
            ) {
                if (isLoadingRemote && days.isEmpty() && isAuthoritative) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = listTopPadding, bottom = bottomInset + 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        MediaLoadingSpinner(
                            size = 34.dp,
                            strokeWidth = 2.5.dp,
                            showBackdrop = false,
                            ringColor = MiuixTheme.colorScheme.primary,
                            trackColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.2f),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "正在整理按日期索引…",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        reverseLayout = true,
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScrollbar(listState, reverseLayout = true),
                        contentPadding = PaddingValues(
                            start = startInset + 12.dp,
                            end = endInset + 12.dp,
                            top = listTopPadding + 8.dp,
                            bottom = bottomInset + 24.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        items(
                            items = months,
                            key = { it.key },
                            contentType = { "calendar_month" },
                        ) { month ->
                            AndroidCalendarMonthSection(
                                roomId = roomId,
                                month = month,
                                resolvingEpochDay = resolvingEpochDay,
                                onDayClick = { cell ->
                                    if (!cell.isClickable || resolvingEpochDay != null) return@AndroidCalendarMonthSection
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
                                                Toast.makeText(
                                                    context,
                                                    "${ChatDateFormatter.formatFullDate(cell.epochDay)} 暂无聊天记录",
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .onSizeChanged { size ->
                        if (size.height > 0 && size.height != headerHeightPx) {
                            headerHeightPx = size.height
                        }
                    },
            ) {
                CompactChatTopBar(
                    insets = parentInsets,
                    backdrop = backdrop,
                    edgeFadeColor = pageBg,
                    navigationIcon = {
                        BackButton(onClick = onDismiss, backdrop = backdrop)
                    },
                    actions = {
                        Box(
                            modifier = Modifier
                                .height(46.dp)
                                .glassPillSurface(shape = CircleShape, backdrop = backdrop)
                                .clip(CircleShape)
                                .clickable {
                                    scope.launch {
                                        listState.animateScrollToItem(0)
                                    }
                                }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "今天",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.primary,
                                maxLines = 1,
                            )
                        }
                    },
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp),
                    ) {
                        Text(
                            text = "按日期跳转",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = subtitleText,
                            fontSize = 11.5.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // 悬浮星期栏（周一 -> 周日）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = startInset + 12.dp, end = endInset + 12.dp)
                        .height(34.dp)
                        .glassPillSurface(
                            shape = CalendarWeekdayBarShape,
                            backdrop = backdrop,
                        )
                        .clip(CalendarWeekdayBarShape)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ChatDateFormatter.WEEKDAY_SHORT_LABELS.forEachIndexed { colIndex, label ->
                        val isWeekend = colIndex >= 5
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isWeekend) {
                                MiuixTheme.colorScheme.primary.copy(alpha = 0.85f)
                            } else {
                                MiuixTheme.colorScheme.onBackgroundVariant
                            },
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // 跨年快速切换年份胶囊栏
                if (years.size > 1) {
                    val yearScrollState = rememberScrollState()
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = startInset + 12.dp, end = endInset + 12.dp)
                            .horizontalScrollbar(yearScrollState, compact = true)
                            .horizontalScroll(yearScrollState),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        years.forEach { year ->
                            val selected = activeVisibleYear == year
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) {
                                            MiuixTheme.colorScheme.primary
                                        } else {
                                            MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.86f)
                                        },
                                    )
                                    .border(
                                        width = 0.6.dp,
                                        color = if (selected) {
                                            Color.Transparent
                                        } else {
                                            MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.5f)
                                        },
                                        shape = CircleShape,
                                    )
                                    .clickable {
                                        val idx = ChatCalendarPolicy.findMonthIndexForYear(months, year)
                                        if (idx >= 0) {
                                            scope.launch { listState.animateScrollToItem(idx) }
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = "${year}年",
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) {
                                        MiuixTheme.colorScheme.onPrimary
                                    } else {
                                        MiuixTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun AndroidCalendarMonthSection(
    roomId: Long,
    month: ChatCalendarMonthModel,
    resolvingEpochDay: Long?,
    onDayClick: (ChatCalendarDayCell) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = month.headerLabel,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                color = MiuixTheme.colorScheme.onBackground,
            )
            if (month.activeDayCount > 0) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${month.activeDayCount}天",
                    fontSize = 11.5.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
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
                            AndroidCalendarDayCellView(
                                roomId = roomId,
                                cell = cell,
                                isResolving = resolvingEpochDay == cell.epochDay,
                                onClick = { onDayClick(cell) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AndroidCalendarDayCellView(
    roomId: Long,
    cell: ChatCalendarDayCell,
    isResolving: Boolean,
    onClick: () -> Unit,
) {
    val primary = MiuixTheme.colorScheme.primary
    val onPrimary = MiuixTheme.colorScheme.onPrimary
    val onSurface = MiuixTheme.colorScheme.onSurface
    val summary = cell.summary
    val previewUrl = summary?.previewImageUrl?.takeIf { it.isNotBlank() }

    val focusRingModifier = if (cell.isFocused) {
        Modifier
            .border(2.dp, primary, CircleShape)
            .padding(3.dp)
    } else if (cell.isToday && cell.state != ChatCalendarDayState.ACTIVE_WITH_MEDIA) {
        Modifier.border(1.25.dp, primary.copy(alpha = 0.72f), CircleShape)
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .then(if (cell.isClickable) Modifier.clickable(onClick = onClick) else Modifier)
            .then(focusRingModifier),
        contentAlignment = Alignment.Center,
    ) {
        when (cell.state) {
            ChatCalendarDayState.ACTIVE_WITH_MEDIA -> {
                if (previewUrl != null) {
                    val context = LocalContext.current
                    val density = LocalDensity.current
                    val cellPx = resolvePhysicalDecodePx(44f, density.density)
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
                    val request = remember(context, cacheKey, roomId, previewMsgId, previewUrl, cellPx) {
                        ImageRequest.Builder(context)
                            .data(
                                CachedMediaImage(
                                    cacheKey = cacheKey,
                                    roomId = roomId,
                                    messageId = previewMsgId,
                                    category = MediaCacheCategory.PHOTOS,
                                    url = previewUrl,
                                    mimeType = "image/jpeg",
                                    preferThumbnail = true,
                                ),
                            )
                            .size(cellPx, cellPx)
                            .scale(Scale.FILL)
                            .precision(Precision.INEXACT)
                            .decoderFactory(ResilientStaticImageDecoder.Factory.SharedFactory)
                            .build()
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        AsyncImage(
                            model = request,
                            contentDescription = ChatDateFormatter.formatFullDate(cell.epochDay),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.34f)),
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
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            ChatCalendarDayState.ACTIVE_TEXT_ONLY -> {
                val fillBg = if (cell.isFocused) {
                    primary
                } else {
                    primary.copy(alpha = 0.13f)
                }
                val textColor = if (cell.isFocused) {
                    onPrimary
                } else if (cell.isToday) {
                    primary
                } else {
                    onSurface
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
                            fontSize = 15.sp,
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
                                    .background(primary.copy(alpha = 0.72f)),
                            )
                        }
                    }
                }
            }

            ChatCalendarDayState.FALLBACK_TAPPABLE -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(if (cell.isFocused) primary else Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isResolving) {
                        MediaLoadingSpinner(
                            size = 18.dp,
                            strokeWidth = 2.dp,
                            showBackdrop = false,
                            ringColor = primary,
                            trackColor = primary.copy(alpha = 0.25f),
                        )
                    } else {
                        Text(
                            text = cell.dayOfMonth.toString(),
                            fontSize = 15.sp,
                            fontWeight = if (cell.isToday || cell.isFocused) FontWeight.SemiBold else FontWeight.Normal,
                            color = when {
                                cell.isFocused -> onPrimary
                                cell.isToday -> primary
                                else -> onSurface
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
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal,
                    color = onSurface,
                    maxLines = 1,
                    modifier = Modifier.alpha(0.28f),
                )
            }
        }
    }
}
