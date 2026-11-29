// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.ui.screens.buildForwardGalleryItems
import im.yunluo7.hikaria.ui.screens.normalizeForwardMessages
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
    fun buildForwardGalleryItemsGroupsPhotosAndStickersAcrossMessages() {
        val photo1 = MessageFile(type = "image/jpeg", url = "https://example.com/p1.jpg", fid = "p1", order = 0)
        val sticker1 = MessageFile(type = "image/gif", url = "https://example.com/s1.gif", fid = "s1", isFace = true)
        val blankImg = MessageFile(type = "image/png", url = "", fid = "blank")
        val photo2 = MessageFile(type = "image/png", url = "https://example.com/p2.png", fid = "p2", order = 0)
        val photo3 = MessageFile(type = "image/webp", url = "https://example.com/p3.webp", fid = "p3", order = 1)

        val m1 = msg(id = "m1", files = listOf(photo1, sticker1))
        val m2 = msg(id = "m2", files = listOf(blankImg))
        val m3 = msg(id = "m3", files = listOf(photo2, photo3))
        val all = listOf(m1, m2, m3)

        val (photoItems, photoIdx) = buildForwardGalleryItems(
            messages = all,
            targetMessage = m3,
            tappedFile = photo3,
            isSticker = false,
        )
        assertEquals(
            listOf(
                "https://example.com/p1.jpg",
                "https://example.com/p2.png",
                "https://example.com/p3.webp",
            ),
            photoItems.map { it.file.url },
        )
        assertEquals(2, photoIdx)

        val (stickerItems, stickerIdx) = buildForwardGalleryItems(
            messages = all,
            targetMessage = m1,
            tappedFile = sticker1,
            isSticker = true,
        )
        assertEquals(listOf("https://example.com/s1.gif"), stickerItems.map { it.file.url })
        assertEquals(0, stickerIdx)
    }

    @Test
    fun buildForwardGalleryItemsFallsBackForMarkdownInlineImage() {
        val photo1 = MessageFile(type = "image/jpeg", url = "https://example.com/p1.jpg", fid = "p1")
        val m1 = msg(id = "m1", files = listOf(photo1))
        val mdInline = MessageFile(type = "image/png", url = "https://example.com/md.png", name = "inline")

        val (items, idx) = buildForwardGalleryItems(
            messages = listOf(m1),
            targetMessage = m1,
            tappedFile = mdInline,
            isSticker = false,
        )
        assertEquals(listOf("https://example.com/md.png"), items.map { it.file.url })
        assertEquals(0, idx)
    }
}
