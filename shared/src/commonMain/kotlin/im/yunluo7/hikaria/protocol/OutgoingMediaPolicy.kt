// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.model.MessageFile
import kotlin.math.roundToInt

enum class OutgoingImageAction {
    PASSTHROUGH,
    REENCODE_STANDARD,
    REENCODE_ORIGINAL_HEIF,
}

enum class OutgoingVideoAction {
    PASSTHROUGH,
    COMPRESS,
}

object OutgoingMediaPolicy {
    const val MAX_IMAGE_EDGE_PX = 2048
    const val PASSTHROUGH_MAX_BYTES = 800 * 1024
    const val ORIGINAL_IMAGE_MAX_BYTES = 28 * 1024 * 1024
    const val MAX_VIDEO_UPLOAD_BYTES = 100L * 1024L * 1024L
    const val MAX_COMPRESS_INPUT_VIDEO_BYTES = 500L * 1024L * 1024L
    const val VIDEO_COMPRESS_MAX_SHORT_SIDE_PX = 720
    const val VIDEO_COMPRESS_TARGET_BITRATE_BPS = 2_500_000
    const val VIDEO_COMPRESS_AUDIO_BITRATE_BPS = 96_000
    const val VIDEO_PASSTHROUGH_SMALL_BYTES = 4L * 1024L * 1024L
    const val MAX_PREVIEW_IMAGES = 9

    private val PASSTHROUGH_MIMES = setOf(
        "image/jpeg",
        "image/jpg",
        "image/png",
        "image/webp",
    )

    fun decideImageAction(
        mimeType: String,
        probedMime: String,
        byteSize: Int,
        maxEdgePx: Int?,
        sendOriginal: Boolean,
        isAnimated: Boolean = false,
    ): OutgoingImageAction {
        val norm = mimeType.substringBefore(';').trim().lowercase()
        val probed = probedMime.substringBefore(';').trim().lowercase()
        val isHeif = norm.contains("heic") ||
            norm.contains("heif") ||
            norm.contains("avif") ||
            probed.contains("heic") ||
            probed.contains("heif") ||
            probed.contains("avif")
        if (isHeif) {
            return if (sendOriginal) {
                OutgoingImageAction.REENCODE_ORIGINAL_HEIF
            } else {
                OutgoingImageAction.REENCODE_STANDARD
            }
        }

        if (isAnimated ||
            norm == "image/gif" ||
            norm == "image/apng" ||
            probed == "image/gif" ||
            probed == "image/apng"
        ) {
            return OutgoingImageAction.PASSTHROUGH
        }

        val effectiveMime = probed.ifBlank { norm }
        val isPassthroughMime = effectiveMime in PASSTHROUGH_MIMES
        if (sendOriginal) {
            return if (isPassthroughMime && byteSize in 1..ORIGINAL_IMAGE_MAX_BYTES) {
                OutgoingImageAction.PASSTHROUGH
            } else {
                OutgoingImageAction.REENCODE_STANDARD
            }
        }

        return if (
            isPassthroughMime &&
            byteSize in 1..PASSTHROUGH_MAX_BYTES &&
            maxEdgePx != null &&
            maxEdgePx in 1..MAX_IMAGE_EDGE_PX
        ) {
            OutgoingImageAction.PASSTHROUGH
        } else {
            OutgoingImageAction.REENCODE_STANDARD
        }
    }

    fun normalizeVideoMimeType(rawMime: String?, fileName: String?): String {
        val clean = rawMime?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        if (clean.startsWith("video/") && clean != "video/*") {
            return clean
        }
        return when (fileName?.substringAfterLast('.', "")?.trim()?.lowercase().orEmpty()) {
            "mp4", "m4v" -> "video/mp4"
            "mov" -> "video/quicktime"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "3gp" -> "video/3gpp"
            "avi" -> "video/x-msvideo"
            else -> "video/mp4"
        }
    }

    fun ensureVideoFileName(rawName: String, mimeType: String): String {
        val clean = rawName.trim().ifBlank { "video_${System.currentTimeMillis()}" }
        if (clean.contains('.')) return clean
        val ext = when (mimeType.lowercase()) {
            "video/quicktime" -> "mov"
            "video/x-matroska" -> "mkv"
            "video/webm" -> "webm"
            "video/3gpp" -> "3gp"
            "video/x-msvideo" -> "avi"
            else -> "mp4"
        }
        return "$clean.$ext"
    }

    fun formatDurationClock(durationMs: Long): String {
        val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        val mm = minutes.toString().padStart(2, '0')
        val ss = seconds.toString().padStart(2, '0')
        return if (hours > 0L) "$hours:$mm:$ss" else "$mm:$ss"
    }

    fun decideVideoAction(
        mimeType: String,
        byteSize: Long,
        width: Int?,
        height: Int?,
        sendOriginal: Boolean,
    ): OutgoingVideoAction {
        if (sendOriginal) {
            return OutgoingVideoAction.PASSTHROUGH
        }
        val norm = mimeType.substringBefore(';').trim().lowercase()
        val shortSide = if (width != null && height != null && width > 0 && height > 0) {
            minOf(width, height)
        } else {
            null
        }
        return if (
            norm == "video/mp4" &&
            byteSize in 1L..VIDEO_PASSTHROUGH_SMALL_BYTES &&
            shortSide != null &&
            shortSide <= VIDEO_COMPRESS_MAX_SHORT_SIDE_PX
        ) {
            OutgoingVideoAction.PASSTHROUGH
        } else {
            OutgoingVideoAction.COMPRESS
        }
    }

    fun computeCompressedVideoDimensions(
        width: Int,
        height: Int,
        maxShortSide: Int = VIDEO_COMPRESS_MAX_SHORT_SIDE_PX,
    ): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 0 to 0
        val safeShortMax = maxShortSide.coerceAtLeast(2)
        val shortSide = minOf(width, height)
        if (shortSide <= safeShortMax) {
            return makeEvenDimension(width) to makeEvenDimension(height)
        }
        val scale = safeShortMax.toDouble() / shortSide.toDouble()
        val outW = makeEvenDimension((width * scale).roundToInt())
        val outH = makeEvenDimension((height * scale).roundToInt())
        return outW to outH
    }

    private fun makeEvenDimension(value: Int): Int {
        val clamped = value.coerceAtLeast(2)
        return if (clamped % 2 == 0) clamped else (clamped - 1).coerceAtLeast(2)
    }

    fun computePendingUploadTimeoutMs(
        byteSize: Long,
        isVideo: Boolean,
        isOriginal: Boolean,
    ): Long {
        val safeSize = byteSize.coerceAtLeast(0L)
        return when {
            isVideo -> (45_000L + (safeSize / (256L * 1024L)) * 1_000L).coerceIn(60_000L, 300_000L)
            isOriginal || safeSize > 2L * 1024L * 1024L ->
                (60_000L + (safeSize / (256L * 1024L)) * 1_000L).coerceIn(90_000L, 180_000L)
            else -> 45_000L
        }
    }

    fun isRedundantVideoFileNameContent(
        content: String,
        files: List<MessageFile>,
    ): Boolean {
        if (files.isEmpty() || !files.all { it.isVideo }) return false
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return true
        if (files.size == 1) {
            val fileName = files[0].name?.trim().orEmpty()
            if (fileName.isNotEmpty() && trimmed.equals(fileName, ignoreCase = true)) {
                return true
            }
        }
        return false
    }
}
