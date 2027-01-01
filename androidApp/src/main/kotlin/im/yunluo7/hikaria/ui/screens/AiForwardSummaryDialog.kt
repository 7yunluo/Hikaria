// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.platform.LocalContext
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
import im.yunluo7.hikaria.ui.components.AiGlowEffect
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.glassPillSurface
import im.yunluo7.hikaria.ui.components.rememberContinuousAiPhase
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.theme.LocalAppFontFamily
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun AiForwardSummaryDialog(
    request: AiForwardSummaryRequest,
    store: AppStore,
    onOpenAiSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val fontFamily = LocalAppFontFamily.current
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

    val summarySubtitle = buildString {
        append(card.title.ifBlank { "聊天记录" })
        val activeModel = summaryModelName.ifBlank { aiModel.model }
        if (activeModel.isNotBlank()) {
            append(" · ").append(activeModel)
        } else {
            append(" · 未配置 AI")
        }
        if (messageCount > 0 && !isCollecting) {
            append(" · ").append(messageCount).append(" 条")
            if (nestedCount > 0) append(" · 含 ").append(nestedCount).append(" 嵌套(${maxDepth + 1}层)")
            if (attachedImageCount > 0) append(" · ").append(attachedImageCount).append(" 图")
            if (timeSpanLabel.isNotBlank()) append(" (").append(timeSpanLabel).append(")")
        }
    }

    CenteredDialog(
        show = true,
        title = "合并转发总结",
        summary = summarySubtitle,
        onDismissRequest = onDismiss,
        scrollableBody = true,
        footer = {
            if (isBusy) {
                TextButton(
                    text = "后台继续",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    minHeight = 36.dp,
                    onClick = onDismiss,
                )
            } else {
                if (rawMarkdown.isNotBlank()) {
                    TextButton(
                        text = "复制总结",
                        minHeight = 36.dp,
                        onClick = {
                            val plain = AiSummaryParser.toPlainCopyText(rawMarkdown, emptyMap())
                            if (plain.isNotBlank()) {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("ai_forward_summary", plain))
                                Toast.makeText(context, "已复制合并转发总结", Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
                TextButton(
                    text = "关闭",
                    minHeight = 36.dp,
                    onClick = onDismiss,
                )
            }
        },
    ) {
        if (!aiModel.isConfigured) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "尚未配置 AI 接口",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Hikaria 不内置任何 AI 服务。请先前往「设置 → AI」填写自有 API 地址与模型名称后再使用合并转发总结。",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        text = "前往配置 AI",
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        minHeight = 36.dp,
                        onClick = {
                            onDismiss()
                            onOpenAiSettings()
                        },
                    )
                }
            }
            return@CenteredDialog
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "支持多级嵌套转发与后台生成",
                    fontSize = 11.5.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                AndroidSummaryIncludeImagesSwitch(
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
                TextField(
                    value = focusHint,
                    onValueChange = { if (!isBusy) focusHint = it },
                    modifier = Modifier.weight(1f),
                    label = "可选关注点，如“提炼结论与链接”",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                    enabled = !isBusy,
                )
                AndroidSummaryDetailSlider(
                    selected = detailLevel,
                    enabled = !isBusy,
                    onSelect = { detailLevel = it },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                AndroidAiSummaryActionButton(
                    isBusy = isBusy,
                    hasExistingSummary = rawMarkdown.isNotBlank(),
                    onStart = { triggerStart() },
                    onStop = { store.stopAiForwardSummary(summaryKey) },
                )
            }

            errorMessage?.let { err ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFE53935).copy(alpha = 0.12f))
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
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                onDismiss()
                                onOpenAiSettings()
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }

            val busyGlowProgress by animateFloatAsState(
                targetValue = if (isBusy) 1f else 0f,
                animationSpec = tween(
                    durationMillis = if (isBusy) 520 else 420,
                    easing = FastOutSlowInEasing,
                ),
                label = "android_fwd_summary_panel_busy_progress",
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
                            alpha = 0.38f * p,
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

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(panelGlowModifier)
                    .clip(panelShape)
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.45f))
                    .then(
                        if (panelGlowActive) {
                            Modifier.drawBehind {
                                val p = busyGlowProgress.coerceIn(0f, 1f)
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            AiGlowEffect.AccentViolet.copy(alpha = 0.11f * p),
                                            AiGlowEffect.AccentCyan.copy(alpha = 0.04f * p),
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
                    ),
            ) {
                when {
                    isCollecting || (isStreaming && rawMarkdown.isBlank()) -> {
                        AndroidAiSummaryGeneratingState(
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
                                .padding(horizontal = 14.dp, vertical = 22.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "点击「开始总结」将自动递归展开所有层级的合并转发内容，期间可点「后台继续」退回聊天。",
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        }
                    }

                    else -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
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
                                                    .background(MiuixTheme.colorScheme.primary),
                                            )
                                            Text(
                                                text = block.text,
                                                fontSize = if (block.level <= 2) 15.sp else 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MiuixTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }

                                    is AiSummaryBlock.BulletItem -> {
                                        val indentDp = (block.indentLevel * 10).dp
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = indentDp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f))
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                                            verticalAlignment = Alignment.Top,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .padding(top = 7.dp)
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(MiuixTheme.colorScheme.primary),
                                            )
                                            AndroidSummaryRichInlineText(
                                                parts = block.parts,
                                                textColor = MiuixTheme.colorScheme.onSurface,
                                                brandColor = MiuixTheme.colorScheme.primary,
                                                codeBgColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                                                fontFamily = fontFamily,
                                                onJump = {},
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }

                                    is AiSummaryBlock.Paragraph -> {
                                        AndroidSummaryRichInlineText(
                                            parts = block.parts,
                                            textColor = MiuixTheme.colorScheme.onSurface,
                                            brandColor = MiuixTheme.colorScheme.primary,
                                            codeBgColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                                            fontFamily = fontFamily,
                                            onJump = {},
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }

                            if (isStreaming) {
                                Spacer(modifier = Modifier.height(2.dp))
                                AndroidAiStreamingIndicator(glowPhase = panelGlowPhase)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AndroidForwardAiHeaderButton(
    isBusy: Boolean,
    hasSummary: Boolean,
    backdrop: LayerBackdrop?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glowPhase by rememberContinuousAiPhase(
        active = isBusy,
        fast = isBusy,
        baseCyclesPerSec = 0.24f,
        fastCyclesPerSec = 0.48f,
    )
    val label = when {
        isBusy -> "总结中"
        hasSummary -> "AI 总结"
        else -> "AI 总结"
    }
    Row(
        modifier = modifier
            .height(34.dp)
            .drawBehind {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@drawBehind
                val brush = AiGlowEffect.rotatingSweepBrush(
                    phase = glowPhase,
                    center = Offset(w / 2f, h / 2f),
                )
                val c = CornerRadius(h / 2f, h / 2f)
                if (isBusy) {
                    val spread = 2.dp.toPx()
                    drawRoundRect(
                        brush = brush,
                        topLeft = Offset(-spread, -spread),
                        size = Size(w + spread * 2f, h + spread * 2f),
                        cornerRadius = CornerRadius(h / 2f + spread, h / 2f + spread),
                        alpha = 0.26f,
                        style = Stroke(width = 4.dp.toPx()),
                    )
                }
                drawRoundRect(
                    brush = brush,
                    cornerRadius = c,
                    alpha = if (isBusy) 0.90f else 0.58f,
                    style = Stroke(width = 1.3.dp.toPx()),
                )
            }
            .glassPillSurface(shape = CircleShape, backdrop = backdrop)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (isBusy) {
            MediaLoadingSpinner(
                size = 13.dp,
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
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

@Composable
fun AndroidAiForwardSummaryStatusPill(
    state: AiForwardSummaryState,
    backdrop: LayerBackdrop?,
    onOpen: () -> Unit,
    onStop: () -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isFailed = state.phase == AiSummaryTaskPhase.FAILED
    val titleShort = state.title.ifBlank { "聊天记录" }.take(12)
    val statusText = when (state.phase) {
        AiSummaryTaskPhase.COLLECTING -> state.statusDetail.ifBlank { "正在后台展开转发「$titleShort」…" }
        AiSummaryTaskPhase.STREAMING -> state.statusDetail.ifBlank {
            if (state.messageCount > 0) {
                "正在后台总结转发「$titleShort」（${state.messageCount} 条）…"
            } else {
                "正在后台总结转发「$titleShort」…"
            }
        }
        AiSummaryTaskPhase.COMPLETED -> if (state.messageCount > 0) {
            "✦ 转发「$titleShort」总结完成（${state.messageCount} 条）"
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

    Row(
        modifier = modifier
            .padding(horizontal = 12.dp, vertical = 4.dp)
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
            .glassPillSurface(shape = CircleShape, backdrop = backdrop)
            .clip(CircleShape)
            .clickable(onClick = onOpen)
            .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (state.isRunning) {
            MediaLoadingSpinner(
                size = 14.dp,
                strokeWidth = 2.dp,
                showBackdrop = false,
                ringColor = AiGlowEffect.AccentViolet,
            )
        }
        Text(
            text = statusText,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = if (isFailed) Color(0xFFE53935) else MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (state.isRunning) {
            Text(
                text = "停止",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFFE53935),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onStop)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDismissBanner),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.Close,
                    contentDescription = "关闭提示",
                    tint = MiuixTheme.colorScheme.onBackgroundVariant,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}
