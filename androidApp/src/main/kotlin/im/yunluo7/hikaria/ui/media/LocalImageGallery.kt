// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import im.yunluo7.hikaria.protocol.ChatDateFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

enum class PickerMediaType {
    ALL,
    IMAGES,
    VIDEOS,
}

const val MIN_GALLERY_COLUMNS = 4
const val MAX_GALLERY_COLUMNS = 32
const val INITIAL_GALLERY_BATCH_LIMIT = 240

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

@Immutable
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
    val dateModifiedSec: Long = 0L,
    val dateTakenMs: Long = 0L,
    val relativePath: String = "",
) {
    @Transient
    private var cachedUri: Uri? = null

    val uri: Uri
        get() = cachedUri ?: Uri.parse(uriString).also { cachedUri = it }

    val effectiveDateSec: Long
        get() = resolveGalleryTimestampSec(
            dateModifiedSec = dateModifiedSec,
            dateTakenMs = dateTakenMs,
            dateAddedSec = dateAddedSec,
        )
}

@Immutable
data class LocalImageAlbum(
    val bucketId: Long?,
    val name: String,
    val count: Int,
    val coverUriString: String?,
    val coverIsVideo: Boolean = false,
    val relativePath: String = "",
) {
    @Transient
    private var cachedCoverUri: Uri? = null

    val coverUri: Uri?
        get() {
            val raw = coverUriString ?: return null
            return cachedCoverUri ?: Uri.parse(raw).also { cachedCoverUri = it }
        }
}

@Immutable
data class LocalGallerySnapshot(
    val allMedia: List<LocalGalleryImage> = emptyList(),
    val albums: List<LocalImageAlbum> = emptyList(),
    val mediaByBucket: Map<Long, List<LocalGalleryImage>> = emptyMap(),
) {
    private val mediaByKeyLazy = lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (allMedia.isEmpty()) {
            emptyMap()
        } else {
            HashMap<String, LocalGalleryImage>((allMedia.size * 4) / 3 + 1).apply {
                for (i in allMedia.indices) {
                    val image = allMedia[i]
                    put(image.uriString, image)
                }
            }
        }
    }

    /**
     * On-demand full key map for callers needing arbitrary random-access lookups.
     * Prefer [findMediaByKey] / [resolveMediaByKeys] for small selections so 30k-item galleries
     * never eagerly allocate a 65k-bucket [HashMap].
     */
    val mediaByKey: Map<String, LocalGalleryImage>
        get() = mediaByKeyLazy.value

    internal fun isMediaByKeyMaterializedForTest(): Boolean = mediaByKeyLazy.isInitialized()

    fun findMediaByKey(key: String): LocalGalleryImage? {
        if (key.isEmpty() || allMedia.isEmpty()) return null
        if (mediaByKeyLazy.isInitialized()) return mediaByKeyLazy.value[key]
        for (i in allMedia.indices) {
            val item = allMedia[i]
            if (item.uriString == key) return item
        }
        return null
    }

    fun resolveMediaByKeys(keys: Collection<String>): Map<String, LocalGalleryImage> {
        if (keys.isEmpty() || allMedia.isEmpty()) return emptyMap()
        if (mediaByKeyLazy.isInitialized()) {
            val map = mediaByKeyLazy.value
            val out = HashMap<String, LocalGalleryImage>(keys.size * 2)
            for (k in keys) {
                map[k]?.let { out[k] = it }
            }
            return out
        }
        val keySet = if (keys is Set<String>) keys else HashSet(keys)
        val out = HashMap<String, LocalGalleryImage>(keySet.size * 2)
        for (i in allMedia.indices) {
            val item = allMedia[i]
            if (item.uriString in keySet) {
                out[item.uriString] = item
                if (out.size == keySet.size) break
            }
        }
        return out
    }
}

/**
 * Deduplicates common MediaStore MIME strings so 30k-photo galleries share canonical `String`
 * instances instead of allocating tens of thousands of identical heap copies.
 */
internal fun internGalleryMimeType(
    raw: String?,
    defaultMime: String,
    extraInternCache: MutableMap<String, String>? = null,
): String {
    if (raw.isNullOrBlank()) return defaultMime
    val trimmed = if (raw[0] <= ' ' || raw[raw.lastIndex] <= ' ') raw.trim() else raw
    if (trimmed.isEmpty()) return defaultMime
    return when (trimmed) {
        "image/jpeg" -> "image/jpeg"
        "image/jpg" -> "image/jpg"
        "image/png" -> "image/png"
        "image/webp" -> "image/webp"
        "image/gif" -> "image/gif"
        "image/heic" -> "image/heic"
        "image/heif" -> "image/heif"
        "image/avif" -> "image/avif"
        "image/bmp" -> "image/bmp"
        "video/mp4" -> "video/mp4"
        "video/quicktime" -> "video/quicktime"
        "video/webm" -> "video/webm"
        "video/3gpp" -> "video/3gpp"
        "video/x-matroska" -> "video/x-matroska"
        else -> extraInternCache?.getOrPut(trimmed) { trimmed } ?: trimmed
    }
}

data class GalleryVisibleGridItemBounds(
    val gridIndex: Int,
    val topPx: Int,
    val heightPx: Int,
)

data class GalleryFastScrollTarget(
    val gridIndex: Int,
    val scrollOffsetPx: Int,
)

fun normalizeEpochSeconds(raw: Long): Long {
    if (raw <= 0L) return 0L
    return if (raw > 100_000_000_000L) raw / 1000L else raw
}

fun resolveGalleryTimestampSec(
    dateModifiedSec: Long,
    dateTakenMs: Long,
    dateAddedSec: Long,
): Long {
    val modified = normalizeEpochSeconds(dateModifiedSec)
    if (modified > 0L) return modified
    val taken = normalizeEpochSeconds(dateTakenMs)
    if (taken > 0L) return taken
    return normalizeEpochSeconds(dateAddedSec)
}

fun normalizeGalleryRelativePath(raw: String?): String =
    raw.orEmpty().trim().trim('/')

fun resolveGalleryBucketName(
    bucketDisplayName: String?,
    relativePath: String?,
): String {
    val trimmedDisplay = bucketDisplayName.orEmpty().trim()
    if (trimmedDisplay.isNotEmpty()) return trimmedDisplay
    val normalizedPath = normalizeGalleryRelativePath(relativePath)
    val lastSegment = normalizedPath.substringAfterLast('/').trim()
    return if (lastSegment.isNotEmpty()) lastSegment else "其他相册"
}

fun formatGalleryDateLabel(
    timestampSec: Long,
    nowMs: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
): String {
    val sec = normalizeEpochSeconds(timestampSec)
    if (sec <= 0L) return ""
    return ChatDateFormatter.formatChatDayLabel(
        timeMs = sec * 1000L,
        nowMs = nowMs,
        zoneId = zoneId,
    )
}

fun resolveGalleryScrollIndicatorMediaIndex(
    visibleItems: List<GalleryVisibleGridItemBounds>,
    thumbCenterYPx: Float,
    cameraItemCount: Int,
    mediaCount: Int,
    scrollProgress: Float,
    canScrollBackward: Boolean = true,
    canScrollForward: Boolean = true,
): Int {
    if (mediaCount <= 0) return -1
    if (!canScrollBackward) return 0
    if (!canScrollForward) return mediaCount - 1

    var bestMediaIdx = -1
    var bestDistance = Float.POSITIVE_INFINITY
    for (i in visibleItems.indices) {
        val item = visibleItems[i]
        val mediaIdx = item.gridIndex - cameraItemCount
        if (mediaIdx !in 0 until mediaCount) continue
        val itemTop = item.topPx.toFloat()
        val itemBottom = (item.topPx + item.heightPx.coerceAtLeast(0)).toFloat()
        val distance = when {
            thumbCenterYPx < itemTop -> itemTop - thumbCenterYPx
            thumbCenterYPx > itemBottom -> thumbCenterYPx - itemBottom
            else -> 0f
        }
        if (distance < bestDistance || (distance == bestDistance && (bestMediaIdx < 0 || mediaIdx < bestMediaIdx))) {
            bestDistance = distance
            bestMediaIdx = mediaIdx
        }
    }
    if (bestMediaIdx >= 0) return bestMediaIdx
    return (scrollProgress.coerceIn(0f, 1f) * (mediaCount - 1)).roundToInt().coerceIn(0, mediaCount - 1)
}

fun computeGalleryFastScrollTarget(
    progress: Float,
    totalGridItems: Int,
    columns: Int,
    viewportHeightPx: Float,
    avgRowHeightPx: Float,
): GalleryFastScrollTarget {
    if (totalGridItems <= 1) return GalleryFastScrollTarget(gridIndex = 0, scrollOffsetPx = 0)
    val safeCols = columns.coerceAtLeast(1)
    val totalRows = (totalGridItems + safeCols - 1) / safeCols
    val safeProgress = progress.coerceIn(0f, 1f)
    if (avgRowHeightPx > 1f && viewportHeightPx > 0f) {
        val visibleRows = (viewportHeightPx / avgRowHeightPx).coerceAtLeast(1f)
        val scrollableRows = (totalRows - visibleRows).coerceAtLeast(0f)
        val exactRow = safeProgress * scrollableRows
        val row = floor(exactRow).toInt().coerceIn(0, (totalRows - 1).coerceAtLeast(0))
        val offsetPx = ((exactRow - row) * avgRowHeightPx).roundToInt().coerceAtLeast(0)
        return GalleryFastScrollTarget(
            gridIndex = (row * safeCols).coerceIn(0, totalGridItems - 1),
            scrollOffsetPx = offsetPx,
        )
    }
    val row = (safeProgress * (totalRows - 1).coerceAtLeast(0)).roundToInt()
    return GalleryFastScrollTarget(
        gridIndex = (row * safeCols).coerceIn(0, totalGridItems - 1),
        scrollOffsetPx = 0,
    )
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

private object GalleryMediaDescComparator : Comparator<LocalGalleryImage> {
    override fun compare(a: LocalGalleryImage, b: LocalGalleryImage): Int {
        val dateCmp = b.effectiveDateSec.compareTo(a.effectiveDateSec)
        if (dateCmp != 0) return dateCmp
        val idCmp = b.id.compareTo(a.id)
        if (idCmp != 0) return idCmp
        return a.isVideo.compareTo(b.isVideo)
    }
}

private fun isSortedGalleryDesc(list: List<LocalGalleryImage>): Boolean {
    for (i in 1 until list.size) {
        if (GalleryMediaDescComparator.compare(list[i - 1], list[i]) > 0) return false
    }
    return true
}

fun mergeGalleryMedia(
    images: List<LocalGalleryImage>,
    videos: List<LocalGalleryImage>,
    limit: Int? = null,
): List<LocalGalleryImage> {
    val safeLimit = limit?.coerceAtLeast(0)
    if (safeLimit == 0) return emptyList()
    if (images.isEmpty() && videos.isEmpty()) return emptyList()

    if (isSortedGalleryDesc(images) && isSortedGalleryDesc(videos)) {
        if (videos.isEmpty()) {
            return if (safeLimit == null || images.size <= safeLimit) images else images.subList(0, safeLimit).toList()
        }
        if (images.isEmpty()) {
            return if (safeLimit == null || videos.size <= safeLimit) videos else videos.subList(0, safeLimit).toList()
        }
        val total = images.size + videos.size
        val targetCap = safeLimit ?: total
        val out = ArrayList<LocalGalleryImage>(minOf(total, targetCap))
        var i = 0
        var j = 0
        while (out.size < targetCap && i < images.size && j < videos.size) {
            if (GalleryMediaDescComparator.compare(images[i], videos[j]) <= 0) {
                out.add(images[i++])
            } else {
                out.add(videos[j++])
            }
        }
        while (out.size < targetCap && i < images.size) out.add(images[i++])
        while (out.size < targetCap && j < videos.size) out.add(videos[j++])
        return out
    }

    val combined = ArrayList<LocalGalleryImage>(images.size + videos.size).apply {
        addAll(images)
        addAll(videos)
    }
    combined.sortWith(GalleryMediaDescComparator)
    return if (safeLimit == null || combined.size <= safeLimit) combined else combined.subList(0, safeLimit).toList()
}

suspend fun loadLocalGalleryAllMedia(
    context: Context,
    limit: Int? = null,
): List<LocalGalleryImage> = coroutineScope {
    val imagesDeferred = async { loadLocalGalleryImages(context, limit) }
    val videosDeferred = async { loadLocalGalleryVideos(context, limit) }
    mergeGalleryMedia(imagesDeferred.await(), videosDeferred.await(), limit)
}

suspend fun loadLocalGalleryMedia(
    context: Context,
    mediaType: PickerMediaType,
    limit: Int? = null,
): List<LocalGalleryImage> = when (mediaType) {
    PickerMediaType.ALL -> loadLocalGalleryAllMedia(context, limit)
    PickerMediaType.IMAGES -> loadLocalGalleryImages(context, limit)
    PickerMediaType.VIDEOS -> loadLocalGalleryVideos(context, limit)
}

suspend fun loadLocalGalleryImages(
    context: Context,
    limit: Int? = null,
): List<LocalGalleryImage> = withContext(Dispatchers.IO) {
    val safeLimit = limit?.coerceAtLeast(0)
    if (safeLimit == 0) return@withContext emptyList()
    val projection = arrayOf(
        MediaStore.Images.Media._ID,
        MediaStore.Images.Media.DISPLAY_NAME,
        MediaStore.Images.Media.SIZE,
        MediaStore.Images.Media.MIME_TYPE,
        MediaStore.Images.Media.BUCKET_ID,
        MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
        MediaStore.Images.Media.DATE_ADDED,
        MediaStore.Images.Media.DATE_MODIFIED,
        MediaStore.Images.Media.DATE_TAKEN,
        MediaStore.Images.Media.RELATIVE_PATH,
        MediaStore.Images.Media.WIDTH,
        MediaStore.Images.Media.HEIGHT,
    )
    val selection = "(${MediaStore.MediaColumns.SIZE} IS NULL OR ${MediaStore.MediaColumns.SIZE} > 0) AND (${MediaStore.MediaColumns.IS_PENDING} IS NULL OR ${MediaStore.MediaColumns.IS_PENDING} = 0)"
    val sortOrder = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
    val baseUriPrefix = "${MediaStore.Images.Media.EXTERNAL_CONTENT_URI}/"
    var result = ArrayList<LocalGalleryImage>()

    runCatching {
        val cursor = queryMediaStore(
            resolver = context.contentResolver,
            uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection = projection,
            selection = selection,
            sortOrder = sortOrder,
            limit = safeLimit,
        )
        cursor?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = c.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
            val sizeCol = c.getColumnIndex(MediaStore.Images.Media.SIZE)
            val mimeCol = c.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)
            val bucketIdCol = c.getColumnIndex(MediaStore.Images.Media.BUCKET_ID)
            val bucketNameCol = c.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            val dateAddedCol = c.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
            val dateModifiedCol = c.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
            val dateTakenCol = c.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
            val relativePathCol = c.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
            val widthCol = c.getColumnIndex(MediaStore.Images.Media.WIDTH)
            val heightCol = c.getColumnIndex(MediaStore.Images.Media.HEIGHT)

            val expectedCount = c.count.coerceAtLeast(0)
            result = ArrayList(if (safeLimit != null) minOf(expectedCount, safeLimit) else expectedCount)
            val bucketNameCache = HashMap<Long, String>()
            val bucketPathCache = HashMap<Long, String>()
            val mimeCache = HashMap<String, String>(8)

            while (c.moveToNext() && (safeLimit == null || result.size < safeLimit)) {
                val id = c.getLong(idCol)
                val uriString = "$baseUriPrefix$id"
                val displayName = if (nameCol >= 0) c.getString(nameCol).orEmpty().ifBlank { "image_$id.jpg" } else "image_$id.jpg"
                val sizeBytes = if (sizeCol >= 0) c.getLong(sizeCol).coerceAtLeast(0L) else 0L
                val mimeType = internGalleryMimeType(
                    raw = if (mimeCol >= 0) c.getString(mimeCol) else null,
                    defaultMime = "image/jpeg",
                    extraInternCache = mimeCache,
                )
                val bucketId = if (bucketIdCol >= 0) c.getLong(bucketIdCol) else 0L
                val relativePath = bucketPathCache[bucketId] ?: run {
                    val rawPath = if (relativePathCol >= 0) c.getString(relativePathCol) else null
                    val normalized = normalizeGalleryRelativePath(rawPath)
                    if (normalized.isNotEmpty()) {
                        bucketPathCache[bucketId] = normalized
                    }
                    normalized
                }
                val bucketName = bucketNameCache[bucketId] ?: run {
                    val rawName = if (bucketNameCol >= 0) c.getString(bucketNameCol) else null
                    val resolved = resolveGalleryBucketName(rawName, relativePath)
                    if (rawName != null && rawName.isNotBlank()) {
                        bucketNameCache[bucketId] = resolved
                    } else if (relativePath.isNotEmpty()) {
                        bucketNameCache[bucketId] = resolved
                    }
                    resolved
                }
                val dateAddedSec = if (dateAddedCol >= 0) c.getLong(dateAddedCol).coerceAtLeast(0L) else 0L
                val dateModifiedSec = if (dateModifiedCol >= 0) c.getLong(dateModifiedCol).coerceAtLeast(0L) else 0L
                val dateTakenMs = if (dateTakenCol >= 0) c.getLong(dateTakenCol).coerceAtLeast(0L) else 0L
                val width = if (widthCol >= 0) c.getInt(widthCol).coerceAtLeast(0) else 0
                val height = if (heightCol >= 0) c.getInt(heightCol).coerceAtLeast(0) else 0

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
                        dateModifiedSec = dateModifiedSec,
                        dateTakenMs = dateTakenMs,
                        relativePath = relativePath,
                    ),
                )
            }
        }
    }
    if (!isSortedGalleryDesc(result)) {
        result.sortWith(GalleryMediaDescComparator)
    }
    result
}

suspend fun loadLocalGalleryVideos(
    context: Context,
    limit: Int? = null,
): List<LocalGalleryImage> = withContext(Dispatchers.IO) {
    val safeLimit = limit?.coerceAtLeast(0)
    if (safeLimit == 0) return@withContext emptyList()
    val projection = arrayOf(
        MediaStore.Video.Media._ID,
        MediaStore.Video.Media.DISPLAY_NAME,
        MediaStore.Video.Media.SIZE,
        MediaStore.Video.Media.MIME_TYPE,
        MediaStore.Video.Media.BUCKET_ID,
        MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
        MediaStore.Video.Media.DATE_ADDED,
        MediaStore.Video.Media.DATE_MODIFIED,
        MediaStore.Video.Media.DATE_TAKEN,
        MediaStore.Video.Media.RELATIVE_PATH,
        MediaStore.Video.Media.WIDTH,
        MediaStore.Video.Media.HEIGHT,
        MediaStore.Video.Media.DURATION,
    )
    val selection = "(${MediaStore.MediaColumns.SIZE} IS NULL OR ${MediaStore.MediaColumns.SIZE} > 0) AND (${MediaStore.MediaColumns.IS_PENDING} IS NULL OR ${MediaStore.MediaColumns.IS_PENDING} = 0)"
    val sortOrder = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
    val baseUriPrefix = "${MediaStore.Video.Media.EXTERNAL_CONTENT_URI}/"
    var result = ArrayList<LocalGalleryImage>()

    runCatching {
        val cursor = queryMediaStore(
            resolver = context.contentResolver,
            uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            projection = projection,
            selection = selection,
            sortOrder = sortOrder,
            limit = safeLimit,
        )
        cursor?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameCol = c.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
            val sizeCol = c.getColumnIndex(MediaStore.Video.Media.SIZE)
            val mimeCol = c.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
            val bucketIdCol = c.getColumnIndex(MediaStore.Video.Media.BUCKET_ID)
            val bucketNameCol = c.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            val dateAddedCol = c.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
            val dateModifiedCol = c.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
            val dateTakenCol = c.getColumnIndex(MediaStore.Video.Media.DATE_TAKEN)
            val relativePathCol = c.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
            val widthCol = c.getColumnIndex(MediaStore.Video.Media.WIDTH)
            val heightCol = c.getColumnIndex(MediaStore.Video.Media.HEIGHT)
            val durationCol = c.getColumnIndex(MediaStore.Video.Media.DURATION)

            val expectedCount = c.count.coerceAtLeast(0)
            result = ArrayList(if (safeLimit != null) minOf(expectedCount, safeLimit) else expectedCount)
            val bucketNameCache = HashMap<Long, String>()
            val bucketPathCache = HashMap<Long, String>()
            val mimeCache = HashMap<String, String>(8)

            while (c.moveToNext() && (safeLimit == null || result.size < safeLimit)) {
                val id = c.getLong(idCol)
                val uriString = "$baseUriPrefix$id"
                val displayName = if (nameCol >= 0) c.getString(nameCol).orEmpty().ifBlank { "video_$id.mp4" } else "video_$id.mp4"
                val sizeBytes = if (sizeCol >= 0) c.getLong(sizeCol).coerceAtLeast(0L) else 0L
                val mimeType = internGalleryMimeType(
                    raw = if (mimeCol >= 0) c.getString(mimeCol) else null,
                    defaultMime = "video/mp4",
                    extraInternCache = mimeCache,
                )
                val bucketId = if (bucketIdCol >= 0) c.getLong(bucketIdCol) else 0L
                val relativePath = bucketPathCache[bucketId] ?: run {
                    val rawPath = if (relativePathCol >= 0) c.getString(relativePathCol) else null
                    val normalized = normalizeGalleryRelativePath(rawPath)
                    if (normalized.isNotEmpty()) {
                        bucketPathCache[bucketId] = normalized
                    }
                    normalized
                }
                val bucketName = bucketNameCache[bucketId] ?: run {
                    val rawName = if (bucketNameCol >= 0) c.getString(bucketNameCol) else null
                    val resolved = resolveGalleryBucketName(rawName, relativePath)
                    if (rawName != null && rawName.isNotBlank()) {
                        bucketNameCache[bucketId] = resolved
                    } else if (relativePath.isNotEmpty()) {
                        bucketNameCache[bucketId] = resolved
                    }
                    resolved
                }
                val dateAddedSec = if (dateAddedCol >= 0) c.getLong(dateAddedCol).coerceAtLeast(0L) else 0L
                val dateModifiedSec = if (dateModifiedCol >= 0) c.getLong(dateModifiedCol).coerceAtLeast(0L) else 0L
                val dateTakenMs = if (dateTakenCol >= 0) c.getLong(dateTakenCol).coerceAtLeast(0L) else 0L
                val width = if (widthCol >= 0) c.getInt(widthCol).coerceAtLeast(0) else 0
                val height = if (heightCol >= 0) c.getInt(heightCol).coerceAtLeast(0) else 0
                val durationMs = if (durationCol >= 0) c.getLong(durationCol).coerceAtLeast(0L) else 0L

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
                        dateModifiedSec = dateModifiedSec,
                        dateTakenMs = dateTakenMs,
                        relativePath = relativePath,
                    ),
                )
            }
        }
    }
    if (!isSortedGalleryDesc(result)) {
        result.sortWith(GalleryMediaDescComparator)
    }
    result
}

private fun queryMediaStore(
    resolver: ContentResolver,
    uri: Uri,
    projection: Array<String>,
    selection: String,
    sortOrder: String,
    limit: Int? = null,
): Cursor? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val queryArgs = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, sortOrder)
            if (limit != null) {
                putInt(ContentResolver.QUERY_ARG_LIMIT, limit.coerceAtLeast(1))
            }
        }
        runCatching {
            resolver.query(uri, projection, queryArgs, null)
        }.getOrNull()?.let { return it }
    }
    return resolver.query(uri, projection, selection, null, sortOrder)
}

private class BucketAccumulator(
    val bucketId: Long,
    var count: Int,
    var newest: LocalGalleryImage,
)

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

    var newestOverall = images.first()
    val buckets = LinkedHashMap<Long, BucketAccumulator>(16)
    for (image in images) {
        if (GalleryMediaDescComparator.compare(image, newestOverall) < 0) {
            newestOverall = image
        }
        val existing = buckets[image.bucketId]
        if (existing == null) {
            buckets[image.bucketId] = BucketAccumulator(
                bucketId = image.bucketId,
                count = 1,
                newest = image,
            )
        } else {
            existing.count += 1
            if (GalleryMediaDescComparator.compare(image, existing.newest) < 0) {
                existing.newest = image
            }
        }
    }

    val allAlbum = LocalImageAlbum(
        bucketId = null,
        name = allAlbumName,
        count = images.size,
        coverUriString = newestOverall.uriString,
        coverIsVideo = newestOverall.isVideo,
        relativePath = "",
    )

    val sortedBuckets = ArrayList<BucketAccumulator>(buckets.size).apply {
        addAll(buckets.values)
        sortWith { a, b -> GalleryMediaDescComparator.compare(a.newest, b.newest) }
    }

    val albums = ArrayList<LocalImageAlbum>(sortedBuckets.size + 1)
    albums.add(allAlbum)
    for (acc in sortedBuckets) {
        val newest = acc.newest
        albums.add(
            LocalImageAlbum(
                bucketId = acc.bucketId,
                name = resolveGalleryBucketName(newest.bucketName, newest.relativePath),
                count = acc.count,
                coverUriString = newest.uriString,
                coverIsVideo = newest.isVideo,
                relativePath = newest.relativePath,
            ),
        )
    }
    return albums
}

fun buildGallerySnapshot(
    images: List<LocalGalleryImage>,
    allAlbumName: String = "全部照片",
): LocalGallerySnapshot {
    if (images.isEmpty()) {
        return LocalGallerySnapshot(
            allMedia = emptyList(),
            albums = buildAlbumsFromImages(emptyList(), allAlbumName = allAlbumName),
            mediaByBucket = emptyMap(),
        )
    }
    val albums = buildAlbumsFromImages(images, allAlbumName = allAlbumName)
    val bucketCounts = HashMap<Long, Int>(albums.size * 2)
    for (album in albums) {
        val bid = album.bucketId ?: continue
        bucketCounts[bid] = album.count
    }
    val mediaByBucket = LinkedHashMap<Long, MutableList<LocalGalleryImage>>(bucketCounts.size * 2)
    for (image in images) {
        val list = mediaByBucket.getOrPut(image.bucketId) {
            ArrayList(bucketCounts[image.bucketId] ?: 4)
        }
        list.add(image)
    }
    return LocalGallerySnapshot(
        allMedia = images,
        albums = albums,
        mediaByBucket = mediaByBucket,
    )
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
    val totalSec = durationMs.coerceAtLeast(0L) / 1000L
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return buildString(8) {
        if (hours > 0L) {
            append(hours)
            append(':')
            if (minutes < 10L) append('0')
        }
        append(minutes)
        append(':')
        if (seconds < 10L) append('0')
        append(seconds)
    }
}
