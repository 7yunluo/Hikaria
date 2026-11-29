// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.model.ForwardCardInfo
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.LocalLoadOriginalImagesByDefault
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton

@Composable
fun ForwardMessagesDialog(
    initialCard: ForwardCardInfo,
    store: AppStore,
    onOpenImageViewer: (urls: List<String>, initialIndex: Int) -> Unit,
    onOpenUserProfile: (UserProfileTarget) -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var stack by remember(initialCard) { mutableStateOf(listOf(initialCard)) }
    val currentCard = stack.last()

    var loading by remember(currentCard) { mutableStateOf(true) }
    var errorMsg by remember(currentCard) { mutableStateOf<String?>(null) }
    var messages by remember(currentCard) { mutableStateOf<List<Message>>(emptyList()) }

    LaunchedEffect(currentCard) {
        loading = true
        errorMsg = null
        messages = emptyList()

        val primary = store.fetchForwardMessages(currentCard.resId, currentCard.fileName)
        val primaryList = primary.getOrNull()
        val needsFallback = primary.isFailure ||
            primaryList.isNullOrEmpty() ||
            MessageFormatter.isForwardErrorResult(primaryList)

        if (!needsFallback) {
            loading = false
            messages = primaryList.orEmpty()
        } else {
            val hasNestedFallback = currentCard.fallbackResId.isNotBlank() &&
                (currentCard.fallbackResId != currentCard.resId || currentCard.fileName != "MultiMsg")
            val hasTopXmlFallback = !hasNestedFallback &&
                currentCard.fileName == "MultiMsg" &&
                currentCard.nestedFileName.isNotBlank() &&
                currentCard.nestedFileName != "MultiMsg"

            when {
                hasNestedFallback -> {
                    val fb = store.fetchForwardMessages(currentCard.fallbackResId, "MultiMsg")
                    val fbList = fb.getOrNull()
                    loading = false
                    if (fb.isSuccess && !fbList.isNullOrEmpty() && !MessageFormatter.isForwardErrorResult(fbList)) {
                        messages = fbList
                    } else {
                        errorMsg = fb.exceptionOrNull()?.message ?: "合并转发消息加载失败"
                    }
                }
                hasTopXmlFallback -> {
                    val fb = store.fetchForwardMessages(currentCard.resId, currentCard.nestedFileName)
                    val fbList = fb.getOrNull()
                    loading = false
                    if (fb.isSuccess && !fbList.isNullOrEmpty() && !MessageFormatter.isForwardErrorResult(fbList)) {
                        messages = fbList
                    } else {
                        errorMsg = fb.exceptionOrNull()?.message ?: "合并转发消息加载失败"
                    }
                }
                else -> {
                    loading = false
                    errorMsg = primary.exceptionOrNull()?.message ?: "合并转发消息为空或已过期"
                }
            }
        }
    }

    DesktopModalDialog(
        title = currentCard.title.ifBlank { "聊天记录" },
        subtitle = if (stack.size > 1) "嵌套第 ${stack.size} 层 · ${currentCard.footer}" else currentCard.footer,
        onDismiss = {
            if (stack.size > 1) stack = stack.dropLast(1) else onDismiss()
        },
        width = 620.dp,
        maxHeight = 680.dp,
        headerActions = if (stack.size > 1) {
            {
                TextButton(text = "返回上一层", onClick = { stack = stack.dropLast(1) })
            }
        } else null,
    ) {
        when {
            loading -> {
                Box(
                    modifier = Modifier.fillMaxWidth().height(240.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("正在拉取合并转发消息…", fontSize = 13.sp, color = liuli.onGlassSecondary)
                }
            }
            errorMsg != null -> {
                Box(
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(errorMsg.orEmpty(), fontSize = 13.sp, color = liuli.onGlassSecondary)
                }
            }
            messages.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("暂无聊天记录内容", fontSize = 13.sp, color = liuli.onGlassSecondary)
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(messages) { msg ->
                        val senderName = msg.username.ifBlank { msg.senderId.toString() }
                        val nestedCard = remember(msg.content, msg.code) {
                            MessageFormatter.parseForwardCard(msg.content, msg.code)
                        }
                        val plainText = remember(msg.content, msg.code, msg.isMarkdown) {
                            MessageFormatter.toPlainPreviewText(
                                MessageFormatter.stripForwardMarkers(msg.content),
                                msg.code,
                                msg.isMarkdown,
                            )
                        }
                        val imageUrls = remember(msg.files) {
                            msg.files.filter { it.isImage && it.url.isNotBlank() }.map { it.url }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(liuli.surfaceCard)
                                .border(1.dp, liuli.hairline, RoundedCornerShape(12.dp))
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ChatAvatar(
                                id = msg.senderId,
                                name = senderName,
                                isGroup = false,
                                size = 32.dp,
                                onClick = {
                                    if (msg.senderId > 0L) {
                                        onOpenUserProfile(UserProfileTarget(msg.senderId, senderName))
                                    }
                                },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = senderName,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = liuli.onGlass,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = "${msg.date} ${msg.timestamp}",
                                        fontSize = 11.sp,
                                        color = liuli.onGlassSecondary,
                                    )
                                }
                                if (plainText.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = plainText,
                                        fontSize = 13.sp,
                                        color = liuli.onGlass,
                                    )
                                }
                                if (imageUrls.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        imageUrls.forEachIndexed { idx, imgUrl ->
                                            val imgFile = msg.files.firstOrNull { it.url == imgUrl }
                                            Box(
                                                modifier = Modifier
                                                    .width(120.dp)
                                                    .height(96.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { onOpenImageViewer(imageUrls, idx) },
                                            ) {
                                                CachedMediaImage(
                                                    cacheKey = if (imgFile != null) {
                                                        MediaCacheKey.forMessageFile(msg.roomId, msg.id, imgFile)
                                                    } else {
                                                        "fwd_${imgUrl.hashCode()}"
                                                    },
                                                    roomId = msg.roomId,
                                                    messageId = msg.id,
                                                    category = MediaCacheCategory.PHOTOS,
                                                    url = imgUrl,
                                                    preferThumbnail = !LocalLoadOriginalImagesByDefault.current,
                                                    contentScale = ContentScale.Crop,
                                                    animated = false,
                                                    maxDimensionPx = 360,
                                                    spinnerSize = 32.dp,
                                                    modifier = Modifier.fillMaxWidth().height(96.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                                if (nestedCard != null) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(liuli.brand.copy(alpha = 0.12f))
                                            .border(1.dp, liuli.brand.copy(alpha = 0.30f), RoundedCornerShape(10.dp))
                                            .clickable {
                                                stack = stack + MessageFormatter.resolveNestedForwardCard(currentCard, nestedCard)
                                            }
                                            .padding(9.dp),
                                    ) {
                                        Text(
                                            text = nestedCard.title,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = liuli.brand,
                                        )
                                        nestedCard.previewLines.forEach { line ->
                                            Text(
                                                text = line,
                                                fontSize = 11.sp,
                                                color = liuli.onGlassSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
