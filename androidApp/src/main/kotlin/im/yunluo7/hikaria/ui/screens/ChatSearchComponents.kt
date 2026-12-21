// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.UserSearchMatcher
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.SearchTimeRange
import androidx.compose.ui.zIndex
import im.yunluo7.hikaria.ui.animation.DropletAdhesionPanelHost
import im.yunluo7.hikaria.ui.animation.dropletAnchorButton
import im.yunluo7.hikaria.ui.animation.rememberDropletAdhesionState
import im.yunluo7.hikaria.ui.components.BackButton
import im.yunluo7.hikaria.ui.components.ComposerGlassSurface
import im.yunluo7.hikaria.ui.components.edgeFadeBackground
import im.yunluo7.hikaria.ui.components.glassPillSurface
import im.yunluo7.hikaria.ui.components.horizontalScrollbar
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal fun filterLocalSearchMatches(
    messages: List<Message>,
    query: String,
    senderId: Long?,
    timeRange: SearchTimeRange,
    remarkByUserId: Map<Long, String> = emptyMap(),
    memberByUserId: Map<Long, GroupMember> = emptyMap(),
): List<Message> {
    val q = query.trim().lowercase()
    val hasLocalFilters = q.isNotEmpty() || timeRange != SearchTimeRange.ALL || senderId != null
    if (!hasLocalFilters) return emptyList()
    val (startTime, endTime) = timeRange.computeBounds()
    return messages.filter { msg ->
        val matchQ = q.isEmpty() ||
            msg.content.lowercase().contains(q) ||
            UserSearchMatcher.matchesSenderQuery(
                senderId = msg.senderId,
                senderName = msg.username,
                query = q,
                remarkByUserId = remarkByUserId,
                member = memberByUserId[msg.senderId],
                allowPinyin = false,
            )
        val matchSender = senderId == null || msg.senderId == senderId
        val matchStart = startTime == null || msg.time >= startTime
        val matchEnd = endTime == null || msg.time <= endTime
        matchQ && matchSender && matchStart && matchEnd
    }.asReversed()
}

internal fun resolveSearchMatches(
    showSearch: Boolean,
    allMessages: List<Message>,
    remoteResults: List<Message>?,
    query: String,
    senderId: Long?,
    timeRange: SearchTimeRange,
    remarkByUserId: Map<Long, String> = emptyMap(),
    memberByUserId: Map<Long, GroupMember> = emptyMap(),
): List<Message> {
    if (!showSearch) return emptyList()
    if (remoteResults != null) return remoteResults
    return filterLocalSearchMatches(
        messages = allMessages,
        query = query,
        senderId = senderId,
        timeRange = timeRange,
        remarkByUserId = remarkByUserId,
        memberByUserId = memberByUserId,
    )
}

internal fun formatSearchMatchCounter(
    currentIndex: Int,
    totalCount: Int,
    hasMore: Boolean,
    isSearching: Boolean,
    hasActiveFilter: Boolean,
): String {
    if (isSearching && totalCount == 0) return "搜索中…"
    if (!hasActiveFilter && totalCount == 0) return ""
    if (totalCount == 0) return "无结果"
    val clamped = currentIndex.coerceIn(0, totalCount - 1)
    return "${clamped + 1} / $totalCount${if (hasMore) "+" else ""}"
}

internal fun stepSearchMatchIndex(
    currentIndex: Int,
    totalCount: Int,
    stepOlder: Boolean,
): Int {
    if (totalCount <= 0) return 0
    return if (stepOlder) {
        (currentIndex + 1).coerceAtMost(totalCount - 1)
    } else {
        (currentIndex - 1).coerceAtLeast(0)
    }
}

private val CalendarSearchIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "CalendarSearch",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(4f, 9.5f)
            lineTo(19f, 9.5f)
            moveTo(8f, 3.5f)
            lineTo(8f, 6.5f)
            moveTo(15f, 3.5f)
            lineTo(15f, 6.5f)
            moveTo(11.5f, 19.5f)
            lineTo(6f, 19.5f)
            curveTo(4.9f, 19.5f, 4f, 18.6f, 4f, 17.5f)
            lineTo(4f, 7f)
            curveTo(4f, 5.9f, 4.9f, 5f, 6f, 5f)
            lineTo(17f, 5f)
            curveTo(18.1f, 5f, 19f, 5.9f, 19f, 7f)
            lineTo(19f, 12f)
        }
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(16.5f, 13.5f)
            arcTo(3f, 3f, 0f, isMoreThanHalf = true, isPositiveArc = true, 16.49f, 13.5f)
            moveTo(18.7f, 18.7f)
            lineTo(21f, 21f)
        }
    }.build()
}

private val PersonSearchIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "PersonSearch",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(10.5f, 4.5f)
            arcTo(3.2f, 3.2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 10.49f, 4.5f)
            moveTo(4f, 19.5f)
            curveTo(4f, 16.3f, 6.9f, 14.2f, 10.5f, 14.2f)
            curveTo(11.6f, 14.2f, 12.6f, 14.4f, 13.4f, 14.7f)
        }
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(16.5f, 13.5f)
            arcTo(3f, 3f, 0f, isMoreThanHalf = true, isPositiveArc = true, 16.49f, 13.5f)
            moveTo(18.7f, 18.7f)
            lineTo(21f, 21f)
        }
    }.build()
}

private val CloudSearchIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "CloudSearch",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(7.5f, 18.5f)
            lineTo(17f, 18.5f)
            curveTo(19.2f, 18.5f, 21f, 16.7f, 21f, 14.5f)
            curveTo(21f, 12.5f, 19.5f, 10.8f, 17.6f, 10.6f)
            curveTo(17f, 7.7f, 14.5f, 5.5f, 11.5f, 5.5f)
            curveTo(8.3f, 5.5f, 5.7f, 7.9f, 5.5f, 11f)
            curveTo(3.8f, 11.5f, 2.5f, 13.1f, 2.5f, 15f)
            curveTo(2.5f, 17f, 4.1f, 18.5f, 6.2f, 18.5f)
            close()
        }
    }.build()
}

private val ChevronUpIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ChevronUp",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.1f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(6.5f, 14.5f)
            lineTo(12f, 9f)
            lineTo(17.5f, 14.5f)
        }
    }.build()
}

private val ChevronDownIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ChevronDown",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.1f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(6.5f, 9.5f)
            lineTo(12f, 15f)
            lineTo(17.5f, 9.5f)
        }
    }.build()
}

private val SearchTimeRangeBarShape = RoundedCornerShape(22.dp)
private val SearchKeyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)

@Composable
internal fun ChatSearchTopBar(
    insets: WindowInsets,
    backdrop: LayerBackdrop?,
    query: String,
    onQueryChange: (String) -> Unit,
    focusRequester: FocusRequester,
    selectedSenderLabel: String?,
    selectedTimeRangeLabel: String?,
    hasAnyFilter: Boolean,
    onClearSender: () -> Unit,
    onClearTimeRange: () -> Unit,
    onClearAll: () -> Unit,
    onSubmitSearch: () -> Unit,
    onExitSearch: () -> Unit,
    modifier: Modifier = Modifier,
    edgeFadeBackdrop: LayerBackdrop? = null,
    edgeFadeColor: Color = MiuixTheme.colorScheme.background,
) {
    val pillShape = CircleShape
    val body1 = MiuixTheme.textStyles.body1
    val onSurface = MiuixTheme.colorScheme.onSurface
    val primary = MiuixTheme.colorScheme.primary
    val searchTextStyle = remember(body1, onSurface) {
        body1.copy(fontSize = 16.sp, color = onSurface)
    }
    val cursorBrush = remember(primary) { SolidColor(primary) }
    val keyboardActions = remember(onSubmitSearch) {
        KeyboardActions(onSearch = { onSubmitSearch() })
    }
    Box(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .edgeFadeBackground(
                    wallpaperBackdrop = edgeFadeBackdrop,
                    edgeColor = edgeFadeColor,
                    fromTop = true,
                ),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(insets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackButton(onClick = onExitSearch, backdrop = backdrop)

            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .glassPillSurface(
                        shape = pillShape,
                        backdrop = backdrop,
                    )
                    .clip(pillShape)
                    .padding(start = 14.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (selectedSenderLabel != null) {
                    SearchFilterTagChip(
                        text = "来自: $selectedSenderLabel",
                        onClick = onClearSender,
                    )
                }
                if (selectedTimeRangeLabel != null) {
                    SearchFilterTagChip(
                        text = selectedTimeRangeLabel,
                        onClick = onClearTimeRange,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = searchTextStyle,
                    cursorBrush = cursorBrush,
                    keyboardOptions = SearchKeyboardOptions,
                    keyboardActions = keyboardActions,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text(
                                text = "搜索",
                                fontSize = 16.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    },
                )
                if (hasAnyFilter) {
                    IconButton(
                        onClick = onClearAll,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Close,
                            contentDescription = "清除",
                            tint = MiuixTheme.colorScheme.onBackgroundVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchFilterTagChip(
    text: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 104.dp),
        )
        Icon(
            imageVector = MiuixIcons.Close,
            contentDescription = "移除筛选",
            tint = MiuixTheme.colorScheme.primary,
            modifier = Modifier.size(12.dp),
        )
    }
}

@Composable
internal fun ChatSearchBottomBar(
    backdrop: LayerBackdrop?,
    isGroup: Boolean,
    selectedTimeRange: SearchTimeRange,
    showTimeRangeBar: Boolean,
    onToggleTimeRangeBar: () -> Unit,
    onSelectTimeRange: (SearchTimeRange) -> Unit,
    hasSenderFilter: Boolean,
    onOpenSenderPicker: () -> Unit,
    isRemoteActive: Boolean,
    isSearchingRemote: Boolean,
    onTriggerRemoteSearch: () -> Unit,
    counterText: String,
    canToggleListMode: Boolean,
    isListMode: Boolean,
    onToggleListMode: () -> Unit,
    showQuickCloudAction: Boolean,
    resetKey: Any? = Unit,
    modifier: Modifier = Modifier,
) {
    val pillShape = CircleShape
    val primary = MiuixTheme.colorScheme.primary
    val inactiveTint = MiuixTheme.colorScheme.onBackgroundVariant

    val timeRangeDropletState = rememberDropletAdhesionState(
        targetOpen = showTimeRangeBar,
        resetKey = resetKey,
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DropletAdhesionPanelHost(
            state = timeRangeDropletState,
            anchorPivotX = 0.08f,
            panelCornerRadius = 22.dp,
            anchorBelowGap = 8.dp,
            shadowBleed = 16.dp,
            modifier = Modifier
                .fillMaxWidth()
                .zIndex(2f),
        ) {
            val rangeScrollState = rememberScrollState()
            ComposerGlassSurface(
                shape = SearchTimeRangeBarShape,
                backdrop = backdrop,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScrollbar(rangeScrollState, compact = true)
                        .horizontalScroll(rangeScrollState)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SearchTimeRange.entries.forEach { range ->
                        val active = range == selectedTimeRange
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (active) primary else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                                )
                                .clickable { onSelectTimeRange(range) }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = range.label,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (active) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .glassPillSurface(
                    shape = pillShape,
                    backdrop = backdrop,
                )
                .clip(pillShape)
                .padding(start = 6.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val timeActive = selectedTimeRange != SearchTimeRange.ALL || showTimeRangeBar
            IconButton(
                onClick = onToggleTimeRangeBar,
                modifier = Modifier
                    .size(38.dp)
                    .dropletAnchorButton(timeRangeDropletState),
            ) {
                Icon(
                    imageVector = CalendarSearchIcon,
                    contentDescription = "按时间筛选",
                    tint = if (timeActive) primary else inactiveTint,
                    modifier = Modifier.size(21.dp),
                )
            }

            if (isGroup) {
                IconButton(
                    onClick = onOpenSenderPicker,
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = PersonSearchIcon,
                        contentDescription = "按成员筛选",
                        tint = if (hasSenderFilter) primary else inactiveTint,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }

            IconButton(
                onClick = onTriggerRemoteSearch,
                enabled = !isSearchingRemote,
                modifier = Modifier.size(38.dp),
            ) {
                Icon(
                    imageVector = CloudSearchIcon,
                    contentDescription = "云端历史搜索",
                    tint = if (isRemoteActive || isSearchingRemote) primary else inactiveTint,
                    modifier = Modifier.size(21.dp),
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            val isStatusCounter = counterText == "搜索中…" || counterText == "无结果"
            Text(
                text = counterText,
                fontSize = 14.sp,
                fontWeight = if (!isStatusCounter && counterText.isNotEmpty()) FontWeight.Medium else FontWeight.Normal,
                color = if (!isStatusCounter && counterText.isNotEmpty()) primary else inactiveTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            when {
                canToggleListMode -> {
                    Text(
                        text = if (isListMode) "在聊天中查看" else "以列表显示",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = primary,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onToggleListMode)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
                showQuickCloudAction -> {
                    Text(
                        text = if (isSearchingRemote) "搜索中…" else "云端搜索",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = primary,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(enabled = !isSearchingRemote, onClick = onTriggerRemoteSearch)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun SearchMatchNavButtons(
    backdrop: LayerBackdrop?,
    canStepOlder: Boolean,
    canStepNewer: Boolean,
    isLoadingMore: Boolean,
    onStepOlder: () -> Unit,
    onStepNewer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SearchNavCircleButton(
            backdrop = backdrop,
            icon = ChevronUpIcon,
            contentDescription = "上一条匹配（更早）",
            enabled = canStepOlder && !isLoadingMore,
            onClick = onStepOlder,
        )
        SearchNavCircleButton(
            backdrop = backdrop,
            icon = ChevronDownIcon,
            contentDescription = "下一条匹配（更新）",
            enabled = canStepNewer,
            onClick = onStepNewer,
        )
    }
}

@Composable
private fun SearchNavCircleButton(
    backdrop: LayerBackdrop?,
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .alpha(if (enabled) 1f else 0.42f)
            .glassPillSurface(
                shape = CircleShape,
                backdrop = backdrop,
            )
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = MiuixTheme.colorScheme.onSurface,
            modifier = Modifier.size(20.dp),
        )
    }
}
