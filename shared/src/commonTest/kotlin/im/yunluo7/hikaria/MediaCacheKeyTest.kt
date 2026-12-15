// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.model.MessageFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
}
