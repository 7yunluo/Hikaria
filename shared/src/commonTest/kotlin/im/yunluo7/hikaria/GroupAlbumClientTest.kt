// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.protocol.GroupAlbumClient
import im.yunluo7.hikaria.protocol.GroupWebApiException
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test
    fun parsePhotoListExtractsPhotourlMapRetZeroAndStringUploadTime() {
        val raw = """
            {
              "ret": 0,
              "data": {
                "totalInAlbum": 2,
                "attach_info": "start_count=1",
                "photolist": [
                  {
                    "sloc": "sloc-photo-1",
                    "name": "campus.jpg",
                    "uploadtime": "2025-05-01 12:30:00",
                    "uploadnick": "摄影委员",
                    "photourl": {
                      "0": { "url": "http://photogz.photo.store.qq.com/orig.jpg&amp;ek=1", "width": 0, "height": 0 },
                      "1": { "url": "https://photogz.photo.store.qq.com/small200.jpg", "width": 200, "height": 200 },
                      "5": { "url": "https://photogz.photo.store.qq.com/large1600.jpg", "width": 1600, "height": 1200 },
                      "11": { "url": "//photogz.photo.store.qq.com/thumb400.jpg", "width": 400, "height": 300 }
                    },
                    "videodata": {
                      "videostatus": 2,
                      "actionurl": "http://group.video.store.qq.com/clip.mp4"
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val result = GroupAlbumClient.parsePhotoListResponse(raw, start = 0, num = 36)
        assertTrue(result.isSuccess)
        val page = result.getOrThrow()
        assertEquals(2, page.total)
        assertTrue(page.hasMore)
        assertEquals(1, page.nextStart)
        assertEquals(1, page.items.size)

        val photo = page.items.first()
        assertEquals("sloc-photo-1", photo.id)
        assertEquals("https://photogz.photo.store.qq.com/orig.jpg&ek=1", photo.originalUrl)
        assertEquals("https://photogz.photo.store.qq.com/thumb400.jpg", photo.previewUrl)
        assertEquals(1600, photo.width)
        assertEquals(1200, photo.height)
        assertTrue(photo.uploadTimeSec > 0L)
        assertEquals("摄影委员", photo.uploaderName)
        assertTrue(photo.isVideo)
        assertEquals("https://group.video.store.qq.com/clip.mp4", photo.videoUrl)
    }

    @Test
    fun parsePhotoListPicksLargestVariantWhenZeroKeyMissing() {
        val raw = """
            {
              "code": 0,
              "data": {
                "photolist": [
                  {
                    "sloc": "sloc-no-zero",
                    "photourl": {
                      "1": { "url": "https://a.photo.store.qq.com/s.jpg", "width": 200, "height": 200, "enlarge_rate": 1 },
                      "5": { "url": "https://a.photo.store.qq.com/l.jpg", "width": 1600, "height": 900, "enlarge_rate": 2 }
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val result = GroupAlbumClient.parsePhotoListResponse(raw, start = 0, num = 36)
        assertTrue(result.isSuccess)
        val photo = result.getOrThrow().items.first()
        assertEquals("https://a.photo.store.qq.com/l.jpg", photo.originalUrl)
        assertEquals("https://a.photo.store.qq.com/l.jpg", photo.previewUrl)
    }

    @Test
    fun parseAlbumListHandlesDataAlbumPhotocntAndCoverVariants() {
        val raw = """
            {
              "code": 0,
              "data": {
                "album": [
                  {
                    "albumid": "alb-str",
                    "title": "字符串封面",
                    "photocnt": 7,
                    "cover": "//p.qpic.cn/cover_str.jpg?a=1&amp;b=2"
                  },
                  {
                    "id": "alb-map",
                    "name": "Map封面",
                    "photocnt": 3,
                    "cover": {
                      "photourl": {
                        "0": { "url": "http://phototj.photo.store.qq.com/orig.jpg", "width": 0, "height": 0 },
                        "11": { "url": "http://phototj.photo.store.qq.com/pre400.jpg", "width": 400, "height": 300 }
                      }
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val result = GroupAlbumClient.parseAlbumListResponse(raw, start = 0, num = 40)
        assertTrue(result.isSuccess)
        val items = result.getOrThrow().items
        assertEquals(2, items.size)
        assertEquals("alb-str", items[0].id)
        assertEquals(7, items[0].photoCount)
        assertEquals("https://p.qpic.cn/cover_str.jpg?a=1&b=2", items[0].coverUrl)
        assertEquals("alb-map", items[1].id)
        assertEquals(3, items[1].photoCount)
        assertEquals("https://phototj.photo.store.qq.com/pre400.jpg", items[1].coverUrl)
    }

    @Test
    fun qzoneImagePolicyResolvesRefererAndHttpFallback() {
        val qzoneReferer = "https://h5.qzone.qq.com/"
        assertEquals(qzoneReferer, QqImageUrlPolicy.resolveImageReferer("https://photogz.photo.store.qq.com/abc.jpg"))
        assertEquals(qzoneReferer, QqImageUrlPolicy.resolveImageReferer("https://group.store.qq.com/qun?/abc"))
        assertEquals(qzoneReferer, QqImageUrlPolicy.resolveImageReferer("https://b.photo.qzone.qq.com/pre1"))
        assertEquals(qzoneReferer, QqImageUrlPolicy.resolveImageReferer("https://a1.qpic.cn/psc?/V5abc/123"))

        assertNull(QqImageUrlPolicy.resolveImageReferer("https://gchat.qpic.cn/gchatpic_new/123/456/0"))
        assertNull(QqImageUrlPolicy.resolveImageReferer("https://multimedia.nt.qq.com.cn/download?appid=1407"))
        assertNull(QqImageUrlPolicy.resolveImageReferer("https://example.com/image.png"))

        assertEquals(
            "http://b.photo.qzone.qq.com/pre1",
            QqImageUrlPolicy.toHttpFallbackOnSslError("https://b.photo.qzone.qq.com/pre1"),
        )
        assertEquals(
            "http://photogz.photo.store.qq.com/abc.jpg",
            QqImageUrlPolicy.toHttpFallbackOnSslError("https://photogz.photo.store.qq.com/abc.jpg"),
        )
        assertEquals(
            "http://a1.qpic.cn/psc?/123",
            QqImageUrlPolicy.toHttpFallbackOnSslError("https://a1.qpic.cn/psc?/123"),
        )
        assertNull(QqImageUrlPolicy.toHttpFallbackOnSslError("http://b.photo.qzone.qq.com/pre1"))
        assertNull(QqImageUrlPolicy.toHttpFallbackOnSslError("https://example.com/a.jpg"))
    }
}
