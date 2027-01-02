// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import im.yunluo7.hikaria.data.ImageContainerInspector
import im.yunluo7.hikaria.protocol.OutgoingImageAction
import im.yunluo7.hikaria.protocol.OutgoingMediaPolicy
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.math.roundToInt

data class PreparedOutgoingImage(
    val bytes: ByteArray,
    val mimeType: String,
    val width: Int?,
    val height: Int?,
)

data class VideoLocalMeta(
    val thumbnail: Bitmap? = null,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
)

object OutgoingImageOptimizer {

    private const val MAX_EDGE_PX = OutgoingMediaPolicy.MAX_IMAGE_EDGE_PX
    private const val JPEG_QUALITY = 86
    private const val ORIGINAL_HEIF_JPEG_QUALITY = 95

    private val PASSTHROUGH_MIMES = setOf(
        "image/jpeg",
        "image/jpg",
        "image/png",
        "image/webp",
    )

    fun probeBounds(resolver: ContentResolver, uri: Uri): Pair<Int, Int>? = runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, opts)
        }
        var w = opts.outWidth
        var h = opts.outHeight
        var orientation = ExifInterface.ORIENTATION_UNDEFINED
        resolver.openInputStream(uri)?.use { exifStream ->
            val exif = ExifInterface(exifStream)
            orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
            if (w <= 0 || h <= 0) {
                w = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
                h = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
            }
        }
        applyExifOrientation(w, h, orientation)
    }.getOrNull()

    fun probeBoundsFromBytes(bytes: ByteArray): Pair<Int, Int>? = runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        var w = opts.outWidth
        var h = opts.outHeight
        var orientation = ExifInterface.ORIENTATION_UNDEFINED
        ByteArrayInputStream(bytes).use { exifStream ->
            val exif = ExifInterface(exifStream)
            orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
            if (w <= 0 || h <= 0) {
                w = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
                h = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
            }
        }
        applyExifOrientation(w, h, orientation)
    }.getOrNull()

    private fun applyExifOrientation(w: Int, h: Int, orientation: Int): Pair<Int, Int>? {
        if (w <= 0 || h <= 0) return null
        return when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90,
            ExifInterface.ORIENTATION_ROTATE_270,
            ExifInterface.ORIENTATION_TRANSPOSE,
            ExifInterface.ORIENTATION_TRANSVERSE -> h to w
            else -> w to h
        }
    }

    fun probeVideoMeta(context: Context, uri: Uri): VideoLocalMeta {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull()
                ?: 0
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull()
                ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull()
                ?: 0
            val (width, height) = if (rotation == 90 || rotation == 270) {
                rawH to rawW
            } else {
                rawW to rawH
            }
            val thumb = runCatching {
                retriever.getScaledFrameAtTime(
                    -1L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    720,
                    720,
                )
            }.getOrNull() ?: runCatching {
                retriever.getFrameAtTime(-1L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { raw ->
                    scaleDownBitmapIfNeeded(raw, 720)
                }
            }.getOrNull()
            VideoLocalMeta(
                thumbnail = thumb,
                durationMs = durationMs,
                width = width,
                height = height,
            )
        } catch (_: Throwable) {
            VideoLocalMeta()
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun scaleDownBitmapIfNeeded(src: Bitmap, maxEdge: Int): Bitmap {
        val longest = maxOf(src.width, src.height)
        if (longest <= maxEdge || src.width <= 0 || src.height <= 0) return src
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val w = (src.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (src.height * ratio).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(src, w, h, true)
        if (scaled !== src) src.recycle()
        return scaled
    }

    fun prepareFromUri(
        context: Context,
        uri: Uri,
        mimeType: String,
        sendOriginal: Boolean = false,
    ): PreparedOutgoingImage? {
        val resolver = context.contentResolver
        val fileSize = runCatching {
            resolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
        }.getOrNull()?.takeIf { it > 0L }

        val prefix = runCatching {
            resolver.openInputStream(uri)?.use { input ->
                val buf = ByteArray(64 * 1024)
                var total = 0
                while (total < buf.size) {
                    val n = input.read(buf, total, buf.size - total)
                    if (n <= 0) break
                    total += n
                }
                if (total == buf.size) buf else buf.copyOf(total)
            }
        }.getOrNull() ?: return null
        if (prefix.isEmpty()) return null

        val inspectedMime = ImageContainerInspector.sniffMimeType(prefix).orEmpty()
        val isAnimatedPrefix = inspectedMime == "image/gif" ||
            mimeType.contains("gif", ignoreCase = true) ||
            ImageContainerInspector.isAnimatedImageBytes(prefix)
        val bounds = probeBounds(resolver, uri)
        val srcW = bounds?.first
        val srcH = bounds?.second
        val maxEdge = if (srcW != null && srcH != null) maxOf(srcW, srcH) else null
        val normalizedMime = mimeType
            .substringBefore(';')
            .trim()
            .lowercase()
            .ifBlank { inspectedMime.ifBlank { "image/jpeg" } }
        val overOriginalLimit = sendOriginal && fileSize != null && fileSize > OutgoingMediaPolicy.ORIGINAL_IMAGE_MAX_BYTES
        val effectiveSendOriginal = sendOriginal && !overOriginalLimit

        val action = if (fileSize != null && fileSize <= Int.MAX_VALUE) {
            OutgoingMediaPolicy.decideImageAction(
                mimeType = normalizedMime,
                probedMime = inspectedMime,
                byteSize = fileSize.toInt(),
                maxEdgePx = maxEdge,
                sendOriginal = effectiveSendOriginal,
                isAnimated = isAnimatedPrefix,
            )
        } else {
            OutgoingImageAction.PASSTHROUGH
        }

        // Fast streaming path: decode directly from ContentResolver without buffering raw multi-MB bytes in JVM heap.
        if (!isAnimatedPrefix && action != OutgoingImageAction.PASSTHROUGH) {
            val keepFullResolution = action == OutgoingImageAction.REENCODE_ORIGINAL_HEIF
            val quality = if (keepFullResolution) ORIGINAL_HEIF_JPEG_QUALITY else JPEG_QUALITY
            val streamed = runCatching {
                val source = ImageDecoder.createSource(resolver, uri)
                var outW = srcW ?: 0
                var outH = srcH ?: 0
                val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val infoW = info.size.width
                    val infoH = info.size.height
                    val longest = maxOf(infoW, infoH)
                    if (!keepFullResolution && longest > MAX_EDGE_PX && infoW > 0 && infoH > 0) {
                        val scale = MAX_EDGE_PX.toFloat() / longest.toFloat()
                        val targetW = (infoW * scale).roundToInt().coerceAtLeast(1)
                        val targetH = (infoH * scale).roundToInt().coerceAtLeast(1)
                        decoder.setTargetSize(targetW, targetH)
                        outW = targetW
                        outH = targetH
                    } else {
                        outW = infoW
                        outH = infoH
                    }
                }
                val (encoded, finalW, finalH) = encodeBitmapToBoundedJpeg(
                    bitmap = bitmap,
                    initialQuality = quality,
                    keepFullResolution = keepFullResolution,
                    fallbackW = outW,
                    fallbackH = outH,
                )
                PreparedOutgoingImage(
                    bytes = encoded,
                    mimeType = "image/jpeg",
                    width = finalW,
                    height = finalH,
                )
            }.getOrNull()
            if (streamed != null) {
                return streamed
            }
        }

        val rawBytes = runCatching { resolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        val fallbackEffectiveOriginal = sendOriginal && rawBytes.size <= OutgoingMediaPolicy.ORIGINAL_IMAGE_MAX_BYTES
        return prepare(rawBytes = rawBytes, mimeType = mimeType, sendOriginal = fallbackEffectiveOriginal)
    }

    private fun encodeBitmapToBoundedJpeg(
        bitmap: Bitmap,
        initialQuality: Int,
        keepFullResolution: Boolean,
        fallbackW: Int,
        fallbackH: Int,
    ): Triple<ByteArray, Int?, Int?> = try {
        fun encodeJpeg(targetBitmap: Bitmap, targetQuality: Int): ByteArray {
            val bytesOut = ByteArrayOutputStream(64 * 1024).use { baos ->
                if (!targetBitmap.compress(Bitmap.CompressFormat.JPEG, targetQuality, baos)) {
                    error("JPEG encode failed")
                }
                baos.toByteArray()
            }
            if (bytesOut.isEmpty()) error("JPEG encode produced empty output")
            return bytesOut
        }

        var encoded = encodeJpeg(bitmap, initialQuality)
        var encodedW = bitmap.width.takeIf { it > 0 } ?: fallbackW.takeIf { it > 0 }
        var encodedH = bitmap.height.takeIf { it > 0 } ?: fallbackH.takeIf { it > 0 }
        if (keepFullResolution && encoded.size > OutgoingMediaPolicy.ORIGINAL_IMAGE_MAX_BYTES) {
            for (fallbackQuality in intArrayOf(88, 80)) {
                encoded = encodeJpeg(bitmap, fallbackQuality)
                if (encoded.size <= OutgoingMediaPolicy.ORIGINAL_IMAGE_MAX_BYTES) break
            }
        }
        if (encoded.size > OutgoingMediaPolicy.ORIGINAL_IMAGE_MAX_BYTES &&
            bitmap.width > 0 &&
            bitmap.height > 0
        ) {
            val longest = maxOf(bitmap.width, bitmap.height)
            if (longest > MAX_EDGE_PX) {
                val scale = MAX_EDGE_PX.toFloat() / longest.toFloat()
                val targetW = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
                val targetH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
                try {
                    encoded = encodeJpeg(scaled, JPEG_QUALITY)
                    encodedW = scaled.width.takeIf { it > 0 } ?: targetW
                    encodedH = scaled.height.takeIf { it > 0 } ?: targetH
                } finally {
                    if (scaled !== bitmap) scaled.recycle()
                }
            }
        }
        Triple(encoded, encodedW, encodedH)
    } finally {
        if (!bitmap.isRecycled) bitmap.recycle()
    }

    fun prepare(
        rawBytes: ByteArray,
        mimeType: String,
        sendOriginal: Boolean = false,
    ): PreparedOutgoingImage {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts) }
        var w = opts.outWidth
        var h = opts.outHeight
        var orientation = ExifInterface.ORIENTATION_UNDEFINED
        runCatching {
            ByteArrayInputStream(rawBytes).use { exifStream ->
                val exif = ExifInterface(exifStream)
                orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
                if (w <= 0 || h <= 0) {
                    w = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
                    h = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
                }
            }
        }
        val exifBounds = applyExifOrientation(w, h, orientation)
        val srcW = exifBounds?.first ?: opts.outWidth.takeIf { it > 0 }
        val srcH = exifBounds?.second ?: opts.outHeight.takeIf { it > 0 }
        val inspectedMime = ImageContainerInspector.sniffMimeType(rawBytes).orEmpty()
        val isAnimatedBytes = ImageContainerInspector.isAnimatedImageBytes(rawBytes)
        val probedMime = inspectedMime.ifBlank { opts.outMimeType?.trim()?.lowercase().orEmpty() }
        val normalizedMime = mimeType
            .substringBefore(';')
            .trim()
            .lowercase()
            .ifBlank { probedMime.ifBlank { "image/jpeg" } }

        val maxEdge = if (srcW != null && srcH != null) maxOf(srcW, srcH) else null
        val action = OutgoingMediaPolicy.decideImageAction(
            mimeType = normalizedMime,
            probedMime = probedMime,
            byteSize = rawBytes.size,
            maxEdgePx = maxEdge,
            sendOriginal = sendOriginal,
            isAnimated = isAnimatedBytes,
        )

        if (action == OutgoingImageAction.PASSTHROUGH) {
            val outMime = when {
                probedMime == "image/gif" || normalizedMime == "image/gif" -> "image/gif"
                probedMime == "image/webp" -> "image/webp"
                probedMime == "image/png" || probedMime == "image/apng" -> "image/png"
                probedMime == "image/jpeg" || probedMime == "image/jpg" -> "image/jpeg"
                normalizedMime == "image/webp" -> "image/webp"
                normalizedMime == "image/png" || normalizedMime == "image/apng" -> "image/png"
                else -> normalizedMime
            }
            return PreparedOutgoingImage(
                bytes = rawBytes,
                mimeType = outMime,
                width = srcW,
                height = srcH,
            )
        }

        val keepFullResolution = action == OutgoingImageAction.REENCODE_ORIGINAL_HEIF
        val quality = if (keepFullResolution) ORIGINAL_HEIF_JPEG_QUALITY else JPEG_QUALITY
        val isHeif = normalizedMime.contains("heic") ||
            normalizedMime.contains("heif") ||
            normalizedMime.contains("avif") ||
            probedMime.contains("heic") ||
            probedMime.contains("heif") ||
            probedMime.contains("avif")

        val decoded = runCatching {
            val source = ImageDecoder.createSource(ByteBuffer.wrap(rawBytes))
            var outW = srcW ?: 0
            var outH = srcH ?: 0
            val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val infoW = info.size.width
                val infoH = info.size.height
                val longest = maxOf(infoW, infoH)
                if (!keepFullResolution && longest > MAX_EDGE_PX && infoW > 0 && infoH > 0) {
                    val scale = MAX_EDGE_PX.toFloat() / longest.toFloat()
                    val targetW = (infoW * scale).roundToInt().coerceAtLeast(1)
                    val targetH = (infoH * scale).roundToInt().coerceAtLeast(1)
                    decoder.setTargetSize(targetW, targetH)
                    outW = targetW
                    outH = targetH
                } else {
                    outW = infoW
                    outH = infoH
                }
            }
            val (compressed, finalW, finalH) = try {
                fun encodeJpeg(targetBitmap: Bitmap, targetQuality: Int): ByteArray {
                    val bytesOut = ByteArrayOutputStream(64 * 1024).use { baos ->
                        if (!targetBitmap.compress(Bitmap.CompressFormat.JPEG, targetQuality, baos)) {
                            error("JPEG encode failed")
                        }
                        baos.toByteArray()
                    }
                    if (bytesOut.isEmpty()) error("JPEG encode produced empty output")
                    return bytesOut
                }

                var encoded = encodeJpeg(bitmap, quality)
                var encodedW = bitmap.width.takeIf { it > 0 } ?: outW.takeIf { it > 0 }
                var encodedH = bitmap.height.takeIf { it > 0 } ?: outH.takeIf { it > 0 }
                if (keepFullResolution && encoded.size > OutgoingMediaPolicy.ORIGINAL_IMAGE_MAX_BYTES) {
                    for (fallbackQuality in intArrayOf(88, 80)) {
                        encoded = encodeJpeg(bitmap, fallbackQuality)
                        if (encoded.size <= OutgoingMediaPolicy.ORIGINAL_IMAGE_MAX_BYTES) break
                    }
                }
                if (encoded.size > OutgoingMediaPolicy.ORIGINAL_IMAGE_MAX_BYTES &&
                    bitmap.width > 0 &&
                    bitmap.height > 0
                ) {
                    val longest = maxOf(bitmap.width, bitmap.height)
                    if (longest > MAX_EDGE_PX) {
                        val scale = MAX_EDGE_PX.toFloat() / longest.toFloat()
                        val targetW = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
                        val targetH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
                        val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
                        try {
                            encoded = encodeJpeg(scaled, JPEG_QUALITY)
                            encodedW = scaled.width.takeIf { it > 0 } ?: targetW
                            encodedH = scaled.height.takeIf { it > 0 } ?: targetH
                        } finally {
                            if (scaled !== bitmap) scaled.recycle()
                        }
                    }
                }
                Triple(encoded, encodedW, encodedH)
            } finally {
                bitmap.recycle()
            }

            val passthroughFallbackMime = probedMime.ifBlank { normalizedMime }
            if (!isHeif &&
                compressed.size >= rawBytes.size &&
                srcW != null &&
                srcH != null &&
                maxOf(srcW, srcH) <= MAX_EDGE_PX &&
                passthroughFallbackMime in PASSTHROUGH_MIMES
            ) {
                PreparedOutgoingImage(
                    bytes = rawBytes,
                    mimeType = passthroughFallbackMime,
                    width = srcW,
                    height = srcH,
                )
            } else {
                PreparedOutgoingImage(
                    bytes = compressed,
                    mimeType = "image/jpeg",
                    width = finalW,
                    height = finalH,
                )
            }
        }.getOrNull()

        return decoded ?: PreparedOutgoingImage(
            bytes = rawBytes,
            mimeType = normalizedMime,
            width = srcW,
            height = srcH,
        )
    }

    fun decodeEditableBitmap(
        context: Context,
        uri: Uri,
        maxEdgePx: Int = 2048,
    ): Result<Bitmap> = runCatching {
        fun decodeSource(source: ImageDecoder.Source): Bitmap =
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                val longest = maxOf(w, h)
                if (longest > maxEdgePx && w > 0 && h > 0) {
                    val scale = maxEdgePx.toFloat() / longest.toFloat()
                    val targetW = (w * scale).roundToInt().coerceAtLeast(1)
                    val targetH = (h * scale).roundToInt().coerceAtLeast(1)
                    decoder.setTargetSize(targetW, targetH)
                }
            }

        runCatching {
            decodeSource(ImageDecoder.createSource(context.contentResolver, uri))
        }.getOrElse {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("无法读取选中的图片")
            if (rawBytes.isEmpty()) error("图片文件为空")
            decodeSource(ImageDecoder.createSource(ByteBuffer.wrap(rawBytes)))
        }
    }

    fun decodeEditableBitmapFromFile(
        file: java.io.File,
        maxEdgePx: Int = 2048,
    ): Result<Bitmap> = runCatching {
        if (!file.exists() || !file.isFile) error("图片文件不存在")
        val source = ImageDecoder.createSource(file)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width
            val h = info.size.height
            val longest = maxOf(w, h)
            if (longest > maxEdgePx && w > 0 && h > 0) {
                val scale = maxEdgePx.toFloat() / longest.toFloat()
                val targetW = (w * scale).roundToInt().coerceAtLeast(1)
                val targetH = (h * scale).roundToInt().coerceAtLeast(1)
                decoder.setTargetSize(targetW, targetH)
            }
        }
    }

    fun rotateBitmap(src: Bitmap, degrees: Int): Bitmap {
        val normalized = ((degrees % 360) + 360) % 360
        if (normalized == 0) return src
        val matrix = Matrix().apply { postRotate(normalized.toFloat()) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
    }

    fun rotateBitmap90(src: Bitmap): Bitmap = rotateBitmap(src, 90)

    fun cropAndEncodeAvatar(
        bitmap: Bitmap,
        cropLeft: Int,
        cropTop: Int,
        cropSize: Int,
        outputMaxEdgePx: Int = 640,
    ): Result<ByteArray> = runCatching {
        val maxSquare = minOf(bitmap.width, bitmap.height).coerceAtLeast(1)
        val safeSize = cropSize.coerceIn(1, maxSquare)
        val safeLeft = cropLeft.coerceIn(0, (bitmap.width - safeSize).coerceAtLeast(0))
        val safeTop = cropTop.coerceIn(0, (bitmap.height - safeSize).coerceAtLeast(0))

        val cropped = Bitmap.createBitmap(bitmap, safeLeft, safeTop, safeSize, safeSize)
        val finalBitmap = if (cropped.width > outputMaxEdgePx || cropped.height > outputMaxEdgePx) {
            val scaled = Bitmap.createScaledBitmap(cropped, outputMaxEdgePx, outputMaxEdgePx, true)
            if (cropped !== bitmap && scaled !== cropped) {
                cropped.recycle()
            }
            scaled
        } else {
            cropped
        }
        try {
            ByteArrayOutputStream().use { baos ->
                if (!finalBitmap.compress(Bitmap.CompressFormat.JPEG, 90, baos)) {
                    error("头像图片编码失败")
                }
                baos.toByteArray()
            }
        } finally {
            if (finalBitmap !== bitmap) {
                finalBitmap.recycle()
            }
        }
    }

    fun prepareAvatarImage(
        context: Context,
        uri: Uri,
        maxEdgePx: Int = 640,
    ): Result<ByteArray> = runCatching {
        fun decodeSource(source: ImageDecoder.Source): Bitmap =
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                val shortest = minOf(w, h)
                if (shortest > maxEdgePx && w > 0 && h > 0) {
                    val scale = maxEdgePx.toFloat() / shortest.toFloat()
                    val targetW = (w * scale).roundToInt().coerceAtLeast(1)
                    val targetH = (h * scale).roundToInt().coerceAtLeast(1)
                    decoder.setTargetSize(targetW, targetH)
                }
            }

        val decoded = runCatching {
            decodeSource(ImageDecoder.createSource(context.contentResolver, uri))
        }.getOrElse {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("无法读取选中的图片")
            if (rawBytes.isEmpty()) error("图片文件为空")
            decodeSource(ImageDecoder.createSource(ByteBuffer.wrap(rawBytes)))
        }

        val squareSize = minOf(decoded.width, decoded.height).coerceAtLeast(1)
        val cropped = if (decoded.width != decoded.height) {
            val offsetX = ((decoded.width - squareSize) / 2).coerceAtLeast(0)
            val offsetY = ((decoded.height - squareSize) / 2).coerceAtLeast(0)
            Bitmap.createBitmap(decoded, offsetX, offsetY, squareSize, squareSize).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }
        val finalBitmap = scaleDownBitmapIfNeeded(cropped, maxEdgePx)
        try {
            ByteArrayOutputStream(32 * 1024).use { baos ->
                if (!finalBitmap.compress(Bitmap.CompressFormat.JPEG, 90, baos)) {
                    error("头像图片编码失败")
                }
                baos.toByteArray()
            }
        } finally {
            finalBitmap.recycle()
        }
    }
}
