// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.model.ScheduledMediaKind
import im.yunluo7.hikaria.model.ScheduledMessageFormatter
import im.yunluo7.hikaria.model.ScheduledMessageItem
import im.yunluo7.hikaria.model.ScheduledMessageStatus
import im.yunluo7.hikaria.ui.dialogs.DesktopModalDialog
import im.yunluo7.hikaria.ui.liquid.GlassPanel
import im.yunluo7.hikaria.ui.liquid.GlassPanelRole
import im.yunluo7.hikaria.ui.theme.LocalLiuliFontFamily
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Edit
import top.yukonga.miuix.kmp.icon.extended.Recent
import top.yukonga.miuix.kmp.icon.extended.Send
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale

private val DesktopScheduledBannerShape = RoundedCornerShape(14.dp)
private val DesktopScheduledChipShape = RoundedCornerShape(9.dp)
private val DesktopScheduledActionShape = RoundedCornerShape(8.dp)
private val DesktopScheduledErrorRed = Color(0xFFEF4444)

@Composable
fun DesktopScheduledMessagesTopBanner(
    roomId: Long,
    items: List<ScheduledMessageItem>,
    onSendNow: (ScheduledMessageItem) -> Unit,
    onEdit: (ScheduledMessageItem) -> Unit,
    onCancel: (ScheduledMessageItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return

    val liuli = LocalLiuliPalette.current
    var expanded by remember(roomId) { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(items) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(15_000L)
        }
    }

    val first = items.first()
    val failedCount = items.count { it.status == ScheduledMessageStatus.FAILED }
    val hasFailed = failedCount > 0
    val accent = if (hasFailed) DesktopScheduledErrorRed else liuli.brand
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = tween(180),
        label = "desktop_scheduled_chevron",
    )

    val titleText = when {
        items.size == 1 && first.status == ScheduledMessageStatus.FAILED ->
            "定时发送失败 · ${ScheduledMessageFormatter.formatScheduledTime(first.scheduledAt, nowMs)}"
        items.size == 1 && first.status == ScheduledMessageStatus.SENDING ->
            "正在发送定时消息…"
        items.size == 1 ->
            "定时发送 · ${ScheduledMessageFormatter.formatScheduledTime(first.scheduledAt, nowMs)}"
        hasFailed ->
            "${items.size} 条定时消息 · $failedCount 条失败"
        else ->
            "${items.size} 条定时消息 · 最近 ${ScheduledMessageFormatter.formatScheduledTime(first.scheduledAt, nowMs)}"
    }
    val previewText = ScheduledMessageFormatter.formatPreviewText(first)
    val badgeText = when {
        hasFailed && items.size == 1 -> "失败"
        first.status == ScheduledMessageStatus.SENDING -> "发送中"
        else -> ScheduledMessageFormatter.formatCountdown(first.scheduledAt, nowMs)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        GlassPanel(
            role = GlassPanelRole.CAPSULE,
            elevated = true,
            shape = DesktopScheduledBannerShape,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable { expanded = !expanded }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Recent,
                            contentDescription = "定时消息",
                            tint = accent,
                            modifier = Modifier.size(15.dp),
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = titleText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (hasFailed) DesktopScheduledErrorRed else liuli.onGlass,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(accent.copy(alpha = 0.14f))
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = badgeText,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = accent,
                                    maxLines = 1,
                                )
                            }
                        }
                        Text(
                            text = previewText,
                            fontSize = 11.5.sp,
                            color = liuli.onGlassSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (!expanded && items.size == 1 && first.status != ScheduledMessageStatus.SENDING) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DesktopScheduledQuickAction(
                                icon = MiuixIcons.Send,
                                label = "立即发",
                                tint = liuli.brand,
                                enabled = true,
                                onClick = { onSendNow(first) },
                            )
                            DesktopScheduledQuickAction(
                                icon = MiuixIcons.Edit,
                                label = "修改",
                                tint = liuli.onGlass,
                                enabled = true,
                                onClick = { onEdit(first) },
                            )
                            DesktopScheduledQuickAction(
                                icon = MiuixIcons.Delete,
                                label = "取消",
                                tint = DesktopScheduledErrorRed,
                                enabled = true,
                                onClick = { onCancel(first) },
                            )
                        }
                    }

                    Icon(
                        imageVector = MiuixIcons.ChevronForward,
                        contentDescription = if (expanded) "收起定时消息" else "展开定时消息",
                        tint = liuli.onGlassSecondary,
                        modifier = Modifier
                            .size(14.dp)
                            .graphicsLayer { rotationZ = chevronRotation },
                    )
                }

                AnimatedVisibility(
                    visible = expanded,
                    enter = expandVertically(animationSpec = tween(200)) + fadeIn(animationSpec = tween(160)),
                    exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(animationSpec = tween(120)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.8.dp)
                                .background(liuli.hairline),
                        )
                        items.forEachIndexed { idx, item ->
                            if (idx > 0) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp)
                                        .height(0.6.dp)
                                        .background(liuli.hairline),
                                )
                            }
                            DesktopScheduledExpandedRow(
                                item = item,
                                nowMs = nowMs,
                                onSendNow = { onSendNow(item) },
                                onEdit = { onEdit(item) },
                                onCancel = { onCancel(item) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopScheduledExpandedRow(
    item: ScheduledMessageItem,
    nowMs: Long,
    onSendNow: () -> Unit,
    onEdit: () -> Unit,
    onCancel: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val isFailed = item.status == ScheduledMessageStatus.FAILED
    val isSending = item.status == ScheduledMessageStatus.SENDING
    val accent = if (isFailed) DesktopScheduledErrorRed else liuli.brand
    val timeLabel = ScheduledMessageFormatter.formatScheduledTime(item.scheduledAt, nowMs)
    val statusLabel = when (item.status) {
        ScheduledMessageStatus.SENDING -> "发送中…"
        ScheduledMessageStatus.FAILED -> "发送失败"
        ScheduledMessageStatus.PENDING -> ScheduledMessageFormatter.formatCountdown(item.scheduledAt, nowMs)
    }
    val errText = item.lastError

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = timeLabel,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                maxLines = 1,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(accent.copy(alpha = 0.13f))
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            ) {
                Text(
                    text = statusLabel,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = accent,
                    maxLines = 1,
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DesktopScheduledQuickAction(
                    icon = MiuixIcons.Send,
                    label = "立即发送",
                    tint = liuli.brand,
                    enabled = !isSending,
                    onClick = onSendNow,
                )
                DesktopScheduledQuickAction(
                    icon = MiuixIcons.Edit,
                    label = "修改",
                    tint = liuli.onGlass,
                    enabled = !isSending,
                    onClick = onEdit,
                )
                DesktopScheduledQuickAction(
                    icon = MiuixIcons.Delete,
                    label = "取消",
                    tint = DesktopScheduledErrorRed,
                    enabled = !isSending,
                    onClick = onCancel,
                )
            }
        }

        Text(
            text = ScheduledMessageFormatter.formatPreviewText(item),
            fontSize = 12.5.sp,
            color = liuli.onGlass,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )

        if (isFailed && !errText.isNullOrBlank()) {
            Text(
                text = "原因：$errText",
                fontSize = 11.sp,
                color = DesktopScheduledErrorRed,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DesktopScheduledQuickAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(DesktopScheduledActionShape)
            .background(tint.copy(alpha = if (enabled) 0.11f else 0.05f))
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) tint else tint.copy(alpha = 0.4f),
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = if (enabled) tint else tint.copy(alpha = 0.4f),
            maxLines = 1,
        )
    }
}

@Composable
fun DesktopScheduleSendDialog(
    title: String = "定时发送",
    confirmLabel: String = "定时发送",
    previewText: String? = null,
    initialScheduledAtMs: Long = ScheduledMessageFormatter.defaultInitialScheduledAt(),
    editableContent: String? = null,
    allowEmptyContent: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (scheduledAtMs: Long, editedContent: String?) -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val fontFamily = LocalLiuliFontFamily.current
    val zone = remember { ZoneId.systemDefault() }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(10_000L)
        }
    }

    val initialZdt = remember(initialScheduledAtMs) {
        val safeInit = maxOf(initialScheduledAtMs, System.currentTimeMillis() + 60_000L)
        Instant.ofEpochMilli(safeInit).atZone(zone)
    }
    var selectedDate by remember(initialScheduledAtMs) { mutableStateOf(initialZdt.toLocalDate()) }
    var selectedHour by remember(initialScheduledAtMs) { mutableIntStateOf(initialZdt.hour) }
    var selectedMinute by remember(initialScheduledAtMs) { mutableIntStateOf(initialZdt.minute) }
    var showMonthCalendar by remember { mutableStateOf(false) }
    var calendarMonth by remember(initialScheduledAtMs) { mutableStateOf(YearMonth.from(initialZdt.toLocalDate())) }
    var contentText by remember(editableContent) { mutableStateOf(editableContent ?: "") }

    val today = remember(nowMs) { Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate() }
    val presets = remember(nowMs / 60_000L) { ScheduledMessageFormatter.buildQuickPresets(nowMs, zone) }
    val selectedEpochMs = remember(selectedDate, selectedHour, selectedMinute) {
        LocalDateTime.of(selectedDate, LocalTime.of(selectedHour, selectedMinute))
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
    }
    val validationError = remember(selectedEpochMs, nowMs, editableContent, contentText, allowEmptyContent) {
        ScheduledMessageFormatter.validateScheduledAt(selectedEpochMs, nowMs)
            ?: if (editableContent != null && !allowEmptyContent && contentText.trim().isEmpty()) {
                "消息内容不能为空"
            } else {
                null
            }
    }
    val isValid = validationError == null

    fun applyEpochMs(epochMs: Long) {
        val zdt = Instant.ofEpochMilli(epochMs).atZone(zone)
        selectedDate = zdt.toLocalDate()
        selectedHour = zdt.hour
        selectedMinute = zdt.minute
        calendarMonth = YearMonth.from(zdt.toLocalDate())
    }

    DesktopModalDialog(
        title = title,
        subtitle = "由 Bifröst 服务端保存并准时发出，客户端离线亦可正常发送",
        onDismiss = onDismiss,
        width = 450.dp,
        maxHeight = 680.dp,
        footer = {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(liuli.hoverOverlay)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "取消",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = liuli.onGlass,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isValid) liuli.brand else liuli.brand.copy(alpha = 0.35f))
                    .then(if (isValid) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                    .clickable(enabled = isValid) {
                        onConfirm(selectedEpochMs, if (editableContent != null) contentText else null)
                    }
                    .padding(horizontal = 18.dp, vertical = 8.dp),
            ) {
                Text(
                    text = confirmLabel,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = liuli.onBrand,
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!previewText.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(liuli.hoverOverlay)
                        .border(0.6.dp, liuli.hairline, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = previewText,
                        fontSize = 12.5.sp,
                        color = liuli.onGlass,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (editableContent != null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "消息内容",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = liuli.onGlassSecondary,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp, max = 120.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(liuli.hoverOverlay)
                            .border(0.8.dp, liuli.hairline, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        BasicTextField(
                            value = contentText,
                            onValueChange = { contentText = it },
                            textStyle = TextStyle(
                                color = liuli.onGlass,
                                fontSize = 13.5.sp,
                                fontFamily = fontFamily,
                            ),
                            cursorBrush = SolidColor(liuli.brand),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // Quick presets
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "快捷时间",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = liuli.onGlassSecondary,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    presets.forEach { preset ->
                        val isSelected = kotlin.math.abs(selectedEpochMs - preset.scheduledAtMs) < 30_000L
                        Box(
                            modifier = Modifier
                                .clip(DesktopScheduledChipShape)
                                .background(
                                    if (isSelected) liuli.brand.copy(alpha = 0.16f)
                                    else liuli.hoverOverlay,
                                )
                                .border(
                                    0.8.dp,
                                    if (isSelected) liuli.brand else liuli.hairline,
                                    DesktopScheduledChipShape,
                                )
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable { applyEpochMs(preset.scheduledAtMs) }
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = preset.label,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) liuli.brand else liuli.onGlass,
                            )
                        }
                    }
                }
            }

            // Date & time selectors
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "日期与时间",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = liuli.onGlassSecondary,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val canPrevDay = selectedDate.isAfter(today)
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(liuli.hoverOverlay)
                            .then(if (canPrevDay) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                            .clickable(enabled = canPrevDay) {
                                val next = selectedDate.minusDays(1)
                                selectedDate = next
                                calendarMonth = YearMonth.from(next)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = MiuixIcons.ChevronBackward,
                            contentDescription = "前一天",
                            tint = if (canPrevDay) liuli.onGlass else liuli.onGlassSecondary.copy(alpha = 0.35f),
                            modifier = Modifier.size(15.dp),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(
                                if (showMonthCalendar) liuli.brand.copy(alpha = 0.14f)
                                else liuli.hoverOverlay,
                            )
                            .border(
                                0.8.dp,
                                if (showMonthCalendar) liuli.brand else liuli.hairline,
                                RoundedCornerShape(9.dp),
                            )
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { showMonthCalendar = !showMonthCalendar },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${ScheduledMessageFormatter.formatDateLabel(selectedDate, today)} · $selectedDate",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (showMonthCalendar) liuli.brand else liuli.onGlass,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(liuli.hoverOverlay)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable {
                                val next = selectedDate.plusDays(1)
                                selectedDate = next
                                calendarMonth = YearMonth.from(next)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = MiuixIcons.ChevronForward,
                            contentDescription = "后一天",
                            tint = liuli.onGlass,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }

                AnimatedVisibility(visible = showMonthCalendar) {
                    DesktopInlineMonthCalendar(
                        month = calendarMonth,
                        selectedDate = selectedDate,
                        minDate = today,
                        onChangeMonth = { calendarMonth = it },
                        onSelectDate = { d ->
                            selectedDate = d
                            showMonthCalendar = false
                        },
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DesktopTimeNumberStepper(
                        label = "小时",
                        value = selectedHour,
                        onDecrement = { selectedHour = (selectedHour + 23) % 24 },
                        onIncrement = { selectedHour = (selectedHour + 1) % 24 },
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = ":",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = liuli.onGlassSecondary,
                    )
                    DesktopTimeNumberStepper(
                        label = "分钟",
                        value = selectedMinute,
                        onDecrement = { selectedMinute = (selectedMinute + 59) % 60 },
                        onIncrement = { selectedMinute = (selectedMinute + 1) % 60 },
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(0, 15, 30, 45).forEach { minVal ->
                        val active = selectedMinute == minVal
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (active) liuli.brand.copy(alpha = 0.16f) else liuli.hoverOverlay,
                                )
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable { selectedMinute = minVal }
                                .padding(vertical = 5.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = String.format(Locale.US, ":%02d", minVal),
                                fontSize = 11.5.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (active) liuli.brand else liuli.onGlassSecondary,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(liuli.hoverOverlay)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { applyEpochMs(selectedEpochMs + 5L * 60_000L) }
                            .padding(vertical = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "+5分",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = liuli.onGlass,
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (isValid) liuli.brand.copy(alpha = 0.10f)
                        else DesktopScheduledErrorRed.copy(alpha = 0.10f),
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    text = validationError
                        ?: "将于 ${ScheduledMessageFormatter.formatScheduledTime(selectedEpochMs, nowMs, zone)} 发送（${ScheduledMessageFormatter.formatCountdown(selectedEpochMs, nowMs)}）",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isValid) liuli.brand else DesktopScheduledErrorRed,
                )
            }
        }
    }
}

@Composable
private fun DesktopTimeNumberStepper(
    label: String,
    value: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(liuli.hoverOverlay)
            .border(0.6.dp, liuli.hairline, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            fontSize = 10.5.sp,
            color = liuli.onGlassSecondary,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(liuli.onGlass.copy(alpha = 0.08f))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(onClick = onDecrement),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "−",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = liuli.onGlass,
                )
            }
            Text(
                text = String.format(Locale.US, "%02d", value),
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                color = liuli.onGlass,
            )
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(liuli.onGlass.copy(alpha = 0.08f))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(onClick = onIncrement),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = liuli.onGlass,
                )
            }
        }
    }
}

@Composable
private fun DesktopInlineMonthCalendar(
    month: YearMonth,
    selectedDate: LocalDate,
    minDate: LocalDate,
    onChangeMonth: (YearMonth) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val firstDay = month.atDay(1)
    val leadingBlanks = firstDay.dayOfWeek.value - 1
    val totalDays = month.lengthOfMonth()
    val totalCells = ((leadingBlanks + totalDays + 6) / 7) * 7
    val canPrevMonth = month.isAfter(YearMonth.from(minDate))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(liuli.hoverOverlay)
            .border(0.6.dp, liuli.hairline, RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .then(if (canPrevMonth) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                    .clickable(enabled = canPrevMonth) { onChangeMonth(month.minusMonths(1)) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.ChevronBackward,
                    contentDescription = "上个月",
                    tint = if (canPrevMonth) liuli.onGlass else liuli.onGlassSecondary.copy(alpha = 0.3f),
                    modifier = Modifier.size(13.dp),
                )
            }
            Text(
                text = "${month.year}年${month.monthValue}月",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = liuli.onGlass,
            )
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { onChangeMonth(month.plusMonths(1)) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.ChevronForward,
                    contentDescription = "下个月",
                    tint = liuli.onGlass,
                    modifier = Modifier.size(13.dp),
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("一", "二", "三", "四", "五", "六", "日").forEach { w ->
                Text(
                    text = w,
                    fontSize = 11.sp,
                    color = liuli.onGlassSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        for (rowStart in 0 until totalCells step 7) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (col in 0 until 7) {
                    val dayNum = rowStart + col - leadingBlanks + 1
                    if (dayNum < 1 || dayNum > totalDays) {
                        Spacer(modifier = Modifier.weight(1f).height(28.dp))
                    } else {
                        val date = month.atDay(dayNum)
                        val enabled = !date.isBefore(minDate)
                        val isSelected = date == selectedDate
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(28.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) liuli.brand else Color.Transparent)
                                .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                                .clickable(enabled = enabled) { onSelectDate(date) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = dayNum.toString(),
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = when {
                                    isSelected -> liuli.onBrand
                                    !enabled -> liuli.onGlassSecondary.copy(alpha = 0.35f)
                                    else -> liuli.onGlass
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun isDesktopScheduledItemTextEditable(item: ScheduledMessageItem): Boolean {
    val kind = item.mediaSummary?.kind ?: return true
    return kind == ScheduledMediaKind.IMAGE || kind == ScheduledMediaKind.MIXED
}
