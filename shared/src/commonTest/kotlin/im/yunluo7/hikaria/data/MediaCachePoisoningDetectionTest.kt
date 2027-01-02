// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MediaCachePoisoningDetectionTest {

    private fun ownedPath(
        category: MediaCacheCategory,
        cacheKey: String,
        suggestedName: String? = null,
        mimeType: String = "image/png",
        url: String = "",
    ): String = "${category.dirName}/${MediaCacheKey.buildLocalFileName(cacheKey, suggestedName, mimeType, url)}"

    private fun entry(
        cacheKey: String,
        roomId: Long = -1001L,
        messageId: String = cacheKey,
        category: MediaCacheCategory = MediaCacheCategory.STICKERS,
        localPath: String,
        mimeType: String = if (category == MediaCacheCategory.VIDEOS) "video/mp4" else "image/png",
        sourceUrl: String = "",
        sizeBytes: Long = 4096L,
        createdAt: Long = 100L,
    ): MediaCacheEntry = MediaCacheEntry(
        cacheKey = cacheKey,
        roomId = roomId,
        messageId = messageId,
        category = category,
        localPath = localPath,
        fileName = localPath.substringAfterLast('/'),
        mimeType = mimeType,
        sourceUrl = sourceUrl,
        sizeBytes = sizeBytes,
        createdAt = createdAt,
        lastAccessedAt = createdAt,
    )

    @Test
    fun unownedPendingPathWithDistinctCanonicalQqImagesAndDifferingSizesPoisonsBoth() {
        val pendingPath = ownedPath(
            category = MediaCacheCategory.STICKERS,
            cacheKey = "pending_img:pending-1001",
            mimeType = "image/png",
        )
        val msgA = entry(
            cacheKey = "msg:1001:srv-A:ord_0_src_aaa",
            roomId = 1001L,
            messageId = "srv-A",
            category = MediaCacheCategory.STICKERS,
            localPath = pendingPath,
            sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1406&fileid=IMG_A&rkey=R1&spec=0",
            sizeBytes = 42_000L,
            createdAt = 100L,
        )
        val msgB = entry(
            cacheKey = "msg:-2002:srv-B:ord_0_src_bbb",
            roomId = -2002L,
            messageId = "srv-B",
            category = MediaCacheCategory.STICKERS,
            localPath = pendingPath,
            sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=IMG_B&rkey=R2&spec=0",
            sizeBytes = 18_500L,
            createdAt = 200L,
        )

        assertFalse(MediaCacheKey.matchesOwnedLocalFileName(msgA.cacheKey, msgA.localPath))
        assertFalse(MediaCacheKey.matchesOwnedLocalFileName(msgB.cacheKey, msgB.localPath))

        val poisoned = MediaCacheKey.selectPoisonedAliasKeys(listOf(msgA, msgB)).toSet()
        assertEquals(setOf(msgA.cacheKey, msgB.cacheKey), poisoned)
    }

    @Test
    fun unownedPendingPathWithDistinctCanonicalQqImagesAndIdenticalSizesPoisonsBoth() {
        val ntPendingPath = ownedPath(
            category = MediaCacheCategory.STICKERS,
            cacheKey = "pending_img:pending-1001",
            mimeType = "image/png",
        )
        val ntMsgA = entry(
            cacheKey = "msg:1001:srv-A:ord_0_src_aaa",
            roomId = 1001L,
            messageId = "srv-A",
            category = MediaCacheCategory.STICKERS,
            localPath = ntPendingPath,
            sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=IMG_A&rkey=R1&spec=0",
            sizeBytes = 32_768L,
            createdAt = 100L,
        )
        val ntMsgB = entry(
            cacheKey = "msg:1001:srv-B:ord_0_src_bbb",
            roomId = 1001L,
            messageId = "srv-B",
            category = MediaCacheCategory.STICKERS,
            localPath = ntPendingPath,
            sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=IMG_B&rkey=R2&spec=0",
            sizeBytes = 32_768L,
            createdAt = 200L,
        )

        val legacyPendingPath = ownedPath(
            category = MediaCacheCategory.PHOTOS,
            cacheKey = "pending_img:pending-1002",
            mimeType = "image/jpeg",
        )
        val legacyMsgA = entry(
            cacheKey = "msg:-1001:srv-C:ord_0_src_ccc",
            roomId = -1001L,
            messageId = "srv-C",
            category = MediaCacheCategory.PHOTOS,
            localPath = legacyPendingPath,
            mimeType = "image/jpeg",
            sourceUrl = "https://gchat.qpic.cn/gchatpic_new/100/200-HASH_A/0?term=2",
            sizeBytes = 32_768L,
            createdAt = 300L,
        )
        val legacyMsgB = entry(
            cacheKey = "msg:-1001:srv-D:ord_0_src_ddd",
            roomId = -1001L,
            messageId = "srv-D",
            category = MediaCacheCategory.PHOTOS,
            localPath = legacyPendingPath,
            mimeType = "image/jpeg",
            sourceUrl = "https://gchat.qpic.cn/gchatpic_new/100/200-HASH_B/0?term=2",
            sizeBytes = 32_768L,
            createdAt = 400L,
        )

        val poisoned = MediaCacheKey.selectPoisonedAliasKeys(
            listOf(ntMsgA, ntMsgB, legacyMsgA, legacyMsgB),
        ).toSet()
        assertEquals(
            setOf(ntMsgA.cacheKey, ntMsgB.cacheKey, legacyMsgA.cacheKey, legacyMsgB.cacheKey),
            poisoned,
        )
    }

    @Test
    fun unownedPendingVideoCollisionPoisonsAllRowsAndDerivedVideoPosters() {
        val pendingVideoPath = ownedPath(
            category = MediaCacheCategory.VIDEOS,
            cacheKey = "pending_vid:pending-1001",
            suggestedName = "clip.mp4",
            mimeType = "video/mp4",
        )
        val vidAKey = "msg:-1001:srv-vid-A:ord_0"
        val vidBKey = "msg:-2002:srv-vid-B:ord_0"
        val vidAPosterKey = MediaCacheKey.videoPosterKeyFor(vidAKey)
        val vidBPosterKey = MediaCacheKey.videoPosterKeyFor(vidBKey)

        val entries = listOf(
            entry(
                cacheKey = vidAKey,
                roomId = -1001L,
                messageId = "srv-vid-A",
                category = MediaCacheCategory.VIDEOS,
                localPath = pendingVideoPath,
                sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1415&rkey=VID_A&spec=0",
                sizeBytes = 100_000L,
                createdAt = 100L,
            ),
            entry(
                cacheKey = vidAPosterKey,
                roomId = -1001L,
                messageId = "srv-vid-A",
                category = MediaCacheCategory.VIDEOS,
                localPath = ownedPath(MediaCacheCategory.VIDEOS, vidAPosterKey, "pA.jpg", "image/jpeg"),
                mimeType = "image/jpeg",
                sourceUrl = "",
                sizeBytes = 2048L,
                createdAt = 101L,
            ),
            entry(
                cacheKey = vidBKey,
                roomId = -2002L,
                messageId = "srv-vid-B",
                category = MediaCacheCategory.VIDEOS,
                localPath = pendingVideoPath,
                sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1415&rkey=VID_B&spec=0",
                sizeBytes = 100_000L,
                createdAt = 200L,
            ),
            entry(
                cacheKey = vidBPosterKey,
                roomId = -2002L,
                messageId = "srv-vid-B",
                category = MediaCacheCategory.VIDEOS,
                localPath = ownedPath(MediaCacheCategory.VIDEOS, vidBPosterKey, "pB.jpg", "image/jpeg"),
                mimeType = "image/jpeg",
                sourceUrl = "",
                sizeBytes = 2048L,
                createdAt = 201L,
            ),
        )

        val poisoned = MediaCacheKey.selectPoisonedAliasKeys(entries).toSet()
        assertEquals(setOf(vidAKey, vidAPosterKey, vidBKey, vidBPosterKey), poisoned)
    }

    @Test
    fun unownedPathWithCategoryOrSizeOrBlankUrlCollisionsPoisonsAllCollidingRows() {
        val sameUrlConflictingSizePath = ownedPath(
            category = MediaCacheCategory.PHOTOS,
            cacheKey = "pending_img:pending-1003",
            mimeType = "image/jpeg",
        )
        val sizeA = entry(
            cacheKey = "msg:-1001:srv-s1:ord_0",
            messageId = "srv-s1",
            category = MediaCacheCategory.PHOTOS,
            localPath = sameUrlConflictingSizePath,
            mimeType = "image/jpeg",
            sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=SAME_FID&rkey=R1&spec=0",
            sizeBytes = 2048L,
            createdAt = 100L,
        )
        val sizeB = entry(
            cacheKey = "msg:-1001:srv-s2:ord_0",
            messageId = "srv-s2",
            category = MediaCacheCategory.PHOTOS,
            localPath = sameUrlConflictingSizePath,
            mimeType = "image/jpeg",
            sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=SAME_FID&rkey=R2&spec=0",
            sizeBytes = 4096L,
            createdAt = 200L,
        )

        val distinctCategoryPath = ownedPath(
            category = MediaCacheCategory.STICKERS,
            cacheKey = "pending_img:pending-1004",
            mimeType = "image/png",
        )
        val catA = entry(
            cacheKey = "msg:-1001:srv-c1:ord_0",
            messageId = "srv-c1",
            category = MediaCacheCategory.STICKERS,
            localPath = distinctCategoryPath,
            sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=CAT_FID&rkey=R1&spec=0",
            sizeBytes = 2048L,
            createdAt = 100L,
        )
        val catB = entry(
            cacheKey = "msg:-1001:srv-c2:ord_0",
            messageId = "srv-c2",
            category = MediaCacheCategory.PHOTOS,
            localPath = distinctCategoryPath,
            sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=CAT_FID&rkey=R2&spec=0",
            sizeBytes = 2048L,
            createdAt = 200L,
        )

        val blankUrlPath = ownedPath(
            category = MediaCacheCategory.VOICE,
            cacheKey = "pending_voice:pending-1005",
            mimeType = "audio/amr",
        )
        val blankA = entry(
            cacheKey = "msg:1001:srv-v1:ord_0",
            roomId = 1001L,
            messageId = "srv-v1",
            category = MediaCacheCategory.VOICE,
            localPath = blankUrlPath,
            mimeType = "audio/amr",
            sourceUrl = "",
            sizeBytes = 3000L,
            createdAt = 100L,
        )
        val blankB = entry(
            cacheKey = "msg:-2002:srv-v2:ord_0",
            roomId = -2002L,
            messageId = "srv-v2",
            category = MediaCacheCategory.VOICE,
            localPath = blankUrlPath,
            mimeType = "audio/amr",
            sourceUrl = "",
            sizeBytes = 3000L,
            createdAt = 200L,
        )

        val poisoned = MediaCacheKey.selectPoisonedAliasKeys(
            listOf(sizeA, sizeB, catA, catB, blankA, blankB),
        ).toSet()
        assertEquals(
            setOf(sizeA.cacheKey, sizeB.cacheKey, catA.cacheKey, catB.cacheKey, blankA.cacheKey, blankB.cacheKey),
            poisoned,
        )
    }

    @Test
    fun pendingOverwriteConflictingWithSettledRowPoisonsBoth() {
        val pendingKey = "pending_img:pending-1001"
        val pendingPath = ownedPath(
            category = MediaCacheCategory.STICKERS,
            cacheKey = pendingKey,
            mimeType = "image/png",
        )
        val oldSettled = entry(
            cacheKey = "msg:1001:srv-old:ord_0",
            roomId = 1001L,
            messageId = "srv-old",
            category = MediaCacheCategory.STICKERS,
            localPath = pendingPath,
            sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1406&fileid=OLD_A&rkey=R1&spec=0",
            sizeBytes = 2048L,
            createdAt = 100L,
        )
        val newPending = entry(
            cacheKey = pendingKey,
            roomId = -2002L,
            messageId = "pending-1001",
            category = MediaCacheCategory.STICKERS,
            localPath = pendingPath,
            sourceUrl = "",
            sizeBytes = 9000L,
            createdAt = 200L,
        )

        val poisoned = MediaCacheKey.selectPoisonedAliasKeys(listOf(oldSettled, newPending)).toSet()
        assertEquals(setOf(oldSettled.cacheKey, newPending.cacheKey), poisoned)
    }

    @Test
    fun unownedPathWithSameStrictUrlIdentityOrSameMessageAndCompatibleSizeIsPreserved() {
        val evictedOwnerPath = ownedPath(
            category = MediaCacheCategory.PHOTOS,
            cacheKey = "msg:-1001:evicted-owner:ord_0",
            mimeType = "image/jpeg",
        )
        val sameUrlA = entry(
            cacheKey = "msg:-1001:srv-1:ord_0",
            roomId = -1001L,
            messageId = "srv-1",
            category = MediaCacheCategory.PHOTOS,
            localPath = evictedOwnerPath,
            mimeType = "image/jpeg",
            sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=SHARED_FID&rkey=R1&spec=0",
            sizeBytes = 4096L,
            createdAt = 100L,
        )
        val sameUrlB = entry(
            cacheKey = "msg:-2002:srv-2:ord_0",
            roomId = -2002L,
            messageId = "srv-2",
            category = MediaCacheCategory.PHOTOS,
            localPath = evictedOwnerPath,
            mimeType = "image/jpeg",
            sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=SHARED_FID&rkey=R2&spec=720",
            sizeBytes = 4096L,
            createdAt = 200L,
        )
        val sameUrlUnknownSize = entry(
            cacheKey = "msg:-3003:srv-3:ord_0",
            roomId = -3003L,
            messageId = "srv-3",
            category = MediaCacheCategory.PHOTOS,
            localPath = evictedOwnerPath,
            mimeType = "image/jpeg",
            sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=SHARED_FID&rkey=R3&spec=0",
            sizeBytes = 0L,
            createdAt = 300L,
        )

        val sameMsgPendingPath = ownedPath(
            category = MediaCacheCategory.VIDEOS,
            cacheKey = "pending_vid:pending-2001",
            suggestedName = "clip.mp4",
            mimeType = "video/mp4",
        )
        val sameMsgA = entry(
            cacheKey = "msg:-1001:srv-501:ord_0_src_aaa",
            roomId = -1001L,
            messageId = "srv-501",
            category = MediaCacheCategory.VIDEOS,
            localPath = sameMsgPendingPath,
            sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1415&rkey=RKEY_1&spec=0",
            sizeBytes = 8192L,
            createdAt = 100L,
        )
        val sameMsgB = entry(
            cacheKey = "msg:-1001:srv-501:ord_0_src_bbb",
            roomId = -1001L,
            messageId = "srv-501",
            category = MediaCacheCategory.VIDEOS,
            localPath = sameMsgPendingPath,
            sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1415&rkey=RKEY_2&spec=0",
            sizeBytes = 8192L,
            createdAt = 200L,
        )

        val poisoned = MediaCacheKey.selectPoisonedAliasKeys(
            listOf(sameUrlA, sameUrlB, sameUrlUnknownSize, sameMsgA, sameMsgB),
        )
        assertTrue(poisoned.isEmpty(), "Expected no poisoned keys, got: $poisoned")
    }

    @Test
    fun ownedPathWithConflictingSizeBytesAliasPoisonsAliasAndPreservesOwner() {
        val ownerKey = "msg:-1001:srv-owner:ord_0"
        val ownerUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=OWNER_FID&rkey=R1&spec=0"
        val ownerPath = ownedPath(
            category = MediaCacheCategory.PHOTOS,
            cacheKey = ownerKey,
            mimeType = "image/jpeg",
            url = ownerUrl,
        )
        val owner = entry(
            cacheKey = ownerKey,
            messageId = "srv-owner",
            category = MediaCacheCategory.PHOTOS,
            localPath = ownerPath,
            mimeType = "image/jpeg",
            sourceUrl = ownerUrl,
            sizeBytes = 4096L,
            createdAt = 100L,
        )
        val conflictingRepeatAlias = entry(
            cacheKey = "msg:-1001:srv-repeat:ord_0",
            messageId = "srv-repeat",
            category = MediaCacheCategory.PHOTOS,
            localPath = ownerPath,
            mimeType = "image/jpeg",
            sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=REPEAT_FID&rkey=R2&spec=0",
            sizeBytes = 8192L,
            createdAt = 200L,
        )
        val conflictingSameFidAlias = entry(
            cacheKey = "msg:-1001:srv-samefid:ord_0",
            messageId = "srv-samefid",
            category = MediaCacheCategory.PHOTOS,
            localPath = ownerPath,
            mimeType = "image/jpeg",
            sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=OWNER_FID&rkey=R3&spec=0",
            sizeBytes = 5000L,
            createdAt = 300L,
        )

        val vidOwnerKey = "msg:-1001:srv-vid-owner:ord_0"
        val vidOwnerPosterKey = MediaCacheKey.videoPosterKeyFor(vidOwnerKey)
        val vidAliasKey = "msg:-1001:srv-vid-owner:ord_0_alt"
        val vidAliasPosterKey = MediaCacheKey.videoPosterKeyFor(vidAliasKey)
        val vidOwnerPath = ownedPath(MediaCacheCategory.VIDEOS, vidOwnerKey, "own.mp4", "video/mp4")
        val vidOwner = entry(
            cacheKey = vidOwnerKey,
            messageId = "srv-vid-owner",
            category = MediaCacheCategory.VIDEOS,
            localPath = vidOwnerPath,
            sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1415&rkey=V1&spec=0",
            sizeBytes = 10_000L,
            createdAt = 100L,
        )
        val vidOwnerPoster = entry(
            cacheKey = vidOwnerPosterKey,
            messageId = "srv-vid-owner",
            category = MediaCacheCategory.VIDEOS,
            localPath = ownedPath(MediaCacheCategory.VIDEOS, vidOwnerPosterKey, "p1.jpg", "image/jpeg"),
            mimeType = "image/jpeg",
            sizeBytes = 1024L,
            createdAt = 101L,
        )
        val vidConflictingAlias = entry(
            cacheKey = vidAliasKey,
            messageId = "srv-vid-owner",
            category = MediaCacheCategory.VIDEOS,
            localPath = vidOwnerPath,
            sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1415&rkey=V2&spec=0",
            sizeBytes = 20_000L,
            createdAt = 200L,
        )
        val vidConflictingPoster = entry(
            cacheKey = vidAliasPosterKey,
            messageId = "srv-vid-owner",
            category = MediaCacheCategory.VIDEOS,
            localPath = ownedPath(MediaCacheCategory.VIDEOS, vidAliasPosterKey, "p2.jpg", "image/jpeg"),
            mimeType = "image/jpeg",
            sizeBytes = 1024L,
            createdAt = 201L,
        )

        val poisoned = MediaCacheKey.selectPoisonedAliasKeys(
            listOf(
                owner,
                conflictingRepeatAlias,
                conflictingSameFidAlias,
                vidOwner,
                vidOwnerPoster,
                vidConflictingAlias,
                vidConflictingPoster,
            ),
        ).toSet()

        assertEquals(
            setOf(
                conflictingRepeatAlias.cacheKey,
                conflictingSameFidAlias.cacheKey,
                vidAliasKey,
                vidAliasPosterKey,
            ),
            poisoned,
        )
        assertFalse(ownerKey in poisoned)
        assertFalse(vidOwnerKey in poisoned)
        assertFalse(vidOwnerPosterKey in poisoned)
    }

    @Test
    fun ownedPathLegitimateRepeatAndForwardAliasesWithCompatibleMetadataArePreserved() {
        val photoOwnerKey = "msg:-1001:srv-photo-1:ord_0"
        val photoOwnerUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=REPEAT_1&rkey=R1&spec=0"
        val photoOwnerPath = ownedPath(
            category = MediaCacheCategory.PHOTOS,
            cacheKey = photoOwnerKey,
            mimeType = "image/jpeg",
            url = photoOwnerUrl,
        )
        val photoOwner = entry(
            cacheKey = photoOwnerKey,
            messageId = "srv-photo-1",
            category = MediaCacheCategory.PHOTOS,
            localPath = photoOwnerPath,
            mimeType = "image/jpeg",
            sourceUrl = photoOwnerUrl,
            sizeBytes = 4096L,
            createdAt = 100L,
        )
        val photoRepeatAlias = entry(
            cacheKey = "msg:-1001:srv-photo-2:ord_0",
            messageId = "srv-photo-2",
            category = MediaCacheCategory.PHOTOS,
            localPath = photoOwnerPath,
            mimeType = "image/jpeg",
            sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=REPEAT_2&rkey=R2&spec=0",
            sizeBytes = 4096L,
            createdAt = 200L,
        )
        val photoForwardUnknownSizeAlias = entry(
            cacheKey = "msg:-2002:srv-photo-3:ord_0",
            roomId = -2002L,
            messageId = "srv-photo-3",
            category = MediaCacheCategory.PHOTOS,
            localPath = photoOwnerPath,
            mimeType = "image/jpeg",
            sourceUrl = "https://gchat.qpic.cn/gchatpic_new/100/200-HASH_FWD/0?term=2",
            sizeBytes = 0L,
            createdAt = 300L,
        )
        val photoRotatedRkeyAlias = entry(
            cacheKey = "msg:-3003:srv-photo-4:ord_0",
            roomId = -3003L,
            messageId = "srv-photo-4",
            category = MediaCacheCategory.PHOTOS,
            localPath = photoOwnerPath,
            mimeType = "image/jpeg",
            sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=REPEAT_1&rkey=R3&spec=720",
            sizeBytes = 4096L,
            createdAt = 400L,
        )

        val stickerOwnerKey = "msg:1001:srv-stk-1:ord_0"
        val stickerOwnerUrl = "https://multimedia.nt.qq.com.cn/download?appid=1406&fileid=STK_1&rkey=S1&spec=0"
        val stickerOwnerPath = ownedPath(
            category = MediaCacheCategory.STICKERS,
            cacheKey = stickerOwnerKey,
            mimeType = "image/png",
            url = stickerOwnerUrl,
        )
        val stickerOwner = entry(
            cacheKey = stickerOwnerKey,
            roomId = 1001L,
            messageId = "srv-stk-1",
            category = MediaCacheCategory.STICKERS,
            localPath = stickerOwnerPath,
            mimeType = "image/png",
            sourceUrl = stickerOwnerUrl,
            sizeBytes = 12_345L,
            createdAt = 500L,
        )
        val stickerRepeatAlias = entry(
            cacheKey = "msg:-2002:srv-stk-2:ord_0",
            roomId = -2002L,
            messageId = "srv-stk-2",
            category = MediaCacheCategory.STICKERS,
            localPath = stickerOwnerPath,
            mimeType = "image/png",
            sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=STK_2&rkey=S2&spec=0",
            sizeBytes = 12_345L,
            createdAt = 600L,
        )

        val poisoned = MediaCacheKey.selectPoisonedAliasKeys(
            listOf(
                photoOwner,
                photoRepeatAlias,
                photoForwardUnknownSizeAlias,
                photoRotatedRkeyAlias,
                stickerOwner,
                stickerRepeatAlias,
            ),
        )
        assertTrue(poisoned.isEmpty(), "Expected legitimate owned aliases to be preserved, got: $poisoned")
    }
}
