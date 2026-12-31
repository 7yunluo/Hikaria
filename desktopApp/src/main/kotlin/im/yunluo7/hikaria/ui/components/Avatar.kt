// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.model.buildQqAvatarUrl
import im.yunluo7.hikaria.protocol.ANONYMOUS_SELF_SENDER_ID
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import im.yunluo7.hikaria.ui.theme.MaterialSchemes
import im.yunluo7.hikaria.ui.theme.PaletteSeeds
import org.jetbrains.skia.Image as SkiaImage
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

private val avatarPaletteCache = ConcurrentHashMap<Int, Pair<Color, Color>>()

private fun cachedAvatarPalette(id: Long, isDark: Boolean): Pair<Color, Color> {
    val presetIdx = abs((id % PaletteSeeds.presets.size).toInt())
    val cacheKey = (presetIdx shl 1) or (if (isDark) 1 else 0)
    return avatarPaletteCache.getOrPut(cacheKey) {
        val seed = PaletteSeeds.presets[presetIdx]
        val scheme = MaterialSchemes.tonalSpot(seed, isDark)
        Color(scheme.primaryContainer) to Color(scheme.onPrimaryContainer)
    }
}

val LocalForceDefaultAvatar = compositionLocalOf { false }
val LocalAiAssistantAvatarBase64 = compositionLocalOf { "" }

private val AI_AVATAR_GRADIENT = listOf(
    Color(0xFF38BDF8),
    Color(0xFF818CF8),
    Color(0xFFC084FC),
    Color(0xFFF472B6),
)

private fun resolveAvatarDecodeMaxPx(targetPx: Int): Int = when {
    targetPx <= 64 -> 64
    targetPx <= 96 -> 96
    targetPx <= 128 -> 128
    targetPx <= 192 -> 192
    targetPx <= 256 -> 256
    else -> targetPx.coerceAtMost(512)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatAvatar(
    id: Long,
    name: String,
    isGroup: Boolean,
    size: Dp = 44.dp,
    online: Boolean? = null,
    avatarUrl: String? = buildQqAvatarUrl(id),
    onClick: (() -> Unit)? = null,
    onDoubleClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val chatColors = LocalChatColors.current
    val forceDefaultAvatar = LocalForceDefaultAvatar.current
    if (AiAssistantIds.isAiAssistantRoom(id)) {
        val customBase64 = LocalAiAssistantAvatarBase64.current
        val decodedBitmap = remember(customBase64) {
            if (customBase64.isBlank()) null
            else runCatching {
                val bytes = Base64.getDecoder().decode(customBase64.substringAfter("base64,", customBase64).trim())
                SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
            }.getOrNull()
        }
        val clickModifier = when {
            onDoubleClick != null -> Modifier.combinedClickable(
                onClick = { onClick?.invoke() },
                onDoubleClick = onDoubleClick,
            )
            onClick != null -> Modifier.clickable(onClick = onClick)
            else -> Modifier
        }
        Box(modifier = modifier.size(size)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(Brush.linearGradient(AI_AVATAR_GRADIENT))
                    .border(1.5.dp, Brush.sweepGradient(AI_AVATAR_GRADIENT + AI_AVATAR_GRADIENT.first()), CircleShape)
                    .then(clickModifier),
                contentAlignment = Alignment.Center,
            ) {
                if (decodedBitmap != null) {
                    Image(
                        bitmap = decodedBitmap,
                        contentDescription = name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = "✦",
                        fontSize = (size.value * 0.46f).sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
            }
        }
        return
    }
    if (forceDefaultAvatar) {
        val (bgColor, fgColor) = if (id == ANONYMOUS_SELF_SENDER_ID || id <= 0L) {
            MiuixTheme.colorScheme.surfaceContainerHigh to MiuixTheme.colorScheme.onSurfaceVariantSummary
        } else {
            cachedAvatarPalette(id, chatColors.isDark)
        }
        Box(modifier = modifier.size(size)) {
            DefaultAvatarSilhouette(
                backgroundColor = bgColor,
                foregroundColor = fgColor,
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }
    val (bgColor, fgColor) = cachedAvatarPalette(id, chatColors.isDark)
    val initial = remember(name) { name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?" }
    val avatarVersion = AvatarRefreshState.versionFor(id)
    val cleanUrl = avatarUrl?.trim().orEmpty()
    val cacheKey = remember(id, cleanUrl) {
        if (cleanUrl.isNotEmpty()) MediaCacheKey.forAvatar(id, cleanUrl) else ""
    }

    val clickModifier = when {
        onDoubleClick != null -> Modifier.combinedClickable(
            onClick = { onClick?.invoke() },
            onDoubleClick = onDoubleClick,
        )
        onClick != null -> Modifier.clickable(onClick = onClick)
        else -> Modifier
    }

    Box(
        modifier = modifier.size(size),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(bgColor)
                .then(clickModifier),
            contentAlignment = Alignment.Center,
        ) {
            if (cleanUrl.isNotEmpty()) {
                val targetPx = with(LocalDensity.current) { size.roundToPx() }
                val decodeMaxDimPx = resolveAvatarDecodeMaxPx(targetPx)
                CachedMediaImage(
                    cacheKey = cacheKey,
                    roomId = 0L,
                    messageId = "",
                    category = MediaCacheCategory.AVATARS,
                    url = cleanUrl,
                    mimeType = "image/jpeg",
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    animated = false,
                    refreshToken = avatarVersion,
                    maxDimensionPx = decodeMaxDimPx,
                    showLoadingSpinner = false,
                    modifier = Modifier.fillMaxSize(),
                    placeholder = {
                        Text(
                            text = initial,
                            fontSize = (size.value * 0.42f).sp,
                            fontWeight = FontWeight.SemiBold,
                            color = fgColor,
                            maxLines = 1,
                        )
                    },
                )
            } else {
                Text(
                    text = initial,
                    fontSize = (size.value * 0.42f).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = fgColor,
                    maxLines = 1,
                )
            }
        }
        if (online != null && !isGroup) {
            val dotColor = if (online) chatColors.onlineGreen else chatColors.offlineGray
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 1.dp, y = 1.dp)
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(MiuixTheme.colorScheme.background)
                    .border(2.dp, MiuixTheme.colorScheme.background, CircleShape)
                    .background(dotColor, CircleShape),
            )
        }
    }
}
