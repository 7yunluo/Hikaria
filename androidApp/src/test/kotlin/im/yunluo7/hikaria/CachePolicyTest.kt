// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.CacheRetentionPolicy
import im.yunluo7.hikaria.data.KeepMediaPeriod
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheEntry
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.MediaCacheManager
import im.yunluo7.hikaria.data.ProbeHttpOutcome
import im.yunluo7.hikaria.data.SingleFlightDownloadCoordinator
import im.yunluo7.hikaria.data.BoundedReadLimitException
import im.yunluo7.hikaria.data.copyBoundedStreamToFile
import im.yunluo7.hikaria.data.formatStorageSize
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.protocol.MediaContentHashCache
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.sun.net.httpserver.HttpServer
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

class CachePolicyTest {

    @Test
    fun messageFileCacheKeyIsStableAcrossUrlRotation() {
        val f1 = MessageFile(
            type = "image/png",
            url = "https://cdn.example.com/a.png?sig=111",
            fid = "file-id-99",
            order = 0,
            name = "pic.png",
        )
        val f2 = f1.copy(url = "https://cdn.example.com/a.png?sig=222")
        val k1 = MediaCacheKey.forMessageFile(roomId = -1001L, messageId = "m-1", file = f1)
        val k2 = MediaCacheKey.forMessageFile(roomId = -1001L, messageId = "m-1", file = f2)
        assertEquals(k1, k2)

        val fOrder1 = MessageFile(type = "image/jpeg", url = "https://a.com/1?t=1", order = 2)
        val fOrder2 = fOrder1.copy(url = "https://a.com/1?t=2")
        assertEquals(
            MediaCacheKey.forMessageFile(-1001L, "m-2", fOrder1),
            MediaCacheKey.forMessageFile(-1001L, "m-2", fOrder2),
        )
    }

    @Test
    fun buildLocalFileNameSanitizesAndInfersExtension() {
        val unsafeName = "../../evil/../../report?.pdf"
        val built = MediaCacheKey.buildLocalFileName(
            cacheKey = "msg:-100:m1:fid_abc",
            suggestedName = unsafeName,
            mimeType = "application/pdf",
            url = "https://example.com/download",
        )
        assertFalse(built.contains('/'))
        assertFalse(built.contains('\\'))
        assertFalse(built.contains(".."))
        assertTrue(built.endsWith(".pdf"))

        val inferredFromMime = MediaCacheKey.buildLocalFileName(
            cacheKey = "msg:-100:m2:ord_0",
            suggestedName = null,
            mimeType = "image/webp; charset=utf-8",
            url = "https://example.com/media",
        )
        assertTrue(inferredFromMime.endsWith(".webp"))
    }

    @Test
    fun retentionPolicyEvictsExpiredThenLruToTarget() {
        val now = 100_000_000_000L
        val dayMs = 24L * 3600_000L
        val entries = listOf(
            entry("expired", size = 500L, lastAccessedAt = now - 8L * dayMs),
            entry("oldest-valid", size = 400L, lastAccessedAt = now - 5L * dayMs),
            entry("middle-valid", size = 400L, lastAccessedAt = now - 2L * dayMs),
            entry("newest-valid", size = 300L, lastAccessedAt = now - 1000L),
        )

        val evicted = CacheRetentionPolicy.selectEntriesToEvict(
            entries = entries,
            keepMedia = KeepMediaPeriod.ONE_WEEK,
            maxSizeBytes = 1000L,
            nowMs = now,
            externalCacheBytes = 100L,
        )
        val evictedKeys = evicted.map { it.cacheKey }.toSet()
        // "expired" evicted by TTL (8 days > 7 days).
        // Remaining = 400 + 400 + 300 + 100(external) = 1200 > 1000 cap -> target 900.
        // Evicting "oldest-valid" (400) drops total to 800 <= 900.
        assertEquals(setOf("expired", "oldest-valid"), evictedKeys)
    }

    @Test
    fun retentionPolicyForeverAndUnlimitedKeepsEverything() {
        val now = 100_000_000_000L
        val entries = listOf(
            entry("a", size = 10_000L, lastAccessedAt = 1L),
            entry("b", size = 20_000L, lastAccessedAt = 2L),
        )
        val evicted = CacheRetentionPolicy.selectEntriesToEvict(
            entries = entries,
            keepMedia = KeepMediaPeriod.FOREVER,
            maxSizeBytes = null,
            nowMs = now,
        )
        assertTrue(evicted.isEmpty())
    }

    @Test
    fun formatStorageSizeFormatsAllUnits() {
        assertEquals("0 B", formatStorageSize(0L))
        assertEquals("512 B", formatStorageSize(512L))
        assertEquals("2.0 KB", formatStorageSize(2048L))
        assertEquals("1.5 MB", formatStorageSize(1536L * 1024L))
        assertEquals("1.50 GB", formatStorageSize((1.5 * 1024.0 * 1024.0 * 1024.0).toLong()))
    }

    @Test
    fun sanitizeSourceUrlStripsDataUrisAndOversizedUrls() {
        assertTrue(MediaCacheManager.isInlineDataUri("data:image/jpeg;base64,/9j/4AAQ"))
        assertTrue(MediaCacheManager.isInlineDataUri("DATA:image/png;base64,AAAA"))
        assertFalse(MediaCacheManager.isInlineDataUri("https://gchat.qpic.cn/download?fileid=123"))

        assertEquals("", MediaCacheManager.sanitizeSourceUrl("data:image/jpeg;base64,/9j/4AAQ"))
        assertEquals("", MediaCacheManager.sanitizeSourceUrl("https://example.com/" + "a".repeat(5000)))
        val normalUrl = "https://gchat.qpic.cn/download?appid=1407&fileid=abc"
        assertEquals(normalUrl, MediaCacheManager.sanitizeSourceUrl(normalUrl))
    }

    @Test
    fun singleFlightCoordinatorDoesNotDeadlockWaitersWhenFirstCallerCancels() = runBlocking {
        val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val coordinator = SingleFlightDownloadCoordinator(bgScope)
        val started = CompletableDeferred<Unit>()
        val allowFinish = CompletableDeferred<Unit>()
        val executions = AtomicInteger(0)
        val expectedFile = File("cached_thumb.jpg")

        val firstCaller = async {
            coordinator.run("k-cancel") {
                executions.incrementAndGet()
                started.complete(Unit)
                allowFinish.await()
                Result.success(expectedFile)
            }
        }
        started.await()

        val secondCaller = async {
            coordinator.run("k-cancel") {
                executions.incrementAndGet()
                Result.success(File("should_not_run.jpg"))
            }
        }

        // Cancel the first caller mid-download (e.g., LazyColumn item disposed)
        firstCaller.cancelAndJoin()
        // Allow the background download to complete
        allowFinish.complete(Unit)

        val secondResult = secondCaller.await()
        assertTrue(secondResult.isSuccess)
        assertEquals(expectedFile, secondResult.getOrNull())
        assertEquals(1, executions.get())

        // Subsequent call starts cleanly rather than seeing stale in-flight state
        val thirdResult = coordinator.run("k-cancel") {
            executions.incrementAndGet()
            Result.success(expectedFile)
        }
        assertTrue(thirdResult.isSuccess)
        assertEquals(2, executions.get())
    }

    @Test
    fun singleFlightCoordinatorEvictsEntryOnFailureSoRetriesSucceed() = runBlocking {
        val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val coordinator = SingleFlightDownloadCoordinator(bgScope)
        val attempts = AtomicInteger(0)

        val failed = coordinator.run("k-retry") {
            attempts.incrementAndGet()
            throw IOException("network reset")
        }
        assertTrue(failed.isFailure)
        assertEquals(1, attempts.get())

        val expectedFile = File("retried.jpg")
        val retried = coordinator.run("k-retry") {
            attempts.incrementAndGet()
            Result.success(expectedFile)
        }
        assertTrue(retried.isSuccess)
        assertEquals(expectedFile, retried.getOrNull())
        assertEquals(2, attempts.get())
    }

    @Test
    fun singleFlightCoordinatorFailsFastWhenScopeIsCancelled() = runBlocking {
        val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val coordinator = SingleFlightDownloadCoordinator(bgScope)
        bgScope.cancel()

        val result = withTimeout(1_000L) {
            coordinator.run("k-cancelled-scope") {
                Result.success(File("never.jpg"))
            }
        }
        assertTrue("Cancelled scope must return failure immediately instead of hanging", result.isFailure)
    }

    @Test
    fun imageResponseValidationRejectsHtmlJsonAndAcceptsImageHeaders() {
        assertTrue(MediaCacheManager.isLikelyInvalidImageContentType("text/html; charset=utf-8"))
        assertTrue(MediaCacheManager.isLikelyInvalidImageContentType("application/json"))
        assertTrue(MediaCacheManager.isLikelyInvalidImageContentType("application/xml"))
        assertFalse(MediaCacheManager.isLikelyInvalidImageContentType("image/jpeg"))
        assertFalse(MediaCacheManager.isLikelyInvalidImageContentType("image/webp"))
        assertFalse(MediaCacheManager.isLikelyInvalidImageContentType("image/svg+xml"))
        assertFalse(MediaCacheManager.isLikelyInvalidImageContentType("application/octet-stream"))

        val htmlBytes = "  <!DOCTYPE html><html>error</html>".toByteArray()
        val jsonBytes = "{\"ret\":-1}".toByteArray()
        val xmlBytes = "<?xml version=\"1.0\"?><Error/>".toByteArray()
        assertTrue(MediaCacheManager.isLikelyInvalidImageBytes(htmlBytes, htmlBytes.size))
        assertTrue(MediaCacheManager.isLikelyInvalidImageBytes(jsonBytes, jsonBytes.size))
        assertTrue(MediaCacheManager.isLikelyInvalidImageBytes(xmlBytes, xmlBytes.size))
        assertTrue(MediaCacheManager.isLikelyInvalidImageBytes(ByteArray(0), 0))

        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val gif = "GIF89a...".toByteArray()
        val webp = "RIFF1234WEBP".toByteArray()
        val bmp = "BM....".toByteArray()
        val avif = byteArrayOf(0, 0, 0, 0x20, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte())
        assertFalse(MediaCacheManager.isLikelyInvalidImageBytes(jpeg, jpeg.size))
        assertFalse(MediaCacheManager.isLikelyInvalidImageBytes(png, png.size))
        assertFalse(MediaCacheManager.isLikelyInvalidImageBytes(gif, gif.size))
        assertFalse(MediaCacheManager.isLikelyInvalidImageBytes(webp, webp.size))
        assertFalse(MediaCacheManager.isLikelyInvalidImageBytes(bmp, bmp.size))
        assertFalse(MediaCacheManager.isLikelyInvalidImageBytes(avif, avif.size))
    }

    @Test
    fun thumbnailKeyAndQqImageUrlPolicyWorkAsExpected() {
        assertEquals(
            "msg:-1001:m1:ord_0:thumb720",
            MediaCacheKey.thumbnailKeyFor("msg:-1001:m1:ord_0"),
        )

        val ntWithSpec = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=abc%2Bdef%2F123%3D&spec=0&rkey=xyz%2B1%3D"
        val ntThumb = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=abc%2Bdef%2F123%3D&spec=720&rkey=xyz%2B1%3D"
        assertTrue(QqImageUrlPolicy.supportsThumbnailVariant(ntWithSpec))
        assertEquals(ntThumb, QqImageUrlPolicy.toThumbnailUrl(ntWithSpec))
        assertEquals(ntWithSpec, QqImageUrlPolicy.toOriginalUrl(ntThumb))

        val ntNoSpec = "https://gchat.qpic.cn/download?appid=1406&fileid=FILE_ID#frag"
        assertTrue(QqImageUrlPolicy.supportsThumbnailVariant(ntNoSpec))
        assertEquals(
            "https://gchat.qpic.cn/download?appid=1406&fileid=FILE_ID&spec=720#frag",
            QqImageUrlPolicy.toThumbnailUrl(ntNoSpec),
        )
        assertEquals(
            "https://gchat.qpic.cn/download?appid=1406&fileid=FILE_ID&spec=0#frag",
            QqImageUrlPolicy.toOriginalUrl(ntNoSpec),
        )

        val legacyGroup = "https://gchat.qpic.cn/gchatpic_new/0/0-0-ABCD/0"
        val legacyGroupThumb = "https://gchat.qpic.cn/gchatpic_new/0/0-0-ABCD/720"
        assertTrue(QqImageUrlPolicy.supportsThumbnailVariant(legacyGroup))
        assertEquals(legacyGroupThumb, QqImageUrlPolicy.toThumbnailUrl(legacyGroup))
        assertEquals(legacyGroup, QqImageUrlPolicy.toOriginalUrl(legacyGroupThumb))

        val legacyC2c = "https://c2cpicdw.qpic.cn/offpic_new/123/456/0?vuin=1"
        assertTrue(QqImageUrlPolicy.supportsThumbnailVariant(legacyC2c))
        assertEquals("https://c2cpicdw.qpic.cn/offpic_new/123/456/720?vuin=1", QqImageUrlPolicy.toThumbnailUrl(legacyC2c))
        assertEquals(legacyC2c, QqImageUrlPolicy.toOriginalUrl("https://c2cpicdw.qpic.cn/offpic_new/123/456/720?vuin=1"))

        val unsupported = listOf(
            "https://p.qlogo.cn/gh/123/123/0",
            "https://q1.qlogo.cn/g?b=qq&nk=1&s=0",
            "https://gxh.vip.qq.com/club/item/parcel/item/ab/abcd/raw300.gif",
            "https://multimedia.nt.qq.com.cn/download?appid=1415&fileid=VID_1&rkey=VID_KEY",
            "https://multimedia.nt.qq.com.cn/download?appid=1413&fileid=VID_2&rkey=VID_KEY",
            "https://example.com/a.jpg",
            "file:///tmp/a.jpg",
            "data:image/png;base64,AAA",
        )
        for (u in unsupported) {
            assertFalse(QqImageUrlPolicy.supportsThumbnailVariant(u))
            assertEquals(u, QqImageUrlPolicy.toThumbnailUrl(u))
            assertEquals(u, QqImageUrlPolicy.toOriginalUrl(u))
        }

        assertFalse(
            QqImageUrlPolicy.shouldUseThumbnail(
                url = ntWithSpec,
                category = MediaCacheCategory.PHOTOS,
                mimeType = "image/jpeg",
                loadOriginalByDefault = true,
            ),
        )
        assertFalse(
            QqImageUrlPolicy.shouldUseThumbnail(
                url = ntWithSpec,
                category = MediaCacheCategory.STICKERS,
                mimeType = "image/png",
                loadOriginalByDefault = false,
            ),
        )
        assertFalse(
            QqImageUrlPolicy.shouldUseThumbnail(
                url = ntWithSpec,
                category = MediaCacheCategory.PHOTOS,
                mimeType = "image/gif",
                loadOriginalByDefault = false,
            ),
        )
        assertFalse(
            QqImageUrlPolicy.shouldUseThumbnail(
                url = ntWithSpec,
                category = MediaCacheCategory.PHOTOS,
                mimeType = "image/jpeg",
                fileName = "anim.gif",
                loadOriginalByDefault = false,
            ),
        )
        assertTrue(
            QqImageUrlPolicy.shouldUseThumbnail(
                url = ntWithSpec,
                category = MediaCacheCategory.PHOTOS,
                mimeType = "image/jpeg",
                fileName = "photo.jpg",
                loadOriginalByDefault = false,
            ),
        )
        assertFalse(
            QqImageUrlPolicy.shouldUseThumbnail(
                url = "$ntWithSpec&fmt=gif",
                category = MediaCacheCategory.PHOTOS,
                mimeType = "image/jpeg",
                loadOriginalByDefault = false,
            ),
        )
        assertFalse(
            QqImageUrlPolicy.shouldUseThumbnail(
                url = ntWithSpec,
                category = MediaCacheCategory.PHOTOS,
                mimeType = "image/webp",
                loadOriginalByDefault = false,
            ),
        )

        val gifHeader = "GIF89a...".toByteArray()
        val (resolvedMime, resolvedExt) = im.yunluo7.hikaria.data.ImageContainerInspector.resolveDownloadedImageMeta(
            headerBytes = gifHeader,
            headerLength = gifHeader.size,
            headerMime = "image/jpeg",
            callerMime = "image/jpeg",
        )
        assertEquals("image/gif", resolvedMime)
        assertEquals("gif", resolvedExt)
        assertEquals("deadbeef_photo.gif", MediaCacheKey.replaceFileExtension("deadbeef_photo.jpg", "gif"))
    }

    @Test
    fun videoPosterKeyAndCopyBoundedStreamToFileWorkCorrectly() {
        assertEquals("msg:1:2:fid_x:vposter", MediaCacheKey.videoPosterKeyFor("msg:1:2:fid_x"))

        val tmpDir = kotlin.io.path.createTempDirectory("cache_policy_test_").toFile()
        try {
            val payload = "hikaria-video-stream".toByteArray()
            val outFile = File(tmpDir, "ok.bin")
            val (size, sha256) = copyBoundedStreamToFile(
                payload.inputStream(),
                outFile,
                maxBytes = 1024L,
                tooLargeMessage = "too large",
            )
            assertEquals(payload.size.toLong(), size)
            assertEquals(64, sha256.length)
            assertEquals("hikaria-video-stream", outFile.readText())

            val overLimitFile = File(tmpDir, "fail.bin")
            var threw = false
            try {
                copyBoundedStreamToFile(
                    payload.inputStream(),
                    overLimitFile,
                    maxBytes = 5L,
                    tooLargeMessage = "over limit",
                )
            } catch (_: BoundedReadLimitException) {
                threw = true
            }
            assertTrue(threw)
            assertFalse(overLimitFile.exists())
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun probeRemoteImageFormatDetectsGifMagicAndSizeAcrossRangeAndHead() {
        val gifPayload = ByteArray(64).also { arr ->
            val hdr = "GIF89a".toByteArray(Charsets.US_ASCII)
            System.arraycopy(hdr, 0, arr, 0, hdr.size)
        }
        val jpegPayload = ByteArray(64).also { arr ->
            arr[0] = 0xFF.toByte()
            arr[1] = 0xD8.toByte()
            arr[2] = 0xFF.toByte()
            arr[3] = 0xE0.toByte()
        }
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        // 1. Range 206 with GIF magic bytes even though Content-Type lies ("image/jpeg"), total 1.5 MB
        server.createContext("/gif-small") { ex ->
            ex.responseHeaders.add("Content-Type", "image/jpeg")
            ex.responseHeaders.add("Content-Range", "bytes 0-31/1572864")
            ex.sendResponseHeaders(206, 32L)
            ex.responseBody.use { it.write(gifPayload, 0, 32) }
        }
        // 2. Range 206 with GIF magic bytes, total 4 MB (<= 5 MB auto-download limit)
        server.createContext("/gif-medium") { ex ->
            ex.responseHeaders.add("Content-Type", "application/octet-stream")
            ex.responseHeaders.add("Content-Range", "bytes 0-31/4194304")
            ex.sendResponseHeaders(206, 32L)
            ex.responseBody.use { it.write(gifPayload, 0, 32) }
        }
        // 3. Range 206 with GIF magic bytes, total 6 MB (> 5 MB)
        server.createContext("/gif-large") { ex ->
            ex.responseHeaders.add("Content-Type", "application/octet-stream")
            ex.responseHeaders.add("Content-Range", "bytes 0-31/6291456")
            ex.sendResponseHeaders(206, 32L)
            ex.responseBody.use { it.write(gifPayload, 0, 32) }
        }
        // 3. Range 206 with JPEG magic bytes
        server.createContext("/static-jpg") { ex ->
            ex.responseHeaders.add("Content-Type", "application/octet-stream")
            ex.responseHeaders.add("Content-Range", "bytes 0-31/500000")
            ex.sendResponseHeaders(206, 32L)
            ex.responseBody.use { it.write(jpegPayload, 0, 32) }
        }
        // 4. Rejects Range GET with 405, responds to HEAD with image/gif + Content-Length
        server.createContext("/head-only-gif") { ex ->
            if (ex.requestMethod.equals("HEAD", ignoreCase = true)) {
                ex.responseHeaders.add("Content-Type", "image/gif")
                ex.responseHeaders.add("Content-Length", "1048576")
                ex.sendResponseHeaders(200, -1L)
                ex.close()
            } else {
                ex.sendResponseHeaders(405, -1L)
                ex.close()
            }
        }
        // 5. Expired URL returns 403 -> RETRY_URL_REFRESH
        server.createContext("/expired") { ex ->
            ex.sendResponseHeaders(403, -1L)
            ex.close()
        }
        server.start()
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            val client = OkHttpClient.Builder().build()

            val smallGif = MediaCacheManager.probeRemoteImageFormat(client, "$base/gif-small")
            assertEquals(ProbeHttpOutcome.DEFINITIVE, smallGif.outcome)
            assertTrue(smallGif.isGif)
            assertEquals(1_572_864L, smallGif.contentLengthBytes)
            assertTrue(QqImageUrlPolicy.shouldAutoDownloadGifOriginal(smallGif.contentLengthBytes))

            val mediumGif = MediaCacheManager.probeRemoteImageFormat(client, "$base/gif-medium")
            assertEquals(ProbeHttpOutcome.DEFINITIVE, mediumGif.outcome)
            assertTrue(mediumGif.isGif)
            assertEquals(4_194_304L, mediumGif.contentLengthBytes)
            assertTrue(QqImageUrlPolicy.shouldAutoDownloadGifOriginal(mediumGif.contentLengthBytes))
            assertFalse(QqImageUrlPolicy.exceedsAutoDownloadGifLimit(mediumGif.contentLengthBytes))

            val largeGif = MediaCacheManager.probeRemoteImageFormat(client, "$base/gif-large")
            assertEquals(ProbeHttpOutcome.DEFINITIVE, largeGif.outcome)
            assertTrue(largeGif.isGif)
            assertEquals(6_291_456L, largeGif.contentLengthBytes)
            assertTrue(QqImageUrlPolicy.exceedsAutoDownloadGifLimit(largeGif.contentLengthBytes))
            assertFalse(QqImageUrlPolicy.exceedsAutoDownloadGifLimit(largeGif.contentLengthBytes, maxBytes = null))
            assertTrue(QqImageUrlPolicy.shouldAutoDownloadGifOriginal(largeGif.contentLengthBytes, maxBytes = null))

            val staticJpg = MediaCacheManager.probeRemoteImageFormat(client, "$base/static-jpg")
            assertEquals(ProbeHttpOutcome.DEFINITIVE, staticJpg.outcome)
            assertFalse(staticJpg.isGif)
            assertEquals(500_000L, staticJpg.contentLengthBytes)

            val headGif = MediaCacheManager.probeRemoteImageFormat(client, "$base/head-only-gif")
            assertEquals(ProbeHttpOutcome.DEFINITIVE, headGif.outcome)
            assertTrue(headGif.isGif)
            assertEquals(1_048_576L, headGif.contentLengthBytes)

            val expired = MediaCacheManager.probeRemoteImageFormat(client, "$base/expired")
            assertEquals(ProbeHttpOutcome.RETRY_URL_REFRESH, expired.outcome)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun matchesOwnedLocalFileNameRecognizesNamedUnnamedAndExtensionUpdatedFiles() {
        val key = "msg:-1001:m-video:fid_abc123"
        val named = MediaCacheKey.buildLocalFileName(key, "clip.mp4", "video/mp4", "https://example.com/v")
        val unnamed = MediaCacheKey.buildLocalFileName(key, null, "image/jpeg", "https://example.com/p")
        val converted = MediaCacheKey.replaceFileExtension(unnamed, "gif")
        assertTrue(MediaCacheKey.matchesOwnedLocalFileName(key, "videos/$named"))
        assertTrue(MediaCacheKey.matchesOwnedLocalFileName(key, "photos/$unnamed"))
        assertTrue(MediaCacheKey.matchesOwnedLocalFileName(key, "photos/$converted"))
        assertFalse(MediaCacheKey.matchesOwnedLocalFileName("msg:-1001:other:fid_xyz", "videos/$named"))
    }

    @Test
    fun contentHashCacheDoesNotCollideAcrossNonCanonicalQueryUrls() {
        MediaContentHashCache.clear()
        try {
            val rkeyImg1 = "https://multimedia.nt.qq.com.cn/download?appid=1407&rkey=ONLY_RKEY_1&spec=0"
            val rkeyImg2 = "https://multimedia.nt.qq.com.cn/download?appid=1407&rkey=ONLY_RKEY_2&spec=0"
            MediaContentHashCache.putOriginalMd5("msg:-1:a:ord_0", rkeyImg1, "11111111111111111111111111111111")
            assertEquals(null, MediaContentHashCache.getOriginalMd5("msg:-1:b:ord_0", rkeyImg2))

            val canon1 = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=SAME_FID&rkey=R1&spec=0"
            val canon2 = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=SAME_FID&rkey=R2&spec=720"
            MediaContentHashCache.putOriginalMd5("msg:-1:c:ord_0", canon1, "22222222222222222222222222222222")
            assertEquals("22222222222222222222222222222222", MediaContentHashCache.getOriginalMd5("msg:-1:d:ord_0", canon2))
        } finally {
            MediaContentHashCache.clear()
        }
    }

    private fun entry(key: String, size: Long, lastAccessedAt: Long) = MediaCacheEntry(
        cacheKey = key,
        roomId = -1001L,
        messageId = key,
        category = MediaCacheCategory.PHOTOS,
        localPath = "photos/$key.jpg",
        fileName = "$key.jpg",
        mimeType = "image/jpeg",
        sourceUrl = "https://example.com/$key.jpg",
        sizeBytes = size,
        createdAt = lastAccessedAt,
        lastAccessedAt = lastAccessedAt,
    )
}
