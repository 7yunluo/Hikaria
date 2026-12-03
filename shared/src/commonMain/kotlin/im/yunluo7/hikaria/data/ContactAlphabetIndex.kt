// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
import com.github.promeg.pinyinhelper.Pinyin
import im.yunluo7.hikaria.model.ContactItem
import java.text.Normalizer
import kotlin.math.abs

@Immutable
data class ContactAlphabetSection(
    val letter: String,
    val contacts: List<ContactItem>,
)

@Immutable
data class ContactAlphabetDirectory(
    val sections: List<ContactAlphabetSection>,
    val totalCount: Int,
    val availableLetters: Set<String>,
) {
    fun buildSectionItemIndexMap(headerOffset: Int = 0): Map<String, Int> {
        if (sections.isEmpty()) return emptyMap()
        val map = LinkedHashMap<String, Int>(sections.size)
        var cursor = headerOffset.coerceAtLeast(0)
        for (section in sections) {
            map[section.letter] = cursor
            cursor += 1 + section.contacts.size
        }
        return map
    }

    fun resolveActiveLetter(firstVisibleItemIndex: Int, headerOffset: Int = 0): String? {
        if (sections.isEmpty()) return null
        val offset = headerOffset.coerceAtLeast(0)
        if (firstVisibleItemIndex <= offset) return sections.first().letter
        var cursor = offset
        for (section in sections) {
            val sectionEnd = cursor + 1 + section.contacts.size
            if (firstVisibleItemIndex < sectionEnd) {
                return section.letter
            }
            cursor = sectionEnd
        }
        return sections.last().letter
    }

    fun resolveJumpTargetLetter(letter: String): String? {
        if (sections.isEmpty()) return null
        if (letter in availableLetters) return letter
        val targetRank = ContactAlphabetIndex.rankOfLetter(letter)
        var preceding: String? = null
        for (section in sections) {
            val rank = ContactAlphabetIndex.rankOfLetter(section.letter)
            if (rank <= targetRank) {
                preceding = section.letter
            } else {
                break
            }
        }
        return preceding ?: sections.first().letter
    }

    companion object {
        val EMPTY = ContactAlphabetDirectory(
            sections = emptyList(),
            totalCount = 0,
            availableLetters = emptySet(),
        )
    }
}

object ContactAlphabetIndex {
    const val OTHER_SECTION: String = "#"
    private const val OTHER_RANK: Int = 26
    private const val NICKNAME_PREFIX: String = "昵称: "

    private val HAN_PINYIN_OVERRIDES: Map<Char, String> = mapOf(
        '葉' to "ye",
        '给' to "gei",
        '这' to "zhe",
        '那' to "na",
        '长' to "chang",
        '曾' to "zeng",
    )

    val ALL_LETTERS: List<String> = ('A'..'Z').map { it.toString() } + OTHER_SECTION

    data class SortKey(
        val letter: String,
        val letterRank: Int,
        val primaryKey: String,
        val compactPinyin: String,
        val initials: String,
    )

    internal fun rankOfLetter(letter: String): Int =
        if (letter.length == 1 && letter[0] in 'A'..'Z') {
            letter[0] - 'A'
        } else {
            OTHER_RANK
        }

    fun computeSortKey(rawName: String): SortKey {
        val trimmed = stripLeadingIgnoredChars(rawName)
        if (trimmed.isEmpty()) {
            return SortKey(
                letter = OTHER_SECTION,
                letterRank = OTHER_RANK,
                primaryKey = "",
                compactPinyin = "",
                initials = "",
            )
        }

        val primaryBuilder = StringBuilder(trimmed.length * 3)
        val compactBuilder = StringBuilder(trimmed.length * 3)
        val initialsBuilder = StringBuilder(trimmed.length)
        var firstLetter: String? = null
        var previousWasAsciiLetter = false

        var i = 0
        while (i < trimmed.length) {
            val ch = trimmed[i]
            if (Character.isHighSurrogate(ch) && i + 1 < trimmed.length && Character.isLowSurrogate(trimmed[i + 1])) {
                val pair = trimmed.substring(i, i + 2)
                if (firstLetter == null) firstLetter = OTHER_SECTION
                primaryBuilder.append(pair)
                previousWasAsciiLetter = false
                i += 2
                continue
            }

            if (Pinyin.isChinese(ch)) {
                val py = HAN_PINYIN_OVERRIDES[ch] ?: Pinyin.toPinyin(ch).lowercase()
                if (py.isNotEmpty() && py[0] in 'a'..'z') {
                    if (firstLetter == null) {
                        firstLetter = py[0].uppercaseChar().toString()
                    }
                    primaryBuilder.append(py).append(' ')
                    compactBuilder.append(py)
                    initialsBuilder.append(py[0])
                } else {
                    if (firstLetter == null) firstLetter = OTHER_SECTION
                    primaryBuilder.append(ch.lowercaseChar())
                }
                previousWasAsciiLetter = false
            } else if (ch.code < 128) {
                val lower = ch.lowercaseChar()
                if (lower in 'a'..'z') {
                    if (firstLetter == null) {
                        firstLetter = lower.uppercaseChar().toString()
                    }
                    primaryBuilder.append(lower)
                    compactBuilder.append(lower)
                    if (!previousWasAsciiLetter) {
                        initialsBuilder.append(lower)
                    }
                    previousWasAsciiLetter = true
                } else {
                    if (firstLetter == null && !isIgnorableChar(ch)) {
                        firstLetter = OTHER_SECTION
                    }
                    if (!isIgnorableChar(ch)) {
                        primaryBuilder.append(lower)
                    } else if (primaryBuilder.isNotEmpty() && primaryBuilder[primaryBuilder.length - 1] != ' ') {
                        primaryBuilder.append(' ')
                    }
                    previousWasAsciiLetter = false
                }
            } else {
                val normalized = normalizeNonAscii(ch)
                var hasAsciiLetter = false
                for (nCh in normalized) {
                    val lower = nCh.lowercaseChar()
                    if (lower in 'a'..'z') {
                        if (firstLetter == null) {
                            firstLetter = lower.uppercaseChar().toString()
                        }
                        primaryBuilder.append(lower)
                        compactBuilder.append(lower)
                        if (!previousWasAsciiLetter && !hasAsciiLetter) {
                            initialsBuilder.append(lower)
                        }
                        hasAsciiLetter = true
                    } else if (!isIgnorableChar(nCh)) {
                        if (firstLetter == null) {
                            firstLetter = OTHER_SECTION
                        }
                        primaryBuilder.append(lower)
                    }
                }
                if (normalized.isEmpty() && firstLetter == null && !isIgnorableChar(ch)) {
                    firstLetter = OTHER_SECTION
                }
                previousWasAsciiLetter = hasAsciiLetter
            }
            i++
        }

        val resolvedLetter = firstLetter ?: OTHER_SECTION
        return SortKey(
            letter = resolvedLetter,
            letterRank = rankOfLetter(resolvedLetter),
            primaryKey = primaryBuilder.toString().trim(),
            compactPinyin = compactBuilder.toString(),
            initials = initialsBuilder.toString(),
        )
    }

    fun sectionLetterFor(name: String): String = computeSortKey(name).letter

    fun sortContacts(contacts: List<ContactItem>): List<ContactItem> {
        if (contacts.size <= 1) return contacts
        return contacts
            .map { IndexedContact(contact = it, sortKey = computeSortKey(displayKeyFor(it))) }
            .sortedWith(INDEXED_COMPARATOR)
            .map { it.contact }
    }

    fun matchesQuery(
        contact: ContactItem,
        normalizedQuery: String,
        precomputedKey: SortKey? = null,
    ): Boolean {
        val q = normalizedQuery.trim().lowercase()
        if (q.isEmpty()) return true
        if (
            contact.name.lowercase().contains(q) ||
            contact.remark.lowercase().contains(q) ||
            abs(contact.id).toString().contains(q) ||
            contact.id.toString().contains(q) ||
            contact.signature.lowercase().contains(q)
        ) {
            return true
        }

        val compactAsciiQuery = q.filter { it in 'a'..'z' }
        val isPureAsciiPinyinQuery = compactAsciiQuery.isNotEmpty() && q.all { it in 'a'..'z' || it.isWhitespace() }
        if (!isPureAsciiPinyinQuery) return false

        val key = precomputedKey ?: computeSortKey(displayKeyFor(contact))
        if (key.compactPinyin.contains(compactAsciiQuery) || key.initials.contains(compactAsciiQuery)) {
            return true
        }

        if (contact.signature.startsWith(NICKNAME_PREFIX)) {
            val nick = contact.signature.removePrefix(NICKNAME_PREFIX).trim()
            if (nick.isNotEmpty()) {
                val nickKey = computeSortKey(nick)
                if (nickKey.compactPinyin.contains(compactAsciiQuery) || nickKey.initials.contains(compactAsciiQuery)) {
                    return true
                }
            }
        }
        val cleanRemark = contact.remark.trim()
        if (cleanRemark.isNotEmpty() && cleanRemark != contact.name) {
            val remarkKey = computeSortKey(cleanRemark)
            if (remarkKey.compactPinyin.contains(compactAsciiQuery) || remarkKey.initials.contains(compactAsciiQuery)) {
                return true
            }
        }
        return false
    }

    fun buildDirectory(
        contacts: List<ContactItem>,
        isGroup: Boolean,
        query: String = "",
    ): ContactAlphabetDirectory {
        val normalizedQuery = query.trim().lowercase()
        val matched = ArrayList<IndexedContact>()
        for (contact in contacts) {
            if (contact.isGroup != isGroup) continue
            val key = computeSortKey(displayKeyFor(contact))
            if (matchesQuery(contact, normalizedQuery, precomputedKey = key)) {
                matched.add(IndexedContact(contact = contact, sortKey = key))
            }
        }
        if (matched.isEmpty()) return ContactAlphabetDirectory.EMPTY

        matched.sortWith(INDEXED_COMPARATOR)

        val sections = ArrayList<ContactAlphabetSection>(27)
        val available = LinkedHashSet<String>(27)
        var currentLetter: String? = null
        var bucket = ArrayList<ContactItem>()

        for (entry in matched) {
            val letter = entry.sortKey.letter
            if (letter != currentLetter) {
                if (currentLetter != null && bucket.isNotEmpty()) {
                    sections.add(ContactAlphabetSection(letter = currentLetter, contacts = bucket))
                }
                currentLetter = letter
                available.add(letter)
                bucket = ArrayList()
            }
            bucket.add(entry.contact)
        }
        if (currentLetter != null && bucket.isNotEmpty()) {
            sections.add(ContactAlphabetSection(letter = currentLetter, contacts = bucket))
        }

        return ContactAlphabetDirectory(
            sections = sections,
            totalCount = matched.size,
            availableLetters = available,
        )
    }

    private fun displayKeyFor(contact: ContactItem): String =
        contact.name.ifBlank { abs(contact.id).toString() }

    private fun stripLeadingIgnoredChars(input: String): String {
        var idx = 0
        while (idx < input.length && isIgnorableChar(input[idx])) {
            idx++
        }
        return if (idx == 0) input else input.substring(idx)
    }

    private fun isIgnorableChar(ch: Char): Boolean {
        if (Character.isWhitespace(ch)) return true
        val type = Character.getType(ch)
        return type == Character.FORMAT.toInt() || type == Character.CONTROL.toInt()
    }

    private fun normalizeNonAscii(ch: Char): String {
        val decomposed = Normalizer.normalize(ch.toString(), Normalizer.Form.NFKD)
        val sb = StringBuilder(decomposed.length)
        for (c in decomposed) {
            if (Character.getType(c) != Character.NON_SPACING_MARK.toInt()) {
                sb.append(c)
            }
        }
        return sb.toString()
    }

    private data class IndexedContact(
        val contact: ContactItem,
        val sortKey: SortKey,
    )

    private val INDEXED_COMPARATOR = Comparator<IndexedContact> { a, b ->
        val rankCmp = a.sortKey.letterRank.compareTo(b.sortKey.letterRank)
        if (rankCmp != 0) return@Comparator rankCmp
        val primaryCmp = a.sortKey.primaryKey.compareTo(b.sortKey.primaryKey)
        if (primaryCmp != 0) return@Comparator primaryCmp
        val lowerCmp = a.contact.name.lowercase().compareTo(b.contact.name.lowercase())
        if (lowerCmp != 0) return@Comparator lowerCmp
        val rawCmp = a.contact.name.compareTo(b.contact.name)
        if (rawCmp != 0) return@Comparator rawCmp
        val absIdCmp = abs(a.contact.id).compareTo(abs(b.contact.id))
        if (absIdCmp != 0) return@Comparator absIdCmp
        a.contact.id.compareTo(b.contact.id)
    }
}
