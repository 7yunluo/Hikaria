// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.ai.AiMessageSummaryEngine
import im.yunluo7.hikaria.ai.AiSummaryBlock
import im.yunluo7.hikaria.ai.AiSummaryDetailLevel
import im.yunluo7.hikaria.ai.AiSummaryInlinePart
import im.yunluo7.hikaria.ai.AiSummaryMessageRef
import im.yunluo7.hikaria.ai.AiSummaryParser
import im.yunluo7.hikaria.ai.AiSummaryRange
import im.yunluo7.hikaria.ai.AiSummaryRoomState
import im.yunluo7.hikaria.ai.AiSummaryTaskPhase
import im.yunluo7.hikaria.ai.AiSummaryTimeCodec
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.ui.components.AiGlowEffect
import im.yunluo7.hikaria.ui.components.DesktopCompactTextField
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.rememberContinuousAiPhase
import im.yunluo7.hikaria.ui.liquid.GlassPanel
import im.yunluo7.hikaria.ui.liquid.GlassPanelRole
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.theme.LocalLiuliFontFamily
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val SummaryActionBtnPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
private val SummaryStatusPillShape = CircleShape
private val SummaryAiAccentViolet = AiGlowEffect.AccentViolet
private val SummaryAiAccentCyan = AiGlowEffect.AccentCyan

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiMessageSummaryDialog(
    store: AppStore,
    room: Room,
    onJumpToMessage: (String) -> Unit,
    onOpenAiSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val fontFamily = LocalLiuliFontFamily.current
    val aiModel = store.prefsState.aiConfig.defaultModel
    val taskState = store.aiSummaryStateFor(room.roomId)
    val unreadContext = store.aiSummaryUnreadContextFor(room.roomId)

    DisposableEffect(room.roomId) {
        store.setAiSummaryDialogVisible(room.roomId, true)
        onDispose {
            store.setAiSummaryDialogVisible(room.roomId, false)
        }
    }

    var selectedRange by remember(room.roomId) {
        mutableStateOf(taskState?.range ?: AiMessageSummaryEngine.defaultRange(unreadContext))
    }
    var detailLevel by remember(room.roomId) {
        mutableStateOf(taskState?.detailLevel ?: AiSummaryDetailLevel.CONCISE)
    }
    var includeImages by remember(room.roomId) {
        mutableStateOf(taskState?.includeImages ?: false)
    }
    var focusHint by remember(room.roomId) { mutableStateOf(taskState?.focusHint.orEmpty()) }
    val defaultCustomPair = remember(room.roomId) { AiSummaryTimeCodec.defaultCustomRangeTexts() }
    var customStartText by remember(room.roomId) {
        mutableStateOf(taskState?.customStartText?.ifBlank { defaultCustomPair.first } ?: defaultCustomPair.first)
    }
    var customEndText by remember(room.roomId) {
        mutableStateOf(taskState?.customEndText?.ifBlank { defaultCustomPair.second } ?: defaultCustomPair.second)
    }
    var customTimeError by remember(room.roomId) { mutableStateOf<String?>(null) }

    val isCollectingMessages = taskState?.phase == AiSummaryTaskPhase.COLLECTING
    val isStreaming = taskState?.phase == AiSummaryTaskPhase.STREAMING
    val isBusy = taskState?.isRunning == true
    val statusDetail = taskState?.statusDetail.orEmpty()
    val rawMarkdown = taskState?.rawMarkdown.orEmpty()
    val refByIndex = taskState?.refByIndex.orEmpty()
    val messageCount = taskState?.messageCount ?: 0
    val attachedImageCount = taskState?.attachedImageCount ?: 0
    val timeSpanLabel = taskState?.timeSpanLabel.orEmpty()
    val summaryModelName = taskState?.modelName.orEmpty()
    val errorMessage = taskState?.errorMessage

    LaunchedEffect(
        taskState?.phase,
        taskState?.range,
        taskState?.detailLevel,
        taskState?.includeImages,
        taskState?.focusHint,
        taskState?.customStartText,
        taskState?.customEndText,
    ) {
        if (taskState != null && taskState.isRunning) {
            selectedRange = taskState.range
            detailLevel = taskState.detailLevel
            includeImages = taskState.includeImages
            focusHint = taskState.focusHint
            if (taskState.customStartText.isNotBlank()) customStartText = taskState.customStartText
            if (taskState.customEndText.isNotBlank()) customEndText = taskState.customEndText
            customTimeError = null
        }
    }

    fun triggerStartSummary() {
        if (isBusy) return
        if (selectedRange == AiSummaryRange.CUSTOM_TIME) {
            val check = AiSummaryTimeCodec.parseWindow(customStartText, customEndText)
            if (check.isFailure) {
                customTimeError = check.exceptionOrNull()?.message ?: "时间范围格式无效"
                return
            }
        }
        customTimeError = null
        store.startAiSummary(
            room = room,
            range = selectedRange,
            detailLevel = detailLevel,
            includeImages = includeImages,
            focusHint = focusHint,
            customStartText = customStartText,
            customEndText = customEndText,
        )
    }

    val parsedDoc = remember(rawMarkdown, refByIndex) {
        AiSummaryParser.parse(rawMarkdown, refByIndex)
    }

    val subtitle = buildString {
        append(room.roomName.ifBlank { "当前会话" })
        val activeModel = summaryModelName.ifBlank { aiModel.model }
        if (activeModel.isNotBlank()) {
            append(" · ").append(activeModel)
        } else {
            append(" · 未配置 AI")
        }
    }

    DesktopModalDialog(
        title = "消息总结",
        subtitle = subtitle,
        onDismiss = onDismiss,
        width = 640.dp,
        maxHeight = 680.dp,
        footer = {
            val statusText = when {
                isCollectingMessages -> statusDetail.ifBlank { "正在收集消息，关闭弹窗后也会在后台继续" }
                isStreaming -> statusDetail.ifBlank { "后台流式生成中 · 已参考 $messageCount 条消息" }
                taskState?.phase == AiSummaryTaskPhase.STOPPED && messageCount > 0 ->
                    "已停止生成 · 共 $messageCount 条消息"
                messageCount > 0 -> buildString {
                    append("共 $messageCount 条消息")
                    if (attachedImageCount > 0) append(" · 含 $attachedImageCount 张图")
                    if (timeSpanLabel.isNotBlank()) append(" · ").append(timeSpanLabel)
                }
                else -> "支持关闭弹窗在后台继续总结，引用标签可直接跳转原消息"
            }
            Text(
                text = statusText,
                fontSize = 11.5.sp,
                color = liuli.onGlassSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            if (isBusy) {
                TextButton(
                    text = "后台继续",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = onDismiss,
                    cornerRadius = 10.dp,
                    minHeight = 34.dp,
                    insideMargin = SummaryActionBtnPadding,
                )
            } else {
                if (rawMarkdown.isNotBlank()) {
                    TextButton(
                        text = "复制总结",
                        onClick = {
                            val plain = AiSummaryParser.toPlainCopyText(rawMarkdown, refByIndex)
                            if (plain.isNotBlank()) {
                                DesktopPlatform.copyTextToClipboard(plain)
                                store.emitLocalToast("已复制总结内容")
                            }
                        },
                        cornerRadius = 10.dp,
                        minHeight = 34.dp,
                        insideMargin = SummaryActionBtnPadding,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                TextButton(
                    text = "关闭",
                    onClick = onDismiss,
                    cornerRadius = 10.dp,
                    minHeight = 34.dp,
                    insideMargin = SummaryActionBtnPadding,
                )
            }
        },
    ) {
        if (!aiModel.isConfigured) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(liuli.surfaceCard)
                    .border(1.dp, liuli.hairline, RoundedCornerShape(14.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "尚未配置 AI 接口",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = liuli.onGlass,
                )
                Text(
                    text = "Hikaria 不内置任何 AI 服务。请先前往「设置 → 更多功能 → AI 配置」填写自有 API 地址与模型名称（支持 OpenAI 兼容、Anthropic、Gemini 及本地 Ollama）。",
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = liuli.onGlassSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        text = "前往配置 AI",
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        cornerRadius = 10.dp,
                        minHeight = 36.dp,
                        insideMargin = SummaryActionBtnPadding,
                        onClick = {
                            onDismiss()
                            onOpenAiSettings()
                        },
                    )
                }
            }
            return@DesktopModalDialog
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 范围选择 + 控制栏
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(liuli.surfaceCard)
                    .border(1.dp, liuli.hairline, RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AiSummaryRange.entries.forEach { range ->
                            val selected = selectedRange == range
                            val chipLabel = if (range == AiSummaryRange.FROM_UNREAD && unreadContext?.hasUnread == true) {
                                "${range.label} (${unreadContext.unreadCount})"
                            } else {
                                range.label
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) liuli.selectedContainer else liuli.surfaceCardSubtle)
                                    .border(
                                        1.dp,
                                        if (selected) liuli.brand.copy(alpha = 0.55f) else liuli.hairline,
                                        RoundedCornerShape(8.dp),
                                    )
                                    .then(if (!isBusy) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                                    .clickable(enabled = !isBusy) {
                                        selectedRange = range
                                        customTimeError = null
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = chipLabel,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) liuli.onSelectedContainer else liuli.onGlass,
                                )
                            }
                        }
                    }
                    DesktopSummaryIncludeImagesSwitch(
                        checked = includeImages,
                        enabled = !isBusy,
                        onCheckedChange = { includeImages = it },
                    )
                }

                if (selectedRange == AiSummaryRange.CUSTOM_TIME) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "从",
                                fontSize = 12.sp,
                                color = liuli.onGlassSecondary,
                            )
                            DesktopCompactTextField(
                                value = customStartText,
                                onValueChange = {
                                    if (!isBusy) {
                                        customStartText = it
                                        customTimeError = null
                                    }
                                },
                                placeholder = "MM-dd HH:mm",
                                onSubmit = { triggerStartSummary() },
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "到",
                                fontSize = 12.sp,
                                color = liuli.onGlassSecondary,
                            )
                            DesktopCompactTextField(
                                value = customEndText,
                                onValueChange = {
                                    if (!isBusy) {
                                        customEndText = it
                                        customTimeError = null
                                    }
                                },
                                placeholder = "MM-dd HH:mm",
                                onSubmit = { triggerStartSummary() },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            val quickAdjusts = listOf(
                                "起点 -1天" to {
                                    customStartText = AiSummaryTimeCodec.shiftFormattedTime(customStartText, -24L * 60L)
                                    customTimeError = null
                                },
                                "起点 -3h" to {
                                    customStartText = AiSummaryTimeCodec.shiftFormattedTime(customStartText, -180L)
                                    customTimeError = null
                                },
                                "起点 -1h" to {
                                    customStartText = AiSummaryTimeCodec.shiftFormattedTime(customStartText, -60L)
                                    customTimeError = null
                                },
                                "终点设为现在" to {
                                    customEndText = AiSummaryTimeCodec.formatInput(System.currentTimeMillis())
                                    customTimeError = null
                                },
                            )
                            quickAdjusts.forEach { (label, action) ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(liuli.surfaceCardSubtle)
                                        .border(0.75.dp, liuli.hairline, RoundedCornerShape(6.dp))
                                        .then(if (!isBusy) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                                        .clickable(enabled = !isBusy, onClick = action)
                                        .padding(horizontal = 7.dp, vertical = 3.dp),
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        color = liuli.onGlassSecondary,
                                    )
                                }
                            }
                        }
                        customTimeError?.let { err ->
                            Text(
                                text = err,
                                fontSize = 11.5.sp,
                                color = Color(0xFFE53935),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DesktopCompactTextField(
                        value = focusHint,
                        onValueChange = { if (!isBusy) focusHint = it },
                        placeholder = "可选关注点，如“只看待办与时间节点”",
                        onSubmit = { triggerStartSummary() },
                        modifier = Modifier.weight(1f),
                    )
                    DesktopSummaryDetailSlider(
                        selected = detailLevel,
                        enabled = !isBusy,
                        onSelect = { detailLevel = it },
                    )
                    DesktopAiSummaryActionButton(
                        isBusy = isBusy,
                        hasExistingSummary = rawMarkdown.isNotBlank(),
                        onStart = { triggerStartSummary() },
                        onStop = { store.stopAiSummary(room.roomId) },
                    )
                }
            }

            errorMessage?.let { err ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFE53935).copy(alpha = 0.12f))
                        .border(1.dp, Color(0xFFE53935).copy(alpha = 0.30f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = err,
                        fontSize = 12.sp,
                        color = Color(0xFFE53935),
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "配置 AI",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = liuli.brand,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable {
                                onDismiss()
                                onOpenAiSettings()
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }

            val scrollState = rememberScrollState()
            val busyGlowProgress by animateFloatAsState(
                targetValue = if (isBusy) 1f else 0f,
                animationSpec = tween(
                    durationMillis = if (isBusy) 520 else 420,
                    easing = FastOutSlowInEasing,
                ),
                label = "desktop_ai_summary_panel_busy_progress",
            )
            val panelGlowActive = isBusy || busyGlowProgress > 0.005f
            val panelGlowPhase by rememberContinuousAiPhase(
                active = panelGlowActive,
                fast = isStreaming,
                baseCyclesPerSec = 0.28f,
                fastCyclesPerSec = 0.42f,
            )
            val panelShape = RoundedCornerShape(14.dp)
            val panelGlowModifier = if (panelGlowActive) {
                Modifier.drawBehind {
                    val w = size.width
                    val h = size.height
                    if (w <= 0f || h <= 0f) return@drawBehind
                    val p = busyGlowProgress.coerceIn(0f, 1f)
                    val rimBrush = AiGlowEffect.rotatingSweepBrush(
                        phase = panelGlowPhase,
                        center = Offset(w / 2f, h / 2f),
                    )
                    val radiusPx = 14.dp.toPx()
                    val pad = 10.dp.toPx()
                    val sweepBottom = (h * p + pad).coerceAtMost(h + pad)
                    clipRect(left = -pad, top = -pad, right = w + pad, bottom = sweepBottom) {
                        val outerSpread = 3.5.dp.toPx() * p
                        drawRoundRect(
                            brush = rimBrush,
                            topLeft = Offset(-outerSpread, -outerSpread),
                            size = Size(w + outerSpread * 2f, h + outerSpread * 2f),
                            cornerRadius = CornerRadius(radiusPx + outerSpread, radiusPx + outerSpread),
                            alpha = 0.20f * p,
                            style = Stroke(width = (6.dp.toPx() * p).coerceAtLeast(0.5f)),
                        )
                        val innerSpread = 1.5.dp.toPx() * p
                        drawRoundRect(
                            brush = rimBrush,
                            topLeft = Offset(-innerSpread, -innerSpread),
                            size = Size(w + innerSpread * 2f, h + innerSpread * 2f),
                            cornerRadius = CornerRadius(radiusPx + innerSpread, radiusPx + innerSpread),
                            alpha = 0.36f * p,
                            style = Stroke(width = (3.dp.toPx() * p).coerceAtLeast(0.5f)),
                        )
                        drawRoundRect(
                            brush = rimBrush,
                            cornerRadius = CornerRadius(radiusPx, radiusPx),
                            alpha = 0.88f * p,
                            style = Stroke(width = 1.5.dp.toPx()),
                        )
                    }
                }
            } else {
                Modifier
            }
            val normalPanelBorderAlpha = (1f - busyGlowProgress).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 420.dp)
                    .then(panelGlowModifier)
                    .clip(panelShape)
                    .background(liuli.surfaceCard)
                    .then(
                        if (panelGlowActive) {
                            Modifier.drawBehind {
                                val p = busyGlowProgress.coerceIn(0f, 1f)
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            SummaryAiAccentViolet.copy(alpha = 0.10f * p),
                                            SummaryAiAccentCyan.copy(alpha = 0.04f * p),
                                            Color.Transparent,
                                        ),
                                        startY = 0f,
                                        endY = (size.height * 0.45f).coerceAtLeast(1f),
                                    ),
                                )
                            }
                        } else {
                            Modifier
                        },
                    )
                    .then(
                        if (normalPanelBorderAlpha > 0.01f) {
                            Modifier.border(
                                1.dp,
                                liuli.hairline.copy(alpha = liuli.hairline.alpha * normalPanelBorderAlpha),
                                panelShape,
                            )
                        } else {
                            Modifier
                        },
                    ),
            ) {
                if (isCollectingMessages || (isStreaming && rawMarkdown.isBlank())) {
                    DesktopAiSummaryGeneratingState(
                        statusText = statusDetail.ifBlank {
                            if (isCollectingMessages) {
                                "正在收集「${selectedRange.label}」聊天记录…"
                            } else {
                                "已收集 $messageCount 条消息，正在请求 ${summaryModelName.ifBlank { aiModel.model }} 生成总结…"
                            }
                        },
                        glowPhase = panelGlowPhase,
                    )
                } else if (parsedDoc.blocks.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 44.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "准备就绪",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = liuli.onGlass,
                        )
                        Text(
                            text = "选择时间或未读范围后点击「开始总结」，期间可随时切回聊天后台运行。结果中的来源标签均可点击跳转原消息。",
                            fontSize = 12.sp,
                            color = liuli.onGlassSecondary,
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(scrollState)
                            .padding(start = 14.dp, end = 18.dp, top = 12.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        parsedDoc.blocks.forEach { block ->
                            when (block) {
                                is AiSummaryBlock.Heading -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(top = 4.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(width = 3.dp, height = 14.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(liuli.brand),
                                        )
                                        Text(
                                            text = block.text,
                                            fontSize = if (block.level <= 2) 15.sp else 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = liuli.onGlass,
                                        )
                                    }
                                }

                                is AiSummaryBlock.BulletItem -> {
                                    val indentDp = (block.indentLevel * 12).dp
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = indentDp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(liuli.surfaceCardSubtle)
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                                            verticalAlignment = Alignment.Top,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .padding(top = 7.dp)
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(liuli.brand),
                                            )
                                            DesktopSummaryRichInlineText(
                                                parts = block.parts,
                                                textColor = liuli.onGlass,
                                                brandColor = liuli.brand,
                                                codeBgColor = liuli.onGlass.copy(alpha = 0.08f),
                                                fontFamily = fontFamily,
                                                onJump = { ref ->
                                                    onDismiss()
                                                    onJumpToMessage(ref.messageId)
                                                },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        if (block.refs.isNotEmpty()) {
                                            DesktopSummaryCitationChipRow(
                                                refs = block.refs,
                                                onJump = { ref ->
                                                    onDismiss()
                                                    onJumpToMessage(ref.messageId)
                                                },
                                                modifier = Modifier.padding(start = 12.dp),
                                            )
                                        }
                                    }
                                }

                                is AiSummaryBlock.Paragraph -> {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        DesktopSummaryRichInlineText(
                                            parts = block.parts,
                                            textColor = liuli.onGlass,
                                            brandColor = liuli.brand,
                                            codeBgColor = liuli.onGlass.copy(alpha = 0.08f),
                                            fontFamily = fontFamily,
                                            onJump = { ref ->
                                                onDismiss()
                                                onJumpToMessage(ref.messageId)
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        if (block.refs.isNotEmpty()) {
                                            DesktopSummaryCitationChipRow(
                                                refs = block.refs,
                                                onJump = { ref ->
                                                    onDismiss()
                                                    onJumpToMessage(ref.messageId)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (isStreaming) {
                            DesktopAiStreamingIndicator(glowPhase = panelGlowPhase)
                        }
                    }
                    DesktopVerticalScrollbarOverlay(scrollState = scrollState, compact = true)
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun DesktopAiSummaryActionButton(
    isBusy: Boolean,
    hasExistingSummary: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    var hovered by remember { mutableStateOf(false) }
    val busyProgress by animateFloatAsState(
        targetValue = if (isBusy) 1f else 0f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "desktop_ai_summary_btn_busy",
    )
    val hoverProgress by animateFloatAsState(
        targetValue = if (hovered) 1f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "desktop_ai_summary_btn_hover",
    )
    val starRotation by animateFloatAsState(
        targetValue = if (isBusy) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.54f, stiffness = 320f),
        label = "desktop_ai_summary_btn_star_rot",
    )
    val bounce = remember { Animatable(1f) }
    var initialized by remember { mutableStateOf(false) }
    LaunchedEffect(isBusy) {
        if (!initialized) {
            initialized = true
            return@LaunchedEffect
        }
        bounce.snapTo(0.89f)
        bounce.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.46f, stiffness = 460f),
        )
    }

    val flowPhase by rememberContinuousAiPhase(
        active = true,
        fast = isBusy,
        baseCyclesPerSec = 0.20f,
        fastCyclesPerSec = 0.50f,
    )

    val shape = RoundedCornerShape(10.dp)
    val labelText = when {
        isBusy -> "停止生成"
        hasExistingSummary -> "重新总结"
        else -> "开始总结"
    }
    val textColor = lerp(Color.White, Color(0xFFFB7185), busyProgress)

    Box(
        modifier = modifier
            .height(34.dp)
            .graphicsLayer {
                val s = bounce.value * (1f + 0.02f * hoverProgress)
                scaleX = s
                scaleY = s
            }
            .drawBehind {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@drawBehind
                val rimBrush = AiGlowEffect.rotatingSweepBrush(
                    phase = flowPhase,
                    center = Offset(w / 2f, h / 2f),
                )
                val fillBrush = AiGlowEffect.periodicLinearBrush(
                    phase = flowPhase,
                    width = w,
                    height = h,
                    periodScale = 1.6f,
                    verticalRatio = 0.32f,
                )
                val radiusPx = 10.dp.toPx()
                val haloBoost = 0.16f + 0.14f * hoverProgress + 0.14f * busyProgress
                // Soft diffused AI aura
                val outerSpread = 3.dp.toPx()
                drawRoundRect(
                    brush = rimBrush,
                    topLeft = Offset(-outerSpread, -outerSpread),
                    size = Size(w + outerSpread * 2f, h + outerSpread * 2f),
                    cornerRadius = CornerRadius(radiusPx + outerSpread, radiusPx + outerSpread),
                    alpha = haloBoost * 0.68f,
                    style = Stroke(width = 5.5.dp.toPx()),
                )
                val innerSpread = 1.dp.toPx()
                drawRoundRect(
                    brush = rimBrush,
                    topLeft = Offset(-innerSpread, -innerSpread),
                    size = Size(w + innerSpread * 2f, h + innerSpread * 2f),
                    cornerRadius = CornerRadius(radiusPx + innerSpread, radiusPx + innerSpread),
                    alpha = haloBoost,
                    style = Stroke(width = 2.5.dp.toPx()),
                )
                // Base dark glass fill when busy
                if (busyProgress > 0.01f) {
                    drawRoundRect(
                        color = liuli.surfaceCardSubtle,
                        cornerRadius = CornerRadius(radiusPx, radiusPx),
                        alpha = busyProgress,
                    )
                    drawRoundRect(
                        brush = fillBrush,
                        cornerRadius = CornerRadius(radiusPx, radiusPx),
                        alpha = 0.10f * busyProgress,
                    )
                }
                // Vivid iridescent fill when ready
                if (busyProgress < 0.99f) {
                    drawRoundRect(
                        brush = fillBrush,
                        cornerRadius = CornerRadius(radiusPx, radiusPx),
                        alpha = (1f - busyProgress).coerceIn(0f, 1f),
                    )
                }
                // Flowing luminous border
                drawRoundRect(
                    brush = rimBrush,
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    alpha = 0.55f + 0.40f * busyProgress + 0.15f * hoverProgress,
                    style = Stroke(width = 1.4.dp.toPx()),
                )
                // Radial ignition wave burst during state switch
                val pulse = sin(busyProgress * PI).toFloat().coerceIn(0f, 1f)
                if (pulse > 0.02f) {
                    val center = Offset(w / 2f, h / 2f)
                    val radius = (12.dp.toPx() + w * 0.55f * busyProgress).coerceAtLeast(1f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                SummaryAiAccentViolet.copy(alpha = 0.42f * pulse),
                                SummaryAiAccentCyan.copy(alpha = 0.20f * pulse),
                                Color.Transparent,
                            ),
                            center = center,
                            radius = radius,
                        ),
                        radius = radius,
                        center = center,
                    )
                }
            }
            .clip(shape)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable {
                if (isBusy) onStop() else onStart()
            }
            .padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier.size(14.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (busyProgress > 0.35f) {
                    MediaLoadingSpinner(
                        size = 13.dp,
                        strokeWidth = 2.dp,
                        showBackdrop = false,
                        ringColor = SummaryAiAccentViolet,
                        modifier = Modifier.graphicsLayer { alpha = busyProgress },
                    )
                }
                if (busyProgress < 0.75f) {
                    Text(
                        text = "✦",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.graphicsLayer {
                            alpha = (1f - busyProgress).coerceIn(0f, 1f)
                            rotationZ = starRotation
                        },
                    )
                }
            }
            Text(
                text = labelText,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DesktopAiSummaryGeneratingState(
    statusText: String,
    glowPhase: Float,
) {
    val liuli = LocalLiuliPalette.current
    val pulse = (0.5f - 0.5f * cos(glowPhase * 2f * PI)).toFloat()
    val skeletonFractions = remember { listOf(0.92f, 0.76f, 0.85f, 0.54f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Breathing luminous AI orb
        Box(
            modifier = Modifier
                .size(44.dp)
                .drawBehind {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val orbCenter = Offset(cx, cy)
                    val sweepBrush = AiGlowEffect.rotatingSweepBrush(phase = glowPhase, center = orbCenter)
                    val outerR = (size.minDimension * 0.56f + 6.dp.toPx() * pulse).coerceAtLeast(1f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                SummaryAiAccentViolet.copy(alpha = 0.34f + 0.14f * pulse),
                                SummaryAiAccentCyan.copy(alpha = 0.15f * pulse),
                                Color.Transparent,
                            ),
                            center = orbCenter,
                            radius = outerR,
                        ),
                        radius = outerR,
                        center = orbCenter,
                    )
                    drawCircle(
                        brush = sweepBrush,
                        radius = size.minDimension * 0.42f,
                        center = orbCenter,
                        alpha = 0.18f + 0.10f * pulse,
                    )
                    drawCircle(
                        brush = sweepBrush,
                        radius = size.minDimension * 0.42f,
                        center = orbCenter,
                        alpha = 0.82f,
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "✦",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = SummaryAiAccentViolet,
                modifier = Modifier.graphicsLayer {
                    rotationZ = glowPhase * 360f
                    val s = 0.94f + 0.12f * pulse
                    scaleX = s
                    scaleY = s
                },
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = statusText,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = liuli.onGlass,
            )
            Text(
                text = "现在即可关闭此窗口或点「后台继续」，总结会在后台完成并提醒您",
                fontSize = 11.sp,
                color = liuli.onGlassSecondary.copy(alpha = 0.80f),
            )
        }

        // Flowing iridescent AI shimmer skeleton preview
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, start = 8.dp, end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            skeletonFractions.forEachIndexed { idx, frac ->
                val barPhase = (glowPhase + idx * 0.14f) % 1f
                Box(
                    modifier = Modifier
                        .fillMaxWidth(frac)
                        .height(8.dp)
                        .clip(CircleShape)
                        .drawBehind {
                            drawRect(color = liuli.onGlass.copy(alpha = 0.06f))
                            drawRect(
                                brush = AiGlowEffect.periodicShimmerBrush(
                                    phase = barPhase,
                                    width = size.width,
                                    peakAlpha = 0.30f,
                                ),
                            )
                        },
                )
            }
        }
    }
}

@Composable
private fun DesktopAiStreamingIndicator(glowPhase: Float) {
    val liuli = LocalLiuliPalette.current
    Row(
        modifier = Modifier
            .padding(top = 6.dp)
            .clip(CircleShape)
            .background(SummaryAiAccentViolet.copy(alpha = 0.10f))
            .border(0.75.dp, SummaryAiAccentViolet.copy(alpha = 0.30f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "✦",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = SummaryAiAccentViolet,
            modifier = Modifier.graphicsLayer { rotationZ = glowPhase * 360f },
        )
        Text(
            text = "AI 正在继续生成…",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = liuli.onGlassSecondary,
        )
    }
}

@Composable
private fun DesktopSummaryIncludeImagesSwitch(
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) liuli.brand else liuli.onGlass.copy(alpha = 0.22f),
        label = "desktop_ai_summary_img_switch_track",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 13.dp else 2.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "desktop_ai_summary_img_switch_thumb",
    )
    Row(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.55f)
            .clip(RoundedCornerShape(8.dp))
            .background(if (checked) liuli.selectedContainer else liuli.surfaceCardSubtle)
            .border(
                1.dp,
                if (checked) liuli.brand.copy(alpha = 0.50f) else liuli.hairline,
                RoundedCornerShape(8.dp),
            )
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "带图",
            fontSize = 12.sp,
            fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
            color = if (checked) liuli.onSelectedContainer else liuli.onGlassSecondary,
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .width(26.dp)
                .height(15.dp)
                .clip(CircleShape)
                .background(trackColor),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }
    }
}

@Composable
private fun DesktopSummaryDetailSlider(
    selected: AiSummaryDetailLevel,
    enabled: Boolean,
    onSelect: (AiSummaryDetailLevel) -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val segmentWidth = 42.dp
    val trackPadding = 2.dp
    val totalWidth = segmentWidth * 2 + trackPadding * 2
    val thumbOffset by animateDpAsState(
        targetValue = if (selected == AiSummaryDetailLevel.CONCISE) 0.dp else segmentWidth,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "desktop_ai_summary_detail_slider",
    )
    val trackShape = RoundedCornerShape(9.dp)
    val thumbShape = RoundedCornerShape(7.dp)

    Box(
        modifier = modifier
            .width(totalWidth)
            .height(34.dp)
            .alpha(if (enabled) 1f else 0.55f)
            .clip(trackShape)
            .background(liuli.surfaceCardSubtle)
            .border(1.dp, liuli.hairline, trackShape)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                var totalDrag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { totalDrag = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        totalDrag += dragAmount
                        if (totalDrag > 12f) {
                            onSelect(AiSummaryDetailLevel.DETAILED)
                        } else if (totalDrag < -12f) {
                            onSelect(AiSummaryDetailLevel.CONCISE)
                        }
                    },
                )
            }
            .padding(trackPadding),
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(thumbShape)
                .background(liuli.selectedContainer)
                .border(0.75.dp, liuli.brand.copy(alpha = 0.45f), thumbShape),
        )
        Row(modifier = Modifier.fillMaxSize()) {
            AiSummaryDetailLevel.entries.forEach { level ->
                val isSelected = selected == level
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                        .clickable(
                            enabled = enabled,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelect(level) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = level.label,
                        fontSize = 11.5.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) liuli.onSelectedContainer else liuli.onGlassSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
fun DesktopAiSummaryStatusPill(
    state: AiSummaryRoomState,
    onOpen: () -> Unit,
    onStop: () -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val isFailed = state.phase == AiSummaryTaskPhase.FAILED
    val statusText = when (state.phase) {
        AiSummaryTaskPhase.COLLECTING -> state.statusDetail.ifBlank { "正在后台收集「${state.range.label}」消息…" }
        AiSummaryTaskPhase.STREAMING -> state.statusDetail.ifBlank {
            if (state.messageCount > 0) {
                "正在后台总结「${state.range.label}」· ${state.messageCount} 条"
            } else {
                "正在后台生成消息总结…"
            }
        }
        AiSummaryTaskPhase.COMPLETED -> if (state.messageCount > 0) {
            "✦ 消息总结已完成（${state.messageCount} 条）"
        } else {
            "✦ 消息总结已完成"
        }
        AiSummaryTaskPhase.FAILED -> "消息总结失败，点击查看原因"
        else -> ""
    }
    if (statusText.isEmpty()) return

    val runningGlowPhase by rememberContinuousAiPhase(
        active = state.isRunning,
        fast = false,
        baseCyclesPerSec = 0.36f,
        fastCyclesPerSec = 0.36f,
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        GlassPanel(
            role = GlassPanelRole.CAPSULE,
            shape = SummaryStatusPillShape,
            modifier = Modifier
                .then(
                    if (state.isRunning) {
                        Modifier.drawBehind {
                            val w = size.width
                            val h = size.height
                            if (w <= 0f || h <= 0f) return@drawBehind
                            val brush = AiGlowEffect.rotatingSweepBrush(
                                phase = runningGlowPhase,
                                center = Offset(w / 2f, h / 2f),
                            )
                            val c = CornerRadius(h / 2f, h / 2f)
                            val spread = 2.dp.toPx()
                            drawRoundRect(
                                brush = brush,
                                topLeft = Offset(-spread, -spread),
                                size = Size(w + spread * 2f, h + spread * 2f),
                                cornerRadius = CornerRadius(h / 2f + spread, h / 2f + spread),
                                alpha = 0.24f,
                                style = Stroke(width = 4.dp.toPx()),
                            )
                            drawRoundRect(
                                brush = brush,
                                cornerRadius = c,
                                alpha = 0.85f,
                                style = Stroke(width = 1.4.dp.toPx()),
                            )
                        }
                    } else {
                        Modifier
                    },
                )
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(onClick = onOpen),
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.isRunning) {
                    MediaLoadingSpinner(
                        size = 14.dp,
                        strokeWidth = 2.dp,
                        showBackdrop = false,
                        ringColor = SummaryAiAccentViolet,
                    )
                }
                Text(
                    text = statusText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isFailed) Color(0xFFE53935) else liuli.onGlass,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "查看",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = liuli.brand,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(liuli.brand.copy(alpha = 0.12f))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
                if (state.isRunning) {
                    Text(
                        text = "停止",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.error,
                        modifier = Modifier
                            .clip(CircleShape)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(onClick = onStop)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(onClick = onDismissBanner),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Close,
                            contentDescription = "隐藏提示",
                            tint = liuli.onGlassSecondary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopSummaryRichInlineText(
    parts: List<AiSummaryInlinePart>,
    textColor: Color,
    brandColor: Color,
    codeBgColor: Color,
    fontFamily: FontFamily?,
    onJump: (AiSummaryMessageRef) -> Unit,
    modifier: Modifier = Modifier,
) {
    val annotated: AnnotatedString = remember(parts, textColor, brandColor, codeBgColor, onJump) {
        buildAnnotatedString {
            parts.forEach { part ->
                when (part) {
                    is AiSummaryInlinePart.Plain -> append(part.text)
                    is AiSummaryInlinePart.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                        append(part.text)
                    }

                    is AiSummaryInlinePart.Code -> withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = codeBgColor,
                        ),
                    ) {
                        append(" ${part.text} ")
                    }

                    is AiSummaryInlinePart.Citation -> {
                        val ref = part.ref
                        val link = LinkAnnotation.Clickable(
                            tag = "summary_ref_${ref.index}",
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = brandColor,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                ),
                                hoveredStyle = SpanStyle(
                                    color = brandColor,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    textDecoration = TextDecoration.Underline,
                                ),
                            ),
                            linkInteractionListener = { onJump(ref) },
                        )
                        append(" ")
                        withLink(link) {
                            append("↗${ref.timeText}")
                        }
                    }
                }
            }
        }
    }
    BasicText(
        text = annotated,
        style = TextStyle(
            color = textColor,
            fontSize = 13.sp,
            lineHeight = 20.sp,
            fontFamily = fontFamily,
        ),
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopSummaryCitationChipRow(
    refs: List<AiSummaryMessageRef>,
    onJump: (AiSummaryMessageRef) -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        refs.forEach { ref ->
            val shortSnippet = ref.snippet.trim().let { raw ->
                if (raw.length <= 18) raw else raw.take(17) + "…"
            }
            Row(
                modifier = Modifier
                    .widthIn(max = 268.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(liuli.brand.copy(alpha = 0.10f))
                    .border(0.75.dp, liuli.brand.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { onJump(ref) }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "↗ ${ref.timeText}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = liuli.brand,
                    maxLines = 1,
                )
                Text(
                    text = ref.senderName,
                    fontSize = 11.sp,
                    color = liuli.onGlass,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (shortSnippet.isNotBlank()) {
                    Text(
                        text = "· $shortSnippet",
                        fontSize = 11.sp,
                        color = liuli.onGlassSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }
        }
    }
}
