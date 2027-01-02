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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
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
import org.jetbrains.skia.Bitmap as SkiaBitmap
import org.jetbrains.skia.Canvas as SkiaCanvas
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint as SkiaPaint
import org.jetbrains.skia.Rect as SkiaRect
import org.jetbrains.skia.SamplingMode
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.lang.ref.WeakReference
import java.security.MessageDigest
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

private class AiAvatarCacheKey(
    val length: Int,
    val sha256: ByteArray,
    val targetEdgePx: Int,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AiAvatarCacheKey) return false
        return length == other.length &&
            targetEdgePx == other.targetEdgePx &&
            sha256.contentEquals(other.sha256)
    }

    override fun hashCode(): Int {
        var h = length
        h = 31 * h + targetEdgePx
        h = 31 * h + sha256.contentHashCode()
        return h
    }
}

private const val MAX_AI_AVATAR_CACHE_ENTRIES = 4
private val aiAvatarBitmapCache = object : LinkedHashMap<AiAvatarCacheKey, ImageBitmap>(4, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<AiAvatarCacheKey, ImageBitmap>?): Boolean =
        size > MAX_AI_AVATAR_CACHE_ENTRIES
}

@Volatile
private var lastAiAvatarIdentityRef: WeakReference<String>? = null
@Volatile
private var lastAiAvatarFingerprint: ByteArray? = null

internal fun clearAiAvatarBitmapCache() {
    synchronized(aiAvatarBitmapCache) {
        aiAvatarBitmapCache.clear()
        lastAiAvatarIdentityRef = null
        lastAiAvatarFingerprint = null
    }
}

private fun fingerprintAiAvatarBase64(customBase64: String): ByteArray {
    val cachedRef = lastAiAvatarIdentityRef
    val cachedDigest = lastAiAvatarFingerprint
    if (cachedRef != null && cachedDigest != null && cachedRef.get() === customBase64) {
        return cachedDigest
    }
    val computed = MessageDigest.getInstance("SHA-256").digest(customBase64.toByteArray(Charsets.UTF_8))
    lastAiAvatarIdentityRef = WeakReference(customBase64)
    lastAiAvatarFingerprint = computed
    return computed
}

/**
 * Decodes and center-crops the custom AI avatar to an exact square of at least [targetEdgePx]
 * physical pixels (capped only by the source image's short side), guaranteeing zero upscaling
 * blur even for extreme aspect ratios while sharing one bitmap across all visible AI bubbles.
 */
internal fun decodeSharedAiAvatarBitmap(customBase64: String, targetEdgePx: Int): ImageBitmap? {
    if (customBase64.isBlank()) return null
    val safeEdge = targetEdgePx.coerceIn(32, 512)
    val digest = fingerprintAiAvatarBase64(customBase64)
    val key = AiAvatarCacheKey(
        length = customBase64.length,
        sha256 = digest,
        targetEdgePx = safeEdge,
    )
    synchronized(aiAvatarBitmapCache) {
        aiAvatarBitmapCache[key]?.let { return it }
    }
    val decoded = runCatching {
        val bytes = Base64.getDecoder().decode(customBase64.substringAfter("base64,", customBase64).trim())
        if (bytes.isEmpty()) return@runCatching null
        SkiaImage.makeFromEncoded(bytes).use { img ->
            val w = img.width
            val h = img.height
            if (w <= 0 || h <= 0) return@use null
            val cropSide = minOf(w, h)
            val srcLeft = (w - cropSide) * 0.5f
            val srcTop = (h - cropSide) * 0.5f
            val dstSide = minOf(cropSide, safeEdge).coerceAtLeast(1)
            val dstBmp = SkiaBitmap()
            var transferred = false
            try {
                dstBmp.allocPixels(ImageInfo.makeN32Premul(dstSide, dstSide))
                dstBmp.erase(0)
                SkiaCanvas(dstBmp).use { canvas ->
                    SkiaPaint().use { paint ->
                        canvas.drawImageRect(
                            image = img,
                            src = SkiaRect.makeXYWH(srcLeft, srcTop, cropSide.toFloat(), cropSide.toFloat()),
                            dst = SkiaRect.makeWH(dstSide.toFloat(), dstSide.toFloat()),
                            samplingMode = SamplingMode.MITCHELL,
                            paint = paint,
                            strict = false,
                        )
                    }
                }
                dstBmp.setImmutable()
                transferred = true
                dstBmp.asComposeImageBitmap()
            } finally {
                if (!transferred) {
                    dstBmp.close()
                }
            }
        }
    }.getOrNull() ?: return null
    synchronized(aiAvatarBitmapCache) {
        aiAvatarBitmapCache[key] = decoded
    }
    return decoded
}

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
        val targetPx = with(LocalDensity.current) { size.roundToPx() }
        val decodeMaxDimPx = resolveAvatarDecodeMaxPx(targetPx)
        val decodedBitmap = remember(customBase64, decodeMaxDimPx) {
            decodeSharedAiAvatarBitmap(customBase64, decodeMaxDimPx)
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
