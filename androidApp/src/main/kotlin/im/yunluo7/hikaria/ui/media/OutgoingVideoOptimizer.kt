// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.AudioEncoderSettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import im.yunluo7.hikaria.data.BoundedReadLimitException
import im.yunluo7.hikaria.data.OutgoingVideoCacheStore
import im.yunluo7.hikaria.data.copyBoundedStreamToFile
import im.yunluo7.hikaria.protocol.OutgoingMediaPolicy
import im.yunluo7.hikaria.protocol.OutgoingVideoAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class PreparedOutgoingVideo(
    val file: File,
    val mimeType: String,
    val fileName: String,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val posterFile: File?,
    val wasCompressed: Boolean,
    val cleanupTempFiles: List<File>,
)

object OutgoingVideoOptimizer {

    @Volatile
    private var cachedVideoStore: OutgoingVideoCacheStore? = null

    private fun videoCacheStore(context: Context): OutgoingVideoCacheStore {
        val existing = cachedVideoStore
        if (existing != null) return existing
        return synchronized(this) {
            cachedVideoStore ?: OutgoingVideoCacheStore(
                File(context.applicationContext.cacheDir, "outgoing_video_cache"),
            ).also { cachedVideoStore = it }
        }
    }

    @OptIn(UnstableApi::class)
    suspend fun prepareVideoForUpload(
        context: Context,
        uri: Uri,
        displayName: String,
        rawMime: String?,
        sendOriginal: Boolean,
        onStageProgress: (stage: String, progress: Float) -> Unit,
    ): Result<PreparedOutgoingVideo> {
        val appContext = context.applicationContext
        val workDir = withContext(Dispatchers.IO) {
            File(appContext.cacheDir, "outgoing_video").apply { mkdirs() }
        }
        val normalizedMime = OutgoingMediaPolicy.normalizeVideoMimeType(rawMime, displayName)
        val effectiveName = OutgoingMediaPolicy.ensureVideoFileName(displayName, normalizedMime)
        val ext = effectiveName.substringAfterLast('.', "mp4").ifBlank { "mp4" }
        val id = UUID.randomUUID().toString()
        val stagedSource = File(workDir, "src_$id.$ext")
        val cleanupFiles = mutableListOf(stagedSource)

        suspend fun deleteTempFilesOffMain() {
            withContext(Dispatchers.IO + NonCancellable) {
                cleanupFiles.forEach { runCatching { it.delete() } }
            }
        }

        val copyLimit = if (sendOriginal) {
            OutgoingMediaPolicy.MAX_VIDEO_UPLOAD_BYTES
        } else {
            OutgoingMediaPolicy.MAX_COMPRESS_INPUT_VIDEO_BYTES
        }
        val limitHint = if (sendOriginal) {
            "$effectiveName 超过 100 MB 原视频上限，请取消勾选「原视频」后压缩发送"
        } else {
            "$effectiveName 超过 500 MB 压缩处理上限"
        }

        try {
            val copyRes = withContext(Dispatchers.IO) {
                runCatching {
                    val inputStream = appContext.contentResolver.openInputStream(uri)
                        ?: error("无法读取视频文件：$effectiveName")
                    inputStream.use { stream ->
                        copyBoundedStreamToFile(stream, stagedSource, copyLimit, limitHint)
                    }
                }
            }
            if (copyRes.isFailure) {
                val err = copyRes.exceptionOrNull()
                if (err is CancellationException) throw err
                deleteTempFilesOffMain()
                return Result.failure(
                    if (err is BoundedReadLimitException) err
                    else IllegalStateException(err?.message ?: "读取视频失败：$effectiveName", err),
                )
            }
            val (stagedSize, sourceSha256Hex) = copyRes.getOrThrow()

            val (width, height, durationMs, posterFile) = withContext(Dispatchers.IO) {
                probeAndExtractTempPoster(stagedSource, File(workDir, "poster_$id.jpg"))
            }
            if (posterFile != null) {
                cleanupFiles.add(posterFile)
            }

            val action = OutgoingMediaPolicy.decideVideoAction(
                mimeType = normalizedMime,
                byteSize = stagedSize,
                width = width.takeIf { it > 0 },
                height = height.takeIf { it > 0 },
                sendOriginal = sendOriginal,
            )

            if (action == OutgoingVideoAction.PASSTHROUGH) {
                if (stagedSize > OutgoingMediaPolicy.MAX_VIDEO_UPLOAD_BYTES) {
                    deleteTempFilesOffMain()
                    return Result.failure(IllegalStateException("$effectiveName 超过 100 MB 上传上限"))
                }
                return Result.success(
                    PreparedOutgoingVideo(
                        file = stagedSource,
                        mimeType = normalizedMime,
                        fileName = effectiveName,
                        width = width,
                        height = height,
                        durationMs = durationMs,
                        posterFile = posterFile,
                        wasCompressed = false,
                        cleanupTempFiles = cleanupFiles,
                    ),
                )
            }

            val cacheStore = videoCacheStore(appContext)
            val cacheKey = OutgoingVideoCacheStore.buildCacheKey(sourceSha256Hex)
            val (outW, outH) = OutgoingMediaPolicy.computeCompressedVideoDimensions(width, height)
            val finalName = OutgoingMediaPolicy.ensureVideoFileName(
                effectiveName.substringBeforeLast('.') + ".mp4",
                "video/mp4",
            )
            val cachedCompressed = withContext(Dispatchers.IO) {
                cacheStore.getCachedFile(cacheKey)?.takeIf {
                    it.length() <= OutgoingMediaPolicy.MAX_VIDEO_UPLOAD_BYTES
                }
            }
            if (cachedCompressed != null) {
                onStageProgress("压缩中", 1f)
                return Result.success(
                    PreparedOutgoingVideo(
                        file = cachedCompressed,
                        mimeType = "video/mp4",
                        fileName = finalName,
                        width = if (outW > 0) outW else width,
                        height = if (outH > 0) outH else height,
                        durationMs = durationMs,
                        posterFile = posterFile,
                        wasCompressed = true,
                        cleanupTempFiles = cleanupFiles,
                    ),
                )
            }

            val compressedOut = File(workDir, "cmp_$id.mp4")
            cleanupFiles.add(compressedOut)
            onStageProgress("压缩中", 0f)

            val transcodeRes = runTransformerCompression(
                context = appContext,
                inputFile = stagedSource,
                outputFile = compressedOut,
                width = width,
                height = height,
                onProgress = { ratio -> onStageProgress("压缩中", ratio) },
            )

            val outSize = if (transcodeRes.isSuccess) {
                withContext(Dispatchers.IO) {
                    if (compressedOut.exists()) compressedOut.length() else 0L
                }
            } else {
                0L
            }
            if (outSize > 0L) {
                val shouldUseCompressed = outSize < stagedSize ||
                    stagedSize > OutgoingMediaPolicy.MAX_VIDEO_UPLOAD_BYTES ||
                    normalizedMime != "video/mp4"
                if (shouldUseCompressed) {
                    if (outSize > OutgoingMediaPolicy.MAX_VIDEO_UPLOAD_BYTES) {
                        deleteTempFilesOffMain()
                        return Result.failure(IllegalStateException("$effectiveName 压缩后仍超过 100 MB 上限"))
                    }
                    val persisted = withContext(Dispatchers.IO) {
                        runCatching { cacheStore.putCompressedFile(cacheKey, compressedOut) }.getOrNull()
                    }
                    val resultFile = persisted ?: compressedOut
                    return Result.success(
                        PreparedOutgoingVideo(
                            file = resultFile,
                            mimeType = "video/mp4",
                            fileName = finalName,
                            width = if (outW > 0) outW else width,
                            height = if (outH > 0) outH else height,
                            durationMs = durationMs,
                            posterFile = posterFile,
                            wasCompressed = true,
                            cleanupTempFiles = cleanupFiles,
                        ),
                    )
                }
            }

            if (stagedSize <= OutgoingMediaPolicy.MAX_VIDEO_UPLOAD_BYTES) {
                return Result.success(
                    PreparedOutgoingVideo(
                        file = stagedSource,
                        mimeType = normalizedMime,
                        fileName = effectiveName,
                        width = width,
                        height = height,
                        durationMs = durationMs,
                        posterFile = posterFile,
                        wasCompressed = false,
                        cleanupTempFiles = cleanupFiles,
                    ),
                )
            }

            deleteTempFilesOffMain()
            val errMsg = transcodeRes.exceptionOrNull()?.message
            return Result.failure(
                IllegalStateException(
                    if (!errMsg.isNullOrBlank()) "视频压缩失败且原视频超过 100 MB：$errMsg"
                    else "视频压缩失败且原视频超过 100 MB",
                ),
            )
        } catch (t: Throwable) {
            deleteTempFilesOffMain()
            throw t
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun runTransformerCompression(
        context: Context,
        inputFile: File,
        outputFile: File,
        width: Int,
        height: Int,
        onProgress: (Float) -> Unit,
    ): Result<File> = withContext(Dispatchers.Main.immediate) {
        val done = CompletableDeferred<Result<File>>()
        val videoEffects = buildList<Effect> {
            val shortSide = if (width > 0 && height > 0) minOf(width, height) else 0
            if (shortSide > OutgoingMediaPolicy.VIDEO_COMPRESS_MAX_SHORT_SIDE_PX) {
                add(Presentation.createForShortSide(OutgoingMediaPolicy.VIDEO_COMPRESS_MAX_SHORT_SIDE_PX))
            }
        }
        val editedMediaItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(inputFile)))
            .setEffects(Effects(emptyList(), videoEffects))
            .build()

        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(
                VideoEncoderSettings.Builder()
                    .setBitrate(OutgoingMediaPolicy.VIDEO_COMPRESS_TARGET_BITRATE_BPS)
                    .build(),
            )
            .setRequestedAudioEncoderSettings(
                AudioEncoderSettings.Builder()
                    .setBitrate(OutgoingMediaPolicy.VIDEO_COMPRESS_AUDIO_BITRATE_BPS)
                    .build(),
            )
            .setEnableFallback(true)
            .build()

        val transformer = Transformer.Builder(context)
            .setLooper(Looper.getMainLooper())
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setEncoderFactory(encoderFactory)
            .addListener(
                object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (!done.isCompleted) {
                            onProgress(1f)
                            done.complete(Result.success(outputFile))
                        }
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException,
                    ) {
                        if (!done.isCompleted) {
                            done.complete(Result.failure(exportException))
                        }
                    }
                },
            )
            .build()

        val progressJob = launch {
            val holder = ProgressHolder()
            while (!done.isCompleted) {
                val state = runCatching { transformer.getProgress(holder) }.getOrNull()
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    onProgress((holder.progress / 100f).coerceIn(0f, 0.99f))
                }
                delay(150L)
            }
        }

        try {
            runCatching { outputFile.delete() }
            transformer.start(editedMediaItem, outputFile.absolutePath)
            done.await()
        } catch (ce: CancellationException) {
            runCatching { transformer.cancel() }
            runCatching { outputFile.delete() }
            throw ce
        } catch (t: Throwable) {
            runCatching { transformer.cancel() }
            Result.failure(t)
        } finally {
            progressJob.cancel()
        }
    }

    private data class TempProbeResult(
        val width: Int,
        val height: Int,
        val durationMs: Long,
        val posterFile: File?,
    )

    private fun probeAndExtractTempPoster(videoFile: File, posterDest: File): TempProbeResult {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(videoFile.absolutePath)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val (width, height) = if (rotation == 90 || rotation == 270) rawH to rawW else rawW to rawH

            val frame = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(-1L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 720, 720)
                } else {
                    retriever.getFrameAtTime(-1L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
            }.getOrNull()

            val savedPoster = if (frame != null) {
                try {
                    FileOutputStream(posterDest).use { fos ->
                        if (frame.compress(Bitmap.CompressFormat.JPEG, 82, fos)) {
                            fos.fd.sync()
                            posterDest
                        } else {
                            null
                        }
                    }
                } catch (_: Throwable) {
                    runCatching { posterDest.delete() }
                    null
                } finally {
                    frame.recycle()
                }
            } else {
                null
            }

            TempProbeResult(
                width = width,
                height = height,
                durationMs = durationMs,
                posterFile = savedPoster,
            )
        } catch (_: Throwable) {
            TempProbeResult(0, 0, 0L, null)
        } finally {
            runCatching { retriever.release() }
        }
    }
}
