// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.key.Keyer
import coil.request.Options
import coil.size.pxOrElse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

data class LocalVideoThumbnail(
    val uri: Uri,
)

class LocalVideoThumbnailKeyer : Keyer<LocalVideoThumbnail> {
    override fun key(data: LocalVideoThumbnail, options: Options): String {
        val w = options.size.width.pxOrElse { 300 }
        val h = options.size.height.pxOrElse { 300 }
        return "video_thumb:${data.uri}@${w}x$h"
    }
}

class LocalVideoThumbnailFetcher(
    private val context: Context,
    private val data: LocalVideoThumbnail,
    private val options: Options,
) : Fetcher {

    override suspend fun fetch(): FetchResult = withContext(Dispatchers.IO) {
        val targetWidth = options.size.width.pxOrElse { 300 }.coerceIn(64, 512)
        val targetHeight = options.size.height.pxOrElse { 300 }.coerceIn(64, 512)

        val bitmap: Bitmap = runCatching {
            context.contentResolver.loadThumbnail(
                data.uri,
                Size(targetWidth, targetHeight),
                null,
            )
        }.getOrNull() ?: loadFrameWithRetriever(targetWidth, targetHeight)
            ?: throw IOException("Unable to load video thumbnail for ${data.uri}")

        DrawableResult(
            drawable = BitmapDrawable(context.resources, bitmap),
            isSampled = true,
            dataSource = DataSource.DISK,
        )
    }

    private fun loadFrameWithRetriever(targetWidth: Int, targetHeight: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, data.uri)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    -1L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    targetWidth,
                    targetHeight,
                ) ?: retriever.getFrameAtTime(-1L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } else {
                retriever.getFrameAtTime(-1L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    class Factory(private val context: Context) : Fetcher.Factory<LocalVideoThumbnail> {
        override fun create(
            data: LocalVideoThumbnail,
            options: Options,
            imageLoader: ImageLoader,
        ): Fetcher = LocalVideoThumbnailFetcher(context.applicationContext, data, options)
    }
}
