// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.key.Keyer
import coil.request.Options
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheManager
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.io.IOException

data class CachedMediaImage(
    val cacheKey: String,
    val roomId: Long,
    val messageId: String,
    val category: MediaCacheCategory,
    val url: String,
    val fileName: String? = null,
    val mimeType: String = "image/jpeg",
    val preferThumbnail: Boolean = false,
)

class CachedMediaImageKeyer : Keyer<CachedMediaImage> {
    override fun key(data: CachedMediaImage, options: Options): String =
        if (data.preferThumbnail) "${data.cacheKey}:thumb720" else data.cacheKey
}

class CachedMediaImageFetcher(
    private val data: CachedMediaImage,
    private val mediaCache: MediaCacheManager,
) : Fetcher {

    override suspend fun fetch(): FetchResult {
        val existing = mediaCache.getCachedOriginalFile(data.cacheKey, data.url, touchAccess = true)
            ?: if (data.preferThumbnail) {
                mediaCache.getCachedThumbnailFile(data.cacheKey, data.url, touchAccess = true)
            } else {
                null
            }
        if (existing != null) {
            return SourceResult(
                source = ImageSource(
                    file = existing.toOkioPath(),
                    fileSystem = FileSystem.SYSTEM,
                    diskCacheKey = null,
                ),
                mimeType = data.mimeType.takeIf { it.isNotBlank() },
                dataSource = DataSource.DISK,
            )
        }
        if (data.url.isBlank()) {
            throw IOException("Empty media URL")
        }
        val downloaded = mediaCache.downloadAndCache(
            cacheKey = data.cacheKey,
            roomId = data.roomId,
            messageId = data.messageId,
            category = data.category,
            url = data.url,
            suggestedName = data.fileName,
            mimeType = data.mimeType,
            preferThumbnail = data.preferThumbnail,
        ).getOrThrow()

        return SourceResult(
            source = ImageSource(
                file = downloaded.toOkioPath(),
                fileSystem = FileSystem.SYSTEM,
                diskCacheKey = null,
            ),
            mimeType = data.mimeType.takeIf { it.isNotBlank() },
            dataSource = DataSource.NETWORK,
        )
    }

    class Factory(private val mediaCache: MediaCacheManager) : Fetcher.Factory<CachedMediaImage> {
        override fun create(
            data: CachedMediaImage,
            options: Options,
            imageLoader: ImageLoader,
        ): Fetcher = CachedMediaImageFetcher(data, mediaCache)
    }
}
