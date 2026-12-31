// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import im.yunluo7.hikaria.data.ImageContainerInspector
import im.yunluo7.hikaria.protocol.OutgoingImageAction
import im.yunluo7.hikaria.protocol.OutgoingMediaPolicy
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.math.roundToInt

data class PreparedOutgoingImage(
    val bytes: ByteArray,
    val mimeType: String,
    val width: Int?,
    val height: Int?,
)

object DesktopImageProcessor {

    private const val MAX_EDGE_PX = OutgoingMediaPolicy.MAX_IMAGE_EDGE_PX
    private const val JPEG_QUALITY = 86
    private const val ORIGINAL_HEIF_JPEG_QUALITY = 95

    private val PASSTHROUGH_MIMES = setOf(
        "image/jpeg",
        "image/jpg",
        "image/png",
        "image/webp",
    )

    fun probeBounds(file: File): Pair<Int, Int>? {
        if (!file.exists() || !file.isFile) return null
        probeBoundsFromImageIo(file)?.let { return it }
        return runCatching {
            probeBoundsFromBytes(file.readBytes())
        }.getOrNull()
    }

    private fun probeBoundsFromImageIo(input: Any): Pair<Int, Int>? = runCatching {
        ImageIO.createImageInputStream(input)?.use { iis ->
            val readers = ImageIO.getImageReaders(iis)
            while (readers.hasNext()) {
                val reader = readers.next()
                try {
                    reader.setInput(iis, true, true)
                    val w = reader.getWidth(0)
                    val h = reader.getHeight(0)
                    if (w > 0 && h > 0) return@runCatching w to h
                } catch (_: Throwable) {
                    // 某些非标准流或扩展格式交由后续 reader 或 Skia 兜底
                } finally {
                    reader.dispose()
                }
            }
            null
        }
    }.getOrNull()

    fun probeBoundsFromBytes(bytes: ByteArray): Pair<Int, Int>? {
        if (bytes.isEmpty()) return null
        probeBoundsFromImageIo(ByteArrayInputStream(bytes))?.let { return it }
        val skiaBounds = runCatching {
            Image.makeFromEncoded(bytes).use { img ->
                if (img.width > 0 && img.height > 0) img.width to img.height else null
            }
        }.getOrNull()
        if (skiaBounds != null) return skiaBounds

        return runCatching {
            ByteArrayInputStream(bytes).use { stream ->
                val img = ImageIO.read(stream) ?: return@runCatching null
                if (img.width > 0 && img.height > 0) img.width to img.height else null
            }
        }.getOrNull()
    }

    fun sniffImageMime(bytes: ByteArray, fallbackMime: String = ""): String =
        ImageContainerInspector.sniffMimeType(bytes)
            ?: fallbackMime.substringBefore(';').trim().lowercase(Locale.US)

    fun prepare(
        rawBytes: ByteArray,
        mimeType: String,
        sendOriginal: Boolean = false,
    ): PreparedOutgoingImage {
        val probedMime = sniffImageMime(rawBytes)
        val isAnimatedBytes = ImageContainerInspector.isAnimatedImageBytes(rawBytes)
        val normalizedMime = mimeType
            .substringBefore(';')
            .trim()
            .lowercase(Locale.US)
            .ifBlank { probedMime.ifBlank { "image/jpeg" } }

        // 先尝试零像素解码的头部探测；非 ImageIO 格式（如 WebP/HEIF）仅解码一次 Skia Image 并复用于后续压缩
        val headerBounds = probeBoundsFromImageIo(ByteArrayInputStream(rawBytes))
        var preDecodedSkia: Image? = null
        val bounds = headerBounds ?: runCatching {
            val img = Image.makeFromEncoded(rawBytes)
            val w = img.width
            val h = img.height
            if (w > 0 && h > 0) {
                preDecodedSkia = img
                w to h
            } else {
                img.close()
                null
            }
        }.getOrNull()
        val srcW = bounds?.first
        val srcH = bounds?.second

        try {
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
                val imgToUse = preDecodedSkia.also { preDecodedSkia = null } ?: Image.makeFromEncoded(rawBytes)
                imgToUse.use { img ->
                    val infoW = img.width
                    val infoH = img.height
                    if (infoW <= 0 || infoH <= 0) return@use null
                    val longest = maxOf(infoW, infoH)
                    val (targetW, targetH) = if (!keepFullResolution && longest > MAX_EDGE_PX) {
                        val scale = MAX_EDGE_PX.toFloat() / longest.toFloat()
                        (infoW * scale).roundToInt().coerceAtLeast(1) to
                            (infoH * scale).roundToInt().coerceAtLeast(1)
                    } else {
                        infoW to infoH
                    }

                    var finalW = targetW
                    var finalH = targetH
                    var compressed = encodeImageAsJpeg(img, 0f, 0f, infoW.toFloat(), infoH.toFloat(), finalW, finalH, quality)
                        ?: return@use null

                    if (keepFullResolution && compressed.size > OutgoingMediaPolicy.ORIGINAL_IMAGE_MAX_BYTES) {
                        for (fallbackQuality in intArrayOf(88, 80)) {
                            val retry = encodeImageAsJpeg(
                                img,
                                0f,
                                0f,
                                infoW.toFloat(),
                                infoH.toFloat(),
                                finalW,
                                finalH,
                                fallbackQuality,
                            ) ?: break
                            compressed = retry
                            if (compressed.size <= OutgoingMediaPolicy.ORIGINAL_IMAGE_MAX_BYTES) break
                        }
                    }
                    if (compressed.size > OutgoingMediaPolicy.ORIGINAL_IMAGE_MAX_BYTES && longest > MAX_EDGE_PX) {
                        val scale = MAX_EDGE_PX.toFloat() / longest.toFloat()
                        val scaledW = (infoW * scale).roundToInt().coerceAtLeast(1)
                        val scaledH = (infoH * scale).roundToInt().coerceAtLeast(1)
                        val retry = encodeImageAsJpeg(
                            img,
                            0f,
                            0f,
                            infoW.toFloat(),
                            infoH.toFloat(),
                            scaledW,
                            scaledH,
                            JPEG_QUALITY,
                        )
                        if (retry != null) {
                            compressed = retry
                            finalW = scaledW
                            finalH = scaledH
                        }
                    }

                    val passthroughFallbackMime = probedMime.ifBlank { normalizedMime }
                    if (!isHeif &&
                        compressed.size >= rawBytes.size &&
                        maxEdge != null &&
                        maxEdge <= MAX_EDGE_PX &&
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
                }
            }.getOrNull()

            return decoded ?: PreparedOutgoingImage(
                bytes = rawBytes,
                mimeType = normalizedMime,
                width = srcW,
                height = srcH,
            )
        } finally {
            runCatching { preDecodedSkia?.close() }
        }
    }

    fun prepareAvatarImage(
        file: File,
        maxEdgePx: Int = 640,
    ): Result<ByteArray> = runCatching {
        if (!file.exists() || !file.isFile) error("无法读取选中的图片")
        val rawBytes = file.readBytes()
        if (rawBytes.isEmpty()) error("图片文件为空")

        Image.makeFromEncoded(rawBytes).use { img ->
            val w = img.width
            val h = img.height
            if (w <= 0 || h <= 0) error("图片尺寸无效")
            val squareSize = minOf(w, h).coerceAtLeast(1)
            val offsetX = ((w - squareSize) / 2f).coerceAtLeast(0f)
            val offsetY = ((h - squareSize) / 2f).coerceAtLeast(0f)
            val outEdge = minOf(squareSize, maxEdgePx).coerceAtLeast(1)
            encodeImageAsJpeg(
                image = img,
                srcLeft = offsetX,
                srcTop = offsetY,
                srcRight = offsetX + squareSize,
                srcBottom = offsetY + squareSize,
                targetW = outEdge,
                targetH = outEdge,
                quality = 90,
            ) ?: error("头像图片编码失败")
        }
    }

    fun scaleDownToJpeg(
        sourceFile: File,
        destFile: File,
        maxDimensionPx: Int = 2048,
        quality: Int = 90,
    ): Boolean = runCatching {
        val rawBytes = sourceFile.readBytes()
        if (rawBytes.isEmpty()) return false
        Image.makeFromEncoded(rawBytes).use { img ->
            val w = img.width
            val h = img.height
            if (w <= 0 || h <= 0) return false
            val longest = maxOf(w, h)
            val (targetW, targetH) = if (longest > maxDimensionPx) {
                val scale = maxDimensionPx.toFloat() / longest.toFloat()
                (w * scale).roundToInt().coerceAtLeast(1) to
                    (h * scale).roundToInt().coerceAtLeast(1)
            } else {
                w to h
            }
            val bytes = encodeImageAsJpeg(
                image = img,
                srcLeft = 0f,
                srcTop = 0f,
                srcRight = w.toFloat(),
                srcBottom = h.toFloat(),
                targetW = targetW,
                targetH = targetH,
                quality = quality,
            ) ?: return false
            destFile.parentFile?.mkdirs()
            destFile.writeBytes(bytes)
            true
        }
    }.getOrDefault(false)

    data class EncodedVisionImage(
        val bytes: ByteArray,
        val width: Int,
        val height: Int,
        val mimeType: String = "image/jpeg",
    )

    fun encodeBytesAsVisionJpegWithSize(
        rawBytes: ByteArray,
        maxDimensionPx: Int = 1536,
        quality: Int = 84,
        maxOutputBytes: Int = 680_000,
    ): EncodedVisionImage? = runCatching {
        if (rawBytes.isEmpty()) return null
        Image.makeFromEncoded(rawBytes).use { img ->
            val w = img.width
            val h = img.height
            if (w <= 0 || h <= 0) return null
            val longest = maxOf(w, h)
            var cap = maxDimensionPx.coerceAtLeast(256)
            var q = quality.coerceIn(50, 95)
            repeat(3) {
                val (targetW, targetH) = if (longest > cap) {
                    val scale = cap.toFloat() / longest.toFloat()
                    (w * scale).roundToInt().coerceAtLeast(1) to
                        (h * scale).roundToInt().coerceAtLeast(1)
                } else {
                    w to h
                }
                val encoded = encodeImageAsJpeg(
                    image = img,
                    srcLeft = 0f,
                    srcTop = 0f,
                    srcRight = w.toFloat(),
                    srcBottom = h.toFloat(),
                    targetW = targetW,
                    targetH = targetH,
                    quality = q,
                ) ?: return null
                if (encoded.size <= maxOutputBytes || cap <= 768) {
                    return EncodedVisionImage(
                        bytes = encoded,
                        width = targetW,
                        height = targetH,
                        mimeType = "image/jpeg",
                    )
                }
                cap = (cap * 3 / 4).coerceAtLeast(768)
                q = (q - 8).coerceAtLeast(68)
            }
            null
        }
    }.getOrNull()

    fun encodeFileAsVisionJpegWithSize(
        sourceFile: File,
        maxDimensionPx: Int = 1536,
        quality: Int = 84,
        maxSourceBytes: Long = 20L * 1024L * 1024L,
    ): EncodedVisionImage? = runCatching {
        if (!sourceFile.exists() || !sourceFile.isFile) return null
        val len = sourceFile.length()
        if (len <= 0L || len > maxSourceBytes) return null
        val rawBytes = sourceFile.readBytes()
        encodeBytesAsVisionJpegWithSize(
            rawBytes = rawBytes,
            maxDimensionPx = maxDimensionPx,
            quality = quality,
        )
    }.getOrNull()

    fun encodeFileAsVisionJpeg(
        sourceFile: File,
        maxDimensionPx: Int = 1536,
        quality: Int = 84,
        maxSourceBytes: Long = 20L * 1024L * 1024L,
    ): ByteArray? = encodeFileAsVisionJpegWithSize(
        sourceFile = sourceFile,
        maxDimensionPx = maxDimensionPx,
        quality = quality,
        maxSourceBytes = maxSourceBytes,
    )?.bytes

    private fun encodeImageAsJpeg(
        image: Image,
        srcLeft: Float,
        srcTop: Float,
        srcRight: Float,
        srcBottom: Float,
        targetW: Int,
        targetH: Int,
        quality: Int,
    ): ByteArray? = Surface.makeRasterN32Premul(targetW, targetH).use { surface ->
        val canvas = surface.canvas
        canvas.clear(0xFFFFFFFF.toInt())
        Paint().use { paint ->
            canvas.drawImageRect(
                image = image,
                src = Rect.makeLTRB(srcLeft, srcTop, srcRight, srcBottom),
                dst = Rect.makeWH(targetW.toFloat(), targetH.toFloat()),
                samplingMode = SamplingMode.MITCHELL,
                paint = paint,
                strict = false,
            )
        }
        surface.makeImageSnapshot().use { snapshot ->
            snapshot.encodeToData(EncodedImageFormat.JPEG, quality)?.use { it.bytes }
        }
    }
}
