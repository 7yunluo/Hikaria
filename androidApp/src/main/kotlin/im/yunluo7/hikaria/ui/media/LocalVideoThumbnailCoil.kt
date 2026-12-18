// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.util.Size
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.key.Keyer
import coil3.request.Options
import coil3.size.pxOrElse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

data class LocalVideoThumbnail(
    val uri: Uri,
)

class LocalVideoThumbnailKeyer : Keyer<LocalVideoThumbnail> {
    override fun key(data: LocalVideoThumbnail, options: Options): String {
        val w = options.size.width.pxOrElse { 300 }.coerceIn(64, 512)
        val h = options.size.height.pxOrElse { 300 }.coerceIn(64, 512)
        return "video_thumb:${data.uri}@${w}x$h"
    }
}

private sealed interface VideoThumbOutcome {
    data class Success(val bitmap: Bitmap) : VideoThumbOutcome
    data class Failure(val error: Throwable) : VideoThumbOutcome
    data object Cancelled : VideoThumbOutcome
}

private object LocalVideoThumbnailCoordinator {
    private val decodeSemaphore = Semaphore(3)
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<VideoThumbOutcome>>()

    suspend fun loadDedup(
        key: String,
        loader: suspend () -> Bitmap,
    ): Bitmap {
        while (true) {
            val created = CompletableDeferred<VideoThumbOutcome>()
            val existing = inFlight.putIfAbsent(key, created)
            if (existing != null) {
                when (val outcome = existing.await()) {
                    is VideoThumbOutcome.Success -> return outcome.bitmap
                    is VideoThumbOutcome.Failure -> throw outcome.error
                    VideoThumbOutcome.Cancelled -> continue
                }
            }
            return try {
                val bmp = decodeSemaphore.withPermit {
                    loader()
                }
                created.complete(VideoThumbOutcome.Success(bmp))
                bmp
            } catch (ce: CancellationException) {
                inFlight.remove(key, created)
                created.complete(VideoThumbOutcome.Cancelled)
                throw ce
            } catch (t: Throwable) {
                created.complete(VideoThumbOutcome.Failure(t))
                throw t
            } finally {
                inFlight.remove(key, created)
            }
        }
    }
}

class LocalVideoThumbnailFetcher(
    private val context: Context,
    private val data: LocalVideoThumbnail,
    private val options: Options,
) : Fetcher {

    override suspend fun fetch(): FetchResult {
        val targetWidth = options.size.width.pxOrElse { 300 }.coerceIn(64, 512)
        val targetHeight = options.size.height.pxOrElse { 300 }.coerceIn(64, 512)
        val dedupKey = "${data.uri}@${targetWidth}x$targetHeight"

        val bitmap = LocalVideoThumbnailCoordinator.loadDedup(dedupKey) {
            withContext(Dispatchers.IO) {
                ensureActive()
                val signal = CancellationSignal()
                val handle = coroutineContext[Job]?.invokeOnCompletion { cause ->
                    if (cause != null) signal.cancel()
                }
                try {
                    val loaded = runCatching {
                        context.contentResolver.loadThumbnail(
                            data.uri,
                            Size(targetWidth, targetHeight),
                            signal,
                        )
                    }.getOrNull()
                    if (loaded != null) {
                        return@withContext scaleDownIfNeeded(loaded, maxOf(targetWidth, targetHeight))
                    }
                    ensureActive()
                    loadFrameWithRetriever(targetWidth, targetHeight)
                        ?: throw IOException("Unable to load video thumbnail for ${data.uri}")
                } finally {
                    handle?.dispose()
                }
            }
        }

        return ImageFetchResult(
            image = bitmap.asImage(shareable = true),
            isSampled = true,
            dataSource = DataSource.DISK,
        )
    }

    private fun loadFrameWithRetriever(targetWidth: Int, targetHeight: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, data.uri)
            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    -1L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    targetWidth,
                    targetHeight,
                ) ?: retriever.getFrameAtTime(-1L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } else {
                retriever.getFrameAtTime(-1L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
            raw?.let { scaleDownIfNeeded(it, maxOf(targetWidth, targetHeight)) }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun scaleDownIfNeeded(src: Bitmap, maxEdge: Int): Bitmap {
        val longest = maxOf(src.width, src.height)
        if (longest <= maxEdge || src.width <= 0 || src.height <= 0) return src
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val w = (src.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (src.height * ratio).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(src, w, h, true)
        if (scaled !== src) src.recycle()
        return scaled
    }

    class Factory(private val context: Context) : Fetcher.Factory<LocalVideoThumbnail> {
        override fun create(
            data: LocalVideoThumbnail,
            options: Options,
            imageLoader: ImageLoader,
        ): Fetcher = LocalVideoThumbnailFetcher(context.applicationContext, data, options)
    }
}
