// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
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
        assertEquals(3L * 1024L * 1024L, limit)

        assertTrue(QqImageUrlPolicy.shouldAutoDownloadGifOriginal(null))
        assertTrue(QqImageUrlPolicy.shouldAutoDownloadGifOriginal(limit))
        assertFalse(QqImageUrlPolicy.shouldAutoDownloadGifOriginal(limit + 1L))
        assertFalse(QqImageUrlPolicy.exceedsAutoDownloadGifLimit(limit))
        assertTrue(QqImageUrlPolicy.exceedsAutoDownloadGifLimit(limit + 1L))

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
                category = MediaCacheCategory.STICKERS,
                mimeType = "image/gif",
                loadOriginalByDefault = true,
                fileSizeBytes = limit + 1L,
                maxAutoDownloadGifBytes = limit,
            ),
        )
    }
}
