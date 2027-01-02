// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
import com.github.promeg.pinyinhelper.Pinyin
import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.protocol.BoundedLruCache
import im.yunluo7.hikaria.protocol.estimateStringBytes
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
        val map = LinkedHashMap<String, Int>(sections.size * 2)
        var cursor = headerOffset.coerceAtLeast(0)
        for (i in sections.indices) {
            val section = sections[i]
            map[section.letter] = cursor
            cursor += 1 + section.contacts.size
        }
        return map
    }

    fun resolveActiveLetter(firstVisibleItemIndex: Int, headerOffset: Int = 0): String? {
        if (sections.isEmpty()) return null
        val offset = headerOffset.coerceAtLeast(0)
        if (firstVisibleItemIndex <= offset) return sections[0].letter
        var cursor = offset
        for (i in sections.indices) {
            val section = sections[i]
            val sectionEnd = cursor + 1 + section.contacts.size
            if (firstVisibleItemIndex < sectionEnd) {
                return section.letter
            }
            cursor = sectionEnd
        }
        return sections[sections.lastIndex].letter
    }

    fun resolveJumpTargetLetter(letter: String): String? {
        if (sections.isEmpty()) return null
        if (letter in availableLetters) return letter
        val targetRank = ContactAlphabetIndex.rankOfLetter(letter)
        var preceding: String? = null
        for (i in sections.indices) {
            val section = sections[i]
            val rank = ContactAlphabetIndex.rankOfLetter(section.letter)
            if (rank <= targetRank) {
                preceding = section.letter
            } else {
                break
            }
        }
        return preceding ?: sections[0].letter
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
    private const val GROUP_NAME_PREFIX: String = "群名: "
    private const val MAX_SORT_KEY_CACHE_SIZE = 4096
    private const val MAX_SORT_KEY_CACHE_BYTES = 1536L * 1024L
    private const val MAX_HAN_PINYIN_CACHE_SIZE = 4096

    private val ASCII_UPPER_LETTERS: Array<String> = Array(26) { ('A' + it).toString() }

    private val HAN_PINYIN_OVERRIDES: Map<Char, String> = mapOf(
        '葉' to "ye",
        '给' to "gei",
        '这' to "zhe",
        '那' to "na",
        '长' to "chang",
        '曾' to "zeng",
    )

    private val EMPTY_SORT_KEY = SortKey(
        letter = OTHER_SECTION,
        letterRank = OTHER_RANK,
        primaryKey = "",
        compactPinyin = "",
        initials = "",
    )

    private val sortKeyCache = BoundedLruCache<String, SortKey>(
        maxEntries = MAX_SORT_KEY_CACHE_SIZE,
        maxWeightBytes = MAX_SORT_KEY_CACHE_BYTES,
        weightOf = { k, v ->
            val compactBytes = if (v.compactPinyin === v.primaryKey) 0L else estimateStringBytes(v.compactPinyin)
            val initialsBytes = if (v.initials === v.primaryKey || v.initials === v.compactPinyin) 0L else estimateStringBytes(v.initials)
            96L + estimateStringBytes(k) + estimateStringBytes(v.primaryKey) + compactBytes + initialsBytes
        },
    )
    private val hanPinyinCache = BoundedLruCache<Char, String>(MAX_HAN_PINYIN_CACHE_SIZE)

    internal fun trimCaches(aggressive: Boolean) {
        sortKeyCache.trim(aggressive)
        if (aggressive) {
            hanPinyinCache.trim(aggressive = true)
        }
    }

    val ALL_LETTERS: List<String> = ('A'..'Z').map { it.toString() } + OTHER_SECTION

    @Immutable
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

    internal fun extractPureAsciiPinyinQuery(normalizedLower: String): String? {
        if (normalizedLower.isEmpty()) return null
        var hasSpace = false
        var hasLetter = false
        for (i in normalizedLower.indices) {
            val ch = normalizedLower[i]
            when {
                ch in 'a'..'z' -> hasLetter = true
                ch.isWhitespace() -> hasSpace = true
                else -> return null
            }
        }
        if (!hasLetter) return null
        if (!hasSpace) return normalizedLower
        val sb = StringBuilder(normalizedLower.length)
        for (i in normalizedLower.indices) {
            val ch = normalizedLower[i]
            if (ch in 'a'..'z') sb.append(ch)
        }
        return sb.toString()
    }

    internal fun canMatchNumericId(normalized: String): Boolean {
        if (normalized.isEmpty()) return false
        for (i in normalized.indices) {
            val ch = normalized[i]
            if (ch !in '0'..'9' && ch != '-') return false
        }
        return true
    }

    internal fun compareLowercase(a: String, b: String): Int {
        val lenA = a.length
        val lenB = b.length
        val minLen = minOf(lenA, lenB)
        for (i in 0 until minLen) {
            val ca = a[i]
            val cb = b[i]
            if (ca != cb) {
                val la = if (ca in 'A'..'Z') (ca.code + 32).toChar() else ca.lowercaseChar()
                val lb = if (cb in 'A'..'Z') (cb.code + 32).toChar() else cb.lowercaseChar()
                if (la != lb) return la - lb
            }
        }
        return lenA - lenB
    }

    private fun resolveHanPinyinLower(ch: Char): String {
        HAN_PINYIN_OVERRIDES[ch]?.let { return it }
        return hanPinyinCache.getOrPut(ch) {
            val raw = Pinyin.toPinyin(ch)
            asciiToLowerIfNeeded(raw)
        }
    }

    private fun asciiToLowerIfNeeded(s: String): String {
        var needsLower = false
        for (i in s.indices) {
            val c = s[i]
            if (c in 'A'..'Z' || c.code >= 128) {
                needsLower = true
                break
            }
        }
        if (!needsLower) return s
        val chars = CharArray(s.length)
        for (i in s.indices) {
            val c = s[i]
            chars[i] = when {
                c in 'A'..'Z' -> (c.code + 32).toChar()
                c.code < 128 -> c
                else -> return s.lowercase()
            }
        }
        return String(chars)
    }

    fun computeSortKey(rawName: String): SortKey {
        if (rawName.isEmpty()) return EMPTY_SORT_KEY
        return sortKeyCache.getOrPut(rawName) {
            computeSortKeyUncached(rawName)
        }
    }

    private fun computeSortKeyUncached(rawName: String): SortKey {
        var startIdx = 0
        val totalLen = rawName.length
        while (startIdx < totalLen && isIgnorableChar(rawName[startIdx])) {
            startIdx++
        }
        if (startIdx >= totalLen) return EMPTY_SORT_KEY

        val remLen = totalLen - startIdx
        val primaryBuilder = StringBuilder(remLen * 3)
        val compactBuilder = StringBuilder(remLen * 3)
        val initialsBuilder = StringBuilder(remLen)
        var firstLetter: String? = null
        var previousWasAsciiLetter = false

        var i = startIdx
        while (i < totalLen) {
            val ch = rawName[i]
            if (ch.code < 128) {
                val lower = if (ch in 'A'..'Z') (ch.code + 32).toChar() else ch
                if (lower in 'a'..'z') {
                    if (firstLetter == null) {
                        firstLetter = ASCII_UPPER_LETTERS[lower - 'a']
                    }
                    primaryBuilder.append(lower)
                    compactBuilder.append(lower)
                    if (!previousWasAsciiLetter) {
                        initialsBuilder.append(lower)
                    }
                    previousWasAsciiLetter = true
                } else {
                    val ignorable = isIgnorableChar(ch)
                    if (firstLetter == null && !ignorable) {
                        firstLetter = OTHER_SECTION
                    }
                    if (!ignorable) {
                        primaryBuilder.append(lower)
                    } else if (primaryBuilder.isNotEmpty() && primaryBuilder[primaryBuilder.length - 1] != ' ') {
                        primaryBuilder.append(' ')
                    }
                    previousWasAsciiLetter = false
                }
                i++
                continue
            }

            if (Character.isHighSurrogate(ch) && i + 1 < totalLen && Character.isLowSurrogate(rawName[i + 1])) {
                if (firstLetter == null) firstLetter = OTHER_SECTION
                primaryBuilder.append(ch).append(rawName[i + 1])
                previousWasAsciiLetter = false
                i += 2
                continue
            }

            if (Pinyin.isChinese(ch)) {
                val py = resolveHanPinyinLower(ch)
                if (py.isNotEmpty() && py[0] in 'a'..'z') {
                    if (firstLetter == null) {
                        firstLetter = ASCII_UPPER_LETTERS[py[0] - 'a']
                    }
                    primaryBuilder.append(py).append(' ')
                    compactBuilder.append(py)
                    initialsBuilder.append(py[0])
                } else {
                    if (firstLetter == null) firstLetter = OTHER_SECTION
                    primaryBuilder.append(ch.lowercaseChar())
                }
                previousWasAsciiLetter = false
            } else {
                val normalized = normalizeNonAscii(ch)
                var hasAsciiLetter = false
                for (nIdx in normalized.indices) {
                    val nCh = normalized[nIdx]
                    val lower = if (nCh in 'A'..'Z') (nCh.code + 32).toChar() else nCh.lowercaseChar()
                    if (lower in 'a'..'z') {
                        if (firstLetter == null) {
                            firstLetter = ASCII_UPPER_LETTERS[lower - 'a']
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
        var pEnd = primaryBuilder.length
        while (pEnd > 0 && primaryBuilder[pEnd - 1].isWhitespace()) {
            pEnd--
        }
        var pStart = 0
        while (pStart < pEnd && primaryBuilder[pStart].isWhitespace()) {
            pStart++
        }
        val primaryKey = if (pStart == 0 && pEnd == primaryBuilder.length) {
            primaryBuilder.toString()
        } else {
            primaryBuilder.substring(pStart, pEnd)
        }
        val compactPinyin = if (compactBuilder.length == primaryKey.length &&
            primaryKey.contentEquals(compactBuilder)
        ) {
            primaryKey
        } else {
            compactBuilder.toString()
        }
        val initials = when {
            initialsBuilder.length == primaryKey.length && primaryKey.contentEquals(initialsBuilder) -> primaryKey
            initialsBuilder.length == compactPinyin.length && compactPinyin.contentEquals(initialsBuilder) -> compactPinyin
            else -> initialsBuilder.toString()
        }
        return SortKey(
            letter = resolvedLetter,
            letterRank = rankOfLetter(resolvedLetter),
            primaryKey = primaryKey,
            compactPinyin = compactPinyin,
            initials = initials,
        )
    }

    fun sectionLetterFor(name: String): String = computeSortKey(name).letter

    fun sortContacts(contacts: List<ContactItem>): List<ContactItem> {
        if (contacts.size <= 1) return contacts
        val indexed = ArrayList<IndexedContact>(contacts.size)
        for (i in contacts.indices) {
            val c = contacts[i]
            indexed.add(IndexedContact(contact = c, sortKey = computeSortKey(displayKeyFor(c))))
        }
        indexed.sortWith(INDEXED_COMPARATOR)
        val result = ArrayList<ContactItem>(indexed.size)
        for (i in indexed.indices) {
            result.add(indexed[i].contact)
        }
        return result
    }

    private fun matchesPreparedQuery(
        contact: ContactItem,
        q: String,
        compactAsciiQuery: String?,
        canMatchId: Boolean,
        precomputedKey: SortKey?,
    ): Boolean {
        if (q.isEmpty()) return true
        if (
            contact.name.contains(q, ignoreCase = true) ||
            contact.remark.contains(q, ignoreCase = true) ||
            contact.signature.contains(q, ignoreCase = true)
        ) {
            return true
        }
        if (canMatchId) {
            val idStr = contact.id.toString()
            if (idStr.contains(q)) return true
            if (contact.id < 0L && abs(contact.id).toString().contains(q)) return true
        }

        if (compactAsciiQuery == null) return false

        val key = precomputedKey ?: computeSortKey(displayKeyFor(contact))
        if (key.compactPinyin.contains(compactAsciiQuery) || key.initials.contains(compactAsciiQuery)) {
            return true
        }

        if (contact.signature.startsWith(NICKNAME_PREFIX)) {
            val nick = contact.signature.substring(NICKNAME_PREFIX.length).trim()
            if (nick.isNotEmpty()) {
                val nickKey = computeSortKey(nick)
                if (nickKey.compactPinyin.contains(compactAsciiQuery) || nickKey.initials.contains(compactAsciiQuery)) {
                    return true
                }
            }
        } else if (contact.signature.startsWith(GROUP_NAME_PREFIX)) {
            val groupName = contact.signature.substring(GROUP_NAME_PREFIX.length).trim()
            if (groupName.isNotEmpty()) {
                val groupKey = computeSortKey(groupName)
                if (groupKey.compactPinyin.contains(compactAsciiQuery) || groupKey.initials.contains(compactAsciiQuery)) {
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

    fun matchesQuery(
        contact: ContactItem,
        normalizedQuery: String,
        precomputedKey: SortKey? = null,
    ): Boolean {
        val q = normalizedQuery.trim().lowercase()
        if (q.isEmpty()) return true
        return matchesPreparedQuery(
            contact = contact,
            q = q,
            compactAsciiQuery = extractPureAsciiPinyinQuery(q),
            canMatchId = canMatchNumericId(q),
            precomputedKey = precomputedKey,
        )
    }

    fun buildDirectory(
        contacts: List<ContactItem>,
        isGroup: Boolean,
        query: String = "",
    ): ContactAlphabetDirectory {
        val normalizedQuery = query.trim().lowercase()
        val compactAsciiQuery = extractPureAsciiPinyinQuery(normalizedQuery)
        val canMatchId = canMatchNumericId(normalizedQuery)
        val matched = ArrayList<IndexedContact>(if (normalizedQuery.isEmpty()) contacts.size else 16)
        for (i in contacts.indices) {
            val contact = contacts[i]
            if (contact.isGroup != isGroup) continue
            if (normalizedQuery.isEmpty()) {
                matched.add(IndexedContact(contact = contact, sortKey = computeSortKey(displayKeyFor(contact))))
            } else if (
                contact.name.contains(normalizedQuery, ignoreCase = true) ||
                contact.remark.contains(normalizedQuery, ignoreCase = true) ||
                contact.signature.contains(normalizedQuery, ignoreCase = true) ||
                (canMatchId && (contact.id.toString().contains(normalizedQuery) ||
                    (contact.id < 0L && abs(contact.id).toString().contains(normalizedQuery))))
            ) {
                matched.add(IndexedContact(contact = contact, sortKey = computeSortKey(displayKeyFor(contact))))
            } else if (compactAsciiQuery != null) {
                val key = computeSortKey(displayKeyFor(contact))
                if (matchesPreparedQuery(contact, normalizedQuery, compactAsciiQuery, canMatchId = false, precomputedKey = key)) {
                    matched.add(IndexedContact(contact = contact, sortKey = key))
                }
            }
        }
        if (matched.isEmpty()) return ContactAlphabetDirectory.EMPTY

        matched.sortWith(INDEXED_COMPARATOR)

        val sections = ArrayList<ContactAlphabetSection>(27)
        val available = LinkedHashSet<String>(27)
        var currentLetter: String? = null
        var bucket = ArrayList<ContactItem>()

        for (i in matched.indices) {
            val entry = matched[i]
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

    private fun isIgnorableChar(ch: Char): Boolean {
        if (Character.isWhitespace(ch)) return true
        val type = Character.getType(ch)
        return type == Character.FORMAT.toInt() || type == Character.CONTROL.toInt()
    }

    private fun normalizeNonAscii(ch: Char): String {
        val decomposed = Normalizer.normalize(ch.toString(), Normalizer.Form.NFKD)
        var hasMark = false
        for (i in decomposed.indices) {
            if (Character.getType(decomposed[i]) == Character.NON_SPACING_MARK.toInt()) {
                hasMark = true
                break
            }
        }
        if (!hasMark) return decomposed
        val sb = StringBuilder(decomposed.length)
        for (i in decomposed.indices) {
            val c = decomposed[i]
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
        val lowerCmp = compareLowercase(a.contact.name, b.contact.name)
        if (lowerCmp != 0) return@Comparator lowerCmp
        val rawCmp = a.contact.name.compareTo(b.contact.name)
        if (rawCmp != 0) return@Comparator rawCmp
        val absIdCmp = abs(a.contact.id).compareTo(abs(b.contact.id))
        if (absIdCmp != 0) return@Comparator absIdCmp
        a.contact.id.compareTo(b.contact.id)
    }
}
