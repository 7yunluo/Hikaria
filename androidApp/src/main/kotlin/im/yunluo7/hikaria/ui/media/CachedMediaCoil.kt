// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.request.Options
import im.yunluo7.hikaria.data.ImageContainerInspector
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
            val resolvedMime = ImageContainerInspector.sniffFileMimeType(existing)
                ?: data.mimeType.takeIf { it.isNotBlank() }
            return SourceFetchResult(
                source = ImageSource(
                    file = existing.toOkioPath(),
                    fileSystem = FileSystem.SYSTEM,
                    diskCacheKey = null,
                ),
                mimeType = resolvedMime,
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

        val resolvedMime = ImageContainerInspector.sniffFileMimeType(downloaded)
            ?: data.mimeType.takeIf { it.isNotBlank() }
        return SourceFetchResult(
            source = ImageSource(
                file = downloaded.toOkioPath(),
                fileSystem = FileSystem.SYSTEM,
                diskCacheKey = null,
            ),
            mimeType = resolvedMime,
            dataSource = DataSource.NETWORK,
        )
    }

    class Factory(
        private val mediaCacheProvider: () -> MediaCacheManager,
    ) : Fetcher.Factory<CachedMediaImage> {
        constructor(mediaCache: MediaCacheManager) : this({ mediaCache })

        override fun create(
            data: CachedMediaImage,
            options: Options,
            imageLoader: ImageLoader,
        ): Fetcher = CachedMediaImageFetcher(data, mediaCacheProvider())
    }
}
