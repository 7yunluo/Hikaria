// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.ReplyPreview
import im.yunluo7.hikaria.protocol.ReplyMediaKind
import im.yunluo7.hikaria.protocol.ReplyPreviewFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplyPreviewFormatterTest {

    @Test
    fun resolvesSingleMultiAndCaptionedImages() {
        val singleImg = ReplyPreviewFormatter.resolve(
            ReplyPreview(
                messageId = "m1",
                username = "灰灰nya",
                content = "",
                files = listOf(MessageFile(type = "image/jpeg", url = "https://example.com/1.jpg", width = 1080, height = 1920)),
            ),
        )
        assertEquals("灰灰nya", singleImg.username)
        assertEquals("图片", singleImg.text)
        assertEquals(ReplyMediaKind.IMAGE, singleImg.mediaKind)
        assertTrue(singleImg.hasThumbnail)
        assertFalse(singleImg.isStickerThumbnail)
        assertEquals("https://example.com/1.jpg", singleImg.thumbnailFile?.url)

        val multiImg = ReplyPreviewFormatter.resolve(
            ReplyPreview(
                messageId = "m2",
                username = "Alice",
                content = "",
                files = listOf(
                    MessageFile(type = "image/jpeg", url = "https://example.com/1.jpg"),
                    MessageFile(type = "image/png", url = "https://example.com/2.png"),
                    MessageFile(type = "image/webp", url = "https://example.com/3.webp", width = 1200, height = 900),
                ),
            ),
        )
        assertEquals("图片 ×3", multiImg.text)
        assertEquals(ReplyMediaKind.IMAGE, multiImg.mediaKind)
        assertEquals("https://example.com/1.jpg", multiImg.thumbnailFile?.url)

        val captioned = ReplyPreviewFormatter.resolve(
            ReplyPreview(
                messageId = "m3",
                username = "Alice",
                content = "第一行\n\t  第二行",
                files = listOf(MessageFile(type = "image/png", url = "https://example.com/cap.png")),
            ),
        )
        assertEquals("第一行 第二行", captioned.text)
        assertEquals(ReplyMediaKind.IMAGE, captioned.mediaKind)
        assertNotNull(captioned.thumbnailFile)
    }

    @Test
    fun resolvesStickerVideoAudioAndFiles() {
        val sticker = ReplyPreviewFormatter.resolve(
            ReplyPreview(
                messageId = "s1",
                username = "Bob",
                content = "",
                files = listOf(MessageFile(type = "image/gif", url = "https://example.com/s.gif", isFace = true)),
            ),
        )
        assertEquals("表情", sticker.text)
        assertEquals(ReplyMediaKind.STICKER, sticker.mediaKind)
        assertTrue(sticker.isStickerThumbnail)
        assertTrue(sticker.hasThumbnail)

        val video = ReplyPreviewFormatter.resolve(
            ReplyPreview(
                messageId = "v1",
                username = "Bob",
                content = "",
                files = listOf(MessageFile(type = "video/mp4", url = "https://example.com/v.mp4")),
            ),
        )
        assertEquals("视频", video.text)
        assertEquals(ReplyMediaKind.VIDEO, video.mediaKind)
        assertTrue(video.hasThumbnail)

        val audioWithDur = ReplyPreviewFormatter.resolve(
            ReplyPreview(
                messageId = "a1",
                username = "Bob",
                content = "",
                files = listOf(MessageFile(type = "audio/mp4", url = "https://example.com/a.m4a", durationSec = 12)),
            ),
        )
        assertEquals("语音 12″", audioWithDur.text)
        assertEquals(ReplyMediaKind.AUDIO, audioWithDur.mediaKind)

        val audioNoDur = ReplyPreviewFormatter.resolve(
            ReplyPreview(
                messageId = "a2",
                username = "Bob",
                content = "",
                files = listOf(MessageFile(type = "audio/mp3", url = "https://example.com/a.mp3")),
            ),
        )
        assertEquals("语音", audioNoDur.text)
        assertEquals(ReplyMediaKind.AUDIO, audioNoDur.mediaKind)

        val namedFile = ReplyPreviewFormatter.resolve(
            ReplyPreview(
                messageId = "f1",
                username = "Bob",
                content = "",
                files = listOf(MessageFile(type = "application/pdf", name = "spec.pdf")),
            ),
        )
        assertEquals("文件 · spec.pdf", namedFile.text)
        assertEquals(ReplyMediaKind.FILE, namedFile.mediaKind)

        val unnamedFile = ReplyPreviewFormatter.resolve(
            ReplyPreview(
                messageId = "f2",
                username = "Bob",
                content = "",
                files = listOf(MessageFile(type = "application/octet-stream")),
            ),
        )
        assertEquals("文件", unnamedFile.text)
        assertEquals(ReplyMediaKind.FILE, unnamedFile.mediaKind)
    }

    @Test
    fun resolvesForwardRichCardsFacesDeletedAndEmptyFallback() {
        val forward = ReplyPreviewFormatter.resolve(
            ReplyPreview(
                messageId = "fw1",
                username = "Alice",
                content = "[Forward: res-123]",
                code = """{"app":"com.tencent.multimsg","meta":{"detail":{"resid":"res-123","source":"群聊的聊天记录"}}}""",
            ),
        )
        assertEquals("[群聊的聊天记录]", forward.text)
        assertEquals(ReplyMediaKind.FORWARD, forward.mediaKind)
        assertTrue(forward.hasThumbnail)

        val jsonCardWithPreview = ReplyPreviewFormatter.resolve(
            ReplyPreview(
                messageId = "c1",
                username = "Alice",
                content = "",
                code = """{"app":"com.tencent.structmsg","meta":{"news":{"title":"Kotlin 文档","desc":"官方指南","preview":"https://example.com/cover.png"}}}""",
            ),
        )
        assertEquals(ReplyMediaKind.CARD, jsonCardWithPreview.mediaKind)
        assertEquals("https://example.com/cover.png", jsonCardWithPreview.thumbnailUrl)
        assertTrue(jsonCardWithPreview.text.contains("Kotlin 文档"))

        val xmlCardWithoutPreview = ReplyPreviewFormatter.resolve(
            ReplyPreview(
                messageId = "c2",
                username = "Alice",
                content = "",
                code = """<msg><item><title>XML 卡片</title></item></msg>""",
            ),
        )
        assertEquals(ReplyMediaKind.CARD, xmlCardWithoutPreview.mediaKind)
        assertNull(xmlCardWithoutPreview.thumbnailUrl)
        assertTrue(xmlCardWithoutPreview.text.contains("XML 卡片"))

        val face = ReplyPreviewFormatter.resolve(
            ReplyPreview(
                messageId = "fc1",
                username = "Alice",
                content = "[Face: 14]",
            ),
        )
        assertEquals(ReplyMediaKind.FACE, face.mediaKind)
        assertEquals("file:///android_asset/faces/014.webp", face.thumbnailUrl)
        assertTrue(face.isStickerThumbnail)
        assertEquals("[微笑]", face.text)

        val superEmoji = ReplyPreviewFormatter.resolve(
            ReplyPreview(
                messageId = "fc2",
                username = "Alice",
                content = "[QLottie: 1,14]",
            ),
        )
        assertEquals(ReplyMediaKind.FACE, superEmoji.mediaKind)
        assertEquals("file:///android_asset/faces/014.webp", superEmoji.thumbnailUrl)
        assertEquals("[微笑]", superEmoji.text)

        val deleted = ReplyPreviewFormatter.resolve(
            ReplyPreview(
                messageId = "d1",
                username = "Alice",
                content = "原本的文字",
                files = listOf(MessageFile(type = "image/jpeg", url = "https://example.com/a.jpg")),
                deleted = true,
            ),
        )
        assertEquals("原消息已撤回", deleted.text)
        assertEquals(ReplyMediaKind.NONE, deleted.mediaKind)
        assertFalse(deleted.hasThumbnail)

        val empty = ReplyPreviewFormatter.resolve(
            ReplyPreview(
                messageId = "e1",
                username = "  ",
                content = " \n\t ",
                senderId = null,
            ),
        )
        assertEquals("未知用户", empty.username)
        assertEquals("[消息]", empty.text)
        assertEquals(ReplyMediaKind.NONE, empty.mediaKind)
    }

    @Test
    fun enrichRecoversMissingFieldsAndDeletedStateFromOriginalMessage() {
        val sparse = ReplyPreview(
            messageId = "orig-1",
            username = "",
            content = "",
            senderId = null,
        )
        val original = Message(
            id = "orig-1",
            roomId = -100L,
            senderId = 123456L,
            username = "七七",
            content = "",
            timestamp = "17:17",
            time = 1000L,
            files = listOf(MessageFile(type = "image/jpeg", url = "https://example.com/orig.jpg")),
            code = """{"app":"test"}""",
        )
        val enriched = ReplyPreviewFormatter.enrich(sparse, original)
        assertEquals("七七", enriched.username)
        assertEquals(123456L, enriched.senderId)
        assertEquals(1, enriched.files.size)
        assertEquals("https://example.com/orig.jpg", enriched.files[0].url)
        assertEquals("""{"app":"test"}""", enriched.code)
        assertFalse(enriched.deleted)

        val resolved = ReplyPreviewFormatter.resolve(enriched)
        assertEquals("七七", resolved.username)
        assertEquals("图片", resolved.text)
        assertEquals(ReplyMediaKind.IMAGE, resolved.mediaKind)

        val deletedEnriched = ReplyPreviewFormatter.enrich(
            enriched,
            original.copy(deleted = true),
        )
        assertTrue(deletedEnriched.deleted)
        assertTrue(deletedEnriched.files.isEmpty())
        assertNull(deletedEnriched.code)
        assertEquals("原消息已撤回", ReplyPreviewFormatter.resolve(deletedEnriched).text)
    }

    @Test
    fun filtersRedundantCardImagesSoReplyResolvesToCard() {
        val reply = ReplyPreview(
            messageId = "card-with-redundant-img",
            username = "Alice",
            content = "[QQ小程序] 哔哩哔哩",
            files = listOf(
                MessageFile(type = "image/jpeg", url = "https://i0.hdslb.com/cover.jpg"),
                MessageFile(type = "image/png", url = "https://i0.hdslb.com/icon.png"),
            ),
            code = """{"app":"com.tencent.miniapp_01","meta":{"detail_1":{"title":"哔哩哔哩","desc":"内核解析","icon":"https://i0.hdslb.com/icon.png","preview":"https://i0.hdslb.com/cover.jpg"}}}""",
        )
        val resolved = ReplyPreviewFormatter.resolve(reply)
        assertEquals(ReplyMediaKind.CARD, resolved.mediaKind)
        assertEquals("https://i0.hdslb.com/cover.jpg", resolved.thumbnailUrl)
        assertEquals("[哔哩哔哩] 内核解析", resolved.text)
    }
}
