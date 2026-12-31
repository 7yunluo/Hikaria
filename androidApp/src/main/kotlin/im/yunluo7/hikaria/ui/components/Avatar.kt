// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.model.buildQqAvatarUrl
import im.yunluo7.hikaria.protocol.ANONYMOUS_SELF_SENDER_ID
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import im.yunluo7.hikaria.ui.theme.MaterialSchemes
import im.yunluo7.hikaria.ui.theme.PaletteSeeds
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

private val avatarPaletteCache = ConcurrentHashMap<Int, Pair<Color, Color>>()

object AvatarRefreshState {
    private val versions = ConcurrentHashMap<Long, MutableLongState>()

    private fun stateFor(entityId: Long): MutableLongState =
        versions.computeIfAbsent(entityId) { mutableLongStateOf(0L) }

    fun versionFor(entityId: Long): Long = stateFor(entityId).longValue

    fun bump(entityId: Long) {
        if (entityId == 0L) return
        val state = stateFor(entityId)
        state.longValue = state.longValue + 1L
    }

    fun clear() {
        versions.clear()
    }
}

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

@Composable
fun ChatAvatar(
    id: Long,
    name: String,
    isGroup: Boolean,
    size: Dp = 46.dp,
    online: Boolean? = null,
    avatarUrl: String? = buildQqAvatarUrl(id),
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
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
        Box(modifier = modifier.size(size)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(Brush.linearGradient(AI_AVATAR_GRADIENT))
                    .border(1.5.dp, Brush.sweepGradient(AI_AVATAR_GRADIENT + AI_AVATAR_GRADIENT.first()), CircleShape),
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
    val context = LocalContext.current
    val density = LocalDensity.current
    val sizePx = with(density) { size.roundToPx().coerceAtLeast(1) }
    val avatarVersion = AvatarRefreshState.versionFor(id)
    val imageRequest = remember(context, id, avatarUrl, sizePx, avatarVersion) {
        avatarUrl?.takeIf { it.isNotBlank() }?.let { url ->
            val cacheKey = MediaCacheKey.forAvatar(id, url)
            val model = CachedMediaImage(
                cacheKey = cacheKey,
                roomId = 0L,
                messageId = "",
                category = MediaCacheCategory.AVATARS,
                url = url,
                mimeType = "image/jpeg",
            )
            ImageRequest.Builder(context)
                .data(model)
                .size(sizePx, sizePx)
                .precision(Precision.INEXACT)
                .memoryCacheKey("${cacheKey}@${sizePx}#v$avatarVersion")
                .apply {
                    if (avatarVersion > 0L) {
                        placeholderMemoryCacheKey("${cacheKey}@${sizePx}#v${avatarVersion - 1L}")
                    }
                }
                .crossfade(false)
                .build()
        }
    }

    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(bgColor),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initial,
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.SemiBold,
                color = fgColor,
                maxLines = 1,
            )
            if (imageRequest != null) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        if (online != null && !isGroup) {
            val dotColor = if (online) chatColors.onlineGreen else chatColors.offlineGray
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 1.dp, y = 1.dp)
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(MiuixTheme.colorScheme.background)
                    .border(2.dp, MiuixTheme.colorScheme.background, CircleShape)
                    .background(dotColor, CircleShape),
            )
        }
    }
}
