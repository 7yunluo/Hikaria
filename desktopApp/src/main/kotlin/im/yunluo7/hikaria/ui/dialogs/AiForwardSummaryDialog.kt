// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.ai.AiForwardSummaryKey
import im.yunluo7.hikaria.ai.AiForwardSummaryRequest
import im.yunluo7.hikaria.ai.AiForwardSummaryState
import im.yunluo7.hikaria.ai.AiModelSlot
import im.yunluo7.hikaria.ai.AiSummaryBlock
import im.yunluo7.hikaria.ai.AiSummaryDetailLevel
import im.yunluo7.hikaria.ai.AiSummaryParser
import im.yunluo7.hikaria.ai.AiSummaryTaskPhase
import im.yunluo7.hikaria.data.AppStore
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

private val ForwardSummaryActionBtnPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)

@Composable
fun AiForwardSummaryDialog(
    request: AiForwardSummaryRequest,
    store: AppStore,
    onOpenAiSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val fontFamily = LocalLiuliFontFamily.current
    val card = request.card
    val summaryKey = remember(card.resId, card.fileName) { AiForwardSummaryKey.of(card) }
    val aiModel = store.prefsState.aiConfig.resolveModel(AiModelSlot.SUMMARY).sanitized()
    val taskState = store.aiForwardSummaryStateFor(summaryKey)

    DisposableEffect(summaryKey) {
        store.setAiForwardSummaryDialogVisible(summaryKey, true)
        onDispose {
            store.setAiForwardSummaryDialogVisible(summaryKey, false)
        }
    }

    var detailLevel by remember(summaryKey) {
        mutableStateOf(taskState?.detailLevel ?: AiSummaryDetailLevel.CONCISE)
    }
    var includeImages by remember(summaryKey) {
        mutableStateOf(taskState?.includeImages ?: false)
    }
    var focusHint by remember(summaryKey) {
        mutableStateOf(taskState?.focusHint.orEmpty())
    }

    val isCollecting = taskState?.phase == AiSummaryTaskPhase.COLLECTING
    val isStreaming = taskState?.phase == AiSummaryTaskPhase.STREAMING
    val isBusy = taskState?.isRunning == true
    val statusDetail = taskState?.statusDetail.orEmpty()
    val rawMarkdown = taskState?.rawMarkdown.orEmpty()
    val messageCount = taskState?.messageCount ?: 0
    val nestedCount = taskState?.nestedForwardCount ?: 0
    val maxDepth = taskState?.maxDepth ?: 0
    val attachedImageCount = taskState?.attachedImageCount ?: 0
    val timeSpanLabel = taskState?.timeSpanLabel.orEmpty()
    val summaryModelName = taskState?.modelName.orEmpty()
    val errorMessage = taskState?.errorMessage

    LaunchedEffect(
        taskState?.phase,
        taskState?.detailLevel,
        taskState?.includeImages,
        taskState?.focusHint,
    ) {
        if (taskState != null && taskState.isRunning) {
            detailLevel = taskState.detailLevel
            includeImages = taskState.includeImages
            focusHint = taskState.focusHint
        }
    }

    var didAutoStart by remember(summaryKey) { mutableStateOf(false) }
    LaunchedEffect(summaryKey, request.autoStart, aiModel.isConfigured) {
        if (!didAutoStart && request.autoStart && aiModel.isConfigured) {
            didAutoStart = true
            val existing = store.aiForwardSummaryStateFor(summaryKey)
            if (existing == null || existing.phase == AiSummaryTaskPhase.IDLE) {
                store.startAiForwardSummary(
                    card = card,
                    sourceRoomId = request.sourceRoomId,
                    sourceRoomName = request.sourceRoomName,
                    detailLevel = detailLevel,
                    includeImages = includeImages,
                    focusHint = focusHint,
                )
            }
        }
    }

    fun triggerStart() {
        if (isBusy) return
        store.startAiForwardSummary(
            card = card,
            sourceRoomId = request.sourceRoomId,
            sourceRoomName = request.sourceRoomName,
            detailLevel = detailLevel,
            includeImages = includeImages,
            focusHint = focusHint,
        )
    }

    val parsedDoc = remember(rawMarkdown) {
        AiSummaryParser.parse(rawMarkdown, emptyMap())
    }

    val subtitle = buildString {
        append(card.title.ifBlank { "聊天记录" })
        val activeModel = summaryModelName.ifBlank { aiModel.model }
        if (activeModel.isNotBlank()) {
            append(" · ").append(activeModel)
        } else {
            append(" · 未配置 AI")
        }
    }

    DesktopModalDialog(
        title = "合并转发总结",
        subtitle = subtitle,
        onDismiss = onDismiss,
        width = 640.dp,
        maxHeight = 680.dp,
        footer = {
            val statusText = when {
                isCollecting -> statusDetail.ifBlank { "正在递归展开多层合并转发，关闭弹窗后也会在后台继续" }
                isStreaming -> statusDetail.ifBlank { "后台流式生成中 · 已展开 $messageCount 条消息" }
                taskState?.phase == AiSummaryTaskPhase.STOPPED && messageCount > 0 ->
                    "已停止生成 · 共 $messageCount 条消息"
                messageCount > 0 -> buildString {
                    append("共 $messageCount 条消息")
                    if (nestedCount > 0) append(" · 含 $nestedCount 个嵌套转发 (${maxDepth + 1} 层)")
                    if (attachedImageCount > 0) append(" · 含 $attachedImageCount 张图")
                    if (timeSpanLabel.isNotBlank()) append(" · ").append(timeSpanLabel)
                }
                else -> "支持多级嵌套合并转发与后台总结，关闭弹窗后仍在 Bifröst 服务端继续"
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
                    insideMargin = ForwardSummaryActionBtnPadding,
                )
            } else {
                if (rawMarkdown.isNotBlank()) {
                    TextButton(
                        text = "复制总结",
                        onClick = {
                            val plain = AiSummaryParser.toPlainCopyText(rawMarkdown, emptyMap())
                            if (plain.isNotBlank()) {
                                DesktopPlatform.copyTextToClipboard(plain)
                                store.emitLocalToast("已复制合并转发总结")
                            }
                        },
                        cornerRadius = 10.dp,
                        minHeight = 34.dp,
                        insideMargin = ForwardSummaryActionBtnPadding,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                TextButton(
                    text = "关闭",
                    onClick = onDismiss,
                    cornerRadius = 10.dp,
                    minHeight = 34.dp,
                    insideMargin = ForwardSummaryActionBtnPadding,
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
                    text = "Hikaria 不内置任何 AI 服务。请先前往「设置 → AI」填写自有 API 地址与模型名称后再使用合并转发总结。",
                    fontSize = 12.5.sp,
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
                        insideMargin = ForwardSummaryActionBtnPadding,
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
            // 控制栏：关注点 + 精简/详细 + 带图 + 开始/停止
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
                    Text(
                        text = "自动递归展开所有嵌套合并转发，梳理多级讨论脉络",
                        fontSize = 11.5.sp,
                        color = liuli.onGlassSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    DesktopSummaryIncludeImagesSwitch(
                        checked = includeImages,
                        enabled = !isBusy,
                        onCheckedChange = { includeImages = it },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DesktopCompactTextField(
                        value = focusHint,
                        onValueChange = { if (!isBusy) focusHint = it },
                        placeholder = "可选关注点，如“整理关键结论与链接”",
                        onSubmit = { triggerStart() },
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
                        onStart = { triggerStart() },
                        onStop = { store.stopAiForwardSummary(summaryKey) },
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
                label = "desktop_fwd_summary_panel_busy_progress",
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
                                            AiGlowEffect.AccentViolet.copy(alpha = 0.09f * p),
                                            AiGlowEffect.AccentCyan.copy(alpha = 0.035f * p),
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
                    .border(
                        1.dp,
                        liuli.hairline.copy(alpha = liuli.hairline.alpha * normalPanelBorderAlpha),
                        panelShape,
                    ),
            ) {
                when {
                    isCollecting || (isStreaming && rawMarkdown.isBlank()) -> {
                        DesktopAiSummaryGeneratingState(
                            statusText = statusDetail.ifBlank {
                                if (isCollecting) {
                                    "正在递归展开合并转发消息…"
                                } else {
                                    "已展开 $messageCount 条消息，正在生成总结…"
                                }
                            },
                            glowPhase = panelGlowPhase,
                        )
                    }

                    parsedDoc.blocks.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 180.dp)
                                .padding(20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "点击「开始总结」即可自动递归展开全部层级并生成结构化总结，期间可点击「后台继续」退回聊天。",
                                fontSize = 12.5.sp,
                                color = liuli.onGlassSecondary,
                            )
                        }
                    }

                    else -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(scrollState)
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            parsedDoc.blocks.forEach { block ->
                                when (block) {
                                    is AiSummaryBlock.Heading -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.padding(top = 2.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(width = 3.dp, height = 14.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(liuli.brand),
                                            )
                                            Text(
                                                text = block.text,
                                                fontSize = if (block.level <= 2) 14.5.sp else 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = liuli.onGlass,
                                            )
                                        }
                                    }

                                    is AiSummaryBlock.BulletItem -> {
                                        val indentDp = (block.indentLevel * 12).dp
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = indentDp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(liuli.surfaceCardSubtle)
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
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
                                                onJump = {},
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }

                                    is AiSummaryBlock.Paragraph -> {
                                        DesktopSummaryRichInlineText(
                                            parts = block.parts,
                                            textColor = liuli.onGlass,
                                            brandColor = liuli.brand,
                                            codeBgColor = liuli.onGlass.copy(alpha = 0.08f),
                                            fontFamily = fontFamily,
                                            onJump = {},
                                            modifier = Modifier.fillMaxWidth(),
                                        )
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
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DesktopForwardAiHeaderButton(
    isBusy: Boolean,
    hasSummary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    var hovered by remember { mutableStateOf(false) }
    val glowPhase by rememberContinuousAiPhase(
        active = isBusy || hovered,
        fast = isBusy,
        baseCyclesPerSec = 0.24f,
        fastCyclesPerSec = 0.48f,
    )
    val shape = RoundedCornerShape(10.dp)
    val label = when {
        isBusy -> "AI 总结中…"
        hasSummary -> "查看 AI 总结"
        else -> "AI 总结"
    }
    Box(
        modifier = modifier
            .height(32.dp)
            .drawBehind {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@drawBehind
                val radiusPx = 10.dp.toPx()
                val brush = AiGlowEffect.rotatingSweepBrush(
                    phase = glowPhase,
                    center = Offset(w / 2f, h / 2f),
                )
                val alpha = when {
                    isBusy -> 0.90f
                    hovered -> 0.80f
                    else -> 0.46f
                }
                if (isBusy || hovered) {
                    val spread = 2.dp.toPx()
                    drawRoundRect(
                        brush = brush,
                        topLeft = Offset(-spread, -spread),
                        size = Size(w + spread * 2f, h + spread * 2f),
                        cornerRadius = CornerRadius(radiusPx + spread, radiusPx + spread),
                        alpha = if (isBusy) 0.26f else 0.16f,
                        style = Stroke(width = 4.dp.toPx()),
                    )
                }
                drawRoundRect(
                    brush = brush,
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    alpha = alpha,
                    style = Stroke(width = 1.3.dp.toPx()),
                )
            }
            .clip(shape)
            .background(
                if (isBusy) {
                    AiGlowEffect.AccentViolet.copy(alpha = 0.16f)
                } else if (hovered) {
                    liuli.brand.copy(alpha = 0.12f)
                } else {
                    liuli.surfaceCardSubtle
                },
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (isBusy) {
                MediaLoadingSpinner(
                    size = 12.dp,
                    strokeWidth = 1.8.dp,
                    showBackdrop = false,
                    ringColor = AiGlowEffect.AccentViolet,
                )
            } else {
                Text(
                    text = "✦",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = AiGlowEffect.AccentViolet,
                )
            }
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = liuli.onGlass,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun DesktopAiForwardSummaryStatusPill(
    state: AiForwardSummaryState,
    onOpen: () -> Unit,
    onStop: () -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val isFailed = state.phase == AiSummaryTaskPhase.FAILED
    val titleShort = state.title.ifBlank { "聊天记录" }.take(14)
    val statusText = when (state.phase) {
        AiSummaryTaskPhase.COLLECTING -> state.statusDetail.ifBlank { "正在后台展开转发「$titleShort」…" }
        AiSummaryTaskPhase.STREAMING -> state.statusDetail.ifBlank {
            if (state.messageCount > 0) {
                "正在后台总结转发「$titleShort」· ${state.messageCount} 条"
            } else {
                "正在后台总结转发「$titleShort」…"
            }
        }
        AiSummaryTaskPhase.COMPLETED -> if (state.messageCount > 0) {
            "✦ 转发「$titleShort」总结已完成（${state.messageCount} 条）"
        } else {
            "✦ 转发「$titleShort」总结已完成"
        }
        AiSummaryTaskPhase.FAILED -> "转发「$titleShort」总结失败，点击查看"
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
            shape = CircleShape,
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
                        size = 13.dp,
                        strokeWidth = 1.8.dp,
                        showBackdrop = false,
                        ringColor = AiGlowEffect.AccentViolet,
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
                if (state.isRunning) {
                    Text(
                        text = "停止",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFE53935),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(onClick = onStop)
                            .padding(horizontal = 5.dp, vertical = 2.dp),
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
                            contentDescription = "关闭提示",
                            tint = liuli.onGlassSecondary,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }
        }
    }
}
