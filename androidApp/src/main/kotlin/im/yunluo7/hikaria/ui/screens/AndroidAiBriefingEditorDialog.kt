// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.ai.AiBriefingLookbackMode
import im.yunluo7.hikaria.ai.AiBriefingSchedulePolicy
import im.yunluo7.hikaria.ai.AiBriefingScopeMode
import im.yunluo7.hikaria.ai.AiBriefingTask
import im.yunluo7.hikaria.ai.AiSummaryDetailLevel
import im.yunluo7.hikaria.ai.DEFAULT_AI_BRIEFING_PRESETS
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.ui.components.GlassCard
import im.yunluo7.hikaria.ui.components.GlassSwitch
import im.yunluo7.hikaria.ui.components.resolveCenteredDialogMaxHeightDp
import im.yunluo7.hikaria.ui.components.resolveCenteredDialogWidthDp
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AndroidAiBriefingEditorDialog(
    store: AppStore,
    initialTask: AiBriefingTask?,
    onDismiss: () -> Unit,
) {
    val configuration = LocalConfiguration.current
    val isEditing = initialTask != null
    val seed = initialTask ?: AiBriefingTask(
        id = "",
        assistantId = store.aiAssistantProfile.assistantId,
        title = "AI 早报",
        enabled = true,
        hour = 8,
        minute = 30,
        daysOfWeek = emptyList(),
        scopeMode = AiBriefingScopeMode.UNMUTED_ROOMS,
        lookbackMode = AiBriefingLookbackMode.SINCE_LAST,
        detailLevel = AiSummaryDetailLevel.CONCISE,
        customFocus = "",
        skipWhenQuiet = true,
        catchUpHours = 6,
    )

    var title by remember(seed.id) { mutableStateOf(seed.title) }
    var hour by remember(seed.id) { mutableIntStateOf(seed.hour.coerceIn(0, 23)) }
    var minute by remember(seed.id) { mutableIntStateOf(seed.minute.coerceIn(0, 59)) }
    var hourInput by remember(seed.id) { mutableStateOf(String.format(Locale.US, "%02d", seed.hour.coerceIn(0, 23))) }
    var minuteInput by remember(seed.id) { mutableStateOf(String.format(Locale.US, "%02d", seed.minute.coerceIn(0, 59))) }
    var daysOfWeek by remember(seed.id) { mutableStateOf(seed.daysOfWeek) }
    var scopeMode by remember(seed.id) { mutableStateOf(seed.scopeMode) }
    var selectedRoomIds by remember(seed.id) { mutableStateOf(seed.roomIds.toSet()) }
    var roomFilter by remember { mutableStateOf("") }
    var lookbackMode by remember(seed.id) { mutableStateOf(seed.lookbackMode) }
    var detailLevel by remember(seed.id) { mutableStateOf(seed.detailLevel) }
    var customFocus by remember(seed.id) { mutableStateOf(seed.customFocus) }
    var skipWhenQuiet by remember(seed.id) { mutableStateOf(seed.skipWhenQuiet) }
    var catchUpHours by remember(seed.id) { mutableIntStateOf(seed.catchUpHours) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val excludedSet = store.aiAssistantProfile.excludedRoomIds.toSet()
    val candidateRooms = remember(store.rooms, excludedSet) {
        store.rooms.filter { !AiAssistantIds.isAiAssistantRoom(it.roomId) && it.roomId !in excludedSet }
    }

    fun applyHour(h: Int) {
        val clamped = ((h % 24) + 24) % 24
        hour = clamped
        hourInput = String.format(Locale.US, "%02d", clamped)
    }

    fun applyMinute(m: Int) {
        val clamped = ((m % 60) + 60) % 60
        minute = clamped
        minuteInput = String.format(Locale.US, "%02d", clamped)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(contentAlignment = Alignment.Center) {
            val availableWidth = if (constraints.hasBoundedWidth) maxWidth.value else configuration.screenWidthDp.toFloat()
            val availableHeight = if (constraints.hasBoundedHeight) maxHeight.value else configuration.screenHeightDp.toFloat()
            val cardWidth = resolveCenteredDialogWidthDp(availableWidth).dp
            val cardMaxHeight = resolveCenteredDialogMaxHeightDp(availableHeight).dp

            GlassCard(
                modifier = Modifier
                    .width(cardWidth)
                    .heightIn(max = cardMaxHeight),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = if (isEditing) "编辑定时 AI 简报" else "新建定时 AI 简报",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MiuixTheme.colorScheme.onSurface,
                    )

                    if (!isEditing) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            DEFAULT_AI_BRIEFING_PRESETS.forEach { preset ->
                                AndroidBriefingChip(
                                    text = "${preset.title} ${String.format(Locale.US, "%02d:%02d", preset.hour, preset.minute)}",
                                    selected = false,
                                ) {
                                    title = preset.title
                                    applyHour(preset.hour)
                                    applyMinute(preset.minute)
                                    daysOfWeek = preset.daysOfWeek
                                    lookbackMode = preset.lookbackMode
                                    detailLevel = preset.detailLevel
                                    customFocus = preset.customFocus
                                }
                            }
                        }
                    }

                    TextField(
                        value = title,
                        onValueChange = { title = it },
                        label = "简报名称（如 AI 早报 / 晚报）",
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // 时间设置
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "触发时间：${String.format(Locale.US, "%02d:%02d", hour, minute)}（${AiBriefingSchedulePolicy.formatDaysSummary(daysOfWeek)}）",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.primary,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            AndroidBriefingChip("-", false) { applyHour(hour - 1) }
                            TextField(
                                value = hourInput,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(2)
                                    hourInput = digits
                                    digits.toIntOrNull()?.takeIf { it in 0..23 }?.let { hour = it }
                                },
                                singleLine = true,
                                modifier = Modifier.width(64.dp),
                            )
                            AndroidBriefingChip("+", false) { applyHour(hour + 1) }
                            Text(":", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onSurface)
                            AndroidBriefingChip("-", false) { applyMinute(minute - 5) }
                            TextField(
                                value = minuteInput,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(2)
                                    minuteInput = digits
                                    digits.toIntOrNull()?.takeIf { it in 0..59 }?.let { minute = it }
                                },
                                singleLine = true,
                                modifier = Modifier.width(64.dp),
                            )
                            AndroidBriefingChip("+", false) { applyMinute(minute + 5) }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            AndroidBriefingChip("每天", daysOfWeek.isEmpty() || daysOfWeek.size == 7) { daysOfWeek = emptyList() }
                            AndroidBriefingChip("工作日", daysOfWeek == listOf(1, 2, 3, 4, 5)) { daysOfWeek = listOf(1, 2, 3, 4, 5) }
                            AndroidBriefingChip("周末", daysOfWeek == listOf(6, 7)) { daysOfWeek = listOf(6, 7) }
                            (1..7).forEach { day ->
                                AndroidBriefingChip(
                                    AiBriefingSchedulePolicy.weekdayShortLabel(day),
                                    daysOfWeek.isNotEmpty() && day in daysOfWeek,
                                ) {
                                    val next = if (daysOfWeek.isEmpty()) setOf(day) else daysOfWeek.toSet().let { s ->
                                        if (day in s) s - day else s + day
                                    }
                                    daysOfWeek = if (next.size == 7) emptyList() else next.sorted()
                                }
                            }
                        }
                    }

                    // 覆盖聊天范围
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("覆盖聊天范围", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            AiBriefingScopeMode.entries.forEach { mode ->
                                AndroidBriefingChip(mode.label, scopeMode == mode) {
                                    scopeMode = mode
                                    validationError = null
                                }
                            }
                        }
                        if (scopeMode == AiBriefingScopeMode.SELECTED_ROOMS) {
                            TextField(
                                value = roomFilter,
                                onValueChange = { roomFilter = it },
                                label = "筛选群聊/好友（已选 ${selectedRoomIds.size} 个）",
                                useLabelAsPlaceholder = true,
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            val filtered = remember(candidateRooms, roomFilter) {
                                val q = roomFilter.trim().lowercase(Locale.ROOT)
                                candidateRooms.filter { q.isEmpty() || it.roomName.lowercase(Locale.ROOT).contains(q) }.take(24)
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                filtered.forEach { r ->
                                    val picked = r.roomId in selectedRoomIds
                                    AndroidBriefingChip(
                                        text = (if (picked) "✓ " else "") + r.roomName.take(12),
                                        selected = picked,
                                    ) {
                                        selectedRoomIds = if (picked) selectedRoomIds - r.roomId else selectedRoomIds + r.roomId
                                        validationError = null
                                    }
                                }
                            }
                        }
                    }

                    // 回溯窗口 & 风格
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("回溯窗口与风格", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            AiBriefingLookbackMode.entries.forEach { mode ->
                                AndroidBriefingChip(mode.label, lookbackMode == mode) { lookbackMode = mode }
                            }
                            AndroidBriefingChip("精简", detailLevel == AiSummaryDetailLevel.CONCISE) {
                                detailLevel = AiSummaryDetailLevel.CONCISE
                            }
                            AndroidBriefingChip("详细", detailLevel == AiSummaryDetailLevel.DETAILED) {
                                detailLevel = AiSummaryDetailLevel.DETAILED
                            }
                        }
                        TextField(
                            value = customFocus,
                            onValueChange = { customFocus = it },
                            label = "可选自定义关注点",
                            useLabelAsPlaceholder = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("无新消息时静默跳过", fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurface)
                            GlassSwitch(checked = skipWhenQuiet, onCheckedChange = { skipWhenQuiet = it })
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf(0 to "不补发", 3 to "3h补发", 6 to "6h补发", 12 to "12h补发", 24 to "24h补发")
                                .forEach { (h, label) ->
                                    AndroidBriefingChip(label, catchUpHours == h) { catchUpHours = h }
                                }
                        }
                    }

                    validationError?.let { err ->
                        Text(err, fontSize = 12.sp, color = Color(0xFFEF4444))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (isEditing && initialTask != null) {
                            TextButton(
                                text = "删除",
                                colors = ButtonDefaults.textButtonColors(textColor = Color(0xFFEF4444)),
                                onClick = {
                                    store.deleteAiBriefingTask(initialTask.id)
                                    onDismiss()
                                },
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        TextButton(text = "取消", onClick = onDismiss)
                        TextButton(
                            text = "保存",
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = {
                                if (scopeMode == AiBriefingScopeMode.SELECTED_ROOMS && selectedRoomIds.isEmpty()) {
                                    validationError = "请至少勾选 1 个聊天"
                                    return@TextButton
                                }
                                val finalHour = hourInput.toIntOrNull()?.coerceIn(0, 23) ?: hour
                                val finalMinute = minuteInput.toIntOrNull()?.coerceIn(0, 59) ?: minute
                                store.saveAiBriefingTask(
                                    seed.copy(
                                        title = title.trim().ifBlank { "AI 简报" },
                                        hour = finalHour,
                                        minute = finalMinute,
                                        daysOfWeek = daysOfWeek,
                                        scopeMode = scopeMode,
                                        roomIds = selectedRoomIds.toList(),
                                        lookbackMode = lookbackMode,
                                        detailLevel = detailLevel,
                                        customFocus = customFocus.trim(),
                                        skipWhenQuiet = skipWhenQuiet,
                                        catchUpHours = catchUpHours,
                                    ),
                                )
                                onDismiss()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AndroidBriefingChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(
                if (selected) MiuixTheme.colorScheme.primaryContainer
                else MiuixTheme.colorScheme.surfaceContainerHigh,
            )
            .border(
                0.8.dp,
                if (selected) MiuixTheme.colorScheme.primary.copy(alpha = 0.45f)
                else MiuixTheme.colorScheme.outline.copy(alpha = 0.16f),
                RoundedCornerShape(9.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MiuixTheme.colorScheme.onPrimaryContainer else MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
