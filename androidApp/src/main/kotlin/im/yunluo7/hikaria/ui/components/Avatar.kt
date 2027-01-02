// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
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
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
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
import java.lang.ref.WeakReference
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicLongArray
import kotlin.math.abs

private val avatarPaletteCache = ConcurrentHashMap<Int, Pair<Color, Color>>()

private data class AiAvatarCacheKey(
    val fingerprint: String,
    val targetPx: Int,
)

private val aiAvatarBitmapCache = object : LruCache<AiAvatarCacheKey, ImageBitmap>(6) {}
private val aiAvatarFingerprintLock = Any()
private var lastAiBase64Ref: WeakReference<String>? = null
private var lastAiBase64Fingerprint: String = ""

private fun fingerprintAiAvatarBase64(base64: String): String {
    synchronized(aiAvatarFingerprintLock) {
        if (lastAiBase64Ref?.get() === base64 && lastAiBase64Fingerprint.isNotEmpty()) {
            return lastAiBase64Fingerprint
        }
    }
    val digest = MessageDigest.getInstance("SHA-256").digest(base64.toByteArray(Charsets.UTF_8))
    val hex = buildString(digest.size * 2 + 12) {
        append(base64.length)
        append(':')
        for (b in digest) {
            val v = b.toInt() and 0xFF
            append("0123456789abcdef"[v ushr 4])
            append("0123456789abcdef"[v and 0x0F])
        }
    }
    synchronized(aiAvatarFingerprintLock) {
        lastAiBase64Ref = WeakReference(base64)
        lastAiBase64Fingerprint = hex
    }
    return hex
}

internal fun clearAiAvatarCache() {
    synchronized(aiAvatarBitmapCache) {
        aiAvatarBitmapCache.evictAll()
    }
    synchronized(aiAvatarFingerprintLock) {
        lastAiBase64Ref = null
        lastAiBase64Fingerprint = ""
    }
}

private fun decodeAiAvatarCached(base64: String, targetPx: Int): ImageBitmap? {
    if (base64.isBlank()) return null
    val safeTargetPx = targetPx.coerceAtLeast(1)
    val key = AiAvatarCacheKey(
        fingerprint = fingerprintAiAvatarBase64(base64),
        targetPx = safeTargetPx,
    )
    synchronized(aiAvatarBitmapCache) {
        aiAvatarBitmapCache.get(key)?.let { return it }
    }
    val decoded = runCatching {
        val bytes = Base64.getDecoder().decode(base64.substringAfter("base64,", base64).trim())
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        var sampleSize = 1
        if (rawW > 0 && rawH > 0) {
            val minSide = minOf(rawW, rawH)
            // Keep decoded dimensions >= full physical pixel size (zero visual degradation).
            while (minSide / (sampleSize * 2) >= safeTargetPx) {
                sampleSize *= 2
            }
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize.coerceAtLeast(1)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
    }.getOrNull() ?: return null
    synchronized(aiAvatarBitmapCache) {
        aiAvatarBitmapCache.put(key, decoded)
    }
    return decoded
}

object AvatarRefreshState {
    private const val STRIPE_COUNT = 16
    private const val MAX_TRACKED_VERSIONS = 512

    private class VersionEntry(
        val counter: AtomicLong = AtomicLong(1L),
        val state: MutableLongState = mutableLongStateOf(1L),
    )

    private val lock = Any()
    private val versions = LinkedHashMap<Long, VersionEntry>(32, 0.75f, true)
    private val atomicStripeEpochs = AtomicLongArray(STRIPE_COUNT)
    private val stripeEpochs = Array(STRIPE_COUNT) { mutableLongStateOf(0L) }
    private val keyEpoch = AtomicLong(0L)

    private fun stripeIndex(entityId: Long): Int =
        ((entityId xor (entityId ushr 32)).toInt() and Int.MAX_VALUE) % STRIPE_COUNT

    fun versionFor(entityId: Long): Long {
        val entry = synchronized(lock) { versions[entityId] }
        if (entry != null) {
            return entry.state.longValue
        }
        // Subscribe only to this entity's stripe (1/16th blast radius) without allocating state on cold reads.
        @Suppress("UNUSED_EXPRESSION")
        stripeEpochs[stripeIndex(entityId)].longValue
        return 0L
    }

    fun cacheKeyEpoch(): Long = keyEpoch.get()

    fun bump(entityId: Long) {
        if (entityId == 0L) return
        var existingToUpdate: VersionEntry? = null
        var evictedEntries: MutableList<VersionEntry>? = null
        var firstBumpStripe = -1
        var nextStripeEpoch = 0L
        synchronized(lock) {
            val existing = versions[entityId]
            if (existing != null) {
                existing.counter.incrementAndGet()
                existingToUpdate = existing
            } else {
                while (versions.size >= MAX_TRACKED_VERSIONS) {
                    val eldestKey = versions.keys.firstOrNull() ?: break
                    val removed = versions.remove(eldestKey)
                    if (removed != null) {
                        if (evictedEntries == null) evictedEntries = ArrayList(2)
                        evictedEntries!!.add(removed)
                    }
                }
                if (evictedEntries != null) {
                    keyEpoch.incrementAndGet()
                }
                versions[entityId] = VersionEntry()
                firstBumpStripe = stripeIndex(entityId)
                nextStripeEpoch = atomicStripeEpochs.incrementAndGet(firstBumpStripe)
            }
        }
        // Mutate Compose snapshot states strictly outside `lock` to prevent lock-order inversion deadlocks.
        val target = existingToUpdate
        if (target != null) {
            writeStateSafely { target.state.longValue = target.counter.get() }
        } else if (firstBumpStripe >= 0) {
            val evicted = evictedEntries
            val stripeIdx = firstBumpStripe
            val epochVal = nextStripeEpoch
            writeStateSafely {
                evicted?.forEach { it.state.longValue = 0L }
                stripeEpochs[stripeIdx].longValue = epochVal
            }
        }
    }

    fun clear() {
        val clearedEntries: List<VersionEntry>
        val nextEpochs: LongArray
        synchronized(lock) {
            if (versions.isEmpty()) return
            clearedEntries = versions.values.toList()
            versions.clear()
            keyEpoch.incrementAndGet()
            nextEpochs = LongArray(STRIPE_COUNT) { i -> atomicStripeEpochs.incrementAndGet(i) }
        }
        // Mutate Compose snapshot states strictly outside `lock` and notify all previously tracked readers.
        writeStateSafely {
            for (entry in clearedEntries) {
                entry.state.longValue = 0L
            }
            for (i in 0 until STRIPE_COUNT) {
                stripeEpochs[i].longValue = nextEpochs[i]
            }
        }
    }

    private inline fun writeStateSafely(crossinline block: () -> Unit) {
        runCatching {
            Snapshot.withMutableSnapshot { block() }
        }.onFailure {
            block()
        }
    }

    internal fun trackedCount(): Int = synchronized(lock) { versions.size }

    internal fun stripeIndexForTest(entityId: Long): Int = stripeIndex(entityId)

    internal fun stripeEpochForTest(stripe: Int): Long = stripeEpochs[stripe].longValue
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
        val density = LocalDensity.current
        val aiSizePx = with(density) { size.roundToPx().coerceAtLeast(1) }
        val decodedBitmap = remember(customBase64, aiSizePx) {
            decodeAiAvatarCached(customBase64, aiSizePx)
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
    val avatarEpoch = AvatarRefreshState.cacheKeyEpoch()
    val imageRequest = remember(context, id, avatarUrl, sizePx, avatarEpoch, avatarVersion) {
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
                .memoryCacheKey("${cacheKey}@${sizePx}#e${avatarEpoch}v$avatarVersion")
                .apply {
                    if (avatarVersion > 0L) {
                        placeholderMemoryCacheKey("${cacheKey}@${sizePx}#e${avatarEpoch}v${avatarVersion - 1L}")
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
