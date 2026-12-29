// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheEntry
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.RemoteImageProbeInfo
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaCacheKeyTest {

    @Test
    fun sameOrderFilesInOneMessageGetDistinctKeys() {
        val first = MessageFile(
            type = "image/jpeg",
            url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=AAA&rkey=r1&spec=0",
            order = 0,
        )
        val second = MessageFile(
            type = "image/jpeg",
            url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=BBB&rkey=r1&spec=0",
            order = 0,
        )
        val third = MessageFile(
            type = "image/jpeg",
            url = "https://cdn.example.com/p/3.jpg?token=t1",
            order = 0,
        )
        val k1 = MediaCacheKey.forMessageFile(-1001L, "m-1", first)
        val k2 = MediaCacheKey.forMessageFile(-1001L, "m-1", second)
        val k3 = MediaCacheKey.forMessageFile(-1001L, "m-1", third)
        assertNotEquals(k1, k2)
        assertNotEquals(k2, k3)
        assertNotEquals(k1, k3)
        assertNotEquals(
            MediaCacheKey.thumbnailKeyFor(k1),
            MediaCacheKey.thumbnailKeyFor(k2),
        )
    }

    @Test
    fun urlRotationsKeepStableKeys() {
        val ntA = MessageFile(
            type = "image/jpeg",
            url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=AAA&rkey=old&spec=0",
            order = 0,
        )
        val ntB = ntA.copy(
            url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=AAA&rkey=new&spec=720",
        )
        assertEquals(
            MediaCacheKey.forMessageFile(-1001L, "m-2", ntA),
            MediaCacheKey.forMessageFile(-1001L, "m-2", ntB),
        )

        val legacyA = MessageFile(
            type = "image/jpeg",
            url = "https://gchat.qpic.cn/gchatpic_new/100/200-HASH/0?term=2",
            order = 1,
        )
        val legacyB = legacyA.copy(
            url = "https://gchat.qpic.cn/gchatpic_new/100/200-HASH/720?term=3",
        )
        assertEquals(
            MediaCacheKey.forMessageFile(-1001L, "m-3", legacyA),
            MediaCacheKey.forMessageFile(-1001L, "m-3", legacyB),
        )

        val genericA = MessageFile(type = "image/jpeg", url = "https://a.com/get?id=1&t=1", order = 2)
        val genericB = genericA.copy(url = "https://a.com/get?t=2&id=1")
        assertEquals(
            MediaCacheKey.forMessageFile(-1001L, "m-4", genericA),
            MediaCacheKey.forMessageFile(-1001L, "m-4", genericB),
        )
        val genericDifferent = genericA.copy(url = "https://a.com/get?id=2&t=1")
        assertNotEquals(
            MediaCacheKey.forMessageFile(-1001L, "m-4", genericA),
            MediaCacheKey.forMessageFile(-1001L, "m-4", genericDifferent),
        )
    }

    @Test
    fun stickerCacheKeyIsStableAcrossVolatileUrlTokens() {
        val u1 = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=STK_1&rkey=rkey_old&spec=0"
        val u2 = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=STK_1&rkey=rkey_new&spec=720"
        assertEquals(MediaCacheKey.forSticker(u1), MediaCacheKey.forSticker(u2))

        val q1 = "https://gchat.qpic.cn/gchatpic_new/0/0-0-ABCD/0?term=2"
        val q2 = "https://gchat.qpic.cn/gchatpic_new/0/0-0-ABCD/720?term=3"
        assertEquals(MediaCacheKey.forSticker(q1), MediaCacheKey.forSticker(q2))
    }

    @Test
    fun gifAutoDownloadLimitAndContentRangeParsingWork() {
        val limit = QqImageUrlPolicy.MAX_AUTO_DOWNLOAD_GIF_BYTES
        assertEquals(5L * 1024L * 1024L, limit)

        assertEquals(limit, QqImageUrlPolicy.effectiveAutoDownloadGifMaxBytes(loadOriginalByDefault = false, isOnWifi = false))
        assertNull(QqImageUrlPolicy.effectiveAutoDownloadGifMaxBytes(loadOriginalByDefault = false, isOnWifi = true))
        assertNull(QqImageUrlPolicy.effectiveAutoDownloadGifMaxBytes(loadOriginalByDefault = true, isOnWifi = false))
        assertNull(QqImageUrlPolicy.effectiveAutoDownloadGifMaxBytes(loadOriginalByDefault = true, isOnWifi = true))

        assertTrue(QqImageUrlPolicy.shouldAutoDownloadGifOriginal(null))
        assertTrue(QqImageUrlPolicy.shouldAutoDownloadGifOriginal(limit))
        assertFalse(QqImageUrlPolicy.shouldAutoDownloadGifOriginal(limit + 1L))
        assertTrue(QqImageUrlPolicy.shouldAutoDownloadGifOriginal(50L * 1024L * 1024L, maxBytes = null))
        assertFalse(QqImageUrlPolicy.exceedsAutoDownloadGifLimit(limit))
        assertTrue(QqImageUrlPolicy.exceedsAutoDownloadGifLimit(limit + 1L))
        assertFalse(QqImageUrlPolicy.exceedsAutoDownloadGifLimit(50L * 1024L * 1024L, maxBytes = null))

        val staleFourMbProbe = RemoteImageProbeInfo(
            identity = "nt:gif4m",
            isGif = true,
            contentLengthBytes = 4L * 1024L * 1024L,
            exceedsAutoDownloadGifLimit = true,
        )
        assertFalse(staleFourMbProbe.exceedsAutoDownloadGifLimitFor(limit))
        assertFalse(staleFourMbProbe.exceedsAutoDownloadGifLimitFor(null))

        val sixMbProbe = RemoteImageProbeInfo(
            identity = "nt:gif6m",
            isGif = true,
            contentLengthBytes = 6L * 1024L * 1024L,
            exceedsAutoDownloadGifLimit = false,
        )
        assertTrue(sixMbProbe.exceedsAutoDownloadGifLimitFor(limit))
        assertFalse(sixMbProbe.exceedsAutoDownloadGifLimitFor(null))

        val chunkedOversizedProbe = RemoteImageProbeInfo(
            identity = "nt:gifchunked",
            isGif = true,
            contentLengthBytes = null,
            exceedsAutoDownloadGifLimit = true,
        )
        assertTrue(chunkedOversizedProbe.exceedsAutoDownloadGifLimitFor(limit))
        assertFalse(chunkedOversizedProbe.exceedsAutoDownloadGifLimitFor(null))

        assertEquals(2_457_600L, QqImageUrlPolicy.parseContentRangeTotalLength("bytes 0-31/2457600"))
        assertEquals(4_194_304L, QqImageUrlPolicy.parseContentRangeTotalLength("bytes */4194304"))
        assertNull(QqImageUrlPolicy.parseContentRangeTotalLength("bytes 0-31/*"))
        assertNull(QqImageUrlPolicy.parseContentRangeTotalLength(null))

        val ntUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=GIF1&rkey=r1&spec=0"
        assertFalse(
            QqImageUrlPolicy.shouldUseThumbnail(
                url = ntUrl,
                category = MediaCacheCategory.PHOTOS,
                mimeType = "image/gif",
                loadOriginalByDefault = false,
                fileSizeBytes = limit,
                maxAutoDownloadGifBytes = limit,
            ),
        )
        assertTrue(
            QqImageUrlPolicy.shouldUseThumbnail(
                url = ntUrl,
                category = MediaCacheCategory.PHOTOS,
                mimeType = "image/gif",
                loadOriginalByDefault = false,
                fileSizeBytes = limit + 1L,
                maxAutoDownloadGifBytes = limit,
            ),
        )
        assertTrue(
            QqImageUrlPolicy.shouldUseThumbnail(
                url = ntUrl,
                category = MediaCacheCategory.STICKERS,
                mimeType = "image/gif",
                loadOriginalByDefault = false,
                fileSizeBytes = limit + 1L,
                maxAutoDownloadGifBytes = limit,
            ),
        )
        assertFalse(
            QqImageUrlPolicy.shouldUseThumbnail(
                url = ntUrl,
                category = MediaCacheCategory.PHOTOS,
                mimeType = "image/gif",
                loadOriginalByDefault = false,
                fileSizeBytes = 20L * 1024L * 1024L,
                maxAutoDownloadGifBytes = null,
            ),
        )
        assertFalse(
            QqImageUrlPolicy.shouldUseThumbnail(
                url = ntUrl,
                category = MediaCacheCategory.STICKERS,
                mimeType = "image/gif",
                loadOriginalByDefault = false,
                fileSizeBytes = 20L * 1024L * 1024L,
                maxAutoDownloadGifBytes = null,
            ),
        )
        assertTrue(
            QqImageUrlPolicy.shouldUseThumbnail(
                url = ntUrl,
                category = MediaCacheCategory.PHOTOS,
                mimeType = "image/jpeg",
                loadOriginalByDefault = false,
                fileSizeBytes = 2L * 1024L * 1024L,
                maxAutoDownloadGifBytes = null,
            ),
        )
        assertFalse(
            QqImageUrlPolicy.shouldUseThumbnail(
                url = ntUrl,
                category = MediaCacheCategory.STICKERS,
                mimeType = "image/gif",
                loadOriginalByDefault = true,
                fileSizeBytes = limit + 1L,
                maxAutoDownloadGifBytes = limit,
            ),
        )
    }

    @Test
    fun ntVideoAndRkeyOnlyUrlsNeverCollideInUrlIdentities() {
        val groupVideoA = "https://multimedia.nt.qq.com.cn/download?appid=1415&format=origin&orgfmt=t264&spec=0&rkey=CAIS_VIDEO_A"
        val groupVideoB = "https://multimedia.nt.qq.com.cn/download?appid=1415&format=origin&orgfmt=t264&spec=0&rkey=CAIS_VIDEO_B"
        assertNotEquals(MediaCacheKey.strictUrlIdentity(groupVideoA), MediaCacheKey.strictUrlIdentity(groupVideoB))
        assertNotEquals(MediaCacheKey.stableUrlIdentity(groupVideoA), MediaCacheKey.stableUrlIdentity(groupVideoB))
        assertNotEquals(
            MediaCacheKey.forMessageFile(-1001L, "m-vid", MessageFile(type = "video/mp4", url = groupVideoA, order = 0)),
            MediaCacheKey.forMessageFile(-1001L, "m-vid", MessageFile(type = "video/mp4", url = groupVideoB, order = 0)),
        )

        val privateVideoA = "https://multimedia.nt.qq.com.cn/download?appid=1413&rkey=CAIS_PRIVATE_1&spec=0"
        val privateVideoB = "https://multimedia.nt.qq.com.cn/download?appid=1413&rkey=CAIS_PRIVATE_2&spec=0"
        assertNotEquals(MediaCacheKey.strictUrlIdentity(privateVideoA), MediaCacheKey.strictUrlIdentity(privateVideoB))
        assertNotEquals(MediaCacheKey.stableUrlIdentity(privateVideoA), MediaCacheKey.stableUrlIdentity(privateVideoB))

        val rkeyImageA = "https://multimedia.nt.qq.com.cn/download?appid=1407&rkey=CAIS_IMG_1&spec=0"
        val rkeyImageB = "https://multimedia.nt.qq.com.cn/download?appid=1407&rkey=CAIS_IMG_2&spec=0"
        assertNotEquals(MediaCacheKey.strictUrlIdentity(rkeyImageA), MediaCacheKey.strictUrlIdentity(rkeyImageB))
        assertNotEquals(MediaCacheKey.stableUrlIdentity(rkeyImageA), MediaCacheKey.stableUrlIdentity(rkeyImageB))
        assertNotEquals(MediaCacheKey.forSticker(rkeyImageA), MediaCacheKey.forSticker(rkeyImageB))

        val tokenFileA = "https://files.example.com/download?token=aaa111"
        val tokenFileB = "https://files.example.com/download?token=bbb222"
        assertNotEquals(MediaCacheKey.strictUrlIdentity(tokenFileA), MediaCacheKey.strictUrlIdentity(tokenFileB))
        assertNotEquals(MediaCacheKey.stableUrlIdentity(tokenFileA), MediaCacheKey.stableUrlIdentity(tokenFileB))
        assertNotEquals(MediaCacheKey.forSticker(tokenFileA), MediaCacheKey.forSticker(tokenFileB))

        val thirdPartySigA = "https://img.example.org/p/photo.jpg?sig=aaa&t=1"
        val thirdPartySigB = "https://img.example.org/p/photo.jpg?sig=bbb&t=2"
        assertNotEquals(MediaCacheKey.strictUrlIdentity(thirdPartySigA), MediaCacheKey.strictUrlIdentity(thirdPartySigB))
        assertNotEquals(MediaCacheKey.forSticker(thirdPartySigA), MediaCacheKey.forSticker(thirdPartySigB))

        val malformedA = "https://cdn.example.com/media [1].jpg?id=first"
        val malformedB = "https://cdn.example.com/media [1].jpg?id=second"
        assertNotEquals(MediaCacheKey.strictUrlIdentity(malformedA), MediaCacheKey.strictUrlIdentity(malformedB))
        assertNotEquals(MediaCacheKey.stableUrlIdentity(malformedA), MediaCacheKey.stableUrlIdentity(malformedB))
    }

    @Test
    fun canonicalQqImagesStillDeduplicateStrictly() {
        val ntGroup1 = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=EH_GROUP_1&rkey=old_key&spec=0"
        val ntGroup2 = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=EH_GROUP_1&rkey=new_key&spec=720"
        assertEquals(MediaCacheKey.strictUrlIdentity(ntGroup1), MediaCacheKey.strictUrlIdentity(ntGroup2))

        val ntGroupDiffFormat = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=EH_GROUP_1&format=origin&orgfmt=png&rkey=new_key&spec=0"
        assertNotEquals(MediaCacheKey.strictUrlIdentity(ntGroup1), MediaCacheKey.strictUrlIdentity(ntGroupDiffFormat))

        val ntC2c1 = "https://c2cpicdw.qpic.cn/download?appid=1406&fileid=EH_C2C_1&rkey=k1&spec=0"
        val ntC2c2 = "https://c2cpicdw.qpic.cn/download?appid=1406&fileid=EH_C2C_1&rkey=k2&spec=720"
        assertEquals(MediaCacheKey.strictUrlIdentity(ntC2c1), MediaCacheKey.strictUrlIdentity(ntC2c2))

        val legacyGroup1 = "https://gchat.qpic.cn/gchatpic_new/123/456-HASH/0?term=2&is_origin=1"
        val legacyGroup2 = "https://gchat.qpic.cn/gchatpic_new/123/456-HASH/720?term=3"
        assertEquals(MediaCacheKey.strictUrlIdentity(legacyGroup1), MediaCacheKey.strictUrlIdentity(legacyGroup2))

        val legacyGroupExtraParam = "https://gchat.qpic.cn/gchatpic_new/123/456-HASH/0?term=2&extra=1"
        assertNotEquals(MediaCacheKey.strictUrlIdentity(legacyGroup1), MediaCacheKey.strictUrlIdentity(legacyGroupExtraParam))

        val legacyC2c1 = "https://c2cpicdw.qpic.cn/offpic_new/123//123-456-HASH/0?term=2"
        val legacyC2c2 = "https://c2cpicdw.qpic.cn/offpic_new/123//123-456-HASH/720?term=255"
        assertEquals(MediaCacheKey.strictUrlIdentity(legacyC2c1), MediaCacheKey.strictUrlIdentity(legacyC2c2))
    }

    @Test
    fun forwardMessageFilesWithoutUrlOrFidDoNotCollide() {
        val videoA = MessageFile(type = "video/mp4", url = "", name = "video.mp4", order = 0)
        val videoB = MessageFile(type = "video/mp4", url = "", name = "video.mp4", order = 0)
        val keyA = MediaCacheKey.forMessageFile(roomId = 0L, messageId = "fwd_res1_0_100_1", file = videoA)
        val keyB = MediaCacheKey.forMessageFile(roomId = 0L, messageId = "fwd_res2_0_200_2", file = videoB)
        assertNotEquals(keyA, keyB)
    }

    @Test
    fun selectPoisonedAliasKeysCleansCollidingAliasesAndPreservesValidEntries() {
        fun ownedPath(category: MediaCacheCategory, cacheKey: String, name: String?, mime: String, url: String): String =
            "${category.dirName}/${MediaCacheKey.buildLocalFileName(cacheKey, name, mime, url)}"

        fun makeEntry(
            cacheKey: String,
            category: MediaCacheCategory,
            localPath: String,
            sourceUrl: String,
            createdAt: Long,
        ): MediaCacheEntry = MediaCacheEntry(
            cacheKey = cacheKey,
            roomId = -1001L,
            messageId = cacheKey,
            category = category,
            localPath = localPath,
            fileName = localPath.substringAfterLast('/'),
            mimeType = if (category == MediaCacheCategory.VIDEOS) "video/mp4" else "image/jpeg",
            sourceUrl = sourceUrl,
            sizeBytes = 1024L,
            createdAt = createdAt,
            lastAccessedAt = createdAt,
        )

        // 1. Poisoned NT video alias sharing disk file with owner video (+ both have :vposter entries)
        val vidOwnerKey = "msg:-1001:vid1:fid_owner"
        val vidOwnerUrl = "https://multimedia.nt.qq.com.cn/download?appid=1415&format=origin&orgfmt=t264&spec=0&rkey=VID_A"
        val vidOwnerPath = ownedPath(MediaCacheCategory.VIDEOS, vidOwnerKey, "a.mp4", "video/mp4", vidOwnerUrl)
        val vidOwner = makeEntry(vidOwnerKey, MediaCacheCategory.VIDEOS, vidOwnerPath, vidOwnerUrl, 100L)
        val vidOwnerPosterKey = MediaCacheKey.videoPosterKeyFor(vidOwnerKey)
        val vidOwnerPoster = makeEntry(
            vidOwnerPosterKey,
            MediaCacheCategory.VIDEOS,
            ownedPath(MediaCacheCategory.VIDEOS, vidOwnerPosterKey, "p1.jpg", "image/jpeg", ""),
            "",
            101L,
        )

        val vidAliasKey = "msg:-1001:vid2:fid_alias"
        val vidAliasUrl = "https://multimedia.nt.qq.com.cn/download?appid=1415&format=origin&orgfmt=t264&spec=0&rkey=VID_B"
        val vidAlias = makeEntry(vidAliasKey, MediaCacheCategory.VIDEOS, vidOwnerPath, vidAliasUrl, 200L)
        val vidAliasPosterKey = MediaCacheKey.videoPosterKeyFor(vidAliasKey)
        val vidAliasPoster = makeEntry(
            vidAliasPosterKey,
            MediaCacheCategory.VIDEOS,
            ownedPath(MediaCacheCategory.VIDEOS, vidAliasPosterKey, "p2.jpg", "image/jpeg", ""),
            "",
            201L,
        )

        // 2. Orphaned poisoned video alias (owner was evicted, only non-owner row remains)
        val orphanAliasKey = "msg:-1001:vid3:fid_orphan"
        val orphanUrl = "https://multimedia.nt.qq.com.cn/download?appid=1415&format=origin&orgfmt=t264&spec=0&rkey=VID_C"
        val evictedOwnerPath = ownedPath(MediaCacheCategory.VIDEOS, "msg:-1001:evicted:fid_old", "old.mp4", "video/mp4", orphanUrl)
        val orphanAlias = makeEntry(orphanAliasKey, MediaCacheCategory.VIDEOS, evictedOwnerPath, orphanUrl, 300L)
        val orphanPosterKey = MediaCacheKey.videoPosterKeyFor(orphanAliasKey)
        val orphanPoster = makeEntry(
            orphanPosterKey,
            MediaCacheCategory.VIDEOS,
            ownedPath(MediaCacheCategory.VIDEOS, orphanPosterKey, "p3.jpg", "image/jpeg", ""),
            "",
            301L,
        )

        // 3. Poisoned non-canonical image alias (rkey-only without fileid=)
        val rkeyImgOwnerKey = "msg:-1001:img1:ord_0"
        val rkeyImgOwnerUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&rkey=IMG_A&spec=0"
        val rkeyImgOwnerPath = ownedPath(MediaCacheCategory.PHOTOS, rkeyImgOwnerKey, null, "image/jpeg", rkeyImgOwnerUrl)
        val rkeyImgOwner = makeEntry(rkeyImgOwnerKey, MediaCacheCategory.PHOTOS, rkeyImgOwnerPath, rkeyImgOwnerUrl, 400L)
        val rkeyImgAliasKey = "msg:-1001:img2:ord_0"
        val rkeyImgAliasUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&rkey=IMG_B&spec=0"
        val rkeyImgAlias = makeEntry(rkeyImgAliasKey, MediaCacheCategory.PHOTOS, rkeyImgOwnerPath, rkeyImgAliasUrl, 500L)

        // 4. Legitimate canonical NT image alias (same fileid=, rotated rkey) -> keep both
        val canonOwnerKey = "msg:-1001:img3:ord_0"
        val canonOwnerUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=VALID_FID&rkey=R1&spec=0"
        val canonOwnerPath = ownedPath(MediaCacheCategory.PHOTOS, canonOwnerKey, null, "image/jpeg", canonOwnerUrl)
        val canonOwner = makeEntry(canonOwnerKey, MediaCacheCategory.PHOTOS, canonOwnerPath, canonOwnerUrl, 600L)
        val canonAliasKey = "msg:-1001:img4:ord_0"
        val canonAliasUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=VALID_FID&rkey=R2&spec=0"
        val canonAlias = makeEntry(canonAliasKey, MediaCacheCategory.PHOTOS, canonOwnerPath, canonAliasUrl, 700L)

        // 5. Legitimate canonical repeat/forward image alias (two distinct explicit fileid=s) -> keep both
        val repeatOwnerKey = "msg:-1001:img5:ord_0"
        val repeatOwnerUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=REPEAT_1&rkey=R1&spec=0"
        val repeatOwnerPath = ownedPath(MediaCacheCategory.PHOTOS, repeatOwnerKey, null, "image/jpeg", repeatOwnerUrl)
        val repeatOwner = makeEntry(repeatOwnerKey, MediaCacheCategory.PHOTOS, repeatOwnerPath, repeatOwnerUrl, 800L)
        val repeatAliasKey = "msg:-1001:img6:ord_0"
        val repeatAliasUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=REPEAT_2&rkey=R2&spec=0"
        val repeatAlias = makeEntry(repeatAliasKey, MediaCacheCategory.PHOTOS, repeatOwnerPath, repeatAliasUrl, 900L)

        // 6. Legitimate standalone NT video (owns its file) -> keep
        val cleanVidKey = "msg:-1001:vid4:fid_clean"
        val cleanVidUrl = "https://multimedia.nt.qq.com.cn/download?appid=1415&format=origin&orgfmt=t264&spec=0&rkey=VID_CLEAN"
        val cleanVid = makeEntry(
            cleanVidKey,
            MediaCacheCategory.VIDEOS,
            ownedPath(MediaCacheCategory.VIDEOS, cleanVidKey, "clean.mp4", "video/mp4", cleanVidUrl),
            cleanVidUrl,
            1000L,
        )

        val poisoned = MediaCacheKey.selectPoisonedAliasKeys(
            listOf(
                vidOwner,
                vidOwnerPoster,
                vidAlias,
                vidAliasPoster,
                orphanAlias,
                orphanPoster,
                rkeyImgOwner,
                rkeyImgAlias,
                canonOwner,
                canonAlias,
                repeatOwner,
                repeatAlias,
                cleanVid,
            ),
        ).toSet()

        assertEquals(
            setOf(
                vidAliasKey,
                vidAliasPosterKey,
                orphanAliasKey,
                orphanPosterKey,
                rkeyImgAliasKey,
            ),
            poisoned,
        )
    }

    @Test
    fun selectPoisonedAliasKeysPreservesPromotedOutgoingVideoAndSameMessageAliases() {
        fun ownedPath(category: MediaCacheCategory, cacheKey: String, name: String?, mime: String, url: String): String =
            "${category.dirName}/${MediaCacheKey.buildLocalFileName(cacheKey, name, mime, url)}"

        val pendingVidKey = "pending_vid:pending-1001"
        val pendingPosterKey = MediaCacheKey.videoPosterKeyFor(pendingVidKey)
        val pendingVideoPath = ownedPath(MediaCacheCategory.VIDEOS, pendingVidKey, "clip.mp4", "video/mp4", "")
        val pendingPosterPath = ownedPath(MediaCacheCategory.VIDEOS, pendingPosterKey, "poster.jpg", "image/jpeg", "")
        val realVideoKey = "msg:-1001:srv-501:ord_0_src_aaa"
        val realVideoRotatedKey = "msg:-1001:srv-501:ord_0_src_bbb"
        val realPosterKey = MediaCacheKey.videoPosterKeyFor(realVideoKey)

        val entries = listOf(
            MediaCacheEntry(
                cacheKey = pendingVidKey,
                roomId = -1001L,
                messageId = "pending-1001",
                category = MediaCacheCategory.VIDEOS,
                localPath = pendingVideoPath,
                fileName = "clip.mp4",
                mimeType = "video/mp4",
                sourceUrl = "",
                sizeBytes = 4096L,
                createdAt = 100L,
                lastAccessedAt = 100L,
            ),
            MediaCacheEntry(
                cacheKey = pendingPosterKey,
                roomId = -1001L,
                messageId = "pending-1001",
                category = MediaCacheCategory.VIDEOS,
                localPath = pendingPosterPath,
                fileName = "poster.jpg",
                mimeType = "image/jpeg",
                sourceUrl = "",
                sizeBytes = 512L,
                createdAt = 101L,
                lastAccessedAt = 101L,
            ),
            MediaCacheEntry(
                cacheKey = realVideoKey,
                roomId = -1001L,
                messageId = "srv-501",
                category = MediaCacheCategory.VIDEOS,
                localPath = pendingVideoPath,
                fileName = "clip.mp4",
                mimeType = "video/mp4",
                sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1415&rkey=RKEY_1&spec=0",
                sizeBytes = 4096L,
                createdAt = 200L,
                lastAccessedAt = 200L,
            ),
            MediaCacheEntry(
                cacheKey = realVideoRotatedKey,
                roomId = -1001L,
                messageId = "srv-501",
                category = MediaCacheCategory.VIDEOS,
                localPath = pendingVideoPath,
                fileName = "clip.mp4",
                mimeType = "video/mp4",
                sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1415&rkey=RKEY_2&spec=0",
                sizeBytes = 4096L,
                createdAt = 300L,
                lastAccessedAt = 300L,
            ),
            MediaCacheEntry(
                cacheKey = realPosterKey,
                roomId = -1001L,
                messageId = "srv-501",
                category = MediaCacheCategory.VIDEOS,
                localPath = pendingPosterPath,
                fileName = "poster.jpg",
                mimeType = "image/jpeg",
                sourceUrl = "",
                sizeBytes = 512L,
                createdAt = 201L,
                lastAccessedAt = 201L,
            ),
        )

        val poisoned = MediaCacheKey.selectPoisonedAliasKeys(entries).toSet()
        assertTrue(pendingVidKey in poisoned)
        assertTrue(pendingPosterKey in poisoned)
        assertFalse(realVideoKey in poisoned)
        assertFalse(realVideoRotatedKey in poisoned)
        assertFalse(realPosterKey in poisoned)
    }

    @Test
    fun selectMatchingMessageMediaEntryResolvesUrlFidDriftAndIsolatesOtherMessages() {
        val videoEntry = MediaCacheEntry(
            cacheKey = "msg:-1001:srv-700:name_initial",
            roomId = -1001L,
            messageId = "srv-700",
            category = MediaCacheCategory.VIDEOS,
            localPath = "videos/abcd1234_clip.mp4",
            fileName = "clip.mp4",
            mimeType = "video/mp4",
            sourceUrl = "",
            sizeBytes = 123_456L,
            createdAt = 100L,
            lastAccessedAt = 100L,
        )
        val posterEntry = MediaCacheEntry(
            cacheKey = MediaCacheKey.videoPosterKeyFor(videoEntry.cacheKey),
            roomId = -1001L,
            messageId = "srv-700",
            category = MediaCacheCategory.VIDEOS,
            localPath = "videos/poster_700.jpg",
            fileName = "poster.jpg",
            mimeType = "image/jpeg",
            sourceUrl = "",
            sizeBytes = 2048L,
            createdAt = 101L,
            lastAccessedAt = 101L,
        )
        val otherRoomEntry = videoEntry.copy(
            cacheKey = "msg:-2002:srv-700:name_other",
            roomId = -2002L,
            localPath = "videos/other_room.mp4",
        )
        val otherMsgEntry = videoEntry.copy(
            cacheKey = "msg:-1001:srv-701:name_other",
            messageId = "srv-701",
            localPath = "videos/other_msg.mp4",
        )

        val entries = listOf(videoEntry, posterEntry, otherRoomEntry, otherMsgEntry)

        // Rotated URL + new fid for the same (roomId, messageId) still resolves to videoEntry (not poster or other msg)
        val queriedFile = MessageFile(
            type = "video/mp4",
            url = "https://multimedia.nt.qq.com.cn/download?appid=1415&rkey=NEW_RKEY&spec=0",
            name = "clip.mp4",
            fid = "new-server-fid",
            size = 123_456L,
        )
        assertEquals(
            videoEntry,
            MediaCacheKey.selectMatchingMessageMediaEntry(entries, -1001L, "srv-700", queriedFile),
        )
        assertEquals(
            posterEntry,
            MediaCacheKey.selectMatchingMessageVideoPosterEntry(entries, -1001L, "srv-700", queriedFile),
        )

        // Different message never matches videoEntry
        assertNull(
            MediaCacheKey.selectMatchingMessageMediaEntry(entries, -1001L, "srv-999", queriedFile),
        )

        // Two distinct video files in the same message: disambiguate by name/size, return null when ambiguous
        val secondVideoSameMsg = videoEntry.copy(
            cacheKey = "msg:-1001:srv-700:name_second",
            localPath = "videos/efgh5678_second.mp4",
            fileName = "second.mp4",
            sizeBytes = 654_321L,
        )
        val multiEntries = listOf(videoEntry, secondVideoSameMsg)
        assertEquals(
            secondVideoSameMsg,
            MediaCacheKey.selectMatchingMessageMediaEntry(
                multiEntries,
                -1001L,
                "srv-700",
                MessageFile(type = "video/mp4", url = "https://example.com/v2", name = "second.mp4"),
            ),
        )
        assertNull(
            MediaCacheKey.selectMatchingMessageMediaEntry(
                multiEntries,
                -1001L,
                "srv-700",
                MessageFile(type = "video/mp4", url = "https://example.com/unknown"),
            ),
        )
    }

    @Test
    fun selectMatchingMessageMediaEntryGuardsGenericFilesAgainstCrossMatching() {
        val videoEntry = MediaCacheEntry(
            cacheKey = "msg:-1001:srv-710:vid",
            roomId = -1001L,
            messageId = "srv-710",
            category = MediaCacheCategory.VIDEOS,
            localPath = "videos/clip_710.mp4",
            fileName = "clip.mp4",
            mimeType = "video/mp4",
            sourceUrl = "",
            sizeBytes = 4096L,
            createdAt = 100L,
            lastAccessedAt = 100L,
        )
        val pdfEntry = MediaCacheEntry(
            cacheKey = "msg:-1001:srv-711:pdf",
            roomId = -1001L,
            messageId = "srv-711",
            category = MediaCacheCategory.FILES,
            localPath = "files/a_711.pdf",
            fileName = "a.pdf",
            mimeType = "application/pdf",
            sourceUrl = "",
            sizeBytes = 4096L,
            createdAt = 100L,
            lastAccessedAt = 100L,
        )

        // Uncached generic file must NOT match a cached video in the same message (even with identical size)
        assertNull(
            MediaCacheKey.selectMatchingMessageMediaEntry(
                entries = listOf(videoEntry),
                roomId = -1001L,
                messageId = "srv-710",
                file = MessageFile(type = "application/pdf", url = "https://example.com/report.pdf", name = "report.pdf", size = 4096L),
            ),
        )
        // Uncached generic file b.zip must NOT match cached a.pdf in the same message (same or different size)
        assertNull(
            MediaCacheKey.selectMatchingMessageMediaEntry(
                entries = listOf(pdfEntry),
                roomId = -1001L,
                messageId = "srv-711",
                file = MessageFile(type = "application/zip", url = "https://example.com/b.zip", name = "b.zip", size = 4096L),
            ),
        )
        assertNull(
            MediaCacheKey.selectMatchingMessageMediaEntry(
                entries = listOf(pdfEntry),
                roomId = -1001L,
                messageId = "srv-711",
                file = MessageFile(type = "application/zip", url = "https://example.com/b.zip", name = "b.zip", size = 9999L),
            ),
        )
        // Video echoed with generic octet-stream MIME still matches by video extension (even if renamed) or exact name
        assertEquals(
            videoEntry,
            MediaCacheKey.selectMatchingMessageMediaEntry(
                entries = listOf(videoEntry),
                roomId = -1001L,
                messageId = "srv-710",
                file = MessageFile(type = "application/octet-stream", url = "", name = "server_renamed.mp4", size = 4096L),
            ),
        )
        val noExtVideoEntry = videoEntry.copy(fileName = "raw_clip_upload")
        assertEquals(
            noExtVideoEntry,
            MediaCacheKey.selectMatchingMessageMediaEntry(
                entries = listOf(noExtVideoEntry),
                roomId = -1001L,
                messageId = "srv-710",
                file = MessageFile(type = "application/octet-stream", url = "", name = "raw_clip_upload"),
            ),
        )
    }

    @Test
    fun isPendingCacheKeyAndVideoAttachmentHelpersWork() {
        assertTrue(MediaCacheKey.isPendingCacheKey("pending_img:p1"))
        assertTrue(MediaCacheKey.isPendingCacheKey("pending_voice:p1"))
        assertTrue(MediaCacheKey.isPendingCacheKey("pending_video:p1"))
        assertTrue(MediaCacheKey.isPendingCacheKey("pending_vid:p1"))
        assertTrue(MediaCacheKey.isPendingCacheKey("pending_vid:p1:vposter"))
        assertTrue(MediaCacheKey.isPendingCacheKey("pending_file:p1"))
        assertFalse(MediaCacheKey.isPendingCacheKey("msg:-1001:m1:fid_abc"))

        assertTrue(MediaCacheKey.isLikelyVideoAttachment("video/mp4", "blob"))
        assertTrue(MediaCacheKey.isLikelyVideoAttachment("application/octet-stream", "clip.MKV"))
        assertTrue(MediaCacheKey.isLikelyVideoAttachment("", "movie.mov"))
        assertFalse(MediaCacheKey.isLikelyVideoAttachment("application/pdf", "report.pdf"))
        assertFalse(MediaCacheKey.isLikelyVideoAttachment("text/plain", "index.ts"))
    }
}
