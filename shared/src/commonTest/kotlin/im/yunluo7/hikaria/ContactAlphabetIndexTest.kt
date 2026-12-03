// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.ContactAlphabetDirectory
import im.yunluo7.hikaria.data.ContactAlphabetIndex
import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.ui.components.resolveIndexSlotFromOffset
import im.yunluo7.hikaria.ui.components.resolveVisibleIndexLetters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactAlphabetIndexTest {

    @Test
    fun sortsEnglishCaseInsensitivelyFromAToZ() {
        val input = listOf(
            ContactItem(id = 1L, name = "zoe"),
            ContactItem(id = 2L, name = "Alice"),
            ContactItem(id = 3L, name = "bob"),
            ContactItem(id = 4L, name = "Charlie"),
            ContactItem(id = 5L, name = "aaron"),
        )
        val sorted = ContactAlphabetIndex.sortContacts(input)
        assertEquals(listOf("aaron", "Alice", "bob", "Charlie", "zoe"), sorted.map { it.name })
    }

    @Test
    fun sortsSimplifiedChineseByPinyin() {
        val names = listOf("赵云", "李雷", "阿明", "张伟", "白露", "林澈", "王芳", "陈晨", "孙悟空")
        val contacts = names.mapIndexed { idx, name -> ContactItem(id = idx + 1L, name = name) }
        val sorted = ContactAlphabetIndex.sortContacts(contacts)
        assertEquals(
            listOf("阿明", "白露", "陈晨", "李雷", "林澈", "孙悟空", "王芳", "张伟", "赵云"),
            sorted.map { it.name },
        )
        assertEquals(
            listOf("A", "B", "C", "L", "S", "W", "Z"),
            ContactAlphabetIndex.buildDirectory(contacts, isGroup = false).sections.map { it.letter },
        )
    }

    @Test
    fun sortsTraditionalChineseByPinyin() {
        val contacts = listOf(
            ContactItem(id = 1L, name = "黃小明"),
            ContactItem(id = 2L, name = "張三"),
            ContactItem(id = 3L, name = "陳大文"),
            ContactItem(id = 4L, name = "葉問"),
            ContactItem(id = 5L, name = "劉德華"),
        )
        val sorted = ContactAlphabetIndex.sortContacts(contacts)
        assertEquals(listOf("陳大文", "黃小明", "劉德華", "葉問", "張三"), sorted.map { it.name })
        assertEquals(
            listOf("C", "H", "L", "Y", "Z"),
            ContactAlphabetIndex.buildDirectory(contacts, isGroup = false).sections.map { it.letter },
        )
        assertEquals("G", ContactAlphabetIndex.sectionLetterFor("给力"))
        assertEquals("Z", ContactAlphabetIndex.sectionLetterFor("这里"))
        assertEquals("N", ContactAlphabetIndex.sectionLetterFor("那里"))
        assertEquals("C", ContactAlphabetIndex.sectionLetterFor("长风"))
        assertEquals("Z", ContactAlphabetIndex.sectionLetterFor("曾明"))
        assertEquals("changfeng", ContactAlphabetIndex.computeSortKey("长风").compactPinyin)
        assertEquals("zengming", ContactAlphabetIndex.computeSortKey("曾明").compactPinyin)
    }

    @Test
    fun interleavesChineseAndEnglishWithinSameLetterSyllableBySyllable() {
        val contacts = listOf(
            ContactItem(id = 1L, name = "安娜"),
            ContactItem(id = 2L, name = "Alice"),
            ContactItem(id = 3L, name = "阿明"),
            ContactItem(id = 4L, name = "Aaron"),
        )
        val sorted = ContactAlphabetIndex.sortContacts(contacts)
        assertEquals(listOf("阿明", "Aaron", "Alice", "安娜"), sorted.map { it.name })
    }

    @Test
    fun normalizesFullwidthAndAccentedLatinCharacters() {
        val contacts = listOf(
            ContactItem(id = 1L, name = "über"),
            ContactItem(id = 2L, name = "Éclair"),
            ContactItem(id = 3L, name = "Ａlpha"),
        )
        assertEquals("A", ContactAlphabetIndex.sectionLetterFor("Ａlpha"))
        assertEquals("E", ContactAlphabetIndex.sectionLetterFor("Éclair"))
        assertEquals("U", ContactAlphabetIndex.sectionLetterFor("über"))
        val sorted = ContactAlphabetIndex.sortContacts(contacts)
        assertEquals(listOf("Ａlpha", "Éclair", "über"), sorted.map { it.name })
    }

    @Test
    fun placesNonLettersInHashBucketAfterZAndTrimsLeadingIgnoredChars() {
        val contacts = listOf(
            ContactItem(id = 1L, name = "😀开心"),
            ContactItem(id = 2L, name = "123群"),
            ContactItem(id = 3L, name = "  \u200B阿哲"),
            ContactItem(id = 4L, name = "#置顶"),
            ContactItem(id = 5L, name = ""),
            ContactItem(id = 6L, name = "Zebra"),
        )
        val directory = ContactAlphabetIndex.buildDirectory(contacts, isGroup = false)
        assertEquals(listOf("A", "Z", "#"), directory.sections.map { it.letter })
        assertEquals(listOf("  \u200B阿哲"), directory.sections[0].contacts.map { it.name })
        assertEquals(listOf("Zebra"), directory.sections[1].contacts.map { it.name })
        assertEquals(4, directory.sections[2].contacts.size)
    }

    @Test
    fun breaksIdenticalNameTiesDeterministicallyById() {
        val contacts = listOf(
            ContactItem(id = 300L, name = "同名"),
            ContactItem(id = 100L, name = "同名"),
            ContactItem(id = 200L, name = "同名"),
        )
        val sorted = ContactAlphabetIndex.sortContacts(contacts)
        assertEquals(listOf(100L, 200L, 300L), sorted.map { it.id })
    }

    @Test
    fun matchesFullPinyinInitialsRemarkSignatureAndId() {
        val friend = ContactItem(
            id = 104857601L,
            name = "林澈",
            remark = "老林",
            signature = "昵称: 真实昵称",
        )
        assertTrue(ContactAlphabetIndex.matchesQuery(friend, "linche"))
        assertTrue(ContactAlphabetIndex.matchesQuery(friend, "lc"))
        assertTrue(ContactAlphabetIndex.matchesQuery(friend, "老林"))
        assertTrue(ContactAlphabetIndex.matchesQuery(friend, "laolin"))
        assertTrue(ContactAlphabetIndex.matchesQuery(friend, "ll"))
        assertTrue(ContactAlphabetIndex.matchesQuery(friend, "10485"))
        assertTrue(ContactAlphabetIndex.matchesQuery(friend, "zsnc"))
        assertFalse(ContactAlphabetIndex.matchesQuery(friend, "zhangsan"))

        val directory = ContactAlphabetIndex.buildDirectory(
            contacts = listOf(
                friend,
                ContactItem(id = 20001L, name = "张三"),
                ContactItem(id = -98241L, name = "开发群", isGroup = true),
            ),
            isGroup = false,
            query = "lc",
        )
        assertEquals(1, directory.totalCount)
        assertEquals(listOf(friend.id), directory.sections.single().contacts.map { it.id })
    }

    @Test
    fun directoryResolvesSectionIndicesActiveLetterAndJumpTargets() {
        val contacts = listOf(
            ContactItem(id = 1L, name = "Alice"),
            ContactItem(id = 2L, name = "Amy"),
            ContactItem(id = 3L, name = "Bob"),
            ContactItem(id = 4L, name = "David"),
            ContactItem(id = 5L, name = "123"),
        )
        val directory = ContactAlphabetIndex.buildDirectory(contacts, isGroup = false)

        // Header offset = 3 (e.g. search + segment + requests card)
        // A: header@3, Alice@4, Amy@5 (next=6)
        // B: header@6, Bob@7 (next=8)
        // D: header@8, David@9 (next=10)
        // #: header@10, 123@11
        val indexMap = directory.buildSectionItemIndexMap(headerOffset = 3)
        assertEquals(mapOf("A" to 3, "B" to 6, "D" to 8, "#" to 10), indexMap)

        assertEquals("A", directory.resolveActiveLetter(0, headerOffset = 3))
        assertEquals("A", directory.resolveActiveLetter(3, headerOffset = 3))
        assertEquals("A", directory.resolveActiveLetter(5, headerOffset = 3))
        assertEquals("B", directory.resolveActiveLetter(6, headerOffset = 3))
        assertEquals("D", directory.resolveActiveLetter(9, headerOffset = 3))
        assertEquals("#", directory.resolveActiveLetter(10, headerOffset = 3))
        assertEquals("#", directory.resolveActiveLetter(99, headerOffset = 3))

        assertEquals("B", directory.resolveJumpTargetLetter("B"))
        assertEquals("B", directory.resolveJumpTargetLetter("C"))
        assertEquals("D", directory.resolveJumpTargetLetter("Z"))
        assertEquals("#", directory.resolveJumpTargetLetter("#"))

        val noADirectory = ContactAlphabetIndex.buildDirectory(
            contacts = listOf(ContactItem(id = 10L, name = "Charlie"), ContactItem(id = 11L, name = "Mike")),
            isGroup = false,
        )
        assertEquals("C", noADirectory.resolveJumpTargetLetter("A"))
        assertEquals("C", noADirectory.resolveJumpTargetLetter("D"))
        assertEquals("M", noADirectory.resolveJumpTargetLetter("Z"))

        assertNull(ContactAlphabetDirectory.EMPTY.resolveActiveLetter(0))
        assertNull(ContactAlphabetDirectory.EMPTY.resolveJumpTargetLetter("A"))
    }

    @Test
    fun indexBarHelpersMapOffsetsAndAdaptToTightHeights() {
        assertEquals(-1, resolveIndexSlotFromOffset(10f, 0f, 27))
        assertEquals(-1, resolveIndexSlotFromOffset(10f, 100f, 0))
        assertEquals(0, resolveIndexSlotFromOffset(-5f, 270f, 27))
        assertEquals(0, resolveIndexSlotFromOffset(0f, 270f, 27))
        assertEquals(13, resolveIndexSlotFromOffset(135f, 270f, 27))
        assertEquals(26, resolveIndexSlotFromOffset(300f, 270f, 27))

        val available = setOf("A", "L", "Z", "#")
        val full = resolveVisibleIndexLetters(
            allLetters = ContactAlphabetIndex.ALL_LETTERS,
            availableLetters = available,
            maxHeightPx = 400f,
            minSlotHeightPx = 11f,
        )
        assertEquals(27, full.size)

        val compact = resolveVisibleIndexLetters(
            allLetters = ContactAlphabetIndex.ALL_LETTERS,
            availableLetters = available,
            maxHeightPx = 180f,
            minSlotHeightPx = 11f,
        )
        assertEquals(listOf("A", "L", "Z", "#"), compact)
    }
}
