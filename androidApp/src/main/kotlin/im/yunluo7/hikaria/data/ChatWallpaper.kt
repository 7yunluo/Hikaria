// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.Immutable
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

enum class ChatWallpaperType(val id: String) {
    DEFAULT("default"),
    SOLID("solid"),
    GRADIENT("gradient"),
    IMAGE("image"),
    ;

    companion object {
        fun fromId(id: String?): ChatWallpaperType =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

@Immutable
data class ChatWallpaper(
    val type: ChatWallpaperType = ChatWallpaperType.DEFAULT,
    val presetId: String? = null,
    val primaryColor: Int = 0,
    val secondaryColor: Int = 0,
    val imagePath: String? = null,
    val dimAlpha: Float = 0.15f,
    val blurDp: Float = 0f,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("type", type.id)
        if (!presetId.isNullOrBlank()) put("presetId", presetId)
        put("primaryColor", primaryColor)
        put("secondaryColor", secondaryColor)
        if (!imagePath.isNullOrBlank()) put("imagePath", imagePath)
        put("dimAlpha", dimAlpha.toDouble())
        put("blurDp", blurDp.toDouble())
    }

    companion object {
        fun fromJson(obj: JSONObject?): ChatWallpaper {
            if (obj == null) return ChatWallpaper()
            val type = ChatWallpaperType.fromId(obj.optString("type", ChatWallpaperType.DEFAULT.id))
            val presetId = obj.opt("presetId")
                ?.takeUnless { it == JSONObject.NULL }
                ?.toString()
                ?.takeIf { it.isNotBlank() }
            val imagePath = obj.opt("imagePath")
                ?.takeUnless { it == JSONObject.NULL }
                ?.toString()
                ?.takeIf { it.isNotBlank() }
            return ChatWallpaper(
                type = type,
                presetId = presetId,
                primaryColor = obj.optInt("primaryColor", 0),
                secondaryColor = obj.optInt("secondaryColor", 0),
                imagePath = imagePath,
                dimAlpha = obj.optDouble("dimAlpha", 0.15).toFloat().coerceIn(0f, 0.7f),
                blurDp = obj.optDouble("blurDp", 0.0).toFloat().coerceIn(0f, 24f),
            )
        }

        fun encodeRoomMap(map: Map<Long, ChatWallpaper>): String {
            if (map.isEmpty()) return ""
            val root = JSONObject()
            map.forEach { (roomId, wallpaper) ->
                root.put(roomId.toString(), wallpaper.toJson())
            }
            return root.toString()
        }

        fun decodeRoomMap(raw: String?): Map<Long, ChatWallpaper> {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return emptyMap()
            return runCatching {
                val root = JSONObject(trimmed)
                buildMap {
                    val keys = root.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val roomId = key.toLongOrNull() ?: continue
                        val obj = root.optJSONObject(key) ?: continue
                        put(roomId, fromJson(obj))
                    }
                }
            }.getOrElse { emptyMap() }
        }
    }
}

data class ChatWallpaperPreset(
    val id: String,
    val name: String,
    val wallpaper: ChatWallpaper,
)

object ChatWallpaperPresets {
    val all: List<ChatWallpaperPreset> = listOf(
        ChatWallpaperPreset(
            id = "default",
            name = "跟随主题",
            wallpaper = ChatWallpaper(type = ChatWallpaperType.DEFAULT, presetId = "default"),
        ),
        ChatWallpaperPreset(
            id = "tg_classic_green",
            name = "经典翠绿",
            wallpaper = ChatWallpaper(
                type = ChatWallpaperType.GRADIENT,
                presetId = "tg_classic_green",
                primaryColor = 0xFFDBEDD5.toInt(),
                secondaryColor = 0xFFC5E1A5.toInt(),
            ),
        ),
        ChatWallpaperPreset(
            id = "tg_sky_blue",
            name = "晴空蔚蓝",
            wallpaper = ChatWallpaper(
                type = ChatWallpaperType.GRADIENT,
                presetId = "tg_sky_blue",
                primaryColor = 0xFFD6EAF8.toInt(),
                secondaryColor = 0xFFAED6F1.toInt(),
            ),
        ),
        ChatWallpaperPreset(
            id = "tg_sunset",
            name = "晚霞暖橙",
            wallpaper = ChatWallpaper(
                type = ChatWallpaperType.GRADIENT,
                presetId = "tg_sunset",
                primaryColor = 0xFFFDEBD0.toInt(),
                secondaryColor = 0xFFFADBD8.toInt(),
            ),
        ),
        ChatWallpaperPreset(
            id = "tg_lavender",
            name = "柔雾薰衣",
            wallpaper = ChatWallpaper(
                type = ChatWallpaperType.GRADIENT,
                presetId = "tg_lavender",
                primaryColor = 0xFFE8DAEF.toInt(),
                secondaryColor = 0xFFD4E6F1.toInt(),
            ),
        ),
        ChatWallpaperPreset(
            id = "tg_paper",
            name = "暖调素纸",
            wallpaper = ChatWallpaper(
                type = ChatWallpaperType.SOLID,
                presetId = "tg_paper",
                primaryColor = 0xFFF6F1E7.toInt(),
            ),
        ),
        ChatWallpaperPreset(
            id = "tg_midnight",
            name = "深邃夜空",
            wallpaper = ChatWallpaper(
                type = ChatWallpaperType.GRADIENT,
                presetId = "tg_midnight",
                primaryColor = 0xFF0F172A.toInt(),
                secondaryColor = 0xFF1E293B.toInt(),
            ),
        ),
        ChatWallpaperPreset(
            id = "tg_forest_dark",
            name = "暗夜松林",
            wallpaper = ChatWallpaper(
                type = ChatWallpaperType.GRADIENT,
                presetId = "tg_forest_dark",
                primaryColor = 0xFF0B1F1A.toInt(),
                secondaryColor = 0xFF16382E.toInt(),
            ),
        ),
        ChatWallpaperPreset(
            id = "tg_obsidian",
            name = "极简纯黑",
            wallpaper = ChatWallpaper(
                type = ChatWallpaperType.SOLID,
                presetId = "tg_obsidian",
                primaryColor = 0xFF0D0D10.toInt(),
            ),
        ),
    )

    fun displayName(wallpaper: ChatWallpaper): String {
        val byPreset = wallpaper.presetId?.let { pid -> all.firstOrNull { it.id == pid }?.name }
        if (byPreset != null) return byPreset
        return when (wallpaper.type) {
            ChatWallpaperType.DEFAULT -> "跟随主题"
            ChatWallpaperType.SOLID -> "纯色背景"
            ChatWallpaperType.GRADIENT -> "渐变背景"
    ChatWallpaperType.IMAGE -> "自定义图片"
        }
    }
}

const val WALLPAPER_DARK_LUMINANCE_THRESHOLD = 0.55f

fun argbLuminance(argb: Int): Float {
    val r = ((argb ushr 16) and 0xFF) / 255f
    val g = ((argb ushr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    return (0.299f * r + 0.587f * g + 0.114f * b).coerceIn(0f, 1f)
}

fun effectiveImageLuminance(rawImageLuminance: Float, dimAlpha: Float): Float =
    (rawImageLuminance.coerceIn(0f, 1f) * (1f - dimAlpha.coerceIn(0f, 0.7f))).coerceIn(0f, 1f)

fun resolveWallpaperIsDark(
    wallpaper: ChatWallpaper,
    fallbackIsDark: Boolean,
    rawImageLuminance: Float? = null,
): Boolean = when (wallpaper.type) {
    ChatWallpaperType.DEFAULT -> fallbackIsDark

    ChatWallpaperType.SOLID -> {
        if (wallpaper.primaryColor != 0) {
            argbLuminance(wallpaper.primaryColor) < WALLPAPER_DARK_LUMINANCE_THRESHOLD
        } else {
            fallbackIsDark
        }
    }

    ChatWallpaperType.GRADIENT -> {
        if (wallpaper.primaryColor == 0 && wallpaper.secondaryColor == 0) {
            fallbackIsDark
        } else {
            val start = if (wallpaper.primaryColor != 0) wallpaper.primaryColor else wallpaper.secondaryColor
            val end = if (wallpaper.secondaryColor != 0) wallpaper.secondaryColor else wallpaper.primaryColor
            val avgLuminance = (argbLuminance(start) + argbLuminance(end)) * 0.5f
            avgLuminance < WALLPAPER_DARK_LUMINANCE_THRESHOLD
        }
    }

    ChatWallpaperType.IMAGE -> {
        if (rawImageLuminance != null) {
            effectiveImageLuminance(rawImageLuminance, wallpaper.dimAlpha) < WALLPAPER_DARK_LUMINANCE_THRESHOLD
        } else if (wallpaper.dimAlpha >= 0.25f) {
            true
        } else {
            fallbackIsDark
        }
    }
}

object ChatWallpaperStorage {
    private const val DIR_NAME = "wallpapers"
    private const val MAX_DIMENSION_PX = 2048

    fun importFromUri(
        context: Context,
        uri: Uri,
        scopeTag: String,
        wallpapersDir: File = File(context.filesDir, DIR_NAME),
    ): String? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
        }
        val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION_PX)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        }.getOrNull() ?: return null

        val dir = wallpapersDir.apply { mkdirs() }
        val safeTag = scopeTag.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val destFile = File(dir, "wp_${safeTag}_${System.currentTimeMillis()}.jpg")
        return try {
            FileOutputStream(destFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            destFile.absolutePath
        } catch (_: Throwable) {
            destFile.delete()
            null
        } finally {
            bitmap.recycle()
        }
    }

    fun pruneUnused(context: Context, activePaths: Set<String>) {
        pruneUnused(File(context.filesDir, DIR_NAME), activePaths)
    }

    fun pruneUnused(wallpapersDir: File, activePaths: Set<String>) {
        if (!wallpapersDir.exists() || !wallpapersDir.isDirectory) return
        wallpapersDir.listFiles()?.forEach { file ->
            if (file.isFile && file.absolutePath !in activePaths) {
                runCatching { file.delete() }
            }
        }
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        if (width <= 0 || height <= 0) return 1
        var sample = 1
        while (width / sample > maxDim || height / sample > maxDim) {
            sample *= 2
        }
        return sample.coerceAtLeast(1)
    }
}

sealed interface ComposerDraftResult {
    data class Update(val text: String) : ComposerDraftResult
    data object Send : ComposerDraftResult
    data object Ignore : ComposerDraftResult
}

fun handleComposerDraftChange(
    previous: String,
    next: String,
    enterToSend: Boolean,
    hasPendingAttachments: Boolean = false,
): ComposerDraftResult {
    if (!enterToSend) return ComposerDraftResult.Update(next)
    if (next.length == previous.length + 1) {
        var prefix = 0
        while (prefix < previous.length && previous[prefix] == next[prefix]) {
            prefix++
        }
        val inserted = next[prefix]
        val suffixMatches = previous.substring(prefix) == next.substring(prefix + 1)
        if (suffixMatches && inserted == '\n') {
            return if (previous.isNotBlank() || hasPendingAttachments) ComposerDraftResult.Send else ComposerDraftResult.Ignore
        }
    }
    return ComposerDraftResult.Update(next)
}
