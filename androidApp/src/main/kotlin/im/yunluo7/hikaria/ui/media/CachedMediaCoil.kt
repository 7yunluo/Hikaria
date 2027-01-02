// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import android.util.LruCache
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

data class CachedMediaImage(
    val cacheKey: String,
    val roomId: Long,
    val messageId: String,
    val category: MediaCacheCategory,
    val url: String,
    val fileName: String? = null,
    val mimeType: String = "image/jpeg",
    val preferThumbnail: Boolean = false,
    val autoDownloadGifMaxBytes: Long? = null,
    val probeOriginalForGif: Boolean = false,
    val fileSizeBytes: Long? = null,
    val fallbackThumbnailUrl: String? = null,
)

class CachedMediaImageKeyer : Keyer<CachedMediaImage> {
    override fun key(data: CachedMediaImage, options: Options): String = when {
        data.preferThumbnail -> "${data.cacheKey}:thumb720"
        data.autoDownloadGifMaxBytes != null -> "${data.cacheKey}:gifcap${data.autoDownloadGifMaxBytes}"
        else -> data.cacheKey
    }
}

private data class ResolvedCachedMedia(
    val file: File,
    val mimeType: String?,
    val dataSource: DataSource,
)

private sealed interface CachedMediaFetchOutcome {
    data class Success(val media: ResolvedCachedMedia) : CachedMediaFetchOutcome
    data class Failure(val error: Throwable) : CachedMediaFetchOutcome
    data object Cancelled : CachedMediaFetchOutcome
}

private object CachedMediaFetchCoordinator {
    private val sniffedMimeCache = LruCache<String, String>(512)
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<CachedMediaFetchOutcome>>()

    fun clearMimeCache() {
        sniffedMimeCache.evictAll()
    }

    fun sniffMimeCached(file: File, fallbackMime: String): String? {
        val len = file.length()
        val mtime = file.lastModified()
        val key = "${file.absolutePath}|$len|$mtime"
        sniffedMimeCache.get(key)?.let { cached ->
            return cached.ifEmpty { fallbackMime.takeIf { it.isNotBlank() } }
        }
        val sniffed = ImageContainerInspector.sniffFileMimeType(file)
        sniffedMimeCache.put(key, sniffed.orEmpty())
        return sniffed ?: fallbackMime.takeIf { it.isNotBlank() }
    }

    suspend fun resolveDedup(
        dedupKey: String,
        resolver: suspend () -> ResolvedCachedMedia,
    ): ResolvedCachedMedia {
        while (true) {
            val created = CompletableDeferred<CachedMediaFetchOutcome>()
            val existing = inFlight.putIfAbsent(dedupKey, created)
            if (existing != null) {
                when (val outcome = existing.await()) {
                    is CachedMediaFetchOutcome.Success -> return outcome.media
                    is CachedMediaFetchOutcome.Failure -> throw outcome.error
                    CachedMediaFetchOutcome.Cancelled -> continue
                }
            }
            return try {
                val resolved = resolver()
                created.complete(CachedMediaFetchOutcome.Success(resolved))
                resolved
            } catch (ce: CancellationException) {
                inFlight.remove(dedupKey, created)
                created.complete(CachedMediaFetchOutcome.Cancelled)
                throw ce
            } catch (t: Throwable) {
                created.complete(CachedMediaFetchOutcome.Failure(t))
                throw t
            } finally {
                inFlight.remove(dedupKey, created)
            }
        }
    }
}

internal fun clearCachedMediaMimeCache() {
    CachedMediaFetchCoordinator.clearMimeCache()
}

class CachedMediaImageFetcher(
    private val data: CachedMediaImage,
    private val mediaCache: MediaCacheManager,
) : Fetcher {

    override suspend fun fetch(): FetchResult {
        val dedupKey = when {
            data.preferThumbnail -> "${data.cacheKey}:thumb720:${data.probeOriginalForGif}:${data.autoDownloadGifMaxBytes}:${data.url}"
            data.autoDownloadGifMaxBytes != null -> "${data.cacheKey}:gifcap${data.autoDownloadGifMaxBytes}:${data.url}"
            else -> "${data.cacheKey}:${data.url}"
        }
        val resolved = CachedMediaFetchCoordinator.resolveDedup(dedupKey) {
            withContext(Dispatchers.IO) {
                val existingOriginal = mediaCache.getCachedOriginalFile(data.cacheKey, data.url, touchAccess = true)
                if (existingOriginal != null) {
                    val resolvedMime = CachedMediaFetchCoordinator.sniffMimeCached(existingOriginal, data.mimeType)
                    return@withContext ResolvedCachedMedia(
                        file = existingOriginal,
                        mimeType = resolvedMime,
                        dataSource = DataSource.DISK,
                    )
                }

                if (data.url.startsWith("data:image/", ignoreCase = true)) {
                    val commaIdx = data.url.indexOf(',')
                    val header = if (commaIdx > 5) data.url.substring(5, commaIdx) else ""
                    val b64 = if (commaIdx > 0 && commaIdx < data.url.lastIndex) data.url.substring(commaIdx + 1).trim() else ""
                    if (header.contains(";base64", ignoreCase = true) && b64.isNotEmpty()) {
                        val decodedBytes = runCatching {
                            android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                        }.getOrNull()?.takeIf { it.isNotEmpty() }
                            ?: throw IOException("Failed to decode inline image data URI")
                        val declaredMime = header.substringBefore(';').trim().ifBlank { data.mimeType }
                        val stored = mediaCache.putBytes(
                            cacheKey = data.cacheKey,
                            roomId = data.roomId,
                            messageId = data.messageId,
                            category = data.category,
                            bytes = decodedBytes,
                            suggestedName = data.fileName,
                            mimeType = declaredMime,
                        ) ?: throw IOException("Failed to cache inline image data URI")
                        val resolvedMime = CachedMediaFetchCoordinator.sniffMimeCached(stored, declaredMime)
                        return@withContext ResolvedCachedMedia(
                            file = stored,
                            mimeType = resolvedMime,
                            dataSource = DataSource.MEMORY,
                        )
                    }
                }

                val knownOversizedGif = data.autoDownloadGifMaxBytes != null &&
                    mediaCache.getProbeInfo(data.url)?.exceedsAutoDownloadGifLimitFor(data.autoDownloadGifMaxBytes) == true
                val canReturnCachedThumb = data.preferThumbnail || knownOversizedGif
                val existingThumb = if (canReturnCachedThumb) {
                    mediaCache.getCachedThumbnailFile(data.cacheKey, data.url, touchAccess = true)
                        ?: data.fallbackThumbnailUrl?.takeIf { it.isNotBlank() && it != data.url }?.let { fb ->
                            mediaCache.getCachedOriginalFile(null, fb, touchAccess = true)
                        }
                } else {
                    null
                }
                if (existingThumb != null) {
                    if (data.probeOriginalForGif && !knownOversizedGif) {
                        mediaCache.scheduleBackgroundGifUpgradeIfNeeded(
                            cacheKey = data.cacheKey,
                            roomId = data.roomId,
                            messageId = data.messageId,
                            category = data.category,
                            url = data.url,
                            suggestedName = data.fileName,
                            mimeType = data.mimeType,
                            autoDownloadGifMaxBytes = data.autoDownloadGifMaxBytes,
                            fileSizeBytes = data.fileSizeBytes,
                        )
                    }
                    val resolvedMime = CachedMediaFetchCoordinator.sniffMimeCached(existingThumb, data.mimeType)
                    return@withContext ResolvedCachedMedia(
                        file = existingThumb,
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
                    autoDownloadGifMaxBytes = data.autoDownloadGifMaxBytes,
                    probeOriginalForGif = data.probeOriginalForGif,
                    fileSizeBytes = data.fileSizeBytes,
                    fallbackThumbnailUrl = data.fallbackThumbnailUrl,
                ).getOrThrow()

                val resolvedMime = CachedMediaFetchCoordinator.sniffMimeCached(downloaded, data.mimeType)
                ResolvedCachedMedia(
                    file = downloaded,
                    mimeType = resolvedMime,
                    dataSource = DataSource.NETWORK,
                )
            }
        }
        return SourceFetchResult(
            source = ImageSource(
                file = resolved.file.toOkioPath(),
                fileSystem = FileSystem.SYSTEM,
                diskCacheKey = null,
            ),
            mimeType = resolved.mimeType,
            dataSource = resolved.dataSource,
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
