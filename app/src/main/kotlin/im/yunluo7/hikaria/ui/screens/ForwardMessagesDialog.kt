// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.model.ForwardCardInfo
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.GroupDivider
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.TelegramMediaLoadingSpinner
import im.yunluo7.hikaria.ui.theme.LocalLoadOriginalImagesByDefault
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun ForwardMessagesDialog(
    initialCard: ForwardCardInfo,
    store: AppStore,
    onDismiss: () -> Unit,
    onPreviewImage: (items: List<GalleryImageItem>, index: Int, isSticker: Boolean) -> Unit,
) {
    var stack by remember(initialCard) { mutableStateOf(listOf(initialCard)) }
    val currentCard = stack.last()
    var resolvedResId by remember(currentCard) { mutableStateOf(currentCard.resId) }
    var loading by remember(currentCard) { mutableStateOf(true) }
    var errorMsg by remember(currentCard) { mutableStateOf<String?>(null) }
    var messages by remember(currentCard) { mutableStateOf<List<Message>>(emptyList()) }
    var profileTarget by remember { mutableStateOf<UserProfileTarget?>(null) }

    LaunchedEffect(currentCard) {
        loading = true
        errorMsg = null
        messages = emptyList()
        resolvedResId = currentCard.resId

        val primary = store.fetchForwardMessages(currentCard.resId, currentCard.fileName)
        val primaryList = primary.getOrNull()
        val needsFallback = primary.isFailure ||
            primaryList.isNullOrEmpty() ||
            MessageFormatter.isForwardErrorResult(primaryList)

        if (needsFallback) {
            val hasNestedFallback = currentCard.fallbackResId.isNotBlank() &&
                (currentCard.fallbackResId != currentCard.resId || currentCard.fileName != "MultiMsg")
            val hasTopLevelXmlFallback = !hasNestedFallback &&
                currentCard.fileName == "MultiMsg" &&
                currentCard.nestedFileName.isNotBlank() &&
                currentCard.nestedFileName != "MultiMsg"

            if (hasNestedFallback) {
                val fallback = store.fetchForwardMessages(currentCard.fallbackResId, "MultiMsg")
                val fallbackList = fallback.getOrNull()
                if (fallback.isSuccess && !fallbackList.isNullOrEmpty() && !MessageFormatter.isForwardErrorResult(fallbackList)) {
                    resolvedResId = currentCard.fallbackResId
                    loading = false
                    messages = fallbackList
                    return@LaunchedEffect
                }
            } else if (hasTopLevelXmlFallback) {
                val fallback = store.fetchForwardMessages(currentCard.resId, currentCard.nestedFileName)
                val fallbackList = fallback.getOrNull()
                if (fallback.isSuccess && !fallbackList.isNullOrEmpty() && !MessageFormatter.isForwardErrorResult(fallbackList)) {
                    loading = false
                    messages = fallbackList
                    return@LaunchedEffect
                }
            }
        }

        loading = false
        primary
            .onSuccess { list -> messages = list }
            .onFailure { err -> errorMsg = err.message ?: "无法读取合并转发消息" }
    }

    CenteredDialog(
        show = true,
        title = currentCard.title,
        summary = if (stack.size > 1) "嵌套转发 · 第 ${stack.size} 层" else currentCard.footer,
        onDismissRequest = onDismiss,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 140.dp, max = 380.dp),
            contentAlignment = Alignment.Center,
        ) {
            when {
                loading -> {
                    Text(
                        text = "正在拉取转发消息…",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                }
                errorMsg != null -> {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                }
                messages.isEmpty() -> {
                    Text(
                        text = "暂无可显示的转发内容",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(messages, key = { "${it.id}_${it.time}_${it.senderId}" }) { msg ->
                            ForwardMessageItem(
                                message = msg,
                                onPreviewImage = { tappedFile ->
                                    val isSticker = MessageVisualClassifier.isEffectiveSticker(
                                        tappedFile,
                                        MediaCacheKey.forMessageFile(msg.roomId, msg.id, tappedFile),
                                    )
                                    val galleryItems = mutableListOf<GalleryImageItem>()
                                    var tappedIdx = -1
                                    for (m in messages) {
                                        for (f in m.files) {
                                            if (!f.isImage) continue
                                            val isTarget = m.id == msg.id &&
                                                f.fid == tappedFile.fid &&
                                                f.url == tappedFile.url &&
                                                f.order == tappedFile.order
                                            val fSticker = MessageVisualClassifier.isEffectiveSticker(
                                                f,
                                                MediaCacheKey.forMessageFile(m.roomId, m.id, f),
                                            )
                                            if (isTarget || fSticker == isSticker) {
                                                if (isTarget && tappedIdx < 0) tappedIdx = galleryItems.size
                                                galleryItems.add(GalleryImageItem(m, f))
                                            }
                                        }
                                    }
                                    if (galleryItems.isNotEmpty() && tappedIdx >= 0) {
                                        onPreviewImage(galleryItems, tappedIdx, isSticker)
                                    } else {
                                        onPreviewImage(listOf(GalleryImageItem(msg, tappedFile)), 0, isSticker)
                                    }
                                },
                                onOpenNested = { nested ->
                                    val nextCard = MessageFormatter.resolveNestedForwardCard(
                                        parent = currentCard.copy(resId = resolvedResId),
                                        nested = nested,
                                    )
                                    stack = stack + nextCard
                                },
                                onAvatarClick = { uid, displayName ->
                                    profileTarget = UserProfileTarget(
                                        userId = uid,
                                        nameHint = displayName,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            if (stack.size > 1) {
                TextButton(
                    text = "返回上一层",
                    onClick = { stack = stack.dropLast(1) },
                )
            }
            TextButton(
                text = "关闭",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = onDismiss,
            )
        }
    }

    profileTarget?.let { target ->
        UserProfileDialog(
            target = target,
            store = store,
            onDismiss = { profileTarget = null },
            onStartPrivateChat = { uid, displayName ->
                profileTarget = null
                onDismiss()
                store.openPrivateChat(uid, displayName)
            },
        )
    }
}

@Composable
private fun ForwardMessageItem(
    message: Message,
    onPreviewImage: (MessageFile) -> Unit,
    onOpenNested: (ForwardCardInfo) -> Unit,
    onAvatarClick: ((Long, String) -> Unit)? = null,
) {
    val nestedCard = remember(message.content, message.code) {
        MessageFormatter.parseForwardCard(message.content, message.code)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChatAvatar(
                id = message.senderId,
                name = message.username,
                isGroup = false,
                size = 24.dp,
                modifier = Modifier
                    .clip(CircleShape)
                    .then(
                        if (message.senderId > 0L && onAvatarClick != null) {
                            Modifier.clickable {
                                onAvatarClick(
                                    message.senderId,
                                    message.username.ifBlank { message.senderId.toString() },
                                )
                            }
                        } else {
                            Modifier
                        },
                    ),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = message.username.ifBlank { message.senderId.toString() },
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = message.timestamp,
                fontSize = 10.sp,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        message.files.forEach { file ->
            if (file.isImage && file.url.isNotBlank()) {
                val ratio = if ((file.width ?: 0) > 0 && (file.height ?: 0) > 0) {
                    (file.width!!.toFloat() / file.height!!.toFloat()).coerceIn(0.35f, 4.5f)
                } else {
                    1.5f
                }
                var isLoading by remember(message.id, file.url) { mutableStateOf(false) }
                val loadOriginalByDefault = LocalLoadOriginalImagesByDefault.current
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp)
                        .aspectRatio(ratio)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MiuixTheme.colorScheme.surfaceContainer)
                        .clickable { onPreviewImage(file) },
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = CachedMediaImage(
                            cacheKey = MediaCacheKey.forMessageFile(message.roomId, message.id, file),
                            roomId = message.roomId,
                            messageId = message.id,
                            category = MediaCacheKey.categoryForFile(file),
                            url = file.url,
                            fileName = file.name,
                            mimeType = file.type,
                            preferThumbnail = !loadOriginalByDefault,
                        ),
                        contentDescription = file.name ?: "转发图片",
                        contentScale = ContentScale.Fit,
                        onLoading = { isLoading = true },
                        onSuccess = { isLoading = false },
                        onError = { isLoading = false },
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (isLoading) {
                        TelegramMediaLoadingSpinner(size = 32.dp)
                    }
                }
            }
        }
        if (nestedCard != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MiuixTheme.colorScheme.surfaceContainer)
                    .clickable { onOpenNested(nestedCard) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(
                    text = nestedCard.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                nestedCard.previewLines.forEach { line ->
                    Text(
                        text = MessageFormatter.toPlainPreviewText(line),
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                GroupDivider()
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = nestedCard.footer,
                    fontSize = 10.sp,
                    color = MiuixTheme.colorScheme.primary,
                )
            }
        }
        if (message.isMarkdown && nestedCard == null && message.content.isNotBlank()) {
            val context = LocalContext.current
            MarkdownMessageContent(
                content = message.content,
                textColor = MiuixTheme.colorScheme.onSurface,
                onLinkClick = { url ->
                    if (MessageFormatter.isExternalHttpUrl(url)) {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    }
                },
                onImageClick = { url, alt ->
                    onPreviewImage(
                        MessageFile(
                            type = "image/png",
                            url = url,
                            name = alt.ifBlank { null },
                        ),
                    )
                },
            )
        } else {
            val cleanText = remember(message.content, nestedCard) {
                val base = if (nestedCard != null) MessageFormatter.stripForwardMarkers(message.content) else message.content
                MessageFormatter.toPlainPreviewText(base)
            }
            if (cleanText.isNotBlank()) {
                Text(
                    text = cleanText,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = MiuixTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
