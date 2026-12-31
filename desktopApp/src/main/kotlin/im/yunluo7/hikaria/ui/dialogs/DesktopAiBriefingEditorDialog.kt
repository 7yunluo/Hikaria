// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.ai.AiBriefingLookbackMode
import im.yunluo7.hikaria.ai.AiBriefingSchedulePolicy
import im.yunluo7.hikaria.ai.AiBriefingScopeMode
import im.yunluo7.hikaria.ai.AiBriefingTask
import im.yunluo7.hikaria.ai.AiSummaryDetailLevel
import im.yunluo7.hikaria.ai.DEFAULT_AI_BRIEFING_PRESETS
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.ui.components.AiCompactSwitch
import im.yunluo7.hikaria.ui.components.DesktopCompactTextField
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import top.yukonga.miuix.kmp.basic.Text
import java.util.Locale

private val BriefingDialogShape = RoundedCornerShape(16.dp)
private val BriefingCardShape = RoundedCornerShape(10.dp)
private val BriefingChipShape = RoundedCornerShape(8.dp)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopAiBriefingEditorDialog(
    store: AppStore,
    initialTask: AiBriefingTask?,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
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

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .width(520.dp)
                .heightIn(max = 680.dp)
                .clip(BriefingDialogShape)
                .background(if (liuli.isDark) Color(0xF51A1E28) else Color(0xFAF8FAFC))
                .border(1.dp, liuli.hairline, BriefingDialogShape)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = if (isEditing) "编辑定时 AI 简报" else "新建定时 AI 简报",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = liuli.onGlass,
                    )
                    Text(
                        text = "自定义触发时间、周期与关注群聊，将自动汇总发送至 AI 助手窗口",
                        fontSize = 11.sp,
                        color = liuli.onGlassSecondary,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 新建时提供快捷模板
                if (!isEditing) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("快捷模板", fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = liuli.onGlassSecondary)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            DEFAULT_AI_BRIEFING_PRESETS.forEach { preset ->
                                BriefingChoiceChip(
                                    label = "${preset.title} (${String.format(Locale.US, "%02d:%02d", preset.hour, preset.minute)})",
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
                }

                // 标题
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("简报名称", fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = liuli.onGlassSecondary)
                    DesktopCompactTextField(
                        value = title,
                        onValueChange = {
                            title = it
                            validationError = null
                        },
                        placeholder = "例如 AI 早报 / 晚间复盘 / 技术群日报",
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // 任意触发时间
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(BriefingCardShape)
                        .background(liuli.surfaceCard)
                        .border(1.dp, liuli.hairline, BriefingCardShape)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("触发时间（24 小时制，任意设置）", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = liuli.onGlass)
                        Text(
                            text = String.format(Locale.US, "%02d:%02d", hour, minute),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = liuli.brand,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        BriefingStepBtn("-") { applyHour(hour - 1) }
                        DesktopCompactTextField(
                            value = hourInput,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(2)
                                hourInput = digits
                                digits.toIntOrNull()?.takeIf { it in 0..23 }?.let { hour = it }
                            },
                            placeholder = "时",
                            modifier = Modifier.width(56.dp),
                        )
                        BriefingStepBtn("+") { applyHour(hour + 1) }
                        Text(":", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = liuli.onGlass)
                        BriefingStepBtn("-") { applyMinute(minute - 5) }
                        DesktopCompactTextField(
                            value = minuteInput,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(2)
                                minuteInput = digits
                                digits.toIntOrNull()?.takeIf { it in 0..59 }?.let { minute = it }
                            },
                            placeholder = "分",
                            modifier = Modifier.width(56.dp),
                        )
                        BriefingStepBtn("+") { applyMinute(minute + 5) }
                        Spacer(modifier = Modifier.width(6.dp))
                        listOf(0, 15, 30, 45).forEach { m ->
                            BriefingChoiceChip(String.format(Locale.US, ":%02d", m), minute == m) {
                                applyMinute(m)
                            }
                        }
                    }

                    // 重复周期
                    Text(
                        text = "重复周期：${AiBriefingSchedulePolicy.formatDaysSummary(daysOfWeek)}",
                        fontSize = 11.5.sp,
                        color = liuli.onGlassSecondary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        BriefingChoiceChip("每天", daysOfWeek.isEmpty() || daysOfWeek.size == 7) {
                            daysOfWeek = emptyList()
                        }
                        BriefingChoiceChip("工作日", daysOfWeek == listOf(1, 2, 3, 4, 5)) {
                            daysOfWeek = listOf(1, 2, 3, 4, 5)
                        }
                        BriefingChoiceChip("周末", daysOfWeek == listOf(6, 7)) {
                            daysOfWeek = listOf(6, 7)
                        }
                        (1..7).forEach { day ->
                            val selected = daysOfWeek.isEmpty() || day in daysOfWeek
                            BriefingChoiceChip(AiBriefingSchedulePolicy.weekdayShortLabel(day), selected && daysOfWeek.isNotEmpty()) {
                                val current = if (daysOfWeek.isEmpty()) setOf(day) else daysOfWeek.toSet().let { s ->
                                    if (day in s) s - day else s + day
                                }
                                daysOfWeek = if (current.size == 7) emptyList() else current.sorted()
                            }
                        }
                    }
                }

                // 关注聊天范围
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(BriefingCardShape)
                        .background(liuli.surfaceCard)
                        .border(1.dp, liuli.hairline, BriefingCardShape)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Text("覆盖聊天范围", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = liuli.onGlass)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AiBriefingScopeMode.entries.forEach { mode ->
                            BriefingChoiceChip(mode.label, scopeMode == mode) {
                                scopeMode = mode
                                validationError = null
                            }
                        }
                    }
                    if (scopeMode == AiBriefingScopeMode.SELECTED_ROOMS) {
                        DesktopCompactTextField(
                            value = roomFilter,
                            onValueChange = { roomFilter = it },
                            placeholder = "筛选要纳入简报的群聊或好友（已选 ${selectedRoomIds.size} 个）…",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        val filtered = remember(candidateRooms, roomFilter) {
                            val q = roomFilter.trim().lowercase(Locale.ROOT)
                            candidateRooms.filter { q.isEmpty() || it.roomName.lowercase(Locale.ROOT).contains(q) }.take(40)
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 150.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            filtered.forEach { r ->
                                val picked = r.roomId in selectedRoomIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(BriefingChipShape)
                                        .background(if (picked) liuli.selectedContainer else Color.Transparent)
                                        .clickable {
                                            selectedRoomIds = if (picked) selectedRoomIds - r.roomId else selectedRoomIds + r.roomId
                                            validationError = null
                                        }
                                        .padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "${if (r.isGroup) "[群] " else ""}${r.roomName}",
                                        fontSize = 11.5.sp,
                                        color = if (picked) liuli.onSelectedContainer else liuli.onGlass,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = if (picked) "✓ 已选" else "选择",
                                        fontSize = 10.5.sp,
                                        color = if (picked) liuli.brand else liuli.onGlassSecondary,
                                    )
                                }
                            }
                        }
                    }
                }

                // 回溯窗口与内容风格
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(BriefingCardShape)
                        .background(liuli.surfaceCard)
                        .border(1.dp, liuli.hairline, BriefingCardShape)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Text("回溯窗口与风格", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = liuli.onGlass)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AiBriefingLookbackMode.entries.forEach { mode ->
                            BriefingChoiceChip(mode.label, lookbackMode == mode) { lookbackMode = mode }
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        BriefingChoiceChip("精简摘要", detailLevel == AiSummaryDetailLevel.CONCISE) {
                            detailLevel = AiSummaryDetailLevel.CONCISE
                        }
                        BriefingChoiceChip("详细展开", detailLevel == AiSummaryDetailLevel.DETAILED) {
                            detailLevel = AiSummaryDetailLevel.DETAILED
                        }
                    }
                    DesktopCompactTextField(
                        value = customFocus,
                        onValueChange = { customFocus = it },
                        placeholder = "可选自定义关注点（如：重点看重要通知、资源链接、约饭活动）",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "时段内无新消息时静默跳过",
                            fontSize = 11.5.sp,
                            color = liuli.onGlass,
                            modifier = Modifier.weight(1f),
                        )
                        AiCompactSwitch(checked = skipWhenQuiet, onCheckedChange = { skipWhenQuiet = it })
                    }
                    Text("若错过触发时刻（如电脑休眠），启动后补发容忍：", fontSize = 11.sp, color = liuli.onGlassSecondary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        listOf(0 to "不补发", 3 to "3 小时内", 6 to "6 小时内", 12 to "12 小时内", 24 to "24 小时内")
                            .forEach { (h, label) ->
                                BriefingChoiceChip(label, catchUpHours == h) { catchUpHours = h }
                            }
                    }
                }

                validationError?.let { err ->
                    Text(err, fontSize = 11.5.sp, color = Color(0xFFEF4444))
                }
            }

            // 底部按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isEditing && initialTask != null) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0x22EF4444))
                            .clickable {
                                store.deleteAiBriefingTask(initialTask.id)
                                onDismiss()
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text("删除任务", fontSize = 12.sp, color = Color(0xFFEF4444), fontWeight = FontWeight.Medium)
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(liuli.surfaceCardSubtle)
                        .border(1.dp, liuli.hairline, CircleShape)
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text("取消", fontSize = 12.sp, color = liuli.onGlass)
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(Color(0xFF38BDF8), Color(0xFF818CF8), Color(0xFFC084FC))))
                        .clickable {
                            if (scopeMode == AiBriefingScopeMode.SELECTED_ROOMS && selectedRoomIds.isEmpty()) {
                                validationError = "选择「指定聊天」时，请至少勾选 1 个群聊或好友"
                                return@clickable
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
                        }
                        .padding(horizontal = 16.dp, vertical = 7.dp),
                ) {
                    Text("保存并同步", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun BriefingChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    Box(
        modifier = Modifier
            .clip(BriefingChipShape)
            .background(if (selected) liuli.selectedContainer else liuli.surfaceCardSubtle)
            .border(1.dp, if (selected) liuli.brand.copy(alpha = 0.5f) else liuli.hairline, BriefingChipShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) liuli.onSelectedContainer else liuli.onGlass,
            maxLines = 1,
        )
    }
}

@Composable
private fun BriefingStepBtn(
    text: String,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    Box(
        modifier = Modifier
            .clip(BriefingChipShape)
            .background(liuli.surfaceCardSubtle)
            .border(1.dp, liuli.hairline, BriefingChipShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        Text(text = text, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = liuli.onGlass)
    }
}
