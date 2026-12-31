// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.ai.AiAssistantDisplayStyle
import im.yunluo7.hikaria.ai.AiAssistantMessage
import im.yunluo7.hikaria.ai.AiAssistantMessageRole
import im.yunluo7.hikaria.ai.AiFollowUpMode
import im.yunluo7.hikaria.ai.AiPendingFollowUp
import im.yunluo7.hikaria.ai.AiToolTraceItem
import im.yunluo7.hikaria.ai.AiToolTraceStatus
import im.yunluo7.hikaria.ai.formatCompactTokenCount
import im.yunluo7.hikaria.ai.formatTokensPerSecond

@Immutable
data class AiAssistantMessageBridge(
    val messageById: (String) -> AiAssistantMessage?,
    val statusHint: String,
    val isDark: Boolean,
    val displayStyle: AiAssistantDisplayStyle = AiAssistantDisplayStyle.BUBBLE,
    val assistantName: String = "Hikaria 助手",
    val onJumpToRef: (roomId: Long, messageId: String) -> Unit,
    val onRegenerate: (messageId: String) -> Unit,
    val onCopyMarkdown: (content: String) -> Unit,
    val onDeleteMessage: (messageId: String) -> Unit,
)

val LocalAiAssistantMessageBridge = compositionLocalOf<AiAssistantMessageBridge?> { null }

private val TraceCardShape = RoundedCornerShape(9.dp)
private val JumpChipShape = RoundedCornerShape(8.dp)
private val GeneratingPillShape = RoundedCornerShape(20.dp)
private val WelcomeCardShape = RoundedCornerShape(16.dp)

@Composable
private fun AiText(
    text: String,
    fontSize: TextUnit,
    color: Color,
    fontWeight: FontWeight = FontWeight.Normal,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    modifier: Modifier = Modifier,
) {
    BasicText(
        text = text,
        style = TextStyle(
            fontSize = fontSize,
            color = color,
            fontWeight = fontWeight,
            lineHeight = (fontSize.value * 1.38f).sp,
        ),
        maxLines = maxLines,
        overflow = overflow,
        modifier = modifier,
    )
}

@Composable
fun AiAssistantBubbleHeader(
    aiMsg: AiAssistantMessage,
    statusHint: String,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    if (aiMsg.role == AiAssistantMessageRole.USER || aiMsg.role == AiAssistantMessageRole.DIVIDER) return
    val hasTraces = aiMsg.toolTraces.isNotEmpty()
    val showStreamingBanner = aiMsg.isStreaming
    val isBriefing = aiMsg.role == AiAssistantMessageRole.BRIEFING
    if (!hasTraces && !showStreamingBanner && !isBriefing) return

    var expanded by remember(aiMsg.id) { mutableStateOf(false) }
    val cardBg = if (isDark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.045f)
    val borderColor = if (isDark) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.09f)
    val primaryText = if (isDark) Color(0xFFE2E8F0) else Color(0xFF1E293B)
    val secondaryText = if (isDark) Color(0xFF94A3B8) else Color(0xFF475569)
    val accent = Color(0xFF60A5FA)

    Column(
        modifier = modifier
            .padding(bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (isBriefing) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(Color(0xFF38BDF8), Color(0xFF818CF8))))
                    .padding(horizontal = 9.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AiText(
                    text = "✦ ${aiMsg.briefingTitle.ifBlank { "AI 定时简报" }}",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }
        }

        if (hasTraces || showStreamingBanner) {
            val runningCount = aiMsg.toolTraces.count { it.status == AiToolTraceStatus.RUNNING }
            val phase by rememberContinuousAiPhase(
                active = showStreamingBanner || runningCount > 0,
                fast = runningCount > 0,
                baseCyclesPerSec = 0.30f,
                fastCyclesPerSec = 0.48f,
            )
            val summaryTitle = when {
                runningCount > 0 -> {
                    val active = aiMsg.toolTraces.lastOrNull { it.status == AiToolTraceStatus.RUNNING }
                    "✦ ${active?.label ?: statusHint.ifBlank { "正在调用站内工具" }}…"
                }
                showStreamingBanner -> "✦ ${statusHint.ifBlank { "正在生成回复…" }}"
                else -> "✦ 已调用 ${aiMsg.toolTraces.size} 项站内工具"
            }

            Column(
                modifier = Modifier
                    .clip(TraceCardShape)
                    .background(cardBg)
                    .then(
                        if (showStreamingBanner || runningCount > 0) {
                            Modifier.drawBehind {
                                val r = 9.dp.toPx()
                                val brush = AiGlowEffect.periodicLinearBrush(
                                    phase = phase,
                                    width = size.width,
                                    height = size.height,
                                )
                                drawRoundRect(
                                    brush = brush,
                                    cornerRadius = CornerRadius(r, r),
                                    style = Stroke(width = 1.1.dp.toPx()),
                                    alpha = 0.72f,
                                )
                            }
                        } else {
                            Modifier.border(1.dp, borderColor, TraceCardShape)
                        },
                    )
                    .clickable(enabled = hasTraces) { expanded = !expanded }
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AiText(
                        text = summaryTitle,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (hasTraces) {
                        AiText(
                            text = if (expanded) "收起" else "详情",
                            fontSize = 10.5.sp,
                            color = accent,
                        )
                    }
                }
                AnimatedVisibility(visible = expanded && hasTraces) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        aiMsg.toolTraces.forEach { trace ->
                            AiToolTraceRow(
                                trace = trace,
                                secondaryColor = secondaryText,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiToolTraceRow(
    trace: AiToolTraceItem,
    secondaryColor: Color,
) {
    val dotColor = when (trace.status) {
        AiToolTraceStatus.RUNNING -> Color(0xFF38BDF8)
        AiToolTraceStatus.DONE -> Color(0xFF22C55E)
        AiToolTraceStatus.ERROR -> Color(0xFFEF4444)
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        AiText(
            text = buildString {
                append(trace.label.ifBlank { trace.toolName })
                if (trace.summary.isNotBlank()) append(" · ").append(trace.summary)
                if (trace.durationMs > 0L) append(" (${trace.durationMs}ms)")
            },
            fontSize = 10.5.sp,
            color = if (trace.status == AiToolTraceStatus.ERROR) Color(0xFFEF4444) else secondaryColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiAssistantBubbleFooter(
    aiMsg: AiAssistantMessage,
    isDark: Boolean,
    onJumpToRef: (Long, String) -> Unit = { _, _ -> },
    onRegenerate: (String) -> Unit,
    onCopyMarkdown: (String) -> Unit = {},
    onDeleteMessage: (String) -> Unit = {},
    borderless: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (aiMsg.isStreaming || aiMsg.role == AiAssistantMessageRole.USER || aiMsg.role == AiAssistantMessageRole.DIVIDER) {
        return
    }
    val pillBg = if (borderless) {
        Color.Transparent
    } else if (isDark) {
        Color(0xB8141822)
    } else {
        Color(0xE6FFFFFF)
    }
    val pillBorder = if (borderless) {
        Color.Transparent
    } else if (isDark) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color.Black.copy(alpha = 0.09f)
    }
    val actionFg = if (isDark) Color(0xFFD6DEE9) else Color(0xFF334155)
    val mutedColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
    val dotColor = if (isDark) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.18f)
    val speedColor = if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    val inputArrowColor = if (isDark) Color(0xFF7DD3FC) else Color(0xFF0284C7)
    val outputArrowColor = if (isDark) Color(0xFF6EE7B7) else Color(0xFF059669)

    val hasContext = aiMsg.contextUsedTokens > 0 && aiMsg.contextLimitTokens > 0
    val hasSpeed = aiMsg.tokensPerSecond > 0.05
    val hasTokenIo = aiMsg.inputTokens > 0 || aiMsg.outputTokens > 0
    val hasMetrics = hasContext || hasSpeed || hasTokenIo

    if (borderless) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (aiMsg.content.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .semantics { contentDescription = "复制回复" }
                            .clickable(role = Role.Button) { onCopyMarkdown(aiMsg.content) },
                        contentAlignment = Alignment.Center,
                    ) {
                        AiCopyIcon(
                            color = mutedColor,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .semantics { contentDescription = "重新生成" }
                        .clickable(role = Role.Button) { onRegenerate(aiMsg.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    AiRegenerateIcon(
                        color = mutedColor,
                        modifier = Modifier.size(14.dp),
                    )
                }
                if (aiMsg.modelLabel.isNotBlank()) {
                    AiText(
                        text = "✦ ${aiMsg.modelLabel}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (hasMetrics) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (hasSpeed) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                        ) {
                            AiSpeedBoltIcon(
                                color = speedColor,
                                modifier = Modifier.size(11.dp),
                            )
                            AiText(
                                text = formatTokensPerSecond(aiMsg.tokensPerSecond),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = mutedColor,
                                maxLines = 1,
                            )
                        }
                    }
                    if (hasContext) {
                        val ratio = (aiMsg.contextUsedTokens.toFloat() / aiMsg.contextLimitTokens.toFloat()).coerceIn(0f, 1f)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            AiContextRingIcon(
                                ratio = ratio,
                                trackColor = mutedColor.copy(alpha = 0.28f),
                                modifier = Modifier.size(11.dp),
                            )
                            AiText(
                                text = "${formatCompactTokenCount(aiMsg.contextUsedTokens)}/${formatCompactTokenCount(aiMsg.contextLimitTokens)}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = mutedColor,
                                maxLines = 1,
                            )
                        }
                    }
                    if (hasTokenIo) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(1.5.dp),
                            ) {
                                AiTokenArrowIcon(
                                    up = true,
                                    color = inputArrowColor,
                                    modifier = Modifier.size(9.5.dp),
                                )
                                AiText(
                                    text = formatCompactTokenCount(aiMsg.inputTokens),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = mutedColor,
                                    maxLines = 1,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(1.5.dp),
                            ) {
                                AiTokenArrowIcon(
                                    up = false,
                                    color = outputArrowColor,
                                    modifier = Modifier.size(9.5.dp),
                                )
                                AiText(
                                    text = formatCompactTokenCount(aiMsg.outputTokens),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = mutedColor,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
        return
    }

    // 悬浮在气泡下方的紧凑胶囊：模型标签 + 图标化指标（上下文用量 / 生成速度 / 输入输出 tokens）+ 重新生成图标按钮
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (aiMsg.modelLabel.isNotBlank()) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(pillBg)
                    .border(0.8.dp, pillBorder, CircleShape)
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            ) {
                AiText(
                    text = "✦ ${aiMsg.modelLabel}",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = mutedColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (hasMetrics) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(pillBg)
                    .border(0.8.dp, pillBorder, CircleShape)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                var emitted = false
                if (hasContext) {
                    val ratio = (aiMsg.contextUsedTokens.toFloat() / aiMsg.contextLimitTokens.toFloat()).coerceIn(0f, 1f)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        AiContextRingIcon(
                            ratio = ratio,
                            trackColor = mutedColor.copy(alpha = 0.28f),
                            modifier = Modifier.size(11.dp),
                        )
                        AiText(
                            text = "${formatCompactTokenCount(aiMsg.contextUsedTokens)}/${formatCompactTokenCount(aiMsg.contextLimitTokens)}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = mutedColor,
                            maxLines = 1,
                        )
                    }
                    emitted = true
                }

                if (hasSpeed) {
                    if (emitted) AiText(text = "·", fontSize = 10.sp, color = dotColor)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        AiSpeedBoltIcon(
                            color = speedColor,
                            modifier = Modifier.size(10.5.dp),
                        )
                        AiText(
                            text = formatTokensPerSecond(aiMsg.tokensPerSecond),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = mutedColor,
                            maxLines = 1,
                        )
                    }
                    emitted = true
                }

                if (hasTokenIo) {
                    if (emitted) AiText(text = "·", fontSize = 10.sp, color = dotColor)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(1.5.dp),
                        ) {
                            AiTokenArrowIcon(
                                up = true,
                                color = inputArrowColor,
                                modifier = Modifier.size(9.dp),
                            )
                            AiText(
                                text = formatCompactTokenCount(aiMsg.inputTokens),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = mutedColor,
                                maxLines = 1,
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(1.5.dp),
                        ) {
                            AiTokenArrowIcon(
                                up = false,
                                color = outputArrowColor,
                                modifier = Modifier.size(9.dp),
                            )
                            AiText(
                                text = formatCompactTokenCount(aiMsg.outputTokens),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = mutedColor,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // 重新生成图标按钮（替代复制/删除，支持普通回复与定时简报）
        Box(
            modifier = Modifier
                .size(23.dp)
                .clip(CircleShape)
                .background(pillBg)
                .border(0.8.dp, pillBorder, CircleShape)
                .semantics { contentDescription = "重新生成" }
                .clickable(role = Role.Button) { onRegenerate(aiMsg.id) },
            contentAlignment = Alignment.Center,
        ) {
            AiRegenerateIcon(
                color = actionFg,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

@Composable
private fun AiContextRingIcon(
    ratio: Float,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    val activeColor = when {
        ratio >= 0.90f -> Color(0xFFEF4444)
        ratio >= 0.75f -> Color(0xFFF59E0B)
        else -> AiGlowEffect.AccentCyan
    }
    Canvas(modifier = modifier) {
        val strokePx = 1.6.dp.toPx()
        val inset = strokePx / 2f
        val arcSize = Size(size.width - strokePx, size.height - strokePx)
        drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokePx),
        )
        drawArc(
            color = activeColor,
            startAngle = -90f,
            sweepAngle = (ratio.coerceIn(0.06f, 1f) * 360f),
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun AiSpeedBoltIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val path = Path().apply {
            moveTo(13.8f * sx, 2.0f * sy)
            lineTo(4.8f * sx, 13.5f * sy)
            lineTo(11.4f * sx, 13.5f * sy)
            lineTo(10.2f * sx, 22.0f * sy)
            lineTo(19.2f * sx, 10.5f * sy)
            lineTo(12.6f * sx, 10.5f * sy)
            close()
        }
        drawPath(path = path, color = color)
    }
}

@Composable
private fun AiTokenArrowIcon(
    up: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val strokePx = 1.5.dp.toPx()
        val cx = size.width / 2f
        val top = size.height * 0.16f
        val bottom = size.height * 0.84f
        val wingX = size.width * 0.28f
        val wingY = size.height * 0.30f
        val path = Path().apply {
            if (up) {
                moveTo(cx, bottom)
                lineTo(cx, top)
                moveTo(cx - wingX, top + wingY)
                lineTo(cx, top)
                lineTo(cx + wingX, top + wingY)
            } else {
                moveTo(cx, top)
                lineTo(cx, bottom)
                moveTo(cx - wingX, bottom - wingY)
                lineTo(cx, bottom)
                lineTo(cx + wingX, bottom - wingY)
            }
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
private fun AiRegenerateIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val strokePx = 1.45.dp.toPx()
        val inset = strokePx + 0.5.dp.toPx()
        val diameter = (size.minDimension - inset * 2f).coerceAtLeast(1f)
        val radius = diameter / 2f
        val cx = size.width / 2f
        val cy = size.height / 2f
        drawArc(
            color = color,
            startAngle = 35f,
            sweepAngle = 285f,
            useCenter = false,
            topLeft = Offset(cx - radius, cy - radius),
            size = Size(diameter, diameter),
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
        // 顺时针圆弧终点 320° (-40°) 处的切线箭头
        val tipX = cx + radius * 0.766f
        val tipY = cy - radius * 0.643f
        val head = (radius * 0.58f).coerceAtLeast(2.dp.toPx())
        val arrow = Path().apply {
            moveTo(tipX - head, tipY - head * 0.10f)
            lineTo(tipX, tipY)
            lineTo(tipX - head * 0.08f, tipY - head)
        }
        drawPath(
            path = arrow,
            color = color,
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
private fun AiCopyIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val strokePx = 1.4.dp.toPx()
        val w = size.width
        val h = size.height
        val r = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        // Back sheet
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.30f, h * 0.12f),
            size = Size(w * 0.56f, h * 0.62f),
            cornerRadius = r,
            style = Stroke(width = strokePx),
        )
        // Front sheet (L-shape outline)
        val front = Path().apply {
            moveTo(w * 0.28f, h * 0.30f)
            lineTo(w * 0.18f, h * 0.30f)
            lineTo(w * 0.18f, h * 0.86f)
            lineTo(w * 0.68f, h * 0.86f)
            lineTo(w * 0.68f, h * 0.76f)
        }
        drawPath(
            path = front,
            color = color,
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * 统一的四芒双星 AI 助手快捷入口图标（供桌面端左侧导航岛与 Android 顶栏共用）。
 */
@Composable
fun AiSparkleIcon(
    modifier: Modifier = Modifier,
    brush: Brush? = null,
    tint: Color? = null,
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        fun drawStar(cx: Float, cy: Float, r: Float, fillBrush: Brush?, fillColor: Color?) {
            val path = Path().apply {
                moveTo(cx * sx, (cy - r) * sy)
                quadraticTo(cx * sx, cy * sy, (cx + r) * sx, cy * sy)
                quadraticTo(cx * sx, cy * sy, cx * sx, (cy + r) * sy)
                quadraticTo(cx * sx, cy * sy, (cx - r) * sx, cy * sy)
                quadraticTo(cx * sx, cy * sy, cx * sx, (cy - r) * sy)
                close()
            }
            if (fillBrush != null) {
                drawPath(path = path, brush = fillBrush)
            } else if (fillColor != null) {
                drawPath(path = path, color = fillColor)
            }
        }
        val effectiveBrush = brush ?: if (tint == null) {
            Brush.linearGradient(
                colors = listOf(
                    AiGlowEffect.AccentCyan,
                    AiGlowEffect.AccentIndigo,
                    AiGlowEffect.AccentViolet,
                    AiGlowEffect.AccentMagenta,
                ),
                start = Offset(0f, 0f),
                end = Offset(size.width, size.height),
            )
        } else {
            null
        }
        drawStar(cx = 10.5f, cy = 13.0f, r = 8.2f, fillBrush = effectiveBrush, fillColor = tint)
        drawStar(cx = 18.6f, cy = 5.4f, r = 3.4f, fillBrush = effectiveBrush, fillColor = tint)
    }
}

@Composable
fun AiAssistantGeneratingBar(
    statusHint: String,
    isDark: Boolean,
    onStop: () -> Unit,
    isGenerating: Boolean = true,
    followUpMode: AiFollowUpMode = AiFollowUpMode.QUEUE,
    onFollowUpModeChange: (AiFollowUpMode) -> Unit = {},
    queuedMessages: List<AiPendingFollowUp> = emptyList(),
    pendingSteerMessages: List<AiPendingFollowUp> = emptyList(),
    onPromoteQueuedToSteer: (String) -> Unit = {},
    onRemoveQueued: (String) -> Unit = {},
    onSendNextQueued: () -> Unit = {},
    onClearQueued: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val phase by rememberContinuousAiPhase(
        active = isGenerating,
        fast = true,
        baseCyclesPerSec = 0.28f,
        fastCyclesPerSec = 0.42f,
    )
    val surfaceColor = if (isDark) Color(0xE8181C24) else Color(0xF5FFFFFF)
    val cardBorder = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f)
    val fgColor = if (isDark) Color(0xFFF1F5F9) else Color(0xFF0F172A)
    val subColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF475569)
    val segBg = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)
    val segActiveBg = if (isDark) Color(0xFF334155) else Color(0xFF0F172A)
    val segActiveFg = Color.White

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (pendingSteerMessages.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .clip(TraceCardShape)
                    .background(if (isDark) Color(0xE01A2234) else Color(0xF2EEF6FF))
                    .border(1.dp, AiGlowEffect.AccentCyan.copy(alpha = 0.45f), TraceCardShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                pendingSteerMessages.forEach { item ->
                    AiText(
                        text = "⚡ 待注入引导：${item.previewText}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (isDark) Color(0xFF7DD3FC) else Color(0xFF0369A1),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (queuedMessages.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .clip(TraceCardShape)
                    .background(surfaceColor)
                    .border(1.dp, cardBorder, TraceCardShape)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AiText(
                        text = "排队待发送 (${queuedMessages.size})",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = subColor,
                    )
                    if (!isGenerating) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(AiGlowEffect.AccentIndigo.copy(alpha = 0.20f))
                                .clickable(onClick = onSendNextQueued)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            AiText(
                                text = "立即发送",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isDark) Color(0xFFA5B4FC) else Color(0xFF4338CA),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onClearQueued)
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    ) {
                        AiText(
                            text = "清空",
                            fontSize = 10.sp,
                            color = subColor,
                        )
                    }
                }
                queuedMessages.take(4).forEachIndexed { idx, item ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AiText(
                            text = "${idx + 1}. ${item.previewText}",
                            fontSize = 11.5.sp,
                            color = fgColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isGenerating) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(AiGlowEffect.AccentViolet.copy(alpha = 0.20f))
                                    .clickable { onPromoteQueuedToSteer(item.id) }
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                            ) {
                                AiText(
                                    text = "⚡ 插话",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isDark) Color(0xFFD8B4FE) else Color(0xFF6B21A8),
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { onRemoveQueued(item.id) }
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                        ) {
                            AiText(
                                text = "✕",
                                fontSize = 10.sp,
                                color = subColor,
                            )
                        }
                    }
                }
                if (queuedMessages.size > 4) {
                    AiText(
                        text = "还有 ${queuedMessages.size - 4} 条待发送…",
                        fontSize = 10.sp,
                        color = subColor,
                    )
                }
            }
        }

        if (isGenerating) {
            Row(
                modifier = Modifier
                    .clip(GeneratingPillShape)
                    .background(surfaceColor)
                    .drawBehind {
                        val r = 20.dp.toPx()
                        val brush = AiGlowEffect.periodicLinearBrush(
                            phase = phase,
                            width = size.width,
                            height = size.height,
                        )
                        drawRoundRect(
                            brush = brush,
                            cornerRadius = CornerRadius(r, r),
                            style = Stroke(width = 1.5.dp.toPx()),
                            alpha = 0.88f,
                        )
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AiText(
                    text = "✦ ${statusHint.ifBlank { "AI 正在回复…" }}",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = fgColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                // 快速切换：排队 / 插话引导
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(segBg)
                        .padding(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(
                        AiFollowUpMode.QUEUE to "排队",
                        AiFollowUpMode.STEER to "插话",
                    ).forEach { (mode, shortLabel) ->
                        val active = followUpMode == mode
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) segActiveBg else Color.Transparent)
                                .clickable { onFollowUpModeChange(mode) }
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            AiText(
                                text = shortLabel,
                                fontSize = 10.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (active) segActiveFg else subColor,
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0x28EF4444))
                        .clickable(onClick = onStop)
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                ) {
                    AiText(
                        text = "■ 停止",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFEF4444),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiAssistantEmptyWelcomeCard(
    assistantName: String,
    subtitle: String,
    isConfigured: Boolean,
    isDark: Boolean,
    onOpenAiSettings: () -> Unit,
    onPickStarter: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardBg = if (isDark) Color(0xCC181C24) else Color(0xE8FFFFFF)
    val borderColor = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
    val titleColor = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val subColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF475569)
    val chipBg = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)

    val starters = listOf(
        "帮我看看哪些群聊有未读消息，挑重点汇报一下",
        "帮我总结一下最活跃的那个群今天聊了什么",
        "帮我模糊搜一下聊天记录里最近提到的好玩东西",
    )

    Column(
        modifier = modifier
            .clip(WelcomeCardShape)
            .background(cardBg)
            .border(1.dp, borderColor, WelcomeCardShape)
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AiText(
            text = "✦ $assistantName",
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = titleColor,
        )
        AiText(
            text = subtitle.ifBlank { "内置 BYOK AI 助手 · 支持日常对话、看图问答、自动总结群聊与模糊检索聊天记录" },
            fontSize = 12.sp,
            color = subColor,
        )
        if (!isConfigured) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(Color(0xFF38BDF8), Color(0xFF818CF8), Color(0xFFC084FC))))
                    .clickable(onClick = onOpenAiSettings)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                AiText(
                    text = "前往配置自有 AI API",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                starters.forEach { prompt ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(chipBg)
                            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
                            .clickable { onPickStarter(prompt) }
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                    ) {
                        AiText(
                            text = prompt,
                            fontSize = 11.5.sp,
                            color = titleColor,
                        )
                    }
                }
            }
            AiText(
                text = "提示：点击右侧边栏或顶栏详情可自定义头像、提示词、切换模型与管理隐私排除名单；发送 /新对话 可重置上下文。",
                fontSize = 10.5.sp,
                color = subColor,
            )
        }
    }
}
