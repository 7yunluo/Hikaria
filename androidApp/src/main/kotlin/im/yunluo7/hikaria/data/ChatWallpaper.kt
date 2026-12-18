// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.Immutable
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

const val MIN_WALLPAPER_DIM_ALPHA = 0f
const val MAX_WALLPAPER_DIM_ALPHA = 0.7f
const val DARK_MODE_WALLPAPER_DIM_ALPHA = 0.35f
const val MIN_WALLPAPER_BLUR_DP = 0f
const val MAX_WALLPAPER_BLUR_DP = 24f
const val MIN_WALLPAPER_IMAGE_SCALE = 1f
const val MAX_WALLPAPER_IMAGE_SCALE = 5f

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
    val sourceImagePath: String? = null,
    val dimAlpha: Float = 0.15f,
    val blurDp: Float = 0f,
    val dimInDarkMode: Boolean = true,
    val imageScale: Float = 1f,
    val imageOffsetX: Float = 0f,
    val imageOffsetY: Float = 0f,
    val imageRotation: Int = 0,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("type", type.id)
        if (!presetId.isNullOrBlank()) put("presetId", presetId)
        put("primaryColor", primaryColor)
        put("secondaryColor", secondaryColor)
        if (!imagePath.isNullOrBlank()) put("imagePath", imagePath)
        if (!sourceImagePath.isNullOrBlank()) put("sourceImagePath", sourceImagePath)
        put("dimAlpha", dimAlpha.toDouble())
        put("blurDp", blurDp.toDouble())
        put("dimInDarkMode", dimInDarkMode)
        put("imageScale", imageScale.toDouble())
        put("imageOffsetX", imageOffsetX.toDouble())
        put("imageOffsetY", imageOffsetY.toDouble())
        put("imageRotation", normalizeWallpaperRotation(imageRotation))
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
            val sourceImagePath = obj.opt("sourceImagePath")
                ?.takeUnless { it == JSONObject.NULL }
                ?.toString()
                ?.takeIf { it.isNotBlank() }
            val dimAlpha = obj.optDouble("dimAlpha", 0.15)
                .toFloat()
                .takeIf { it.isFinite() }
                ?.coerceIn(MIN_WALLPAPER_DIM_ALPHA, MAX_WALLPAPER_DIM_ALPHA)
                ?: 0.15f
            val blurDp = obj.optDouble("blurDp", 0.0)
                .toFloat()
                .takeIf { it.isFinite() }
                ?.coerceIn(MIN_WALLPAPER_BLUR_DP, MAX_WALLPAPER_BLUR_DP)
                ?: 0f
            val imageScale = obj.optDouble("imageScale", 1.0)
                .toFloat()
                .takeIf { it.isFinite() }
                ?.coerceIn(MIN_WALLPAPER_IMAGE_SCALE, MAX_WALLPAPER_IMAGE_SCALE)
                ?: 1f
            val imageOffsetX = obj.optDouble("imageOffsetX", 0.0)
                .toFloat()
                .takeIf { it.isFinite() }
                ?.coerceIn(-1f, 1f)
                ?: 0f
            val imageOffsetY = obj.optDouble("imageOffsetY", 0.0)
                .toFloat()
                .takeIf { it.isFinite() }
                ?.coerceIn(-1f, 1f)
                ?: 0f
            val imageRotation = normalizeWallpaperRotation(obj.optInt("imageRotation", 0))
            return ChatWallpaper(
                type = type,
                presetId = presetId,
                primaryColor = obj.optInt("primaryColor", 0),
                secondaryColor = obj.optInt("secondaryColor", 0),
                imagePath = imagePath,
                sourceImagePath = sourceImagePath,
                dimAlpha = dimAlpha,
                blurDp = blurDp,
                dimInDarkMode = obj.optBoolean("dimInDarkMode", true),
                imageScale = imageScale,
                imageOffsetX = imageOffsetX,
                imageOffsetY = imageOffsetY,
                imageRotation = imageRotation,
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

@Immutable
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

    private val presetsById: Map<String, ChatWallpaperPreset> = all.associateBy { it.id }

    fun displayName(wallpaper: ChatWallpaper): String {
        val byPreset = wallpaper.presetId?.let { presetsById[it]?.name }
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

fun normalizeWallpaperRotation(degrees: Int): Int {
    val mod = ((degrees % 360) + 360) % 360
    return ((mod + 45) / 90 * 90) % 360
}

fun argbLuminance(argb: Int): Float {
    val r = ((argb ushr 16) and 0xFF) / 255f
    val g = ((argb ushr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    return (0.299f * r + 0.587f * g + 0.114f * b).coerceIn(0f, 1f)
}

fun effectiveImageLuminance(rawImageLuminance: Float, dimAlpha: Float): Float =
    (rawImageLuminance.coerceIn(0f, 1f) * (1f - dimAlpha.coerceIn(0f, MAX_WALLPAPER_DIM_ALPHA))).coerceIn(0f, 1f)

fun effectiveWallpaperDimAlpha(
    wallpaper: ChatWallpaper,
    isDarkTheme: Boolean,
    dimInDarkModeEnabled: Boolean = wallpaper.dimInDarkMode,
): Float {
    val baseDim = when (wallpaper.type) {
        ChatWallpaperType.IMAGE -> wallpaper.dimAlpha.coerceIn(MIN_WALLPAPER_DIM_ALPHA, MAX_WALLPAPER_DIM_ALPHA)
        else -> 0f
    }
    val darkBonus = if (
        isDarkTheme &&
        dimInDarkModeEnabled &&
        wallpaper.type != ChatWallpaperType.DEFAULT
    ) {
        DARK_MODE_WALLPAPER_DIM_ALPHA
    } else {
        0f
    }
    return (1f - (1f - baseDim) * (1f - darkBonus)).coerceIn(0f, 0.88f)
}

private fun applyScrimLuminance(rawLuminance: Float, effectiveDim: Float): Float =
    (rawLuminance.coerceIn(0f, 1f) * (1f - effectiveDim.coerceIn(0f, 1f))).coerceIn(0f, 1f)

fun resolveWallpaperIsDark(
    wallpaper: ChatWallpaper,
    fallbackIsDark: Boolean,
    rawImageLuminance: Float? = null,
    isDarkTheme: Boolean = false,
    dimInDarkModeEnabled: Boolean = wallpaper.dimInDarkMode,
): Boolean {
    val effectiveDim = effectiveWallpaperDimAlpha(
        wallpaper = wallpaper,
        isDarkTheme = isDarkTheme,
        dimInDarkModeEnabled = dimInDarkModeEnabled,
    )
    return when (wallpaper.type) {
        ChatWallpaperType.DEFAULT -> fallbackIsDark

        ChatWallpaperType.SOLID -> {
            if (wallpaper.primaryColor != 0) {
                applyScrimLuminance(argbLuminance(wallpaper.primaryColor), effectiveDim) <
                    WALLPAPER_DARK_LUMINANCE_THRESHOLD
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
                applyScrimLuminance(avgLuminance, effectiveDim) < WALLPAPER_DARK_LUMINANCE_THRESHOLD
            }
        }

        ChatWallpaperType.IMAGE -> {
            if (rawImageLuminance != null) {
                applyScrimLuminance(rawImageLuminance, effectiveDim) < WALLPAPER_DARK_LUMINANCE_THRESHOLD
            } else if (effectiveDim >= 0.25f) {
                true
            } else {
                fallbackIsDark
            }
        }
    }
}

fun computeWallpaperPresetColumns(
    availableWidthDp: Float,
    minTileWidthDp: Float = 82f,
    horizontalSpacingDp: Float = 10f,
    minColumns: Int = 2,
    maxColumns: Int = ChatWallpaperPresets.all.size,
): Int {
    val safeMin = minColumns.coerceAtLeast(1)
    val safeMax = maxColumns.coerceAtLeast(safeMin)
    if (!availableWidthDp.isFinite() || availableWidthDp <= 0f) {
        return 3.coerceIn(safeMin, safeMax)
    }
    val step = (minTileWidthDp + horizontalSpacingDp).coerceAtLeast(1f)
    val raw = ((availableWidthDp + horizontalSpacingDp) / step).toInt()
    return raw.coerceIn(safeMin, safeMax)
}

@Immutable
data class WallpaperCropRect(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
)

object WallpaperCropMath {
    fun baseCoverScale(
        bmpW: Float,
        bmpH: Float,
        viewportW: Float,
        viewportH: Float,
    ): Float {
        if (bmpW <= 0f || bmpH <= 0f || viewportW <= 0f || viewportH <= 0f) return 1f
        return max(viewportW / bmpW, viewportH / bmpH)
    }

    fun maxPanOffsets(
        bmpW: Float,
        bmpH: Float,
        viewportW: Float,
        viewportH: Float,
        userScale: Float,
    ): Pair<Float, Float> {
        val safeScale = userScale.coerceIn(MIN_WALLPAPER_IMAGE_SCALE, MAX_WALLPAPER_IMAGE_SCALE)
        val totalScale = baseCoverScale(bmpW, bmpH, viewportW, viewportH) * safeScale
        val maxX = ((bmpW * totalScale - viewportW) / 2f).coerceAtLeast(0f)
        val maxY = ((bmpH * totalScale - viewportH) / 2f).coerceAtLeast(0f)
        return maxX to maxY
    }

    fun clampOffsets(
        offsetX: Float,
        offsetY: Float,
        bmpW: Float,
        bmpH: Float,
        viewportW: Float,
        viewportH: Float,
        userScale: Float,
    ): Pair<Float, Float> {
        val (maxX, maxY) = maxPanOffsets(bmpW, bmpH, viewportW, viewportH, userScale)
        val clampedX = offsetX.takeIf { it.isFinite() }?.coerceIn(-maxX, maxX) ?: 0f
        val clampedY = offsetY.takeIf { it.isFinite() }?.coerceIn(-maxY, maxY) ?: 0f
        return clampedX to clampedY
    }

    fun normalizeOffsets(
        offsetX: Float,
        offsetY: Float,
        bmpW: Float,
        bmpH: Float,
        viewportW: Float,
        viewportH: Float,
        userScale: Float,
    ): Pair<Float, Float> {
        val (maxX, maxY) = maxPanOffsets(bmpW, bmpH, viewportW, viewportH, userScale)
        val normX = if (maxX > 0.5f) (offsetX / maxX).coerceIn(-1f, 1f) else 0f
        val normY = if (maxY > 0.5f) (offsetY / maxY).coerceIn(-1f, 1f) else 0f
        return normX to normY
    }

    fun denormalizeOffsets(
        normX: Float,
        normY: Float,
        bmpW: Float,
        bmpH: Float,
        viewportW: Float,
        viewportH: Float,
        userScale: Float,
    ): Pair<Float, Float> {
        val (maxX, maxY) = maxPanOffsets(bmpW, bmpH, viewportW, viewportH, userScale)
        val safeNormX = normX.takeIf { it.isFinite() }?.coerceIn(-1f, 1f) ?: 0f
        val safeNormY = normY.takeIf { it.isFinite() }?.coerceIn(-1f, 1f) ?: 0f
        return (safeNormX * maxX) to (safeNormY * maxY)
    }

    fun zoomAroundViewportCenter(
        oldScale: Float,
        newScale: Float,
        offsetX: Float,
        offsetY: Float,
        bmpW: Float,
        bmpH: Float,
        viewportW: Float,
        viewportH: Float,
    ): Pair<Float, Float> {
        val safeOld = oldScale.coerceIn(MIN_WALLPAPER_IMAGE_SCALE, MAX_WALLPAPER_IMAGE_SCALE)
        val safeNew = newScale.coerceIn(MIN_WALLPAPER_IMAGE_SCALE, MAX_WALLPAPER_IMAGE_SCALE)
        val factor = safeNew / safeOld
        return clampOffsets(
            offsetX = offsetX * factor,
            offsetY = offsetY * factor,
            bmpW = bmpW,
            bmpH = bmpH,
            viewportW = viewportW,
            viewportH = viewportH,
            userScale = safeNew,
        )
    }

    fun applyTransformGesture(
        oldScale: Float,
        zoomChange: Float,
        panX: Float,
        panY: Float,
        centroidX: Float,
        centroidY: Float,
        offsetX: Float,
        offsetY: Float,
        bmpW: Float,
        bmpH: Float,
        viewportW: Float,
        viewportH: Float,
    ): Triple<Float, Float, Float> {
        val safeOld = oldScale.coerceIn(MIN_WALLPAPER_IMAGE_SCALE, MAX_WALLPAPER_IMAGE_SCALE)
        val safeZoom = zoomChange.takeIf { it.isFinite() && it > 0f } ?: 1f
        val nextScale = (safeOld * safeZoom).coerceIn(MIN_WALLPAPER_IMAGE_SCALE, MAX_WALLPAPER_IMAGE_SCALE)
        val appliedZoom = nextScale / safeOld
        val cX = centroidX - viewportW / 2f
        val cY = centroidY - viewportH / 2f
        val rawX = (offsetX - cX) * appliedZoom + cX + panX
        val rawY = (offsetY - cY) * appliedZoom + cY + panY
        val (clampedX, clampedY) = clampOffsets(rawX, rawY, bmpW, bmpH, viewportW, viewportH, nextScale)
        return Triple(nextScale, clampedX, clampedY)
    }

    fun computeCropRect(
        bmpW: Int,
        bmpH: Int,
        viewportW: Float,
        viewportH: Float,
        userScale: Float,
        offsetX: Float,
        offsetY: Float,
    ): WallpaperCropRect {
        val safeBmpW = bmpW.coerceAtLeast(1)
        val safeBmpH = bmpH.coerceAtLeast(1)
        if (viewportW <= 0f || viewportH <= 0f) {
            return WallpaperCropRect(0, 0, safeBmpW, safeBmpH)
        }
        val safeScale = userScale.coerceIn(MIN_WALLPAPER_IMAGE_SCALE, MAX_WALLPAPER_IMAGE_SCALE)
        val totalScale = baseCoverScale(
            bmpW = safeBmpW.toFloat(),
            bmpH = safeBmpH.toFloat(),
            viewportW = viewportW,
            viewportH = viewportH,
        ) * safeScale
        val (clampedX, clampedY) = clampOffsets(
            offsetX = offsetX,
            offsetY = offsetY,
            bmpW = safeBmpW.toFloat(),
            bmpH = safeBmpH.toFloat(),
            viewportW = viewportW,
            viewportH = viewportH,
            userScale = safeScale,
        )
        val rawW = (viewportW / totalScale).roundToInt().coerceIn(1, safeBmpW)
        val rawH = (viewportH / totalScale).roundToInt().coerceIn(1, safeBmpH)
        val rawLeft = (safeBmpW / 2f + (-viewportW / 2f - clampedX) / totalScale)
            .roundToInt()
            .coerceIn(0, (safeBmpW - rawW).coerceAtLeast(0))
        val rawTop = (safeBmpH / 2f + (-viewportH / 2f - clampedY) / totalScale)
            .roundToInt()
            .coerceIn(0, (safeBmpH - rawH).coerceAtLeast(0))
        return WallpaperCropRect(
            left = rawLeft,
            top = rawTop,
            width = rawW,
            height = rawH,
        )
    }
}

object ChatWallpaperStorage {
    private const val DIR_NAME = "wallpapers"
    private const val MAX_DIMENSION_PX = 2048
    private const val MAX_SOURCE_DIMENSION_PX = 2560
    private val SAFE_SCOPE_TAG_REGEX = Regex("[^a-zA-Z0-9_-]")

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

        return try {
            saveBitmapAsJpeg(
                bitmap = bitmap,
                scopeTag = scopeTag,
                prefix = "wp",
                wallpapersDir = wallpapersDir,
                maxEdgePx = MAX_DIMENSION_PX,
                quality = 90,
            )
        } finally {
            bitmap.recycle()
        }
    }

    fun cropAndSaveWallpaper(
        sourceBitmap: Bitmap,
        displayBitmap: Bitmap,
        existingSourcePath: String?,
        cropRect: WallpaperCropRect,
        scopeTag: String,
        wallpapersDir: File,
    ): Pair<String, String>? {
        val reusedSource = existingSourcePath?.takeIf { it.isNotBlank() && File(it).exists() }
        val sourcePath = reusedSource ?: saveBitmapAsJpeg(
            bitmap = sourceBitmap,
            scopeTag = scopeTag,
            prefix = "wp_src",
            wallpapersDir = wallpapersDir,
            maxEdgePx = MAX_SOURCE_DIMENSION_PX,
            quality = 92,
        ) ?: return null

        val safeW = cropRect.width.coerceIn(1, displayBitmap.width.coerceAtLeast(1))
        val safeH = cropRect.height.coerceIn(1, displayBitmap.height.coerceAtLeast(1))
        val safeLeft = cropRect.left.coerceIn(0, (displayBitmap.width - safeW).coerceAtLeast(0))
        val safeTop = cropRect.top.coerceIn(0, (displayBitmap.height - safeH).coerceAtLeast(0))

        val cropped = runCatching {
            Bitmap.createBitmap(displayBitmap, safeLeft, safeTop, safeW, safeH)
        }.getOrNull()
        if (cropped == null) {
            if (reusedSource == null) runCatching { File(sourcePath).delete() }
            return null
        }

        val croppedPath = try {
            saveBitmapAsJpeg(
                bitmap = cropped,
                scopeTag = scopeTag,
                prefix = "wp",
                wallpapersDir = wallpapersDir,
                maxEdgePx = MAX_DIMENSION_PX,
                quality = 92,
            )
        } finally {
            if (cropped !== displayBitmap) {
                cropped.recycle()
            }
        }

        if (croppedPath == null) {
            if (reusedSource == null) runCatching { File(sourcePath).delete() }
            return null
        }
        return croppedPath to sourcePath
    }

    fun saveBitmapAsJpeg(
        bitmap: Bitmap,
        scopeTag: String,
        prefix: String,
        wallpapersDir: File,
        maxEdgePx: Int = MAX_DIMENSION_PX,
        quality: Int = 92,
    ): String? {
        val dir = wallpapersDir.apply { mkdirs() }
        val safeTag = scopeTag.replace(SAFE_SCOPE_TAG_REGEX, "_")
        val unique = UUID.randomUUID().toString().take(6)
        val destFile = File(dir, "${prefix}_${safeTag}_${System.currentTimeMillis()}_${unique}.jpg")
        val longest = maxOf(bitmap.width, bitmap.height)
        val outputBitmap = if (longest > maxEdgePx && bitmap.width > 0 && bitmap.height > 0) {
            val ratio = maxEdgePx.toFloat() / longest.toFloat()
            val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
            val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
            runCatching { Bitmap.createScaledBitmap(bitmap, targetW, targetH, true) }.getOrNull() ?: bitmap
        } else {
            bitmap
        }
        return try {
            BufferedOutputStream(FileOutputStream(destFile), 32 * 1024).use { out ->
                if (!outputBitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)) {
                    error("JPEG compress failed")
                }
            }
            destFile.absolutePath
        } catch (_: Throwable) {
            runCatching { destFile.delete() }
            null
        } finally {
            if (outputBitmap !== bitmap) {
                outputBitmap.recycle()
            }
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
        val suffixMatches = previous.regionMatches(prefix, next, prefix + 1, previous.length - prefix)
        if (suffixMatches && inserted == '\n') {
            return if (previous.isNotBlank() || hasPendingAttachments) ComposerDraftResult.Send else ComposerDraftResult.Ignore
        }
    }
    return ComposerDraftResult.Update(next)
}
