// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class PickerMediaType {
    ALL,
    IMAGES,
    VIDEOS,
}

const val MIN_GALLERY_COLUMNS = 4
const val MAX_GALLERY_COLUMNS = 32

enum class GalleryAccessLevel {
    FULL,
    LIMITED,
    DENIED,
}

enum class PickerSheetDetent {
    DISMISS,
    HALF,
    FULL,
}

data class LocalGalleryImage(
    val id: Long,
    val uriString: String,
    val displayName: String,
    val sizeBytes: Long,
    val mimeType: String,
    val bucketId: Long,
    val bucketName: String,
    val dateAddedSec: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long = 0L,
    val isVideo: Boolean = false,
) {
    val uri: Uri
        get() = Uri.parse(uriString)
}

data class LocalImageAlbum(
    val bucketId: Long?,
    val name: String,
    val count: Int,
    val coverUriString: String?,
    val coverIsVideo: Boolean = false,
) {
    val coverUri: Uri?
        get() = coverUriString?.let(Uri::parse)
}

fun requiredGalleryPermissions(mediaType: PickerMediaType = PickerMediaType.ALL): Array<String> {
    if (mediaType == PickerMediaType.ALL) {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
            )
            else -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
            )
        }
    }
    val mediaPermission = when (mediaType) {
        PickerMediaType.IMAGES -> Manifest.permission.READ_MEDIA_IMAGES
        PickerMediaType.VIDEOS -> Manifest.permission.READ_MEDIA_VIDEO
        PickerMediaType.ALL -> Manifest.permission.READ_MEDIA_IMAGES
    }
    return when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
            mediaPermission,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
            mediaPermission,
        )
        else -> arrayOf(
            Manifest.permission.READ_EXTERNAL_STORAGE,
        )
    }
}

fun checkGalleryAccessLevel(
    context: Context,
    mediaType: PickerMediaType = PickerMediaType.ALL,
): GalleryAccessLevel {
    if (mediaType == PickerMediaType.ALL) {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasImages = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_IMAGES,
            ) == PackageManager.PERMISSION_GRANTED
            val hasVideos = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_VIDEO,
            ) == PackageManager.PERMISSION_GRANTED
            val hasSelected = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
                ) == PackageManager.PERMISSION_GRANTED
            when {
                hasImages && hasVideos -> GalleryAccessLevel.FULL
                hasImages || hasVideos || hasSelected -> GalleryAccessLevel.LIMITED
                else -> GalleryAccessLevel.DENIED
            }
        } else {
            val hasLegacy = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
            if (hasLegacy) GalleryAccessLevel.FULL else GalleryAccessLevel.DENIED
        }
    }
    val mediaPermission = when (mediaType) {
        PickerMediaType.IMAGES -> Manifest.permission.READ_MEDIA_IMAGES
        PickerMediaType.VIDEOS -> Manifest.permission.READ_MEDIA_VIDEO
        PickerMediaType.ALL -> Manifest.permission.READ_MEDIA_IMAGES
    }
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val hasFull = ContextCompat.checkSelfPermission(
            context,
            mediaPermission,
        ) == PackageManager.PERMISSION_GRANTED
        if (hasFull) {
            GalleryAccessLevel.FULL
        } else if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            GalleryAccessLevel.LIMITED
        } else {
            GalleryAccessLevel.DENIED
        }
    } else {
        val hasLegacy = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_EXTERNAL_STORAGE,
        ) == PackageManager.PERMISSION_GRANTED
        if (hasLegacy) GalleryAccessLevel.FULL else GalleryAccessLevel.DENIED
    }
}

fun mergeGalleryMedia(
    images: List<LocalGalleryImage>,
    videos: List<LocalGalleryImage>,
    limit: Int = 1000,
): List<LocalGalleryImage> {
    val safeLimit = limit.coerceAtLeast(0)
    if (safeLimit == 0) return emptyList()
    return (images + videos)
        .sortedWith(
            compareByDescending<LocalGalleryImage> { it.dateAddedSec }
                .thenByDescending { it.id }
                .thenBy { it.isVideo },
        )
        .take(safeLimit)
}

suspend fun loadLocalGalleryAllMedia(
    context: Context,
    limit: Int = 1000,
): List<LocalGalleryImage> = coroutineScope {
    val imagesDeferred = async { loadLocalGalleryImages(context, limit) }
    val videosDeferred = async { loadLocalGalleryVideos(context, limit) }
    mergeGalleryMedia(imagesDeferred.await(), videosDeferred.await(), limit)
}

suspend fun loadLocalGalleryMedia(
    context: Context,
    mediaType: PickerMediaType,
    limit: Int = 1000,
): List<LocalGalleryImage> = when (mediaType) {
    PickerMediaType.ALL -> loadLocalGalleryAllMedia(context, limit)
    PickerMediaType.IMAGES -> loadLocalGalleryImages(context, limit)
    PickerMediaType.VIDEOS -> loadLocalGalleryVideos(context, limit)
}

suspend fun loadLocalGalleryImages(
    context: Context,
    limit: Int = 1000,
): List<LocalGalleryImage> = withContext(Dispatchers.IO) {
    val projection = arrayOf(
        MediaStore.Images.Media._ID,
        MediaStore.Images.Media.DISPLAY_NAME,
        MediaStore.Images.Media.SIZE,
        MediaStore.Images.Media.MIME_TYPE,
        MediaStore.Images.Media.BUCKET_ID,
        MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
        MediaStore.Images.Media.DATE_ADDED,
        MediaStore.Images.Media.WIDTH,
        MediaStore.Images.Media.HEIGHT,
    )
    val selection = "${MediaStore.Images.Media.SIZE} > 0 AND ${MediaStore.Images.Media.IS_PENDING} = 0"
    val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC, ${MediaStore.Images.Media._ID} DESC"
    val result = ArrayList<LocalGalleryImage>(limit.coerceAtMost(256))

    runCatching {
        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            null,
            sortOrder,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
            val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_ID)
            val bucketNameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
            val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)

            while (cursor.moveToNext() && result.size < limit) {
                val id = cursor.getLong(idCol)
                val uriString = ContentUris.withAppendedId(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    id,
                ).toString()
                val displayName = cursor.getString(nameCol).orEmpty().ifBlank { "image_$id.jpg" }
                val sizeBytes = cursor.getLong(sizeCol).coerceAtLeast(0L)
                val mimeType = cursor.getString(mimeCol).orEmpty().ifBlank { "image/jpeg" }
                val bucketId = cursor.getLong(bucketIdCol)
                val bucketName = cursor.getString(bucketNameCol).orEmpty().ifBlank { "其他相册" }
                val dateAddedSec = cursor.getLong(dateCol).coerceAtLeast(0L)
                val width = cursor.getInt(widthCol).coerceAtLeast(0)
                val height = cursor.getInt(heightCol).coerceAtLeast(0)

                result.add(
                    LocalGalleryImage(
                        id = id,
                        uriString = uriString,
                        displayName = displayName,
                        sizeBytes = sizeBytes,
                        mimeType = mimeType,
                        bucketId = bucketId,
                        bucketName = bucketName,
                        dateAddedSec = dateAddedSec,
                        width = width,
                        height = height,
                    ),
                )
            }
        }
    }
    result
}

suspend fun loadLocalGalleryVideos(
    context: Context,
    limit: Int = 1000,
): List<LocalGalleryImage> = withContext(Dispatchers.IO) {
    val projection = arrayOf(
        MediaStore.Video.Media._ID,
        MediaStore.Video.Media.DISPLAY_NAME,
        MediaStore.Video.Media.SIZE,
        MediaStore.Video.Media.MIME_TYPE,
        MediaStore.Video.Media.BUCKET_ID,
        MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
        MediaStore.Video.Media.DATE_ADDED,
        MediaStore.Video.Media.WIDTH,
        MediaStore.Video.Media.HEIGHT,
        MediaStore.Video.Media.DURATION,
    )
    val selection = "${MediaStore.Video.Media.SIZE} > 0 AND ${MediaStore.Video.Media.IS_PENDING} = 0"
    val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC, ${MediaStore.Video.Media._ID} DESC"
    val result = ArrayList<LocalGalleryImage>(limit.coerceAtMost(256))

    runCatching {
        context.contentResolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            null,
            sortOrder,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
            val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_ID)
            val bucketNameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
            val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
            val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)

            while (cursor.moveToNext() && result.size < limit) {
                val id = cursor.getLong(idCol)
                val uriString = ContentUris.withAppendedId(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    id,
                ).toString()
                val displayName = cursor.getString(nameCol).orEmpty().ifBlank { "video_$id.mp4" }
                val sizeBytes = cursor.getLong(sizeCol).coerceAtLeast(0L)
                val mimeType = cursor.getString(mimeCol).orEmpty().ifBlank { "video/mp4" }
                val bucketId = cursor.getLong(bucketIdCol)
                val bucketName = cursor.getString(bucketNameCol).orEmpty().ifBlank { "其他相册" }
                val dateAddedSec = cursor.getLong(dateCol).coerceAtLeast(0L)
                val width = cursor.getInt(widthCol).coerceAtLeast(0)
                val height = cursor.getInt(heightCol).coerceAtLeast(0)
                val durationMs = cursor.getLong(durationCol).coerceAtLeast(0L)

                result.add(
                    LocalGalleryImage(
                        id = id,
                        uriString = uriString,
                        displayName = displayName,
                        sizeBytes = sizeBytes,
                        mimeType = mimeType,
                        bucketId = bucketId,
                        bucketName = bucketName,
                        dateAddedSec = dateAddedSec,
                        width = width,
                        height = height,
                        durationMs = durationMs,
                        isVideo = true,
                    ),
                )
            }
        }
    }
    result
}

fun buildAlbumsFromImages(
    images: List<LocalGalleryImage>,
    allAlbumName: String = "全部照片",
): List<LocalImageAlbum> {
    if (images.isEmpty()) {
        return listOf(
            LocalImageAlbum(
                bucketId = null,
                name = allAlbumName,
                count = 0,
                coverUriString = null,
            ),
        )
    }

    val allAlbum = LocalImageAlbum(
        bucketId = null,
        name = allAlbumName,
        count = images.size,
        coverUriString = images.first().uriString,
        coverIsVideo = images.first().isVideo,
    )

    val bucketGroups = LinkedHashMap<Long, MutableList<LocalGalleryImage>>()
    for (image in images) {
        bucketGroups.getOrPut(image.bucketId) { mutableListOf() }.add(image)
    }

    val perBucketAlbums = bucketGroups.entries
        .map { (bucketId, bucketImages) ->
            val newest = bucketImages.maxByOrNull { it.dateAddedSec } ?: bucketImages.first()
            LocalImageAlbum(
                bucketId = bucketId,
                name = newest.bucketName.ifBlank { "其他相册" },
                count = bucketImages.size,
                coverUriString = newest.uriString,
                coverIsVideo = newest.isVideo,
            ) to newest.dateAddedSec
        }
        .sortedByDescending { it.second }
        .map { it.first }

    return listOf(allAlbum) + perBucketAlbums
}

fun filterImagesByAlbum(
    images: List<LocalGalleryImage>,
    bucketId: Long?,
): List<LocalGalleryImage> {
    return if (bucketId == null) {
        images
    } else {
        images.filter { it.bucketId == bucketId }
    }
}

fun toggleImageSelection(
    selectedIds: List<Long>,
    targetId: Long,
    maxItems: Int,
): List<Long> {
    if (targetId in selectedIds) {
        return selectedIds.filterNot { it == targetId }
    }
    if (selectedIds.size >= maxItems.coerceAtLeast(0)) {
        return selectedIds
    }
    return selectedIds + targetId
}

fun toggleMediaSelection(
    selectedKeys: List<String>,
    targetKey: String,
    maxItems: Int,
): List<String> {
    if (targetKey in selectedKeys) {
        return selectedKeys.filterNot { it == targetKey }
    }
    if (selectedKeys.size >= maxItems.coerceAtLeast(0)) {
        return selectedKeys
    }
    return selectedKeys + targetKey
}

object SwipeUpSendDefaults {
    const val VERTICAL_BIAS_RATIO = 1.25f
    const val TRIGGER_THRESHOLD_DP = 72f
    const val MAX_LIFT_DP = 136f
    const val QUICK_FLING_VELOCITY_PX_PER_SEC = -1100f
}

fun shouldLockSwipeUpSend(
    totalDx: Float,
    totalDy: Float,
    touchSlopPx: Float,
): Boolean = totalDy < -touchSlopPx &&
    abs(totalDy) > abs(totalDx) * SwipeUpSendDefaults.VERTICAL_BIAS_RATIO

fun shouldAbortSwipeUpSend(
    totalDx: Float,
    totalDy: Float,
    touchSlopPx: Float,
): Boolean = (abs(totalDx) > touchSlopPx && abs(totalDx) >= abs(totalDy)) ||
    (totalDy > touchSlopPx && abs(totalDy) >= abs(totalDx))

fun computeSwipeUpLiftOffsetPx(
    rawDy: Float,
    maxLiftPx: Float,
): Float {
    if (rawDy >= 0f || maxLiftPx <= 0f) return 0f
    return rawDy.coerceIn(-maxLiftPx, 0f)
}

fun shouldTriggerSwipeUpSend(
    liftOffsetPx: Float,
    triggerThresholdPx: Float,
    velocityYPxPerSec: Float = 0f,
): Boolean = (-liftOffsetPx >= triggerThresholdPx) ||
    (velocityYPxPerSec <= SwipeUpSendDefaults.QUICK_FLING_VELOCITY_PX_PER_SEC && -liftOffsetPx >= triggerThresholdPx * 0.45f)

fun resolveSheetSnapTarget(
    currentHeightPx: Float,
    halfHeightPx: Float,
    fullHeightPx: Float,
    velocityY: Float,
): PickerSheetDetent {
    if (velocityY < -600f) {
        return PickerSheetDetent.FULL
    }
    if (velocityY > 600f) {
        val threshold = halfHeightPx + (fullHeightPx - halfHeightPx) * 0.2f
        return if (currentHeightPx > threshold) PickerSheetDetent.HALF else PickerSheetDetent.DISMISS
    }
    return when {
        currentHeightPx >= (halfHeightPx + fullHeightPx) / 2f -> PickerSheetDetent.FULL
        currentHeightPx < halfHeightPx * 0.62f -> PickerSheetDetent.DISMISS
        else -> PickerSheetDetent.HALF
    }
}

fun computePinchedColumnCount(
    startColumns: Int,
    cumulativeZoom: Float,
    minColumns: Int = MIN_GALLERY_COLUMNS,
    maxColumns: Int = MAX_GALLERY_COLUMNS,
): Int {
    val safeStart = startColumns.coerceIn(minColumns, maxColumns)
    if (!cumulativeZoom.isFinite() || cumulativeZoom <= 0f) {
        return safeStart
    }
    return (safeStart.toFloat() / cumulativeZoom).roundToInt().coerceIn(minColumns, maxColumns)
}

/** Keeps the half-screen media strip height stable below the half detent and above the floor. */
fun computePickerVisibleContentHeightPx(
    sheetHeightPx: Float,
    halfHeightPx: Float,
    contentTopInSheetPx: Float,
    bottomBarHeightPx: Float,
    minVisibleContentPx: Float,
): Float {
    val effectiveSheetHeightPx = sheetHeightPx.coerceAtLeast(halfHeightPx)
    return (effectiveSheetHeightPx - contentTopInSheetPx - bottomBarHeightPx)
        .coerceAtLeast(minVisibleContentPx)
}

fun formatVideoDuration(durationMs: Long): String {
    val totalSec = (durationMs.coerceAtLeast(0L) / 1000L)
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}
