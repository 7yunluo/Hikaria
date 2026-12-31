// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import im.yunluo7.hikaria.ai.AiAssistantDisplayStyle
import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.ai.AiAssistantPersonaPreset
import im.yunluo7.hikaria.ai.AiBriefingSchedulePolicy
import im.yunluo7.hikaria.ai.AiBriefingTask
import im.yunluo7.hikaria.ai.AiFollowUpMode
import im.yunluo7.hikaria.ai.AiModelSlot
import im.yunluo7.hikaria.ai.AiSummaryDetailLevel
import im.yunluo7.hikaria.ai.DEFAULT_AI_ASSISTANT_PERSONA_PRESET
import im.yunluo7.hikaria.ai.DEFAULT_AI_PERSONA_ID
import im.yunluo7.hikaria.ai.MAX_AI_CONTEXT_TOKENS
import im.yunluo7.hikaria.ai.MIN_AI_CONTEXT_TOKENS
import im.yunluo7.hikaria.ai.formatAiTemperature
import im.yunluo7.hikaria.ai.formatAiWorkspaceFileSize
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.GlassSwitch
import im.yunluo7.hikaria.ui.components.resolveCenteredDialogMaxHeightDp
import im.yunluo7.hikaria.ui.components.resolveCenteredDialogWidthDp
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AndroidAiAssistantInfoDialog(
    store: AppStore,
    onDismiss: () -> Unit,
    onOpenAiSettings: () -> Unit,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val profile = store.aiAssistantProfile
    val aiConfig = store.prefsState.aiConfig.sanitized()
    val configuredProfiles = remember(aiConfig) { aiConfig.effectiveProfiles.filter { it.isConfigured } }
    val activeModel = remember(aiConfig, profile.preferredModelId) {
        aiConfig.resolveProfile(AiModelSlot.CHAT, profile.preferredModelId)
    }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            store.updateAiAssistantAvatarFromUri(uri)
        }
    }

    var nameDraft by remember(profile.name) { mutableStateOf(profile.name) }
    var subtitleDraft by remember(profile.subtitle) { mutableStateOf(profile.subtitle) }
    var promptDraft by remember(profile.systemPrompt) { mutableStateOf(profile.systemPrompt) }
    var tempDraft by remember(profile.temperature) { mutableStateOf(formatAiTemperature(profile.temperature)) }
    var contextTokensDraft by remember(profile.maxContextTokens) { mutableStateOf(profile.maxContextTokens.toString()) }
    var selectedCustomPersonaId by remember { mutableStateOf<String?>(null) }
    var customPersonaTitleDraft by remember { mutableStateOf("") }
    var creatingPersona by remember { mutableStateOf(false) }
    var newPersonaTitle by remember { mutableStateOf("") }
    var newPersonaPrompt by remember { mutableStateOf("") }
    var newPersonaTemp by remember { mutableStateOf(formatAiTemperature(profile.temperature)) }
    var newPersonaTokens by remember { mutableStateOf(profile.maxContextTokens.toString()) }
    var showPersonaEditor by remember { mutableStateOf(false) }

    var showQuickSummary by remember { mutableStateOf(false) }
    var summaryRoomFilter by remember { mutableStateOf("") }
    var selectedSummaryRoomId by remember { mutableStateOf<Long?>(null) }
    var summaryRangePreset by remember { mutableStateOf("last_24h") }
    var summaryDetail by remember { mutableStateOf(AiSummaryDetailLevel.CONCISE) }
    var quickSearchQuery by remember { mutableStateOf("") }

    var showPrivacyList by remember { mutableStateOf(false) }
    var privacyFilter by remember { mutableStateOf("") }
    var showWorkspaceFiles by remember { mutableStateOf(false) }
    var confirmClearWorkspace by remember { mutableStateOf(false) }
    var showWorkspaceTerminal by remember { mutableStateOf(false) }
    var terminalCmdDraft by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    var editingBriefingTask by remember { mutableStateOf<AiBriefingTask?>(null) }
    var showCreateBriefingDialog by remember { mutableStateOf(false) }

    LaunchedEffect(store.supportsBridgeAiWorkspace, showWorkspaceFiles) {
        if (store.supportsBridgeAiWorkspace && (showWorkspaceFiles || store.aiWorkspaceSummary == null)) {
            store.refreshAiWorkspace(silent = true)
        }
    }
    LaunchedEffect(store.supportsBridgeAiWorkspaceTerminal, showWorkspaceTerminal) {
        if (store.supportsBridgeAiWorkspaceTerminal && (showWorkspaceTerminal || store.aiWorkspaceTerminalState == null)) {
            store.refreshAiWorkspaceTerminal(silent = true)
        }
    }

    val realRooms = remember(store.rooms) {
        store.rooms.filterNot { AiAssistantIds.isAiAssistantRoom(it.roomId) }
    }
    val chatColors = LocalChatColors.current
    val heroGradient = remember(chatColors.isDark) {
        if (chatColors.isDark) {
            listOf(Color(0xFF1A2442), Color(0xFF2B2252), Color(0xFF182A3E))
        } else {
            listOf(Color(0xFF38BDF8), Color(0xFF6366F1), Color(0xFFA855F7))
        }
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
            val scrollState = rememberScrollState()

            Box(
                modifier = Modifier
                    .width(cardWidth)
                    .heightIn(max = cardMaxHeight)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MiuixTheme.colorScheme.background),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScrollbar(scrollState, compact = true)
                        .verticalScroll(scrollState),
                ) {
                    // 顶部 AI 助手设置渐变头栏（替代好友资料页，提供返回按钮与助手信息）
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.linearGradient(heroGradient))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.18f))
                                    .clickable(onClick = onDismiss),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = MiuixIcons.Back,
                                    contentDescription = "返回",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Text(
                                text = "AI 助手设置",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .border(2.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                                .clickable { avatarPicker.launch("image/*") },
                            contentAlignment = Alignment.Center,
                        ) {
                            ChatAvatar(
                                id = profile.roomId,
                                name = profile.name,
                                isGroup = false,
                                size = 72.dp,
                            )
                        }

                        Text(
                            text = profile.name,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = profile.subtitle.ifBlank { "内置 AI 助手 · 点击头像可更换形象" },
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val runtimeStatusLabel = when {
                            store.supportsBridgeAiRuntime -> "✦ Bifröst 服务端运行"
                            store.supportsBridgeAiAssistantSync -> "✦ 已跨端同步"
                            else -> "仅本机运行"
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.18f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "${activeModel?.let { aiConfig.modelDisplayLabel(it) } ?: "未配置模型"} · $runtimeStatusLabel",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            AndroidAssistantHeroAction("更换头像") { avatarPicker.launch("image/*") }
                            if (profile.avatarBase64.isNotBlank()) {
                                AndroidAssistantHeroAction("默认头像") { store.clearAiAssistantAvatar() }
                            }
                            AndroidAssistantHeroAction("开启新对话") {
                                store.insertAiAssistantContextDivider()
                                onDismiss()
                            }
                            AndroidAssistantHeroAction("模型与槽位设置") {
                                onDismiss()
                                onOpenAiSettings()
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {

                    // 模型切换
                    if (configuredProfiles.isNotEmpty()) {
                        AndroidAssistantSection("当前对话模型") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                AndroidAssistantTag("跟随主力", profile.preferredModelId.isEmpty()) {
                                    store.updateAiAssistantProfile { it.copy(preferredModelId = "") }
                                }
                                configuredProfiles.forEach { prof ->
                                    AndroidAssistantTag(aiConfig.modelDisplayLabel(prof), profile.preferredModelId == prof.id) {
                                        store.updateAiAssistantProfile { it.copy(preferredModelId = prof.id) }
                                    }
                                }
                            }
                        }
                    }

                    // 生成中发送消息策略（排队发送 / 插话引导）
                    AndroidAssistantSection("生成中发送消息") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AiFollowUpMode.entries.forEach { mode ->
                                val selected = profile.followUpMode == mode
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) MiuixTheme.colorScheme.primary else Color.Transparent)
                                        .clickable { store.setAiAssistantFollowUpMode(mode) }
                                        .padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = mode.label,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) Color.White else MiuixTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (profile.followUpMode == AiFollowUpMode.QUEUE) {
                                "当前回复或工具完成后按序发送，不打断进行中的任务"
                            } else {
                                "工具执行中自动注入引导；输出正文时立即插话改向"
                            },
                            fontSize = 11.5.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                    }

                    // 聊天显示模式（气泡模式 / 全屏显示）
                    AndroidAssistantSection("消息显示模式") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AiAssistantDisplayStyle.entries.forEach { style ->
                                val selected = profile.displayStyle == style
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) MiuixTheme.colorScheme.primary else Color.Transparent)
                                        .clickable { store.setAiAssistantDisplayStyle(style) }
                                        .padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = style.label,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) Color.White else MiuixTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (profile.displayStyle == AiAssistantDisplayStyle.BUBBLE) {
                                "全宽聊天气泡，铺满屏幕宽度展示更多长文与表格信息"
                            } else {
                                "无边框全屏文档排版，沉浸阅读 AI 长回复与代码"
                            },
                            fontSize = 11.5.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                    }

                    // 快捷站内能力
                    AndroidAssistantSection("站内快捷能力") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TextField(
                                value = quickSearchQuery,
                                onValueChange = { quickSearchQuery = it },
                                label = "让助手模糊搜聊天记录…",
                                useLabelAsPlaceholder = true,
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            AndroidAssistantPill("检索", accent = quickSearchQuery.isNotBlank()) {
                                val q = quickSearchQuery.trim()
                                if (q.isNotEmpty()) {
                                    quickSearchQuery = ""
                                    onDismiss()
                                    store.runAiAssistantQuickSearch(q)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f))
                                .clickable { showQuickSummary = !showQuickSummary }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("✦ 总结指定群聊 / 私聊", fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurface)
                            Text(if (showQuickSummary) "收起" else "展开", fontSize = 12.sp, color = MiuixTheme.colorScheme.primary)
                        }

                        AnimatedVisibility(visible = showQuickSummary) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextField(
                                    value = summaryRoomFilter,
                                    onValueChange = { summaryRoomFilter = it },
                                    label = "筛选群名或好友名…",
                                    useLabelAsPlaceholder = true,
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                val excluded = profile.excludedRoomIds.toSet()
                                val candidates = remember(realRooms, summaryRoomFilter, excluded) {
                                    val q = summaryRoomFilter.trim().lowercase(Locale.ROOT)
                                    realRooms
                                        .filter { it.roomId !in excluded }
                                        .filter { q.isEmpty() || it.roomName.lowercase(Locale.ROOT).contains(q) }
                                        .take(10)
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    candidates.forEach { target ->
                                        AndroidAssistantTag(target.roomName.take(14), selectedSummaryRoomId == target.roomId) {
                                            selectedSummaryRoomId = target.roomId
                                        }
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    listOf("unread" to "从未读", "today" to "当天", "last_24h" to "近24h", "this_week" to "本周")
                                        .forEach { (k, l) ->
                                            AndroidAssistantTag(l, summaryRangePreset == k) { summaryRangePreset = k }
                                        }
                                    AndroidAssistantTag("精简", summaryDetail == AiSummaryDetailLevel.CONCISE) {
                                        summaryDetail = AiSummaryDetailLevel.CONCISE
                                    }
                                    AndroidAssistantTag("详细", summaryDetail == AiSummaryDetailLevel.DETAILED) {
                                        summaryDetail = AiSummaryDetailLevel.DETAILED
                                    }
                                }
                                val tid = selectedSummaryRoomId
                                TextButton(
                                    text = if (tid != null) "发送给助手总结" else "请先选择会话",
                                    enabled = tid != null,
                                    colors = ButtonDefaults.textButtonColorsPrimary(),
                                    onClick = {
                                        if (tid != null) {
                                            onDismiss()
                                            store.runAiAssistantQuickSummary(
                                                targetRoomId = tid,
                                                rangePreset = summaryRangePreset,
                                                detailLevel = summaryDetail,
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }

                    // 人设与提示词
                    val allPersonas = remember(profile.customPersonas) {
                        listOf(DEFAULT_AI_ASSISTANT_PERSONA_PRESET) + profile.customPersonas
                    }
                    val matchedCustomPersona = remember(profile.customPersonas, selectedCustomPersonaId, profile.systemPrompt) {
                        profile.customPersonas.firstOrNull { it.id == selectedCustomPersonaId }
                            ?: profile.customPersonas.firstOrNull { it.systemPrompt.trim() == profile.systemPrompt.trim() }
                    }
                    val activePersonaId = when {
                        creatingPersona -> null
                        matchedCustomPersona != null -> matchedCustomPersona.id
                        profile.systemPrompt.trim() == DEFAULT_AI_ASSISTANT_PERSONA_PRESET.systemPrompt.trim() -> DEFAULT_AI_PERSONA_ID
                        else -> null
                    }

                    AndroidAssistantSection(
                        title = "人设与系统提示词",
                        trailing = if (showPersonaEditor || creatingPersona) "收起" else "编辑",
                        onHeaderClick = {
                            if (creatingPersona) {
                                creatingPersona = false
                                showPersonaEditor = false
                            } else {
                                showPersonaEditor = !showPersonaEditor
                                if (showPersonaEditor && matchedCustomPersona != null) {
                                    selectedCustomPersonaId = matchedCustomPersona.id
                                    customPersonaTitleDraft = matchedCustomPersona.title
                                }
                            }
                        },
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            allPersonas.forEach { preset ->
                                AndroidAssistantTag(
                                    text = preset.title,
                                    selected = activePersonaId == preset.id,
                                ) {
                                    creatingPersona = false
                                    selectedCustomPersonaId = if (preset.id == DEFAULT_AI_PERSONA_ID) null else preset.id
                                    customPersonaTitleDraft = if (preset.id == DEFAULT_AI_PERSONA_ID) "" else preset.title
                                    promptDraft = preset.systemPrompt
                                    tempDraft = formatAiTemperature(preset.temperature)
                                    contextTokensDraft = preset.maxContextTokens.toString()
                                    store.updateAiAssistantProfile {
                                        it.copy(
                                            systemPrompt = preset.systemPrompt,
                                            temperature = preset.temperature,
                                            maxContextTokens = preset.maxContextTokens,
                                        )
                                    }
                                    Toast.makeText(context, "已切换人设：${preset.title}", Toast.LENGTH_SHORT).show()
                                }
                            }
                            AndroidAssistantTag(
                                text = "+ 新建人设",
                                selected = creatingPersona,
                            ) {
                                creatingPersona = !creatingPersona
                                if (creatingPersona) {
                                    showPersonaEditor = true
                                    newPersonaTitle = ""
                                    newPersonaPrompt = ""
                                    newPersonaTemp = formatAiTemperature(profile.temperature)
                                    newPersonaTokens = profile.maxContextTokens.toString()
                                }
                            }
                        }
                        Text(
                            text = "温度：${formatAiTemperature(profile.temperature)} · 上下文：${String.format(Locale.US, "%,d", profile.maxContextTokens)} tokens",
                            fontSize = 11.5.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )

                        AnimatedVisibility(visible = creatingPersona) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "新建自定义人设",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                                TextField(
                                    value = newPersonaTitle,
                                    onValueChange = { newPersonaTitle = it.take(32) },
                                    label = "人设名称（如 技术搭档 / 翻译官）",
                                    useLabelAsPlaceholder = true,
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                TextField(
                                    value = newPersonaPrompt,
                                    onValueChange = { newPersonaPrompt = it },
                                    label = "系统提示词（System Prompt）",
                                    useLabelAsPlaceholder = true,
                                    maxLines = 5,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    TextField(
                                        value = newPersonaTemp,
                                        onValueChange = { raw ->
                                            newPersonaTemp = raw.filter { it.isDigit() || it == '.' }.take(4)
                                        },
                                        label = "温度 (0~2)",
                                        useLabelAsPlaceholder = true,
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextField(
                                        value = newPersonaTokens,
                                        onValueChange = { raw ->
                                            newPersonaTokens = raw.filter { it.isDigit() }.take(6)
                                        },
                                        label = "上下文 Tokens",
                                        useLabelAsPlaceholder = true,
                                        singleLine = true,
                                        modifier = Modifier.weight(1.3f),
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(
                                        text = "添加并应用",
                                        colors = ButtonDefaults.textButtonColorsPrimary(),
                                        onClick = {
                                            val title = newPersonaTitle.trim()
                                            if (title.isEmpty()) {
                                                Toast.makeText(context, "请输入人设名称", Toast.LENGTH_SHORT).show()
                                                return@TextButton
                                            }
                                            val parsedTemp = newPersonaTemp.trim().toDoubleOrNull()
                                            if (parsedTemp == null || parsedTemp !in 0.0..2.0) {
                                                Toast.makeText(context, "创意温度请输入 0.0 ~ 2.0 之间的数字", Toast.LENGTH_SHORT).show()
                                                return@TextButton
                                            }
                                            val parsedTokens = newPersonaTokens.trim().toIntOrNull()
                                            if (parsedTokens == null || parsedTokens !in MIN_AI_CONTEXT_TOKENS..MAX_AI_CONTEXT_TOKENS) {
                                                Toast.makeText(context, "上下文 Tokens 请输入 $MIN_AI_CONTEXT_TOKENS ~ $MAX_AI_CONTEXT_TOKENS 之间的整数", Toast.LENGTH_SHORT).show()
                                                return@TextButton
                                            }
                                            val created = AiAssistantPersonaPreset(
                                                id = "persona_${System.currentTimeMillis()}",
                                                title = title,
                                                systemPrompt = newPersonaPrompt.trim(),
                                                temperature = parsedTemp,
                                                maxContextTokens = parsedTokens,
                                            ).sanitized()
                                            selectedCustomPersonaId = created.id
                                            customPersonaTitleDraft = created.title
                                            promptDraft = created.systemPrompt
                                            tempDraft = formatAiTemperature(created.temperature)
                                            contextTokensDraft = created.maxContextTokens.toString()
                                            creatingPersona = false
                                            store.updateAiAssistantProfile {
                                                it.copy(
                                                    systemPrompt = created.systemPrompt,
                                                    temperature = created.temperature,
                                                    maxContextTokens = created.maxContextTokens,
                                                    customPersonas = it.customPersonas + created,
                                                )
                                            }
                                            Toast.makeText(context, "已添加并应用人设「${created.title}」", Toast.LENGTH_SHORT).show()
                                        },
                                    )
                                    TextButton(
                                        text = "取消",
                                        onClick = { creatingPersona = false },
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = showPersonaEditor && !creatingPersona) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextField(
                                    value = nameDraft,
                                    onValueChange = { nameDraft = it },
                                    label = "助手名称",
                                    useLabelAsPlaceholder = true,
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                TextField(
                                    value = subtitleDraft,
                                    onValueChange = { subtitleDraft = it },
                                    label = "助手简介",
                                    useLabelAsPlaceholder = true,
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                if (matchedCustomPersona != null) {
                                    TextField(
                                        value = customPersonaTitleDraft.ifEmpty { matchedCustomPersona.title },
                                        onValueChange = { customPersonaTitleDraft = it.take(32) },
                                        label = "自定义人设标签名",
                                        useLabelAsPlaceholder = true,
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                TextField(
                                    value = promptDraft,
                                    onValueChange = { promptDraft = it },
                                    label = "系统提示词（System Prompt）",
                                    useLabelAsPlaceholder = true,
                                    maxLines = 6,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    TextField(
                                        value = tempDraft,
                                        onValueChange = { raw ->
                                            tempDraft = raw.filter { it.isDigit() || it == '.' }.take(4)
                                        },
                                        label = "温度 (0~2)",
                                        useLabelAsPlaceholder = true,
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextField(
                                        value = contextTokensDraft,
                                        onValueChange = { raw ->
                                            contextTokensDraft = raw.filter { it.isDigit() }.take(6)
                                        },
                                        label = "上下文 Tokens",
                                        useLabelAsPlaceholder = true,
                                        singleLine = true,
                                        modifier = Modifier.weight(1.3f),
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(
                                        text = "保存修改",
                                        colors = ButtonDefaults.textButtonColorsPrimary(),
                                        onClick = {
                                            val parsedTemp = tempDraft.trim().toDoubleOrNull()
                                            if (parsedTemp == null || parsedTemp !in 0.0..2.0) {
                                                Toast.makeText(context, "创意温度请输入 0.0 ~ 2.0 之间的数字", Toast.LENGTH_SHORT).show()
                                                return@TextButton
                                            }
                                            val parsedTokens = contextTokensDraft.trim().toIntOrNull()
                                            if (parsedTokens == null || parsedTokens !in MIN_AI_CONTEXT_TOKENS..MAX_AI_CONTEXT_TOKENS) {
                                                Toast.makeText(context, "上下文 Tokens 请输入 $MIN_AI_CONTEXT_TOKENS ~ $MAX_AI_CONTEXT_TOKENS 之间的整数", Toast.LENGTH_SHORT).show()
                                                return@TextButton
                                            }
                                            val cleanPrompt = promptDraft.trim()
                                            val editTarget = matchedCustomPersona
                                            store.updateAiAssistantProfile { current ->
                                                val nextCustom = if (editTarget != null) {
                                                    current.customPersonas.map { p ->
                                                        if (p.id == editTarget.id) {
                                                            p.copy(
                                                                title = customPersonaTitleDraft.trim().ifBlank { p.title },
                                                                systemPrompt = cleanPrompt,
                                                                temperature = parsedTemp,
                                                                maxContextTokens = parsedTokens,
                                                            ).sanitized()
                                                        } else {
                                                            p
                                                        }
                                                    }
                                                } else {
                                                    current.customPersonas
                                                }
                                                current.copy(
                                                    name = nameDraft.trim().ifBlank { "Hikaria 助手" },
                                                    subtitle = subtitleDraft.trim(),
                                                    systemPrompt = cleanPrompt,
                                                    temperature = parsedTemp,
                                                    maxContextTokens = parsedTokens,
                                                    customPersonas = nextCustom,
                                                )
                                            }
                                            Toast.makeText(context, "已保存并同步人设", Toast.LENGTH_SHORT).show()
                                        },
                                    )
                                    if (matchedCustomPersona != null) {
                                        TextButton(
                                            text = "删除此人设",
                                            onClick = {
                                                val targetId = matchedCustomPersona.id
                                                val targetTitle = matchedCustomPersona.title
                                                selectedCustomPersonaId = null
                                                customPersonaTitleDraft = ""
                                                store.updateAiAssistantProfile { current ->
                                                    current.copy(
                                                        customPersonas = current.customPersonas.filterNot { it.id == targetId },
                                                    )
                                                }
                                                Toast.makeText(context, "已删除自定义人设「$targetTitle」", Toast.LENGTH_SHORT).show()
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 工具权限与隐私
                    AndroidAssistantSection("工具权限与隐私") {
                        AndroidPermRow("查看会话列表", profile.allowListChatsTool) { v ->
                            store.updateAiAssistantProfile { it.copy(allowListChatsTool = v) }
                        }
                        AndroidPermRow("读取聊天记录原文", profile.allowReadMessagesTool) { v ->
                            store.updateAiAssistantProfile { it.copy(allowReadMessagesTool = v) }
                        }
                        AndroidPermRow("调用消息总结引擎", profile.allowSummarizeTool) { v ->
                            store.updateAiAssistantProfile { it.copy(allowSummarizeTool = v) }
                        }
                        AndroidPermRow("调用 AI 模糊检索", profile.allowSearchHistoryTool) { v ->
                            store.updateAiAssistantProfile { it.copy(allowSearchHistoryTool = v) }
                        }
                        AndroidPermRow("工作区文件读写（隔离沙盒）", profile.allowWorkspaceFilesTool) { v ->
                            store.updateAiAssistantProfile { it.copy(allowWorkspaceFilesTool = v) }
                        }
                        AndroidPermRow("工作区终端执行（Bash）", profile.allowWorkspaceShellTool) { v ->
                            store.updateAiAssistantProfile { it.copy(allowWorkspaceShellTool = v) }
                        }
                        AndroidPermRow("联网搜索与网页抓取", profile.allowWebSearchTool) { v ->
                            store.updateAiAssistantProfile { it.copy(allowWebSearchTool = v) }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f))
                                .clickable { showPrivacyList = !showPrivacyList }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "隐私排除会话（已排除 ${profile.excludedRoomIds.size} 个）",
                                fontSize = 12.5.sp,
                                color = MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = if (showPrivacyList) "收起" else "管理",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        AnimatedVisibility(visible = showPrivacyList) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextField(
                                    value = privacyFilter,
                                    onValueChange = { privacyFilter = it },
                                    label = "筛选要隐藏的聊天…",
                                    useLabelAsPlaceholder = true,
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                val excludedSet = profile.excludedRoomIds.toSet()
                                val filtered = remember(realRooms, privacyFilter) {
                                    val q = privacyFilter.trim().lowercase(Locale.ROOT)
                                    realRooms.filter { q.isEmpty() || it.roomName.lowercase(Locale.ROOT).contains(q) }.take(15)
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    filtered.forEach { r ->
                                        val isEx = r.roomId in excludedSet
                                        AndroidAssistantTag(
                                            text = if (isEx) "✕ ${r.roomName.take(12)}" else r.roomName.take(12),
                                            selected = isEx,
                                        ) {
                                            store.toggleAiAssistantExcludedRoom(r.roomId)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 隔离云端沙盒工作区
                    val wsSummary = store.aiWorkspaceSummary
                    val wsFileEntries = remember(wsSummary) {
                        wsSummary?.entries?.filter { !it.isDir }.orEmpty()
                    }
                    AndroidAssistantSection(
                        title = "隔离云端工作区",
                        trailing = if (store.supportsBridgeAiWorkspace) {
                            if (showWorkspaceFiles) "收起" else "展开 (${wsSummary?.totalFiles ?: 0})"
                        } else {
                            "需升级"
                        },
                        onHeaderClick = {
                            if (store.supportsBridgeAiWorkspace) {
                                showWorkspaceFiles = !showWorkspaceFiles
                                if (showWorkspaceFiles) store.refreshAiWorkspace(silent = true)
                            }
                        },
                    ) {
                        if (!store.supportsBridgeAiWorkspace) {
                            Text(
                                text = "连接最新版 Bifröst 后启用：支持文本/代码、Word/Excel/PDF/PPT 与 ZIP 压缩包沙盒读写，双端同步共享。",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        } else {
                            val usedText = if (wsSummary != null) {
                                "${wsSummary.totalFiles} 个文件 · 已用 ${formatAiWorkspaceFileSize(wsSummary.totalBytes)} / ${formatAiWorkspaceFileSize(wsSummary.maxBytes)}"
                            } else if (store.aiWorkspaceLoading) {
                                "正在读取沙盒工作区…"
                            } else {
                                "沙盒目录隔离于 Bifröst 服务端，跨端共享"
                            }
                            Text(
                                text = if (store.aiWorkspaceUploadingCount > 0) {
                                    "$usedText · 正在上传 ${store.aiWorkspaceUploadingCount} 个文件…"
                                } else {
                                    usedText
                                },
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                AndroidAssistantTag(
                                    text = if (store.aiWorkspaceLoading) "刷新中…" else "刷新列表",
                                    selected = false,
                                ) {
                                    if (!store.aiWorkspaceLoading) {
                                        showWorkspaceFiles = true
                                        store.refreshAiWorkspace(silent = false)
                                    }
                                }
                                if (wsFileEntries.isNotEmpty()) {
                                    AndroidAssistantTag(
                                        text = if (confirmClearWorkspace) "确认清空工作区？" else "清空工作区",
                                        selected = confirmClearWorkspace,
                                    ) {
                                        if (confirmClearWorkspace) {
                                            confirmClearWorkspace = false
                                            store.clearAiWorkspace()
                                        } else {
                                            confirmClearWorkspace = true
                                        }
                                    }
                                }
                            }
                            AnimatedVisibility(visible = showWorkspaceFiles) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (wsFileEntries.isEmpty()) {
                                        Text(
                                            text = "工作区暂无文件。直接在聊天中点「+ → 发送文件」即可交给助手整理、修改并回传。",
                                            fontSize = 11.5.sp,
                                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                                        )
                                    } else {
                                        wsFileEntries.take(50).forEach { entry ->
                                            val dirBadge = when {
                                                entry.path.startsWith("inbox/") -> "收件"
                                                entry.path.startsWith("output/") -> "产出"
                                                else -> ""
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f))
                                                    .clickable {
                                                        store.openAiWorkspaceFile(entry) { localFile, mimeType ->
                                                            val mediaMgr = store.mediaCache
                                                            if (mediaMgr != null) {
                                                                openLocalFileWithIntent(
                                                                    context = context,
                                                                    contentUri = mediaMgr.getFileProviderUri(localFile),
                                                                    mimeType = mimeType,
                                                                )
                                                            } else {
                                                                Toast.makeText(context, "缓存管理器不可用", Toast.LENGTH_SHORT).show()
                                                            }
                                                        }
                                                    }
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = entry.name,
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = MiuixTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        text = buildString {
                                                            if (dirBadge.isNotEmpty()) append("$dirBadge · ")
                                                            append(formatAiWorkspaceFileSize(entry.size))
                                                            if (entry.path != entry.name) {
                                                                append(" · ${entry.path.substringBeforeLast('/', "")}")
                                                            }
                                                        },
                                                        fontSize = 10.5.sp,
                                                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                Text(
                                                    text = "删除",
                                                    fontSize = 11.5.sp,
                                                    color = Color(0xFFEF4444),
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .clickable { store.deleteAiWorkspaceFile(entry.path) }
                                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 隔离工作区 Bash 终端
                    val termState = store.aiWorkspaceTerminalState
                    val termRecords = termState?.records.orEmpty()
                    AndroidAssistantSection(
                        title = "工作区终端 (Bash)",
                        trailing = when {
                            !store.supportsBridgeAiWorkspaceTerminal -> "需升级"
                            termState?.running == true -> "运行中…"
                            showWorkspaceTerminal -> "收起"
                            else -> "展开 (${termRecords.size})"
                        },
                        onHeaderClick = {
                            if (store.supportsBridgeAiWorkspaceTerminal) {
                                showWorkspaceTerminal = !showWorkspaceTerminal
                                if (showWorkspaceTerminal) store.refreshAiWorkspaceTerminal(silent = true)
                            }
                        },
                    ) {
                        if (!store.supportsBridgeAiWorkspaceTerminal) {
                            Text(
                                text = "连接最新版 Bifröst 后启用：AI 助手可在隔离工作区内使用专属 Bash 终端组合执行命令与脚本。",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        } else {
                            val shellLabel = termState?.shell?.ifBlank { "bash" } ?: "bash"
                            val toolsSummary = termState?.availableTools?.take(8)?.joinToString(" · ").orEmpty()
                            Text(
                                text = if (toolsSummary.isNotEmpty()) {
                                    "Shell: $shellLabel · 可用：$toolsSummary"
                                } else {
                                    "Shell: $shellLabel · 工作目录隔离于助手沙盒工作区"
                                },
                                fontSize = 11.5.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                AndroidAssistantTag(
                                    text = if (showWorkspaceTerminal) "收起终端" else "打开终端",
                                    selected = showWorkspaceTerminal,
                                ) {
                                    showWorkspaceTerminal = !showWorkspaceTerminal
                                    if (showWorkspaceTerminal) store.refreshAiWorkspaceTerminal(silent = true)
                                }
                                if (termState?.running == true) {
                                    AndroidAssistantTag(text = "中止运行", selected = true) {
                                        store.killAiWorkspaceTerminalCommand()
                                    }
                                }
                                if (termRecords.isNotEmpty()) {
                                    AndroidAssistantTag(text = "清空记录", selected = false) {
                                        store.clearAiWorkspaceTerminalHistory()
                                    }
                                }
                            }
                            AnimatedVisibility(visible = showWorkspaceTerminal) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val termScroll = rememberScrollState()
                                    LaunchedEffect(termRecords.size, termRecords.lastOrNull()?.status) {
                                        termScroll.scrollTo(termScroll.maxValue)
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 100.dp, max = 240.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF0D1117))
                                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                                            .verticalScroll(termScroll)
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        if (termRecords.isEmpty()) {
                                            Text(
                                                text = "$ 终端就绪。可直接让 AI 在聊天中用 bash 执行任务，或在下方输入命令测试。",
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace,
                                                color = Color(0xFF8B949E),
                                            )
                                        } else {
                                            SelectionContainer {
                                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    termRecords.takeLast(20).forEach { rec ->
                                                        val statusColor = when (rec.status) {
                                                            "done" -> Color(0xFF3FB950)
                                                            "running" -> Color(0xFF38BDF8)
                                                            else -> Color(0xFFF85149)
                                                        }
                                                        val statusText = when (rec.status) {
                                                            "running" -> "运行中…"
                                                            "timeout" -> "超时"
                                                            "killed" -> "已中止"
                                                            else -> "exit ${rec.exitCode ?: -1}"
                                                        }
                                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                            Row(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                            ) {
                                                                Text(
                                                                    text = if (rec.source == "user") "我" else "AI",
                                                                    fontSize = 9.5.sp,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    color = if (rec.source == "user") Color(0xFF7DD3FC) else Color(0xFFC4B5FD),
                                                                )
                                                                Text(
                                                                    text = "$ ${rec.command}",
                                                                    fontSize = 11.sp,
                                                                    fontFamily = FontFamily.Monospace,
                                                                    fontWeight = FontWeight.Medium,
                                                                    color = Color(0xFFE6EDF3),
                                                                    maxLines = 2,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                    modifier = Modifier.weight(1f),
                                                                )
                                                                Text(
                                                                    text = if (rec.durationMs > 0L) "$statusText · ${rec.durationMs}ms" else statusText,
                                                                    fontSize = 9.5.sp,
                                                                    fontFamily = FontFamily.Monospace,
                                                                    color = statusColor,
                                                                )
                                                            }
                                                            if (rec.stdout.isNotBlank()) {
                                                                Text(
                                                                    text = rec.stdout.trimEnd().take(1600),
                                                                    fontSize = 10.5.sp,
                                                                    lineHeight = 14.5.sp,
                                                                    fontFamily = FontFamily.Monospace,
                                                                    color = Color(0xFFC9D1D9),
                                                                )
                                                            }
                                                            if (rec.stderr.isNotBlank()) {
                                                                Text(
                                                                    text = rec.stderr.trimEnd().take(1000),
                                                                    fontSize = 10.5.sp,
                                                                    lineHeight = 14.5.sp,
                                                                    fontFamily = FontFamily.Monospace,
                                                                    color = Color(0xFFFF7B72),
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        TextField(
                                            value = terminalCmdDraft,
                                            onValueChange = { terminalCmdDraft = it },
                                            label = "$ 输入 bash 命令…",
                                            useLabelAsPlaceholder = true,
                                            singleLine = true,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(
                                            text = if (termState?.running == true) "运行中" else "运行",
                                            colors = ButtonDefaults.textButtonColorsPrimary(),
                                            enabled = terminalCmdDraft.isNotBlank() && termState?.running != true,
                                            onClick = {
                                                val cmd = terminalCmdDraft.trim()
                                                if (cmd.isNotEmpty() && termState?.running != true) {
                                                    terminalCmdDraft = ""
                                                    store.execAiWorkspaceTerminalCommand(cmd)
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 定时早报 / 晚报中心
                    val briefingTasks = store.aiBriefingTasks
                    AndroidAssistantSection(
                        title = "定时早报 / 晚报",
                        trailing = "+ 新建",
                        onHeaderClick = { showCreateBriefingDialog = true },
                    ) {
                        if (briefingTasks.isEmpty()) {
                            Text(
                                text = "可自由设定任意时间与周期（如 08:30 早报、22:00 晚报），定时跨群汇总并附原消息跳转链接。",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                AndroidAssistantPill("+ AI 早报 (08:30)", accent = true) {
                                    store.createPresetAiBriefingTask("morning")
                                }
                                AndroidAssistantPill("+ AI 晚报 (22:00)", accent = false) {
                                    store.createPresetAiBriefingTask("evening")
                                }
                                AndroidAssistantPill("自定义时间", accent = false) {
                                    showCreateBriefingDialog = true
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                briefingTasks.forEach { task ->
                                    val isRunning = task.id in store.aiBriefingRunningTaskIds
                                    val progress = store.aiBriefingProgressByTaskId[task.id].orEmpty()
                                    val nextLabel = AiBriefingSchedulePolicy.nextScheduledTimeLabel(task)
                                    val daysLabel = AiBriefingSchedulePolicy.formatDaysSummary(task.daysOfWeek)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f))
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${task.title} · ${task.formattedTime}",
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MiuixTheme.colorScheme.onSurface,
                                                )
                                                Text(
                                                    text = "$daysLabel · 下次：$nextLabel",
                                                    fontSize = 11.sp,
                                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                                )
                                            }
                                            GlassSwitch(
                                                checked = task.enabled,
                                                onCheckedChange = { enabled ->
                                                    store.toggleAiBriefingTaskEnabled(task.id, enabled)
                                                },
                                            )
                                        }
                                        if (isRunning && progress.isNotBlank()) {
                                            Text("✦ $progress", fontSize = 11.5.sp, color = MiuixTheme.colorScheme.primary)
                                        } else if (task.lastStatus == "error" && task.lastError.isNotBlank()) {
                                            Text("上次失败：${task.lastError}", fontSize = 11.sp, color = Color(0xFFEF4444))
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            AndroidAssistantTag(if (isRunning) "生成中…" else "立即生成", isRunning) {
                                                if (!isRunning) {
                                                    store.triggerAiBriefingNow(task.id)
                                                    onDismiss()
                                                }
                                            }
                                            AndroidAssistantTag("编辑", false) { editingBriefingTask = task }
                                        }
                                    }
                                }
                                AndroidAssistantPill("+ 新建自定义简报", accent = false) {
                                    showCreateBriefingDialog = true
                                }
                            }
                        }
                    }

                    AndroidAssistantSection("会话管理") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AndroidAssistantTag(if (profile.pinned) "已置顶" else "置顶会话", profile.pinned) {
                                store.updateAiAssistantProfile { it.copy(pinned = !it.pinned) }
                            }
                            AndroidAssistantTag(if (profile.muted) "已免打扰" else "免打扰", profile.muted) {
                                store.updateAiAssistantProfile { it.copy(muted = !it.muted) }
                            }
                            AndroidAssistantPill(if (confirmClear) "确认清空全部记录？" else "清空聊天记录", accent = confirmClear) {
                                if (confirmClear) {
                                    confirmClear = false
                                    store.clearAiAssistantHistory()
                                } else {
                                    confirmClear = true
                                }
                            }
                        }
                    }
                    }
                }
            }
        }
    }

    if (showCreateBriefingDialog || editingBriefingTask != null) {
        AndroidAiBriefingEditorDialog(
            store = store,
            initialTask = editingBriefingTask,
            onDismiss = {
                showCreateBriefingDialog = false
                editingBriefingTask = null
            },
        )
    }
}

@Composable
private fun AndroidAssistantHeroAction(
    text: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.2f))
            .border(0.8.dp, Color.White.copy(alpha = 0.28f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = text,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AndroidAssistantSection(
    title: String,
    trailing: String = "",
    onHeaderClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.65f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onHeaderClick != null) Modifier.clickable(onClick = onHeaderClick) else Modifier),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface)
            if (trailing.isNotBlank()) {
                Text(trailing, fontSize = 11.5.sp, color = MiuixTheme.colorScheme.primary)
            }
        }
        content()
    }
}

@Composable
private fun AndroidPermRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        GlassSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AndroidAssistantTag(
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

@Composable
private fun AndroidAssistantPill(
    text: String,
    accent: Boolean,
    onClick: () -> Unit,
) {
    val brush = if (accent) {
        Brush.horizontalGradient(listOf(Color(0xFF38BDF8), Color(0xFF818CF8), Color(0xFFC084FC)))
    } else {
        null
    }
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .then(
                if (brush != null) Modifier.background(brush)
                else Modifier
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.25f), CircleShape),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = if (accent) Color.White else MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}
