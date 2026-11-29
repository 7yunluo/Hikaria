// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.protocol.QqReactionCatalog
import im.yunluo7.hikaria.protocol.ReactionChoice
import im.yunluo7.hikaria.protocol.ReactionPickerCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QqReactionCatalogTest {

    @Test
    fun catalogsCoverAllAvailableQqFacesSuperEmojisAndOfficialUnicodeEmojis() {
        val qqIds = QqReactionCatalog.qqFaceChoices.mapNotNull { it.faceId }.toSet()
        assertEquals(QqFaceCatalog.availableAssetIds, qqIds)

        val superIds = QqReactionCatalog.superEmojiChoices.mapNotNull { it.faceId }.toSet()
        assertEquals(QqFaceCatalog.superEmojiIds.toSet(), superIds)
        assertTrue(superIds.isNotEmpty())
        assertTrue(QqFaceCatalog.availableAssetIds.containsAll(superIds))

        assertEquals(71, QqReactionCatalog.unicodeReactionCodePoints.size)
        assertEquals(71, QqReactionCatalog.unicodeChoices.size)
        assertTrue(QqReactionCatalog.unicodeChoices.all { it.type == 2 && !it.unicodeEmoji.isNullOrBlank() })
    }

    @Test
    fun recordRecentKeyDeduplicatesMovesToFrontAndCapsAtMax() {
        var recent = emptyList<String>()
        for (i in 1..60) {
            recent = QqReactionCatalog.recordRecentKey(recent, id = i.toString(), type = 1, maxCount = 48)
        }
        assertEquals(48, recent.size)
        assertEquals("1:60", recent.first())
        assertEquals("1:13", recent.last())

        // Re-using an older reaction moves it to index 0 without creating duplicates
        recent = QqReactionCatalog.recordRecentKey(recent, id = "020", type = 1, maxCount = 48)
        assertEquals(48, recent.size)
        assertEquals("1:20", recent.first())
        assertEquals(1, recent.count { it == "1:20" })
    }

    @Test
    fun quickChoicesPrioritizeRecentIncludingSuperEmojisAndFillDefaults() {
        val superFaceId = QqFaceCatalog.superEmojiIds.first()
        val recent = listOf("1:$superFaceId", "2:128525", "1:999999", "invalid")
        val quick = QqReactionCatalog.quickChoices(recent)

        assertEquals(QqReactionCatalog.QUICK_BAR_LIMIT, quick.size)
        assertEquals(ReactionChoice(superFaceId.toString(), 1), quick[0])
        assertEquals(ReactionChoice("128525", 2), quick[1])
        assertEquals(quick.map { it.key }.distinct().size, quick.size)
        assertFalse(quick.any { it.id == "999999" })
    }

    @Test
    fun choicesForCategoryPlaceRecentAtFrontWithoutDuplicates() {
        val superFaceId = QqFaceCatalog.superEmojiIds.last()
        val recent = listOf("2:128557", "1:$superFaceId", "1:14")

        val all = QqReactionCatalog.choicesForCategory(ReactionPickerCategory.ALL, recent)
        assertEquals("2:128557", all[0].key)
        assertEquals("1:$superFaceId", all[1].key)
        assertEquals("1:14", all[2].key)
        assertEquals(all.size, all.map { it.key }.distinct().size)
        assertEquals(QqFaceCatalog.availableAssetIds.size + 71, all.size)

        val superOnly = QqReactionCatalog.choicesForCategory(ReactionPickerCategory.SUPER, recent)
        assertEquals("1:$superFaceId", superOnly.first().key)
        assertTrue(superOnly.all { it.isSuperEmoji })

        val qqOnly = QqReactionCatalog.choicesForCategory(ReactionPickerCategory.QQ_FACE, recent)
        assertEquals("1:$superFaceId", qqOnly[0].key)
        assertEquals("1:14", qqOnly[1].key)
        assertTrue(qqOnly.all { it.type == 1 })

        val emojiOnly = QqReactionCatalog.choicesForCategory(ReactionPickerCategory.EMOJI, recent)
        assertEquals("2:128557", emojiOnly.first().key)
        assertTrue(emojiOnly.all { it.type == 2 })

        assertNull(QqReactionCatalog.parseKey("1:notanumber"))
        assertNull(QqReactionCatalog.parseKey("3:76"))
    }
}
