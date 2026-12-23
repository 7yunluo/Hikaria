// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.voice

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner

private val DialogShape = RoundedCornerShape(22.dp)
private val ButtonShape = RoundedCornerShape(999.dp)
private val QrContainerShape = RoundedCornerShape(16.dp)

/**
 * Standalone modal card displayed when the voice sidecar requires QR code authentication.
 */
@Composable
fun VoiceLoginQrCard(
    qrBase64: String?,
    isLoading: Boolean,
    errorMessage: String?,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    qrContent: @Composable (String) -> Unit,
    modifier: Modifier = Modifier,
    onSaveQr: ((String) -> Unit)? = null,
) {
    val hasQr = !qrBase64.isNullOrBlank()
    Column(
        modifier = modifier
            .widthIn(min = 308.dp, max = 360.dp)
            .clip(DialogShape)
            .background(Color(0xFF1E222A))
            .border(1.dp, Color.White.copy(alpha = 0.14f), DialogShape)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BasicText(
                text = "语音 Sidecar 登录",
                style = TextStyle(
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            BasicText(
                text = "请使用手机 QQ 扫描下方二维码",
                style = TextStyle(
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                ),
            )
        }

        Box(
            modifier = Modifier
                .size(268.dp)
                .clip(QrContainerShape)
                .background(if (hasQr) Color.White else Color.White.copy(alpha = 0.08f))
                .padding(if (hasQr) 14.dp else 0.dp),
            contentAlignment = Alignment.Center,
        ) {
            when {
                isLoading && !hasQr -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MediaLoadingSpinner(size = 28.dp, showBackdrop = false, ringColor = Color.White)
                        BasicText(
                            text = "获取二维码中…",
                            style = TextStyle(
                                color = Color.White.copy(alpha = 0.76f),
                                fontSize = 13.sp,
                            ),
                        )
                    }
                }
                hasQr -> {
                    qrContent(qrBase64!!)
                }
                else -> {
                    BasicText(
                        text = errorMessage ?: "暂时无法获取二维码",
                        style = TextStyle(
                            color = Color(0xFFFFB4A9),
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                        ),
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }

        if (hasQr && !errorMessage.isNullOrBlank()) {
            BasicText(
                text = errorMessage,
                style = TextStyle(
                    color = Color(0xFFFFB4A9),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                ),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            BasicText(
                text = if (isLoading) "刷新中…" else "刷新二维码",
                style = TextStyle(
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                ),
                modifier = Modifier
                    .clip(ButtonShape)
                    .background(Color(0xFF3B82F6).copy(alpha = if (isLoading) 0.55f else 0.92f))
                    .clickable(enabled = !isLoading, onClick = onRefresh)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
            if (hasQr && onSaveQr != null) {
                BasicText(
                    text = "保存二维码",
                    style = TextStyle(
                        color = Color.White.copy(alpha = 0.94f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    modifier = Modifier
                        .clip(ButtonShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .clickable { onSaveQr(qrBase64!!) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
            BasicText(
                text = "关闭",
                style = TextStyle(
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                ),
                modifier = Modifier
                    .clip(ButtonShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}
