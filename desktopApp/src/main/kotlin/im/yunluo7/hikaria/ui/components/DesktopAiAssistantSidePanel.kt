// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.WindowScope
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
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.ui.dialogs.DesktopAiBriefingEditorDialog
import im.yunluo7.hikaria.ui.liquid.GlassPanel
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import java.util.Locale

private val AiPanelIslandShape = RoundedCornerShape(14.dp)
private val AiPanelCardShape = RoundedCornerShape(11.dp)
private val AiPanelChipShape = RoundedCornerShape(7.dp)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WindowScope.DesktopAiAssistantSidePanel(
    store: AppStore,
    onOpenAiSettings: () -> Unit,
    isUndecorated: Boolean = false,
    onToggleWindowMaximize: () -> Unit = {},
    onRestoreBeforeDrag: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val scope = rememberCoroutineScope()
    val profile = store.aiAssistantProfile
    val aiConfig = store.prefsState.aiConfig.sanitized()
    val configuredProfiles = remember(aiConfig) { aiConfig.effectiveProfiles.filter { it.isConfigured } }
    val activeModelProfile = remember(aiConfig, profile.preferredModelId) {
        aiConfig.resolveProfile(AiModelSlot.CHAT, profile.preferredModelId)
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
    var summaryFocus by remember { mutableStateOf("") }

    var quickSearchQuery by remember { mutableStateOf("") }
    var showPrivacyList by remember { mutableStateOf(false) }
    var privacyFilter by remember { mutableStateOf("") }
    var showWorkspaceFiles by remember { mutableStateOf(false) }
    var confirmClearWorkspace by remember { mutableStateOf(false) }
    var showWorkspaceTerminal by remember { mutableStateOf(false) }
    var terminalCmdDraft by remember { mutableStateOf("") }
    var confirmClearHistory by remember { mutableStateOf(false) }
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
    val scrollState = rememberScrollState()

    GlassPanel(
        modifier = modifier.fillMaxHeight(),
        shape = AiPanelIslandShape,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 1. 顶部 AI 助手身份卡片
            HikariaWindowDragArea(
                enabled = isUndecorated,
                onDoubleClick = onToggleWindowMaximize,
                onRestoreBeforeDrag = onRestoreBeforeDrag,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(AiPanelCardShape)
                        .background(liuli.surfaceCard)
                        .border(1.dp, liuli.hairline, AiPanelCardShape)
                        .padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ChatAvatar(
                        id = profile.roomId,
                        name = profile.name,
                        isGroup = false,
                        size = 56.dp,
                        onClick = {
                            scope.launch {
                                val picked = withContext(Dispatchers.IO) {
                                    DesktopPlatform.pickOpenFiles(
                                        title = "选择 AI 助手头像",
                                        multiSelection = false,
                                        extensions = listOf("png", "jpg", "jpeg", "webp"),
                                    )
                                }
                                picked.firstOrNull()?.let { file ->
                                    store.updateAiAssistantAvatarFromFile(file)
                                }
                            }
                        },
                    )
                    Text(
                        text = profile.name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = liuli.onGlass,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = profile.subtitle.ifBlank { "点击头像更换形象" },
                        fontSize = 11.sp,
                        color = liuli.onGlassSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        AiSmallActionPill(
                            text = "换头像",
                            accent = false,
                            onClick = {
                                scope.launch {
                                    val picked = withContext(Dispatchers.IO) {
                                        DesktopPlatform.pickOpenFiles(
                                            title = "选择 AI 助手头像",
                                            multiSelection = false,
                                            extensions = listOf("png", "jpg", "jpeg", "webp"),
                                        )
                                    }
                                    picked.firstOrNull()?.let { store.updateAiAssistantAvatarFromFile(it) }
                                }
                            },
                        )
                        if (profile.avatarBase64.isNotBlank()) {
                            AiSmallActionPill(
                                text = "默认头像",
                                accent = false,
                                onClick = { store.clearAiAssistantAvatar() },
                            )
                        }
                        val runtimeBadgeText = when {
                            store.supportsBridgeAiRuntime -> "✦ Bifröst 服务端运行"
                            store.supportsBridgeAiAssistantSync -> "✦ 已跨端同步"
                            else -> "仅本机"
                        }
                        AiSmallActionPill(
                            text = runtimeBadgeText,
                            accent = store.supportsBridgeAiRuntime || store.supportsBridgeAiAssistantSync,
                            onClick = {},
                        )
                    }
                }
            }

            // 2. 当前模型与对话操作
            AiSideCard(
                title = "对话模型",
                trailing = activeModelProfile?.let { aiConfig.modelDisplayLabel(it) } ?: "未配置",
            ) {
                if (configuredProfiles.isEmpty()) {
                    Text(
                        text = "尚未配置 API 模型，请先前往 AI 设置填写自有密钥与地址。",
                        fontSize = 11.sp,
                        color = liuli.onGlassSecondary,
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        AiChoiceTag(
                            text = "跟随主力",
                            selected = profile.preferredModelId.isEmpty(),
                            onClick = { store.updateAiAssistantProfile { it.copy(preferredModelId = "") } },
                        )
                        configuredProfiles.forEach { prof ->
                            AiChoiceTag(
                                text = aiConfig.modelDisplayLabel(prof),
                                selected = profile.preferredModelId == prof.id,
                                onClick = { store.updateAiAssistantProfile { it.copy(preferredModelId = prof.id) } },
                            )
                        }
                    }
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AiSmallActionPill(
                        text = "管理模型与槽位",
                        accent = true,
                        onClick = onOpenAiSettings,
                    )
                    AiSmallActionPill(
                        text = "开启新对话",
                        accent = false,
                        onClick = { store.insertAiAssistantContextDivider() },
                    )
                }
                // 生成中发送消息策略（排队发送 / 插话引导）
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .clip(AiPanelChipShape)
                        .background(liuli.surfaceCardSubtle)
                        .border(1.dp, liuli.hairline, AiPanelChipShape)
                        .padding(horizontal = 9.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "生成中发送消息",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = liuli.onGlass,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(liuli.surfaceCard)
                            .border(0.8.dp, liuli.hairline, RoundedCornerShape(8.dp))
                            .padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AiFollowUpMode.entries.forEach { mode ->
                            val selected = profile.followUpMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (selected) liuli.selectedContainer else Color.Transparent)
                                    .clickable { store.setAiAssistantFollowUpMode(mode) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = mode.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) liuli.onSelectedContainer else liuli.onGlassSecondary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Text(
                        text = if (profile.followUpMode == AiFollowUpMode.QUEUE) {
                            "当前回复或工具执行完成后按序发送，不打断进行中的任务"
                        } else {
                            "工具运行中自动注入引导；输出正文时立即插话改向"
                        },
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        color = liuli.onGlassSecondary,
                    )
                }
                // 聊天显示模式（气泡模式 / 全屏显示）
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .clip(AiPanelChipShape)
                        .background(liuli.surfaceCardSubtle)
                        .border(1.dp, liuli.hairline, AiPanelChipShape)
                        .padding(horizontal = 9.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "消息显示模式",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = liuli.onGlass,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(liuli.surfaceCard)
                            .border(0.8.dp, liuli.hairline, RoundedCornerShape(8.dp))
                            .padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AiAssistantDisplayStyle.entries.forEach { style ->
                            val selected = profile.displayStyle == style
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (selected) liuli.selectedContainer else Color.Transparent)
                                    .clickable { store.setAiAssistantDisplayStyle(style) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = style.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) liuli.onSelectedContainer else liuli.onGlassSecondary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Text(
                        text = if (profile.displayStyle == AiAssistantDisplayStyle.BUBBLE) {
                            "全宽聊天气泡，铺满窗口宽度展示更多长文与表格信息"
                        } else {
                            "无边框全屏文档排版，沉浸阅读 AI 长回复与代码"
                        },
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        color = liuli.onGlassSecondary,
                    )
                }
            }

            // 3. 站内快捷 AI 能力（总结群聊 / 模糊检索）
            AiSideCard(title = "站内快捷能力") {
                // 快捷模糊检索
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DesktopCompactTextField(
                        value = quickSearchQuery,
                        onValueChange = { quickSearchQuery = it },
                        placeholder = "模糊搜聊天记录…",
                        modifier = Modifier.weight(1f),
                    )
                    AiSmallActionPill(
                        text = "检索",
                        accent = quickSearchQuery.isNotBlank(),
                        onClick = {
                            val q = quickSearchQuery.trim()
                            if (q.isNotEmpty()) {
                                quickSearchQuery = ""
                                store.runAiAssistantQuickSearch(q)
                            }
                        },
                    )
                }

                // 展开总结指定聊天
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(AiPanelChipShape)
                        .background(liuli.surfaceCardSubtle)
                        .clickable { showQuickSummary = !showQuickSummary }
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "✦ 总结指定群聊 / 私聊",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = liuli.onGlass,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = if (showQuickSummary) "收起" else "展开",
                        fontSize = 10.5.sp,
                        color = liuli.brand,
                        maxLines = 1,
                        softWrap = false,
                    )
                }

                AnimatedVisibility(visible = showQuickSummary) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DesktopCompactTextField(
                            value = summaryRoomFilter,
                            onValueChange = { summaryRoomFilter = it },
                            placeholder = "筛选群名或好友名…",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        val filteredRooms = remember(realRooms, summaryRoomFilter, profile.excludedRoomIds) {
                            val q = summaryRoomFilter.trim().lowercase(Locale.ROOT)
                            val excluded = profile.excludedRoomIds.toSet()
                            realRooms
                                .filter { it.roomId !in excluded }
                                .filter { q.isEmpty() || it.roomName.lowercase(Locale.ROOT).contains(q) }
                                .take(12)
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 128.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            filteredRooms.forEach { target ->
                                val picked = selectedSummaryRoomId == target.roomId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(AiPanelChipShape)
                                        .background(if (picked) liuli.selectedContainer else Color.Transparent)
                                        .clickable { selectedSummaryRoomId = target.roomId }
                                        .padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = if (target.isGroup) "群" else "私",
                                        fontSize = 9.5.sp,
                                        color = if (picked) liuli.onSelectedContainer else liuli.onGlassSecondary,
                                    )
                                    Text(
                                        text = target.roomName,
                                        fontSize = 11.5.sp,
                                        color = if (picked) liuli.onSelectedContainer else liuli.onGlass,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            listOf("unread" to "从未读", "today" to "当天", "last_24h" to "近24h", "this_week" to "本周")
                                .forEach { (key, label) ->
                                    AiChoiceTag(label, summaryRangePreset == key) { summaryRangePreset = key }
                                }
                            AiChoiceTag("精简", summaryDetail == AiSummaryDetailLevel.CONCISE) {
                                summaryDetail = AiSummaryDetailLevel.CONCISE
                            }
                            AiChoiceTag("详细", summaryDetail == AiSummaryDetailLevel.DETAILED) {
                                summaryDetail = AiSummaryDetailLevel.DETAILED
                            }
                        }
                        DesktopCompactTextField(
                            value = summaryFocus,
                            onValueChange = { summaryFocus = it },
                            placeholder = "可选关注点（如只看通知和链接）",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        val targetId = selectedSummaryRoomId
                        AiSmallActionPill(
                            text = if (targetId != null) "发送给助手总结" else "请先选择上方会话",
                            accent = targetId != null,
                            onClick = {
                                if (targetId != null) {
                                    store.runAiAssistantQuickSummary(
                                        targetRoomId = targetId,
                                        rangePreset = summaryRangePreset,
                                        focus = summaryFocus,
                                        detailLevel = summaryDetail,
                                    )
                                    showQuickSummary = false
                                }
                            },
                        )
                    }
                }
            }

            // 4. 人设与系统提示词编辑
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

            AiSideCard(
                title = "人设与提示词",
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
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    allPersonas.forEach { preset ->
                        val active = activePersonaId == preset.id
                        AiChoiceTag(preset.title, active) {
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
                            store.emitLocalToast("已切换人设：${preset.title}")
                        }
                    }
                    AiChoiceTag("+ 新建人设", creatingPersona) {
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
                    fontSize = 10.5.sp,
                    color = liuli.onGlassSecondary,
                )

                AnimatedVisibility(visible = creatingPersona) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .clip(AiPanelChipShape)
                            .background(liuli.surfaceCardSubtle)
                            .border(1.dp, liuli.hairline, AiPanelChipShape)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "新建自定义人设",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = liuli.onGlass,
                        )
                        DesktopCompactTextField(
                            value = newPersonaTitle,
                            onValueChange = { newPersonaTitle = it.take(32) },
                            placeholder = "人设名称（如 技术搭档 / 翻译官）",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        DesktopCompactTextField(
                            value = newPersonaPrompt,
                            onValueChange = { newPersonaPrompt = it },
                            placeholder = "系统提示词（System Prompt）",
                            singleLine = false,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 76.dp),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("创意温度 (0~2)", fontSize = 10.sp, color = liuli.onGlassSecondary)
                                DesktopCompactTextField(
                                    value = newPersonaTemp,
                                    onValueChange = { raw ->
                                        newPersonaTemp = raw.filter { it.isDigit() || it == '.' }.take(4)
                                    },
                                    placeholder = "0.6",
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Column(modifier = Modifier.weight(1.3f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("上下文上限 (Tokens)", fontSize = 10.sp, color = liuli.onGlassSecondary)
                                DesktopCompactTextField(
                                    value = newPersonaTokens,
                                    onValueChange = { raw ->
                                        newPersonaTokens = raw.filter { it.isDigit() }.take(6)
                                    },
                                    placeholder = "16000",
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AiSmallActionPill(
                                text = "添加并应用",
                                accent = true,
                                onClick = {
                                    val title = newPersonaTitle.trim()
                                    if (title.isEmpty()) {
                                        store.emitLocalToast("请输入人设名称")
                                        return@AiSmallActionPill
                                    }
                                    val parsedTemp = newPersonaTemp.trim().toDoubleOrNull()
                                    if (parsedTemp == null || parsedTemp !in 0.0..2.0) {
                                        store.emitLocalToast("创意温度请输入 0.0 ~ 2.0 之间的数字")
                                        return@AiSmallActionPill
                                    }
                                    val parsedTokens = newPersonaTokens.trim().toIntOrNull()
                                    if (parsedTokens == null || parsedTokens !in MIN_AI_CONTEXT_TOKENS..MAX_AI_CONTEXT_TOKENS) {
                                        store.emitLocalToast("上下文 Tokens 请输入 $MIN_AI_CONTEXT_TOKENS ~ $MAX_AI_CONTEXT_TOKENS 之间的整数")
                                        return@AiSmallActionPill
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
                                    store.emitLocalToast("已添加并应用人设「${created.title}」")
                                },
                            )
                            AiSmallActionPill(
                                text = "取消",
                                accent = false,
                                onClick = { creatingPersona = false },
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = showPersonaEditor && !creatingPersona) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DesktopCompactTextField(
                            value = nameDraft,
                            onValueChange = { nameDraft = it },
                            placeholder = "助手名称",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        DesktopCompactTextField(
                            value = subtitleDraft,
                            onValueChange = { subtitleDraft = it },
                            placeholder = "助手简介",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (matchedCustomPersona != null) {
                            DesktopCompactTextField(
                                value = customPersonaTitleDraft.ifEmpty { matchedCustomPersona.title },
                                onValueChange = { customPersonaTitleDraft = it.take(32) },
                                placeholder = "自定义人设标签名",
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        DesktopCompactTextField(
                            value = promptDraft,
                            onValueChange = { promptDraft = it },
                            placeholder = "系统提示词（决定助手性格、回复风格与规则）",
                            singleLine = false,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 84.dp),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("创意温度 (0~2)", fontSize = 10.sp, color = liuli.onGlassSecondary)
                                DesktopCompactTextField(
                                    value = tempDraft,
                                    onValueChange = { raw ->
                                        tempDraft = raw.filter { it.isDigit() || it == '.' }.take(4)
                                    },
                                    placeholder = "0.6",
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Column(modifier = Modifier.weight(1.3f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("上下文上限 (Tokens)", fontSize = 10.sp, color = liuli.onGlassSecondary)
                                DesktopCompactTextField(
                                    value = contextTokensDraft,
                                    onValueChange = { raw ->
                                        contextTokensDraft = raw.filter { it.isDigit() }.take(6)
                                    },
                                    placeholder = "16000",
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AiSmallActionPill(
                                text = "保存修改",
                                accent = true,
                                onClick = {
                                    val parsedTemp = tempDraft.trim().toDoubleOrNull()
                                    if (parsedTemp == null || parsedTemp !in 0.0..2.0) {
                                        store.emitLocalToast("创意温度请输入 0.0 ~ 2.0 之间的数字")
                                        return@AiSmallActionPill
                                    }
                                    val parsedTokens = contextTokensDraft.trim().toIntOrNull()
                                    if (parsedTokens == null || parsedTokens !in MIN_AI_CONTEXT_TOKENS..MAX_AI_CONTEXT_TOKENS) {
                                        store.emitLocalToast("上下文 Tokens 请输入 $MIN_AI_CONTEXT_TOKENS ~ $MAX_AI_CONTEXT_TOKENS 之间的整数")
                                        return@AiSmallActionPill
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
                                    store.emitLocalToast("已保存并同步 AI 助手人设")
                                },
                            )
                            if (matchedCustomPersona != null) {
                                AiSmallActionPill(
                                    text = "删除此人设",
                                    accent = false,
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
                                        store.emitLocalToast("已删除自定义人设「$targetTitle」")
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // 5. 工具权限与隐私黑名单
            AiSideCard(title = "工具权限与隐私") {
                AiPermissionRow("查看会话列表", profile.allowListChatsTool) { v ->
                    store.updateAiAssistantProfile { it.copy(allowListChatsTool = v) }
                }
                AiPermissionRow("读取聊天记录原文", profile.allowReadMessagesTool) { v ->
                    store.updateAiAssistantProfile { it.copy(allowReadMessagesTool = v) }
                }
                AiPermissionRow("调用消息总结引擎", profile.allowSummarizeTool) { v ->
                    store.updateAiAssistantProfile { it.copy(allowSummarizeTool = v) }
                }
                AiPermissionRow("调用 AI 模糊检索", profile.allowSearchHistoryTool) { v ->
                    store.updateAiAssistantProfile { it.copy(allowSearchHistoryTool = v) }
                }
                AiPermissionRow("工作区文件读写（隔离沙盒）", profile.allowWorkspaceFilesTool) { v ->
                    store.updateAiAssistantProfile { it.copy(allowWorkspaceFilesTool = v) }
                }
                AiPermissionRow("工作区终端执行（Bash）", profile.allowWorkspaceShellTool) { v ->
                    store.updateAiAssistantProfile { it.copy(allowWorkspaceShellTool = v) }
                }
                AiPermissionRow("联网搜索与网页抓取", profile.allowWebSearchTool) { v ->
                    store.updateAiAssistantProfile { it.copy(allowWebSearchTool = v) }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(AiPanelChipShape)
                        .background(liuli.surfaceCardSubtle)
                        .clickable { showPrivacyList = !showPrivacyList }
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "隐私排除会话（已排除 ${profile.excludedRoomIds.size} 个）",
                        fontSize = 11.sp,
                        color = liuli.onGlass,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = if (showPrivacyList) "收起" else "管理",
                        fontSize = 10.5.sp,
                        color = liuli.brand,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                AnimatedVisibility(visible = showPrivacyList) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        DesktopCompactTextField(
                            value = privacyFilter,
                            onValueChange = { privacyFilter = it },
                            placeholder = "筛选要对 AI 隐藏的聊天…",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        val excludedSet = profile.excludedRoomIds.toSet()
                        val list = remember(realRooms, privacyFilter) {
                            val q = privacyFilter.trim().lowercase(Locale.ROOT)
                            realRooms.filter { q.isEmpty() || it.roomName.lowercase(Locale.ROOT).contains(q) }.take(20)
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 140.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            list.forEach { r ->
                                val isExcluded = r.roomId in excludedSet
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(AiPanelChipShape)
                                        .background(if (isExcluded) Color(0x22EF4444) else Color.Transparent)
                                        .clickable { store.toggleAiAssistantExcludedRoom(r.roomId) }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = r.roomName,
                                        fontSize = 11.sp,
                                        color = liuli.onGlass,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = if (isExcluded) "已隐藏" else "允许",
                                        fontSize = 10.sp,
                                        color = if (isExcluded) Color(0xFFEF4444) else liuli.onGlassSecondary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5.5 隔离云端沙盒工作区
            val wsSummary = store.aiWorkspaceSummary
            val wsFileEntries = remember(wsSummary) {
                wsSummary?.entries?.filter { !it.isDir }.orEmpty()
            }
            AiSideCard(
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
                        fontSize = 10.5.sp,
                        color = liuli.onGlassSecondary,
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
                        fontSize = 10.5.sp,
                        color = liuli.onGlassSecondary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AiChoiceTag(
                            text = if (store.aiWorkspaceLoading) "刷新中…" else "刷新列表",
                            selected = false,
                            onClick = {
                                if (!store.aiWorkspaceLoading) {
                                    showWorkspaceFiles = true
                                    store.refreshAiWorkspace(silent = false)
                                }
                            },
                        )
                        if (wsFileEntries.isNotEmpty()) {
                            AiChoiceTag(
                                text = if (confirmClearWorkspace) "确认清空工作区？" else "清空工作区",
                                selected = confirmClearWorkspace,
                                onClick = {
                                    if (confirmClearWorkspace) {
                                        confirmClearWorkspace = false
                                        store.clearAiWorkspace()
                                    } else {
                                        confirmClearWorkspace = true
                                    }
                                },
                            )
                        }
                    }
                    AnimatedVisibility(visible = showWorkspaceFiles) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (wsFileEntries.isEmpty()) {
                                Text(
                                    text = "工作区暂无文件。直接在聊天窗口发送或拖入文档，即可交给助手整理、修改并回传。",
                                    fontSize = 10.5.sp,
                                    color = liuli.onGlassSecondary,
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 180.dp)
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    wsFileEntries.take(60).forEach { entry ->
                                        val dirBadge = when {
                                            entry.path.startsWith("inbox/") -> "收件"
                                            entry.path.startsWith("output/") -> "产出"
                                            else -> ""
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(AiPanelChipShape)
                                                .background(liuli.surfaceCardSubtle)
                                                .clickable {
                                                    store.openAiWorkspaceFile(entry) { localFile, _ ->
                                                        if (!DesktopPlatform.openFileWithSystem(localFile)) {
                                                            DesktopPlatform.openDirectoryInFileManager(localFile)
                                                        }
                                                    }
                                                }
                                                .padding(horizontal = 8.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = entry.name,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = liuli.onGlass,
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
                                                    fontSize = 9.5.sp,
                                                    color = liuli.onGlassSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Text(
                                                text = "另存",
                                                fontSize = 10.sp,
                                                color = liuli.brand,
                                                modifier = Modifier
                                                    .clip(AiPanelChipShape)
                                                    .clickable {
                                                        store.openAiWorkspaceFile(entry) { localFile, _ ->
                                                            scope.launch {
                                                                withContext(Dispatchers.IO) {
                                                                    DesktopPlatform.saveFileToDestination(entry.name, localFile)
                                                                }.onSuccess { saved ->
                                                                    store.emitLocalToast("已保存至 ${saved.name}")
                                                                }.onFailure { err ->
                                                                    val m = err.message.orEmpty()
                                                                    if (m.isNotBlank() && !m.contains("取消")) {
                                                                        store.emitLocalToast("保存失败：$m")
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                            )
                                            Text(
                                                text = "删",
                                                fontSize = 10.sp,
                                                color = Color(0xFFEF4444),
                                                modifier = Modifier
                                                    .clip(AiPanelChipShape)
                                                    .clickable { store.deleteAiWorkspaceFile(entry.path) }
                                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5.6 隔离工作区 Bash 终端
            val termState = store.aiWorkspaceTerminalState
            val termRecords = termState?.records.orEmpty()
            AiSideCard(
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
                        fontSize = 10.5.sp,
                        color = liuli.onGlassSecondary,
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
                        fontSize = 10.sp,
                        color = liuli.onGlassSecondary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AiChoiceTag(
                            text = if (showWorkspaceTerminal) "收起终端" else "打开终端",
                            selected = showWorkspaceTerminal,
                            onClick = {
                                showWorkspaceTerminal = !showWorkspaceTerminal
                                if (showWorkspaceTerminal) store.refreshAiWorkspaceTerminal(silent = true)
                            },
                        )
                        if (termState?.running == true) {
                            AiChoiceTag(
                                text = "中止运行",
                                selected = true,
                                onClick = { store.killAiWorkspaceTerminalCommand() },
                            )
                        }
                        if (termRecords.isNotEmpty()) {
                            AiChoiceTag(
                                text = "清空记录",
                                selected = false,
                                onClick = { store.clearAiWorkspaceTerminalHistory() },
                            )
                        }
                    }
                    AnimatedVisibility(visible = showWorkspaceTerminal) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val termScroll = rememberScrollState()
                            LaunchedEffect(termRecords.size, termRecords.lastOrNull()?.status) {
                                termScroll.scrollTo(termScroll.maxValue)
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 96.dp, max = 230.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(Color(0xFF0D1117))
                                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(9.dp))
                                    .verticalScroll(termScroll)
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (termRecords.isEmpty()) {
                                    Text(
                                        text = "$ 终端就绪。可直接让 AI 在聊天中用 bash 执行任务，或在下方输入命令测试。",
                                        fontSize = 10.5.sp,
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
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = if (rec.source == "user") Color(0xFF7DD3FC) else Color(0xFFC4B5FD),
                                                        )
                                                        Text(
                                                            text = "$ ${rec.command}",
                                                            fontSize = 10.5.sp,
                                                            fontFamily = FontFamily.Monospace,
                                                            fontWeight = FontWeight.Medium,
                                                            color = Color(0xFFE6EDF3),
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f),
                                                        )
                                                        Text(
                                                            text = if (rec.durationMs > 0L) "$statusText · ${rec.durationMs}ms" else statusText,
                                                            fontSize = 9.sp,
                                                            fontFamily = FontFamily.Monospace,
                                                            color = statusColor,
                                                        )
                                                    }
                                                    if (rec.stdout.isNotBlank()) {
                                                        Text(
                                                            text = rec.stdout.trimEnd().take(1600),
                                                            fontSize = 10.sp,
                                                            lineHeight = 14.sp,
                                                            fontFamily = FontFamily.Monospace,
                                                            color = Color(0xFFC9D1D9),
                                                        )
                                                    }
                                                    if (rec.stderr.isNotBlank()) {
                                                        Text(
                                                            text = rec.stderr.trimEnd().take(1000),
                                                            fontSize = 10.sp,
                                                            lineHeight = 14.sp,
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
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                DesktopCompactTextField(
                                    value = terminalCmdDraft,
                                    onValueChange = { terminalCmdDraft = it },
                                    placeholder = "$ 输入 bash 命令…",
                                    modifier = Modifier.weight(1f),
                                )
                                AiSmallActionPill(
                                    text = if (termState?.running == true) "运行中" else "运行",
                                    accent = terminalCmdDraft.isNotBlank() && termState?.running != true,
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

            // 6. 定时早报 / 晚报 / 自定义简报中心
            val briefingTasks = store.aiBriefingTasks
            AiSideCard(
                title = "定时早报 / 晚报",
                trailing = "+ 新建",
                onHeaderClick = { showCreateBriefingDialog = true },
            ) {
                if (briefingTasks.isEmpty()) {
                    Text(
                        text = "可自由设定任意时间与周期（如 08:30 早报、22:00 晚报），定时跨群汇总并附原消息跳转链接。",
                        fontSize = 11.sp,
                        color = liuli.onGlassSecondary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AiSmallActionPill("+ AI 早报 (08:30)", accent = true) {
                            store.createPresetAiBriefingTask("morning")
                        }
                        AiSmallActionPill("+ AI 晚报 (22:00)", accent = false) {
                            store.createPresetAiBriefingTask("evening")
                        }
                        AiSmallActionPill("自定义时间", accent = false) {
                            showCreateBriefingDialog = true
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        briefingTasks.forEach { task ->
                            val isRunning = task.id in store.aiBriefingRunningTaskIds
                            val progress = store.aiBriefingProgressByTaskId[task.id].orEmpty()
                            val nextLabel = AiBriefingSchedulePolicy.nextScheduledTimeLabel(task)
                            val daysLabel = AiBriefingSchedulePolicy.formatDaysSummary(task.daysOfWeek)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(AiPanelChipShape)
                                    .background(liuli.surfaceCardSubtle)
                                    .border(1.dp, liuli.hairline, AiPanelChipShape)
                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${task.title} · ${task.formattedTime}",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = liuli.onGlass,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "$daysLabel · 下次：$nextLabel",
                                            fontSize = 10.sp,
                                            color = liuli.onGlassSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    AiCompactSwitch(
                                        checked = task.enabled,
                                        onCheckedChange = { enabled ->
                                            store.toggleAiBriefingTaskEnabled(task.id, enabled)
                                        },
                                    )
                                }
                                if (isRunning && progress.isNotBlank()) {
                                    Text(
                                        text = "✦ $progress",
                                        fontSize = 10.5.sp,
                                        color = liuli.brand,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                } else if (task.lastStatus == "error" && task.lastError.isNotBlank()) {
                                    Text(
                                        text = "上次失败：${task.lastError}",
                                        fontSize = 10.sp,
                                        color = Color(0xFFEF4444),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    AiChoiceTag(
                                        text = if (isRunning) "生成中…" else "立即生成",
                                        selected = isRunning,
                                        onClick = { if (!isRunning) store.triggerAiBriefingNow(task.id) },
                                    )
                                    AiChoiceTag(
                                        text = "编辑时间/范围",
                                        selected = false,
                                        onClick = { editingBriefingTask = task },
                                    )
                                }
                            }
                        }
                        AiSmallActionPill("+ 新建自定义简报", accent = false) {
                            showCreateBriefingDialog = true
                        }
                    }
                }
            }

            // 7. 会话选项与清空历史
            AiSideCard(title = "会话管理") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AiChoiceTag(if (profile.pinned) "已置顶" else "置顶会话", profile.pinned) {
                        store.updateAiAssistantProfile { it.copy(pinned = !it.pinned) }
                    }
                    AiChoiceTag(if (profile.muted) "已免打扰" else "免打扰", profile.muted) {
                        store.updateAiAssistantProfile { it.copy(muted = !it.muted) }
                    }
                    AiSmallActionPill(
                        text = if (confirmClearHistory) "确认清空全部记录？" else "清空聊天记录",
                        accent = confirmClearHistory,
                        onClick = {
                            if (confirmClearHistory) {
                                confirmClearHistory = false
                                store.clearAiAssistantHistory()
                            } else {
                                confirmClearHistory = true
                            }
                        },
                    )
                }
            }
        }
    }

    if (showCreateBriefingDialog || editingBriefingTask != null) {
        DesktopAiBriefingEditorDialog(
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
private fun AiSideCard(
    title: String,
    trailing: String = "",
    onHeaderClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AiPanelCardShape)
            .background(liuli.surfaceCard)
            .border(1.dp, liuli.hairline, AiPanelCardShape)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onHeaderClick != null) Modifier.clickable(onClick = onHeaderClick) else Modifier),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = liuli.onGlass,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (trailing.isNotBlank()) {
                Text(
                    text = trailing,
                    fontSize = 10.5.sp,
                    color = liuli.brand,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        content()
    }
}

@Composable
internal fun AiCompactSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val trackWidth = 34.dp
    val trackHeight = 19.dp
    val thumbSize = 15.dp
    val trackPadding = 2.dp
    val trackColor by animateColorAsState(
        targetValue = if (checked) {
            liuli.brand
        } else if (liuli.isDark) {
            Color(0x38FFFFFF)
        } else {
            Color(0x2E0F172A)
        },
        animationSpec = tween(durationMillis = 160),
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) trackWidth - thumbSize - trackPadding else trackPadding,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    )
    Box(
        modifier = modifier
            .width(trackWidth)
            .height(trackHeight)
            .clip(CircleShape)
            .background(trackColor)
            .border(
                width = 0.75.dp,
                color = if (checked) Color.Transparent else liuli.hairline,
                shape = CircleShape,
            )
            .clickable { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(thumbSize)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

@Composable
private fun AiPermissionRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            color = liuli.onGlass,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        AiCompactSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun AiChoiceTag(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    Box(
        modifier = Modifier
            .clip(AiPanelChipShape)
            .background(if (selected) liuli.selectedContainer else liuli.surfaceCardSubtle)
            .border(1.dp, if (selected) liuli.brand.copy(alpha = 0.45f) else liuli.hairline, AiPanelChipShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) liuli.onSelectedContainer else liuli.onGlassSecondary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AiSmallActionPill(
    text: String,
    accent: Boolean,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val bgBrush = if (accent) {
        Brush.horizontalGradient(listOf(Color(0xFF38BDF8), Color(0xFF818CF8), Color(0xFFC084FC)))
    } else {
        null
    }
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .then(
                if (bgBrush != null) {
                    Modifier.background(bgBrush)
                } else {
                    Modifier
                        .background(liuli.surfaceCardSubtle)
                        .border(1.dp, liuli.hairline, CircleShape)
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = if (accent) Color.White else liuli.onGlass,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
