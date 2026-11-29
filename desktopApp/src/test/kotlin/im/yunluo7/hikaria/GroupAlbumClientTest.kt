// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.protocol.GroupAlbumClient
import im.yunluo7.hikaria.protocol.GroupWebApiException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupAlbumClientTest {

    @Test
    fun computeGtkFromCookiesUsesFullPskeyBeforeSkey() {
        val cookies = "uin=o01234567; skey=@ShortSkey; p_skey=AbCdEfGhIjKlMnOpQrSt"
        var expected = 5381
        for (c in "AbCdEfGhIjKlMnOpQrSt") {
            expected += (expected shl 5) + c.code
        }
        assertEquals((expected and 0x7fffffff).toLong(), GroupAlbumClient.computeGtkFromCookies(cookies))

        val skeyOnly = "uin=o123; skey=@OnlySkey"
        var expectedSkey = 5381
        for (c in "@OnlySkey") {
            expectedSkey += (expectedSkey shl 5) + c.code
        }
        assertEquals((expectedSkey and 0x7fffffff).toLong(), GroupAlbumClient.computeGtkFromCookies(skeyOnly))
    }

    @Test
    fun extractUinFromCookiesStripsPrefix() {
        assertEquals(1234567L, GroupAlbumClient.extractUinFromCookies("uin=o001234567; p_skey=abc"))
        assertEquals(98765L, GroupAlbumClient.extractUinFromCookies("p_uin=o98765"))
        assertEquals(42L, GroupAlbumClient.extractUinFromCookies("skey=abc", fallbackUin = 42L))
    }

    @Test
    fun parseAlbumListUnwrapsJsonpAndParsesFields() {
        val raw = """
            _Callback({
              "code": 0,
              "data": {
                "total": 2,
                "haveMore": 1,
                "albumList": [
                  {
                    "id": "album-uuid-1",
                    "name": "活动照片&amp;留念",
                    "desc": "2026年合照",
                    "picNum": 18,
                    "createTime": 1700000000,
                    "modifyTime": 1700001000,
                    "createuin": 10001,
                    "createnickname": "群主",
                    "cover": { "url": "http://p.qpic.cn/cover1.jpg" }
                  }
                ]
              }
            });
        """.trimIndent()

        val result = GroupAlbumClient.parseAlbumListResponse(raw, start = 0, num = 40)
        assertTrue(result.isSuccess)
        val page = result.getOrThrow()
        assertTrue(page.hasMore)
        assertEquals(1, page.nextStart)
        assertEquals(1, page.items.size)
        val album = page.items.first()
        assertEquals("album-uuid-1", album.id)
        assertEquals("活动照片&留念", album.name)
        assertEquals(18, album.photoCount)
        assertEquals("https://p.qpic.cn/cover1.jpg", album.coverUrl)
    }

    @Test
    fun parsePhotoListHandlesImagesVideosAndAuthErrors() {
        val raw = """
            {
              "code": 0,
              "data": {
                "total": 2,
                "haveMore": 0,
                "attach_info": "cursor_1",
                "photoList": [
                  {
                    "lloc": "lloc-1",
                    "sloc": "sloc-1",
                    "name": "photo1.jpg",
                    "pre": "http://b.photo.qzone.qq.com/pre1",
                    "raw": "http://b.photo.qzone.qq.com/raw1",
                    "width": 1920,
                    "height": 1080,
                    "uploadTime": 1700005000,
                    "uploader": { "uin": 888, "name": "Uploader" }
                  },
                  {
                    "lloc": "lloc-2",
                    "pre": "http://b.photo.qzone.qq.com/vcover",
                    "is_video": 1,
                    "video_info": { "video_url": "http://v.qq.com/video.mp4" }
                  }
                ]
              }
            }
        """.trimIndent()

        val result = GroupAlbumClient.parsePhotoListResponse(raw, start = 0, num = 60)
        assertTrue(result.isSuccess)
        val page = result.getOrThrow()
        assertFalse(page.hasMore)
        assertEquals("cursor_1", page.attachInfo)
        assertEquals(2, page.items.size)
        assertEquals("https://b.photo.qzone.qq.com/raw1", page.items[0].originalUrl)
        assertEquals("Uploader", page.items[0].uploaderName)
        assertTrue(page.items[1].isVideo)
        assertEquals("https://v.qq.com/video.mp4", page.items[1].videoUrl)

        val authFail = GroupAlbumClient.parseAlbumListResponse("""{"code": -3000, "message": "not login"}""", 0, 20)
        assertTrue(authFail.isFailure)
        assertTrue((authFail.exceptionOrNull() as GroupWebApiException).isAuthError)
    }
}
