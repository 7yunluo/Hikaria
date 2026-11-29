// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.ui.dialogs.buildForwardGalleryUrls
import im.yunluo7.hikaria.ui.dialogs.normalizeForwardMessages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ForwardMessagesHelperTest {

    private fun msg(
        id: String,
        senderId: Long = 10001L,
        time: Long = 1_700_000_000_000L,
        files: List<MessageFile> = emptyList(),
    ) = Message(
        id = id,
        roomId = 0L,
        senderId = senderId,
        username = "User$senderId",
        content = "",
        timestamp = "12:00",
        time = time,
        files = files,
    )

    @Test
    fun normalizeForwardMessagesAssignsUniqueIdsForBlankAndDuplicateEntries() {
        val raw = listOf(
            msg(id = "", senderId = 1L, time = 100L),
            msg(id = "m1", senderId = 2L, time = 200L),
            msg(id = "m1", senderId = 3L, time = 300L),
            msg(id = "   ", senderId = 4L, time = 400L),
            msg(id = "m2", senderId = 5L, time = 500L),
        )

        val normalized = normalizeForwardMessages(raw, resId = "res-abc")
        assertEquals(raw.size, normalized.size)
        assertEquals("m1", normalized[1].id)
        assertEquals("m2", normalized[4].id)
        assertTrue(normalized.all { it.id.isNotBlank() })
        assertEquals(normalized.size, normalized.map { it.id }.distinct().size)
        assertNotEquals(normalized[1].id, normalized[2].id)
    }

    @Test
    fun normalizeForwardMessagesHandlesEmptyList() {
        assertTrue(normalizeForwardMessages(emptyList(), "res-empty").isEmpty())
    }

    @Test
    fun buildForwardGalleryUrlsCollectsAllImagesAcrossMessagesAndLocatesTarget() {
        val img1 = MessageFile(type = "image/jpeg", url = "https://example.com/1.jpg", fid = "f1", order = 0)
        val vid = MessageFile(type = "video/mp4", url = "https://example.com/v.mp4", fid = "v1")
        val blankImg = MessageFile(type = "image/png", url = "", fid = "blank")
        val img2 = MessageFile(type = "image/png", url = "https://example.com/2.png", fid = "f2", order = 0)
        val img3 = MessageFile(type = "image/webp", url = "https://example.com/3.webp", fid = "f3", order = 1)

        val m1 = msg(id = "m1", files = listOf(img1, vid))
        val m2 = msg(id = "m2", files = listOf(blankImg))
        val m3 = msg(id = "m3", files = listOf(img2, img3))
        val all = listOf(m1, m2, m3)

        val (urls, startIdx) = buildForwardGalleryUrls(all, targetMessage = m3, tappedFile = img3)
        assertEquals(
            listOf(
                "https://example.com/1.jpg",
                "https://example.com/2.png",
                "https://example.com/3.webp",
            ),
            urls,
        )
        assertEquals(2, startIdx)
    }

    @Test
    fun buildForwardGalleryUrlsFallsBackForMarkdownInlineImage() {
        val img1 = MessageFile(type = "image/jpeg", url = "https://example.com/1.jpg", fid = "f1")
        val m1 = msg(id = "m1", files = listOf(img1))
        val mdInline = MessageFile(type = "image/png", url = "https://example.com/md.png", name = "inline")

        val (urls, startIdx) = buildForwardGalleryUrls(listOf(m1), targetMessage = m1, tappedFile = mdInline)
        assertEquals(listOf("https://example.com/md.png"), urls)
        assertEquals(0, startIdx)
    }
}
