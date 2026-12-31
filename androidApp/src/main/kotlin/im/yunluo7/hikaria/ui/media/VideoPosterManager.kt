// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.MediaCacheManager
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.protocol.DecodedMediaMeta
import im.yunluo7.hikaria.protocol.MediaVisualMetaCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

data class VideoPosterMeta(
    val posterFile: File? = null,
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L,
)

object VideoPosterManager {
    private const val NEGATIVE_CACHE_TTL_MS = 30_000L
    private const val REMOTE_PROBE_TIMEOUT_MS = 8_000L
    private const val POSTER_MAX_EDGE_PX = 720
    private const val POSTER_JPEG_QUALITY = 82
    private const val MAX_META_CACHE_ENTRIES = 512

    private val localProbeSemaphore = Semaphore(3)
    private val remoteSemaphore = Semaphore(2)
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<VideoPosterMeta?>>()
    private val metaCacheLock = Any()
    private val metaCache = object : LinkedHashMap<String, VideoPosterMeta>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, VideoPosterMeta>?): Boolean =
            size > MAX_META_CACHE_ENTRIES
    }
    private val failedTimestamps = ConcurrentHashMap<String, Long>()

    private fun getCachedMeta(key: String): VideoPosterMeta? =
        synchronized(metaCacheLock) { metaCache[key] }

    private fun putCachedMeta(key: String, value: VideoPosterMeta) {
        synchronized(metaCacheLock) { metaCache[key] = value }
    }

    private fun removeCachedMeta(key: String) {
        synchronized(metaCacheLock) { metaCache.remove(key) }
    }

    fun clearMemoryCache() {
        synchronized(metaCacheLock) { metaCache.clear() }
        failedTimestamps.clear()
    }

    /**
     * Pure in-memory lookup safe for Compose composition (zero disk or SQLite I/O).
     */
    fun peekCachedPoster(
        roomId: Long,
        messageId: String,
        file: MessageFile,
        mediaCache: MediaCacheManager?,
    ): VideoPosterMeta? {
        val videoKey = MediaCacheKey.forMessageFile(roomId, messageId, file)
        getCachedMeta(videoKey)?.let { return it }
        val entry = mediaCache?.peekCachedPosterForMessageVideo(roomId, messageId, file)
        if (entry != null && entry.sizeBytes > 0L) {
            val visual = MediaVisualMetaCache.get(videoKey, file.url)
            val meta = VideoPosterMeta(
                posterFile = mediaCache.resolveLocalFile(entry.localPath),
                width = visual?.width ?: file.width ?: 0,
                height = visual?.height ?: file.height ?: 0,
                durationMs = visual?.durationMs ?: ((file.durationSec ?: 0) * 1000L),
            )
            putCachedMeta(videoKey, meta)
            return meta
        }
        return null
    }

    fun getCachedPosterIfPresent(
        roomId: Long,
        messageId: String,
        file: MessageFile,
        mediaCache: MediaCacheManager?,
    ): VideoPosterMeta? {
        val videoKey = MediaCacheKey.forMessageFile(roomId, messageId, file)
        getCachedMeta(videoKey)?.let { cached ->
            if (cached.posterFile == null || cached.posterFile.exists()) {
                return cached
            }
            removeCachedMeta(videoKey)
        }
        val diskPoster = mediaCache?.getCachedPosterForMessageVideo(roomId, messageId, file, touchAccess = false)
        if (diskPoster != null) {
            val visual = MediaVisualMetaCache.get(videoKey, file.url)
            val meta = VideoPosterMeta(
                posterFile = diskPoster,
                width = visual?.width ?: file.width ?: 0,
                height = visual?.height ?: file.height ?: 0,
                durationMs = visual?.durationMs ?: ((file.durationSec ?: 0) * 1000L),
            )
            putCachedMeta(videoKey, meta)
            return meta
        }
        return null
    }

    fun extractAndCacheFromLocalFile(
        file: File,
        videoCacheKey: String,
        roomId: Long,
        messageId: String,
        mediaCache: MediaCacheManager?,
        sourceUrl: String = "",
    ): VideoPosterMeta? {
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        val extracted = probeFromLocalPath(file.absolutePath) ?: return null
        val posterFile = if (extracted.jpegBytes != null && mediaCache != null) {
            val posterKey = MediaCacheKey.videoPosterKeyFor(videoCacheKey)
            mediaCache.putBytes(
                cacheKey = posterKey,
                roomId = roomId,
                messageId = messageId,
                category = MediaCacheCategory.VIDEOS,
                bytes = extracted.jpegBytes,
                suggestedName = "${posterKey.hashCode()}.jpg",
                mimeType = "image/jpeg",
                sourceUrl = "",
            )
        } else {
            null
        }
        val meta = VideoPosterMeta(
            posterFile = posterFile,
            width = extracted.width,
            height = extracted.height,
            durationMs = extracted.durationMs,
        )
        if (extracted.width > 0 && extracted.height > 0) {
            MediaVisualMetaCache.put(
                cacheKey = videoCacheKey,
                url = sourceUrl.ifBlank { null },
                meta = DecodedMediaMeta(
                    width = extracted.width,
                    height = extracted.height,
                    isAnimated = false,
                    isSticker = false,
                    durationMs = extracted.durationMs,
                ),
            )
        }
        putCachedMeta(videoCacheKey, meta)
        failedTimestamps.remove(videoCacheKey)
        return meta
    }

    fun aliasCachedPoster(
        fromVideoKey: String,
        toVideoKey: String,
        roomId: Long,
        messageId: String,
        mediaCache: MediaCacheManager?,
        sourceUrl: String,
    ): Boolean {
        val fromPosterKey = MediaCacheKey.videoPosterKeyFor(fromVideoKey)
        val toPosterKey = MediaCacheKey.videoPosterKeyFor(toVideoKey)
        val aliasedInMemory = mediaCache?.aliasCachedEntryInMemory(
            fromKey = fromPosterKey,
            toKey = toPosterKey,
            roomId = roomId,
            messageId = messageId,
            sourceUrl = "",
        ) ?: true
        synchronized(metaCacheLock) {
            metaCache[fromVideoKey]?.let { prev ->
                metaCache[toVideoKey] = prev
            }
        }
        failedTimestamps.remove(toVideoKey)
        MediaVisualMetaCache.alias(fromVideoKey, null, toVideoKey, sourceUrl)
        return aliasedInMemory
    }

    private fun recordFailure(videoKey: String) {
        if (failedTimestamps.size >= MAX_META_CACHE_ENTRIES) {
            val cutoff = System.currentTimeMillis() - NEGATIVE_CACHE_TTL_MS
            failedTimestamps.entries.removeIf { it.value < cutoff }
        }
        failedTimestamps[videoKey] = System.currentTimeMillis()
    }

    suspend fun ensurePoster(
        context: Context,
        roomId: Long,
        messageId: String,
        file: MessageFile,
        mediaCache: MediaCacheManager?,
        resolveRemoteUrl: (suspend () -> String?)? = null,
        resolveFreshUrl: (suspend (failedUrl: String) -> String?)? = null,
    ): VideoPosterMeta? {
        val videoKey = MediaCacheKey.forMessageFile(roomId, messageId, file)
        val diskOrMem = withContext(Dispatchers.IO) {
            getCachedPosterIfPresent(roomId, messageId, file, mediaCache)
        }
        if (diskOrMem != null && diskOrMem.posterFile != null) {
            return diskOrMem
        }

        val failedAt = failedTimestamps[videoKey]
        if (failedAt != null && System.currentTimeMillis() - failedAt < NEGATIVE_CACHE_TTL_MS) {
            return getCachedMeta(videoKey)
        }

        val created = CompletableDeferred<VideoPosterMeta?>()
        val existingDeferred = inFlight.putIfAbsent(videoKey, created)
        if (existingDeferred != null) {
            return existingDeferred.await()
        }

        return try {
            val result = withContext(Dispatchers.IO) {
                // 1) Check already cached full video file (handles URL/rkey/fid drift)
                val cachedVideo = mediaCache?.getCachedFileForMessageFile(
                    roomId = roomId,
                    messageId = messageId,
                    file = file,
                    resolvedUrl = file.url,
                    touchAccess = false,
                )
                if (cachedVideo != null) {
                    val meta = localProbeSemaphore.withPermit {
                        extractAndCacheFromLocalFile(
                            file = cachedVideo,
                            videoCacheKey = videoKey,
                            roomId = roomId,
                            messageId = messageId,
                            mediaCache = mediaCache,
                            sourceUrl = file.url,
                        )
                    }
                    if (meta != null) return@withContext meta
                }

                // 2) Check local file:// or content:// URI
                val rawUrl = file.url.trim()
                if (rawUrl.startsWith("file://", ignoreCase = true)) {
                    val localPath = Uri.parse(rawUrl).path
                    val localFile = localPath?.let(::File)
                    if (localFile != null && localFile.exists()) {
                        val meta = localProbeSemaphore.withPermit {
                            extractAndCacheFromLocalFile(
                                file = localFile,
                                videoCacheKey = videoKey,
                                roomId = roomId,
                                messageId = messageId,
                                mediaCache = mediaCache,
                                sourceUrl = rawUrl,
                            )
                        }
                        if (meta != null) return@withContext meta
                    }
                } else if (rawUrl.startsWith("content://", ignoreCase = true)) {
                    val extracted = localProbeSemaphore.withPermit {
                        probeFromContentUri(context, Uri.parse(rawUrl))
                    }
                    if (extracted != null) {
                        val posterFile = if (extracted.jpegBytes != null && mediaCache != null) {
                            val posterKey = MediaCacheKey.videoPosterKeyFor(videoKey)
                            mediaCache.putBytes(
                                cacheKey = posterKey,
                                roomId = roomId,
                                messageId = messageId,
                                category = MediaCacheCategory.VIDEOS,
                                bytes = extracted.jpegBytes,
                                suggestedName = "${posterKey.hashCode()}.jpg",
                                mimeType = "image/jpeg",
                                sourceUrl = "",
                            )
                        } else {
                            null
                        }
                        val meta = VideoPosterMeta(
                            posterFile = posterFile,
                            width = extracted.width,
                            height = extracted.height,
                            durationMs = extracted.durationMs,
                        )
                        if (extracted.width > 0 && extracted.height > 0) {
                            MediaVisualMetaCache.put(
                                cacheKey = videoKey,
                                url = rawUrl,
                                meta = DecodedMediaMeta(
                                    width = extracted.width,
                                    height = extracted.height,
                                    isAnimated = false,
                                    isSticker = false,
                                    durationMs = extracted.durationMs,
                                ),
                            )
                        }
                        putCachedMeta(videoKey, meta)
                        return@withContext meta
                    }
                }

                // 3) Remote HTTP URL probe (throttled + bounded timeout)
                val targetUrl = rawUrl.takeIf {
                    (it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)) &&
                        !im.yunluo7.hikaria.protocol.BridgeJsonMapper.isMissingNtDownloadRkey(it)
                } ?: resolveRemoteUrl?.invoke()?.trim()?.takeIf {
                    it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
                }

                if (targetUrl.isNullOrBlank()) {
                    recordFailure(videoKey)
                    return@withContext null
                }

                var effectiveRemoteUrl = targetUrl
                var extracted = remoteSemaphore.withPermit {
                    withTimeoutOrNull(REMOTE_PROBE_TIMEOUT_MS) {
                        probeFromRemoteUrl(targetUrl)
                    }
                }
                if (extracted == null && resolveFreshUrl != null) {
                    val freshUrl = runCatching { resolveFreshUrl(targetUrl) }
                        .getOrNull()
                        ?.trim()
                        ?.takeIf {
                            (it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)) &&
                                it != targetUrl
                        }
                    if (freshUrl != null) {
                        effectiveRemoteUrl = freshUrl
                        extracted = remoteSemaphore.withPermit {
                            withTimeoutOrNull(REMOTE_PROBE_TIMEOUT_MS) {
                                probeFromRemoteUrl(freshUrl)
                            }
                        }
                    }
                }
                if (extracted == null) {
                    recordFailure(videoKey)
                    return@withContext null
                }

                val posterFile = if (extracted.jpegBytes != null && mediaCache != null) {
                    val posterKey = MediaCacheKey.videoPosterKeyFor(videoKey)
                    mediaCache.putBytes(
                        cacheKey = posterKey,
                        roomId = roomId,
                        messageId = messageId,
                        category = MediaCacheCategory.VIDEOS,
                        bytes = extracted.jpegBytes,
                        suggestedName = "${posterKey.hashCode()}.jpg",
                        mimeType = "image/jpeg",
                        sourceUrl = "",
                    )
                } else {
                    null
                }
                val meta = VideoPosterMeta(
                    posterFile = posterFile,
                    width = extracted.width,
                    height = extracted.height,
                    durationMs = extracted.durationMs,
                )
                if (extracted.width > 0 && extracted.height > 0) {
                    MediaVisualMetaCache.put(
                        cacheKey = videoKey,
                        url = effectiveRemoteUrl.ifBlank { file.url },
                        meta = DecodedMediaMeta(
                            width = extracted.width,
                            height = extracted.height,
                            isAnimated = false,
                            isSticker = false,
                            durationMs = extracted.durationMs,
                        ),
                    )
                }
                putCachedMeta(videoKey, meta)
                meta
            }
            created.complete(result)
            result
        } catch (ce: CancellationException) {
            created.complete(null)
            throw ce
        } catch (t: Throwable) {
            recordFailure(videoKey)
            created.complete(null)
            null
        } finally {
            inFlight.remove(videoKey, created)
        }
    }

    private data class ProbedPosterPayload(
        val jpegBytes: ByteArray?,
        val width: Int,
        val height: Int,
        val durationMs: Long,
    )

    private fun probeFromLocalPath(path: String): ProbedPosterPayload? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(path)
            extractPayload(retriever)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun probeFromContentUri(context: Context, uri: Uri): ProbedPosterPayload? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            extractPayload(retriever)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun probeFromRemoteUrl(url: String): ProbedPosterPayload? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(url, mapOf("User-Agent" to MediaCacheManager.BROWSER_USER_AGENT))
            extractPayload(retriever)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractPayload(retriever: MediaMetadataRetriever): ProbedPosterPayload {
        val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull()
            ?.coerceAtLeast(0L)
            ?: 0L
        val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
        val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
        val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        val (width, height) = if (rotation == 90 || rotation == 270) rawH to rawW else rawW to rawH

        val frameBitmap = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    -1L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    POSTER_MAX_EDGE_PX,
                    POSTER_MAX_EDGE_PX,
                )
            } else {
                null
            }
        }.getOrNull() ?: runCatching {
            retriever.getFrameAtTime(-1L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { raw ->
                scaleDownBitmap(raw, POSTER_MAX_EDGE_PX)
            }
        }.getOrNull()

        val jpegBytes = frameBitmap?.let { bmp ->
            try {
                ByteArrayOutputStream(24 * 1024).use { baos ->
                    if (bmp.compress(Bitmap.CompressFormat.JPEG, POSTER_JPEG_QUALITY, baos)) {
                        baos.toByteArray()
                    } else {
                        null
                    }
                }
            } finally {
                bmp.recycle()
            }
        }
        return ProbedPosterPayload(
            jpegBytes = jpegBytes,
            width = width,
            height = height,
            durationMs = durationMs,
        )
    }

    private fun scaleDownBitmap(src: Bitmap, maxEdge: Int): Bitmap {
        val longest = maxOf(src.width, src.height)
        if (longest <= maxEdge || src.width <= 0 || src.height <= 0) return src
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val w = (src.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (src.height * ratio).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(src, w, h, true)
        if (scaled !== src) src.recycle()
        return scaled
    }
}
