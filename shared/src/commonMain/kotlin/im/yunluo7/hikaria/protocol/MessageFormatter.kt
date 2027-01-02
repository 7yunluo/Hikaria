// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import im.yunluo7.hikaria.model.AtMention
import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.model.ForwardCardInfo
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.InlineCommandAction
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.RichCardInfo
import im.yunluo7.hikaria.model.Room
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

sealed interface FormattedSegment {
    data class Plain(val text: String) : FormattedSegment
    data class Mention(val qq: Long, val display: String) : FormattedSegment
    data class Face(val id: Int, val label: String) : FormattedSegment
    data class Link(val url: String) : FormattedSegment
    data class UnicodeEmoji(val emoji: String, val codepoint: String) : FormattedSegment
}

sealed interface StandaloneFaceContent {
    data class SuperEmoji(
        val faceId: Int,
        val label: String,
        val packId: Int,
        val resultId: Int?,
    ) : StandaloneFaceContent

    data class Faces(val faces: List<FormattedSegment.Face>) : StandaloneFaceContent

    data class UnicodeEmojis(val items: List<StandaloneUnicodeEmoji>) : StandaloneFaceContent
}

@Immutable
data class MentionDisplayLookup(
    val groupMembersById: Map<Long, GroupMember> = emptyMap(),
    val contactsById: Map<Long, ContactItem> = emptyMap(),
    val selfUin: Long = 0L,
    val selfNick: String = "",
) {
    val isEmpty: Boolean
        get() = groupMembersById.isEmpty() && contactsById.isEmpty() && (selfUin <= 0L || selfNick.isBlank())

    fun resolve(qq: Long): String? {
        if (qq <= 0L) return null
        val qqStr = qq.toString()
        groupMembersById[qq]?.let { member ->
            val card = member.card.trim()
            if (card.isNotEmpty() && card != qqStr) return card
            val nick = member.nickname.trim()
            if (nick.isNotEmpty() && nick != qqStr) return nick
        }
        if (selfUin > 0L && qq == selfUin) {
            val cleanSelf = selfNick.trim()
            if (cleanSelf.isNotEmpty() && cleanSelf != qqStr) return cleanSelf
        }
        contactsById[qq]?.takeUnless { it.isGroup }?.let { contact ->
            val remark = contact.remark.trim()
            if (remark.isNotEmpty() && remark != qqStr) return remark
            val name = contact.name.trim()
            if (name.isNotEmpty() && name != qqStr) return name
        }
        return null
    }

    companion object {
        val Empty = MentionDisplayLookup()
    }
}

val LocalMentionDisplayLookup = compositionLocalOf { MentionDisplayLookup.Empty }

object MessageFormatter {

    private const val MAX_CACHEABLE_CONTENT_LEN = 2048
    private const val MAX_CACHEABLE_CODE_LEN = 4096

    private data class CardCacheKey(
        val content: String,
        val code: String?,
    )

    private data class PreviewCacheKey(
        val content: String,
        val code: String?,
        val isMarkdown: Boolean,
    )

    private data class RoomMinuteDateInfo(
        val zoneId: ZoneId,
        val epochMinute: Long,
        val year: Int,
        val month: Int,
        val day: Int,
        val hour: Int,
        val minute: Int,
        val offsetSeconds: Int,
    )

    private data class ZoneMinuteKey(
        val zoneId: ZoneId,
        val epochMinute: Long,
    )

    private data class CachedTodayKey(
        val zoneId: ZoneId,
        val epochMinute: Long,
        val date: LocalDate,
    )

    private val forwardCardCache = NullableBoundedLruCache<CardCacheKey, ForwardCardInfo>(
        maxEntries = 256,
        maxWeightBytes = 512L * 1024L,
        weightOf = { k, _ -> 96L + estimateStringBytes(k.content) + estimateStringBytes(k.code) },
    )
    private val richCardCache = NullableBoundedLruCache<CardCacheKey, RichCardInfo>(
        maxEntries = 256,
        maxWeightBytes = 512L * 1024L,
        weightOf = { k, _ -> 128L + estimateStringBytes(k.content) + estimateStringBytes(k.code) },
    )
    private val plainPreviewCache = BoundedLruCache<PreviewCacheKey, String>(
        maxEntries = 512,
        maxWeightBytes = 1024L * 1024L,
        weightOf = { k, v -> 96L + estimateStringBytes(k.content) + estimateStringBytes(k.code) + estimateStringBytes(v) },
    )
    private val richTextNoEmojiCache = BoundedLruCache<String, List<FormattedSegment>>(
        maxEntries = 512,
        maxWeightBytes = 1024L * 1024L,
        weightOf = { k, v -> 64L + estimateStringBytes(k) * 2L + v.size.toLong() * 48L },
    )
    private val richTextWithEmojiCache = BoundedLruCache<String, List<FormattedSegment>>(
        maxEntries = 512,
        maxWeightBytes = 1024L * 1024L,
        weightOf = { k, v -> 64L + estimateStringBytes(k) * 2L + v.size.toLong() * 48L },
    )
    private val standaloneFaceNoEmojiCache = NullableBoundedLruCache<String, StandaloneFaceContent>(
        maxEntries = 256,
        maxWeightBytes = 256L * 1024L,
        weightOf = { k, _ -> 64L + estimateStringBytes(k) },
    )
    private val standaloneFaceWithEmojiCache = NullableBoundedLruCache<String, StandaloneFaceContent>(
        maxEntries = 256,
        maxWeightBytes = 256L * 1024L,
        weightOf = { k, _ -> 64L + estimateStringBytes(k) },
    )
    private val roomMinuteDateCache = BoundedLruCache<ZoneMinuteKey, RoomMinuteDateInfo>(512)

    @Volatile
    private var cachedToday: CachedTodayKey? = null

    internal fun trimCaches(aggressive: Boolean) {
        forwardCardCache.trim(aggressive)
        richCardCache.trim(aggressive)
        plainPreviewCache.trim(aggressive)
        richTextNoEmojiCache.trim(aggressive)
        richTextWithEmojiCache.trim(aggressive)
        standaloneFaceNoEmojiCache.trim(aggressive)
        standaloneFaceWithEmojiCache.trim(aggressive)
        roomMinuteDateCache.trim(aggressive)
        if (aggressive) {
            cachedToday = null
        }
    }

    internal fun estimatedCacheEntriesForTest(): Int =
        forwardCardCache.estimatedEntries() +
            richCardCache.estimatedEntries() +
            plainPreviewCache.estimatedEntries() +
            richTextNoEmojiCache.estimatedEntries() +
            richTextWithEmojiCache.estimatedEntries() +
            standaloneFaceNoEmojiCache.estimatedEntries() +
            standaloneFaceWithEmojiCache.estimatedEntries() +
            roomMinuteDateCache.estimatedEntries()

    private val ICA_AT_REGEX = Regex("""<IcaAt\s+qq=["']?(\d+|all)["']?>([^<]*)</IcaAt>""", RegexOption.IGNORE_CASE)
    private val LEGACY_AT_REGEX = Regex("""<IcalinguaAt\s+qq=["']?(\d+|all)["']?>([\s\S]*?)</IcalinguaAt>""", RegexOption.IGNORE_CASE)
    private val QLOTTIE_REGEX = Regex("""\[QLottie:\s*\d+\s*,\s*(\d+)(?:\s*,\s*\d+)?]""")
    private val FULL_QLOTTIE_REGEX = Regex("""^\[QLottie:\s*(\d+)\s*,\s*(\d+)(?:\s*,\s*(\d+))?]$""")
    private val FACE_REGEX = Regex("""\[Face:\s*(\d+)]""")
    private val FORWARD_MARKER_REGEX = Regex("""\[Forward:\s*([^\r\n\]]+)]""")
    private val NESTED_FORWARD_MARKER_REGEX = Regex("""\[NestedForward:\s*([^\r\n\]]+)]""")
    private val XML_RESID_REGEX = Regex("""\bm_resid\s*=\s*(['"])([\s\S]*?)\1""", RegexOption.IGNORE_CASE)
    private val XML_FILENAME_REGEX = Regex("""\bm_fileName\s*=\s*(['"])([\s\S]*?)\1""", RegexOption.IGNORE_CASE)
    private val XML_TITLE_REGEX = Regex("""<title\b[^>]*>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE)
    private val XML_SUMMARY_REGEX = Regex("""<summary\b[^>]*>([\s\S]*?)</summary>""", RegexOption.IGNORE_CASE)
    private val XML_BRIEF_REGEX = Regex("""\bbrief\s*=\s*(['"])([\s\S]*?)\1""", RegexOption.IGNORE_CASE)
    private val XML_URL_ATTR_REGEX = Regex("""\burl\s*=\s*(['"])([\s\S]*?)\1""", RegexOption.IGNORE_CASE)
    private val XML_SOURCE_NAME_REGEX = Regex("""<source\b[^>]*\bname\s*=\s*(['"])([\s\S]*?)\1""", RegexOption.IGNORE_CASE)
    private val XML_SOURCE_ICON_REGEX = Regex("""<source\b[^>]*\bicon\s*=\s*(['"])([\s\S]*?)\1""", RegexOption.IGNORE_CASE)
    private val XML_PICTURE_COVER_REGEX = Regex("""<picture\b[^>]*\bcover\s*=\s*(['"])([\s\S]*?)\1""", RegexOption.IGNORE_CASE)
    private val CARD_PLACEHOLDER_TEXTS = hashSetOf(
        "[卡片消息]",
        "[JSON消息]",
        "[XML消息]",
        "[QQ小程序]",
        "[分享]",
        "[链接]",
        "[JSON]",
        "[XML]",
        "[群相册]",
    )
    private val CARD_LEADING_TAG_REGEX = Regex("""^\[[^\]\r\n]+]\s*""")
    private val PREVIEW_SFACE_REGEX = Regex("""\[sFace:\s*(.*?)(?:\(\d+\))?]""")
    private val PREVIEW_CARD_BEFORE_TAG_REGEX = Regex("""\[(JSON|XML)]\s*(?=\[)""")
    private val PREVIEW_CARD_WITH_TEXT_REGEX = Regex("""\[(JSON|XML)]\s*(?=\S)""")
    private val PREVIEW_CARD_BARE_REGEX = Regex("""\[(JSON|XML)]""")
    private val URL_REGEX = Regex("""https?://[^\s<>"'\u4e00-\u9fff\u3000-\u303f\uff00-\uffef]+""")
    private val INLINE_TOKEN_REGEX = Regex("""<IcaAt\s+qq=["']?(\d+|all)["']?>([^<]*)</IcaAt>|\[Face:\s*(\d+)]""", RegexOption.IGNORE_CASE)
    private val WHITESPACE_REGEX = Regex("""\s+""")
    private val SENTINEL_SPACE_REGEX = Regex("""\s*\u0000\s*""")
    private val PREFERRED_CARD_META_KEYS = arrayOf("detail_1", "news", "music", "miniapp", "contact", "location", "detail")

    fun encodeXmlEntities(value: String): String {
        var needsEncode = false
        for (i in 0 until value.length) {
            when (value[i]) {
                '&', '<', '>', '"', '\'' -> {
                    needsEncode = true
                    break
                }
            }
        }
        if (!needsEncode) return value
        return buildString(value.length + 8) {
            for (ch in value) {
                when (ch) {
                    '&' -> append("&amp;")
                    '<' -> append("&lt;")
                    '>' -> append("&gt;")
                    '"' -> append("&quot;")
                    '\'' -> append("&apos;")
                    else -> append(ch)
                }
            }
        }
    }

    fun decodeXmlEntities(value: String): String {
        val firstAmp = value.indexOf('&')
        if (firstAmp < 0) return value
        val len = value.length
        var sb: StringBuilder? = null
        var lastCopy = 0
        var idx = firstAmp
        while (idx >= 0 && idx < len) {
            val replacement: Char
            val entityLen: Int
            when {
                value.regionMatches(idx, "&amp;", 0, 5) -> {
                    replacement = '&'
                    entityLen = 5
                }
                value.regionMatches(idx, "&lt;", 0, 4) -> {
                    replacement = '<'
                    entityLen = 4
                }
                value.regionMatches(idx, "&gt;", 0, 4) -> {
                    replacement = '>'
                    entityLen = 4
                }
                value.regionMatches(idx, "&quot;", 0, 6) -> {
                    replacement = '"'
                    entityLen = 6
                }
                value.regionMatches(idx, "&apos;", 0, 6) -> {
                    replacement = '\''
                    entityLen = 6
                }
                else -> {
                    idx = value.indexOf('&', idx + 1)
                    continue
                }
            }
            val out = sb ?: StringBuilder(len).also { sb = it }
            out.append(value, lastCopy, idx).append(replacement)
            lastCopy = idx + entityLen
            idx = value.indexOf('&', lastCopy)
        }
        val out = sb ?: return value
        out.append(value, lastCopy, len)
        return out.toString()
    }

    fun normalizeAtDisplay(decodedName: String): String {
        val trimmed = decodedName.trim()
        return when {
            trimmed.isEmpty() -> "@"
            trimmed[0] == '@' -> trimmed
            else -> "@$trimmed"
        }
    }

    fun isPlaceholderAtDisplay(display: String, qq: Long): Boolean {
        val stripped = display.trim().trimStart('@').trim()
        if (stripped.isEmpty()) return true
        if (qq <= 0L) {
            return stripped == "0" || stripped == "1" || stripped.equals("all", ignoreCase = true)
        }
        return stripped == qq.toString()
    }

    fun resolveMentionDisplay(
        qq: Long,
        rawDisplay: String,
        resolveUserName: (Long) -> String?,
    ): String {
        if (qq <= 0L) {
            return if (isPlaceholderAtDisplay(rawDisplay, qq)) "@全体成员" else normalizeAtDisplay(rawDisplay)
        }
        if (!isPlaceholderAtDisplay(rawDisplay, qq)) {
            return normalizeAtDisplay(rawDisplay)
        }
        val resolved = resolveUserName(qq)
            ?.trim()
            ?.trimStart('@')
            ?.trim()
            ?.takeIf { it.isNotEmpty() && it != qq.toString() }
        return if (resolved != null) "@$resolved" else normalizeAtDisplay(rawDisplay)
    }

    fun hasAtMarkup(raw: String): Boolean {
        if (raw.isEmpty() || '<' !in raw) return false
        return raw.contains("IcaAt", ignoreCase = true) || raw.contains("IcalinguaAt", ignoreCase = true)
    }

    fun resolvePlaceholderMentions(
        raw: String,
        resolveUserName: (Long) -> String?,
    ): String {
        if (!hasAtMarkup(raw)) return raw
        var current = raw
        if (current.contains("IcalinguaAt", ignoreCase = true)) {
            current = LEGACY_AT_REGEX.replace(current) { match ->
                val rawQq = match.groupValues[1]
                val decoded = runCatching { URLDecoder.decode(match.groupValues[2], "UTF-8") }
                    .getOrDefault(match.groupValues[2])
                val qq = if (isAllMentionToken(rawQq)) 0L else (rawQq.toLongOrNull() ?: 0L)
                val resolved = resolveMentionDisplay(qq, decoded, resolveUserName)
                if (resolved == normalizeAtDisplay(decoded)) {
                    match.value
                } else {
                    val qqAttr = if (isAllMentionToken(rawQq)) "all" else rawQq
                    "<IcaAt qq=$qqAttr>${encodeXmlEntities(resolved)}</IcaAt>"
                }
            }
        }
        if (current.contains("IcaAt", ignoreCase = true)) {
            current = ICA_AT_REGEX.replace(current) { match ->
                val rawQq = match.groupValues[1]
                val decoded = decodeXmlEntities(match.groupValues[2])
                val qq = if (isAllMentionToken(rawQq)) 0L else (rawQq.toLongOrNull() ?: 0L)
                val resolved = resolveMentionDisplay(qq, decoded, resolveUserName)
                if (resolved == normalizeAtDisplay(decoded)) {
                    match.value
                } else {
                    "<IcaAt qq=$rawQq>${encodeXmlEntities(resolved)}</IcaAt>"
                }
            }
        }
        return current
    }

    fun formatFaceId(id: Int): String = QqFaceCatalog.formatBracketName(id)

    fun localizeLastMessageUsername(username: String): String {
        val trimmed = username.trim()
        return if (trimmed.equals("You", ignoreCase = true)) "您" else username
    }

    fun localizePreviewPlaceholders(text: String): String {
        if (text.isEmpty()) return text
        var idx = text.indexOf('[')
        if (idx < 0) return text
        var hasSimple = false
        var hasSFace = false
        var hasCardTag = false
        val len = text.length
        while (idx >= 0 && idx + 4 < len) {
            when (text[idx + 1]) {
                'I' -> if (text.regionMatches(idx, "[Image]", 0, 7)) hasSimple = true
                'S' -> if (text.regionMatches(idx, "[Sticker]", 0, 9)) hasSimple = true
                'V' -> if (text.regionMatches(idx, "[Video]", 0, 7)) hasSimple = true
                'A' -> if (text.regionMatches(idx, "[Audio]", 0, 7)) hasSimple = true
                'F' -> if (text.regionMatches(idx, "[File]", 0, 6) ||
                    text.regionMatches(idx, "[Forward multiple messages]", 0, 27)
                ) {
                    hasSimple = true
                }
                'L' -> if (text.regionMatches(idx, "[Link]", 0, 6)) hasSimple = true
                's' -> if (text.regionMatches(idx, "[sFace:", 0, 7)) hasSFace = true
                'J' -> if (text.regionMatches(idx, "[JSON]", 0, 6)) hasCardTag = true
                'X' -> if (text.regionMatches(idx, "[XML]", 0, 5)) hasCardTag = true
            }
            if (hasSimple && hasSFace && hasCardTag) break
            idx = text.indexOf('[', idx + 1)
        }
        if (!hasSimple && !hasSFace && !hasCardTag) return text

        var current = text
        if (hasSimple) {
            if ("[Image]" in current) current = current.replace("[Image]", "[图片]")
            if ("[Sticker]" in current) current = current.replace("[Sticker]", "[表情]")
            if ("[Video]" in current) current = current.replace("[Video]", "[视频]")
            if ("[Audio]" in current) current = current.replace("[Audio]", "[语音]")
            if ("[File]" in current) current = current.replace("[File]", "[文件]")
            if ("[Link]" in current) current = current.replace("[Link]", "[链接]")
            if ("[Forward multiple messages]" in current) {
                current = current.replace("[Forward multiple messages]", "[合并转发]")
            }
        }
        if (hasSFace) {
            current = PREVIEW_SFACE_REGEX.replace(current) { match ->
                val name = match.groupValues[1].trim()
                if (name.isNotEmpty()) "[$name]" else "[表情]"
            }
        }
        if (hasCardTag) {
            current = PREVIEW_CARD_BEFORE_TAG_REGEX.replace(current, "")
            current = PREVIEW_CARD_WITH_TEXT_REGEX.replace(current, "[卡片] ")
            current = PREVIEW_CARD_BARE_REGEX.replace(current, "[卡片消息]")
        }
        return current
    }

    fun replaceFacesAndMentionsPlain(raw: String): String {
        if (raw.isEmpty()) return ""
        var hasLt = false
        var hasBracket = false
        for (i in 0 until raw.length) {
            val ch = raw[i]
            if (ch == '<') {
                hasLt = true
                if (hasBracket) break
            } else if (ch == '[') {
                hasBracket = true
                if (hasLt) break
            }
        }
        if (!hasLt && !hasBracket) return raw

        var current = raw
        if (hasLt) {
            if (current.contains("IcalinguaAt", ignoreCase = true)) {
                current = LEGACY_AT_REGEX.replace(current) { match ->
                    val decoded = runCatching { URLDecoder.decode(match.groupValues[2], "UTF-8") }
                        .getOrDefault(match.groupValues[2])
                    normalizeAtDisplay(decoded)
                }
            }
            if (current.contains("IcaAt", ignoreCase = true)) {
                current = ICA_AT_REGEX.replace(current) { match ->
                    normalizeAtDisplay(decodeXmlEntities(match.groupValues[2]))
                }
            }
        }
        if (hasBracket) {
            if (current.contains("[QLottie:")) {
                current = QLOTTIE_REGEX.replace(current) { match ->
                    formatFaceId(match.groupValues[1].toIntOrNull() ?: 0)
                }
            }
            if (current.contains("[Face:")) {
                current = FACE_REGEX.replace(current) { match ->
                    formatFaceId(match.groupValues[1].toIntOrNull() ?: 0)
                }
            }
        }
        return current
    }

    fun stripAtMarkupWithOrderShift(
        raw: String,
        orders: List<Int?>,
    ): Pair<String, List<Int?>> {
        if (raw.isEmpty()) return "" to orders
        val shifted = orders.toMutableList()

        fun applyRegex(input: String, regex: Regex, transform: (MatchResult) -> String): String {
            var current = input
            var searchFrom = 0
            while (searchFrom <= current.length) {
                val match = regex.find(current, searchFrom) ?: break
                val start = match.range.first
                val replacedLength = match.range.last - start + 1
                val replacement = transform(match)
                val replacementLength = replacement.length
                val end = start + replacedLength
                val delta = replacementLength - replacedLength
                for (i in shifted.indices) {
                    val ord = shifted[i] ?: continue
                    if (ord >= end) {
                        shifted[i] = (ord + delta).coerceAtLeast(0)
                    } else if (ord > start) {
                        shifted[i] = start + replacementLength
                    }
                }
                current = current.substring(0, start) + replacement + current.substring(end)
                searchFrom = start + replacementLength
            }
            return current
        }

        var working = raw
        if (working.contains("IcalinguaAt", ignoreCase = true)) {
            working = applyRegex(working, LEGACY_AT_REGEX) { match ->
                val decoded = runCatching { URLDecoder.decode(match.groupValues[2], "UTF-8") }
                    .getOrDefault(match.groupValues[2])
                normalizeAtDisplay(decoded)
            }
        }
        if (working.contains("IcaAt", ignoreCase = true)) {
            working = applyRegex(working, ICA_AT_REGEX) { match ->
                normalizeAtDisplay(decodeXmlEntities(match.groupValues[2]))
            }
        }
        return working to shifted.toList()
    }

    fun stripAtMarkupToPlainText(raw: String): String =
        stripAtMarkupWithOrderShift(raw, emptyList()).first

    fun normalizeForwardJsonCode(rawCode: String): String {
        val trimmed = rawCode.trim()
        if (!trimmed.startsWith("{")) return rawCode
        val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return rawCode
        if (obj.optString("app") != "com.tencent.multimsg") return trimmed
        val existingExtra = obj.opt("extra")
        if (existingExtra !is String || existingExtra.isBlank()) {
            val detail = obj.optJSONObject("meta")?.optJSONObject("detail")
            val resId = detail?.optString("resid", "").orEmpty().trim()
            val uniseq = detail?.optString("uniseq", "").orEmpty().trim()
            if (resId.isNotEmpty() && uniseq.isNotEmpty()) {
                obj.put("extra", JSONObject().put("tsum", 1).put("filename", uniseq).toString())
                return obj.toString()
            }
        }
        return trimmed
    }

    fun formatImageFilePreview(file: MessageFile): String {
        val custom = file.summary?.trim()?.takeIf { it.isNotEmpty() }
        if (custom != null) return custom
        return if (MessageVisualClassifier.isDeclaredSticker(file)) "[表情]" else "[图片]"
    }

    fun formatImageFilesPreview(imageFiles: List<MessageFile>): String {
        val custom = imageFiles.firstOrNull { !it.summary.isNullOrBlank() }?.summary?.trim()
        if (!custom.isNullOrEmpty()) return custom
        return if (imageFiles.all { MessageVisualClassifier.isDeclaredSticker(it) }) "[表情]" else "[图片]"
    }

    fun formatForwardDialogPreview(
        message: Message,
        plainText: String,
        maxLength: Int = 60,
    ): String {
        val clean = plainText.trim()
        if (clean.isNotBlank()) return clean.take(maxLength)
        val video = message.files.firstOrNull { it.isVideo }
        if (video != null) {
            val name = video.name?.trim().orEmpty()
            return if (name.isNotEmpty()) "[视频] $name".take(maxLength) else "[视频]"
        }
        if (message.files.any { it.isAudio }) return "[语音]"
        val imageFiles = message.files.filter { it.isImage }
        if (imageFiles.isNotEmpty()) {
            return formatImageFilesPreview(imageFiles).take(maxLength)
        }
        val otherFile = message.files.firstOrNull()
        if (otherFile != null) {
            val name = otherFile.name?.trim().orEmpty()
            return if (name.isNotEmpty()) "[文件] $name".take(maxLength) else "[文件]"
        }
        return "[消息]"
    }

    fun parseForwardCard(content: String, code: String?): ForwardCardInfo? {
        if (code.isNullOrBlank() &&
            !content.contains("[Forward:") &&
            !content.contains("[NestedForward:")
        ) {
            return null
        }
        if (content.length <= MAX_CACHEABLE_CONTENT_LEN && (code == null || code.length <= MAX_CACHEABLE_CODE_LEN)) {
            return forwardCardCache.getOrPut(CardCacheKey(content, code)) {
                parseForwardCardUncached(content, code)
            }
        }
        return parseForwardCardUncached(content, code)
    }

    private fun parseForwardCardUncached(content: String, code: String?): ForwardCardInfo? {
        val forwardMatch = if ("[Forward:" in content) FORWARD_MARKER_REGEX.find(content) else null
        val nestedMatch = if ("[NestedForward:" in content) NESTED_FORWARD_MARKER_REGEX.find(content) else null
        val markerResId = forwardMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val markerNested = nestedMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()

        var codeResId = ""
        var codeFileName = ""
        var title = ""
        val previewLines = mutableListOf<String>()
        var footer = ""

        val cleanCode = code?.trim().orEmpty()
        if (cleanCode.startsWith("{")) {
            runCatching {
                val root = JSONObject(cleanCode)
                val detail = root.optJSONObject("meta")?.optJSONObject("detail")
                if (detail != null) {
                    codeResId = detail.optString("resid", "").trim()
                    codeFileName = detail.optString("uniseq", "").trim()
                    title = detail.optString("source", "").ifBlank { detail.optString("title", "") }.trim()
                    val newsArr = detail.optJSONArray("news")
                    if (newsArr != null) {
                        for (i in 0 until newsArr.length()) {
                            val line = when (val item = newsArr.opt(i)) {
                                is JSONObject -> item.optString("text", "")
                                is String -> item
                                else -> ""
                            }.trim()
                            if (line.isNotEmpty()) previewLines.add(line)
                        }
                    }
                    footer = detail.optString("summary", "")
                        .ifBlank { root.optString("prompt", "") }
                        .ifBlank { root.optString("desc", "") }
                        .trim()
                }
            }
        } else if (cleanCode.contains("<")) {
            codeResId = XML_RESID_REGEX.find(cleanCode)?.groupValues?.getOrNull(2)?.trim().orEmpty()
            codeFileName = XML_FILENAME_REGEX.find(cleanCode)?.groupValues?.getOrNull(2)?.trim().orEmpty()
            val titles = XML_TITLE_REGEX.findAll(cleanCode)
                .map { decodeXmlEntities(unwrapCdata(it.groupValues[1])).trim() }
                .filter { it.isNotEmpty() }
                .toList()
            if (titles.isNotEmpty()) {
                title = titles[0]
                previewLines.addAll(titles.drop(1))
            }
            val rawSummary = XML_SUMMARY_REGEX.find(cleanCode)?.groupValues?.getOrNull(1)
                ?: XML_BRIEF_REGEX.find(cleanCode)?.groupValues?.getOrNull(2)
                ?: ""
            footer = decodeXmlEntities(unwrapCdata(rawSummary)).trim()
        }

        val ownResId = markerResId.ifBlank { codeResId }
        val nestedName = codeFileName.ifBlank { markerNested }
        val effectiveResId = ownResId.ifBlank { markerNested }
        if (effectiveResId.isBlank() && forwardMatch == null && nestedMatch == null) {
            return null
        }
        val cleanFooter = footer.trim().removePrefix("[").removeSuffix("]").ifBlank { "查看转发消息" }
        return ForwardCardInfo(
            resId = effectiveResId,
            fileName = "MultiMsg",
            nestedFileName = nestedName,
            fallbackResId = ownResId,
            title = title.ifBlank { "聊天记录" },
            previewLines = previewLines.take(4),
            footer = cleanFooter,
        )
    }

    fun isForwardErrorResult(messages: List<Message>): Boolean =
        messages.size == 1 &&
            messages[0].senderId == 0L &&
            (messages[0].id == "0" || messages[0].username == "错误")

    fun resolveNestedForwardCard(parent: ForwardCardInfo, nested: ForwardCardInfo): ForwardCardInfo {
        if (parent.resId.isNotBlank() && nested.nestedFileName.isNotBlank()) {
            val fallback = nested.fallbackResId
                .ifBlank { nested.resId.takeIf { it != nested.nestedFileName }.orEmpty() }
            return nested.copy(
                resId = parent.resId,
                fileName = nested.nestedFileName,
                fallbackResId = fallback,
            )
        }
        return nested.copy(
            resId = nested.resId.ifBlank { parent.resId },
            fileName = "MultiMsg",
            fallbackResId = "",
        )
    }

    fun stripForwardMarkers(content: String): String {
        val hasForward = "[Forward:" in content
        val hasNested = "[NestedForward:" in content
        if (!hasForward && !hasNested) return content.trim()
        var stripped = content
        if (hasForward) stripped = FORWARD_MARKER_REGEX.replace(stripped, "")
        if (hasNested) stripped = NESTED_FORWARD_MARKER_REGEX.replace(stripped, "")
        return stripped.trim()
    }

    fun parseRichCard(content: String, code: String?): RichCardInfo? {
        if (code.isNullOrBlank()) return null
        if (content.length <= MAX_CACHEABLE_CONTENT_LEN && code.length <= MAX_CACHEABLE_CODE_LEN) {
            return richCardCache.getOrPut(CardCacheKey(content, code)) {
                parseRichCardInternal(content, code, checkForward = true)
            }
        }
        return parseRichCardInternal(content, code, checkForward = true)
    }

    private fun parseRichCardInternal(
        content: String,
        code: String?,
        checkForward: Boolean,
    ): RichCardInfo? {
        val cleanCode = code?.trim().orEmpty()
        if (cleanCode.isEmpty()) return null
        if (checkForward && parseForwardCard(content, cleanCode) != null) return null

        if (cleanCode[0] == '{') {
            val root = runCatching { JSONObject(cleanCode) }.getOrNull() ?: return null
            val prompt = cleanCardPrompt(root.optNullableText("prompt").orEmpty())
            val rootDesc = root.optNullableText("desc").orEmpty()
            val appName = root.optNullableText("app").orEmpty()
            val meta = root.optJSONObject("meta")

            var subKey: String? = null
            var subObj: JSONObject? = null
            if (meta != null) {
                for (candidate in PREFERRED_CARD_META_KEYS) {
                    val found = meta.optJSONObject(candidate)
                    if (found != null) {
                        subKey = candidate
                        subObj = found
                        break
                    }
                }
                if (subObj == null) {
                    val keys = meta.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val found = meta.optJSONObject(k)
                        if (found != null) {
                            subKey = k
                            subObj = found
                            break
                        }
                    }
                }
            }

            val rawSubTitle = subObj?.optNullableText("title")?.let(::decodeXmlEntities).orEmpty()
            val rawSubDesc = subObj?.optNullableText("desc")?.let(::decodeXmlEntities).orEmpty()
            val rawSubName = subObj?.optNullableText("name")?.let(::decodeXmlEntities).orEmpty()
            val rawSubAddress = subObj?.optNullableText("address")?.let(::decodeXmlEntities).orEmpty()
            val rawSubTag = subObj?.optNullableText("tag")?.let(::decodeXmlEntities).orEmpty()
            val nestedAppTitle = subObj?.optJSONObject("app")?.optNullableText("title")?.let(::decodeXmlEntities).orEmpty()
            val decodedRootDesc = decodeXmlEntities(rootDesc)
            val decodedPrompt = decodeXmlEntities(prompt)

            val isMiniAppDetail = subKey == "detail_1" && rawSubTag.isEmpty() && rawSubTitle.isNotEmpty() && rawSubDesc.isNotEmpty()
            val title = if (isMiniAppDetail) {
                rawSubDesc
            } else {
                rawSubTitle.ifEmpty {
                    rawSubName.ifEmpty {
                        rawSubDesc.ifEmpty {
                            decodedRootDesc.ifEmpty { decodedPrompt }
                        }
                    }
                }
            }
            val rawPreviewField = subObj?.optNullableText("preview").orEmpty()
            val summaryCandidate = run {
                val c1 = if (isMiniAppDetail) decodedRootDesc else rawSubDesc
                if (c1.isNotEmpty() && c1 != title) return@run c1
                val c2 = subObj?.optNullableText("summary")?.let(::decodeXmlEntities).orEmpty()
                if (c2.isNotEmpty() && c2 != title) return@run c2
                if (rawSubAddress.isNotEmpty() && rawSubAddress != title) return@run rawSubAddress
                if (rawPreviewField.isNotEmpty() && !isCardAssetUrl(rawPreviewField)) {
                    val c4 = decodeXmlEntities(rawPreviewField)
                    if (c4 != title) return@run c4
                }
                if (decodedRootDesc.isNotEmpty() && decodedRootDesc != title) return@run decodedRootDesc
                ""
            }

            val sourceTag = when {
                rawSubTag.isNotEmpty() -> rawSubTag
                isMiniAppDetail -> rawSubTitle
                nestedAppTitle.isNotEmpty() -> nestedAppTitle
                decodedPrompt.isNotEmpty() && decodedPrompt != title && decodedPrompt != summaryCandidate -> decodedPrompt
                else -> null
            }

            val iconUrl =
                subObj?.optNullableText("icon")?.let(::normalizeCardAssetUrl)
                    ?: subObj?.optNullableText("appicon")?.let(::normalizeCardAssetUrl)
                    ?: subObj?.optNullableText("tagIcon")?.let(::normalizeCardAssetUrl)
                    ?: subObj?.optNullableText("tag_icon")?.let(::normalizeCardAssetUrl)
                    ?: root.optNullableText("icon")?.let(::normalizeCardAssetUrl)

            val previewCandidate =
                rawPreviewField.takeIf { it.isNotEmpty() }?.let(::normalizeCardAssetUrl)
                    ?: subObj?.optNullableText("pic")?.let(::normalizeCardAssetUrl)
                    ?: subObj?.optNullableText("cover")?.let(::normalizeCardAssetUrl)
                    ?: subObj?.optNullableText("qqdocurl")?.takeIf(::looksLikeImageUrl)?.let(::normalizeCardAssetUrl)
                    ?: iconUrl

            val jumpUrl =
                subObj?.optNullableText("jumpUrl")?.let(::normalizeCardHttpUrl)
                    ?: subObj?.optNullableText("pcJumpUrl")?.let(::normalizeCardHttpUrl)
                    ?: subObj?.optNullableText("contentJumpUrl")?.let(::normalizeCardHttpUrl)
                    ?: subObj?.optNullableText("qqdocurl")?.let(::normalizeCardHttpUrl)
                    ?: subObj?.optNullableText("musicUrl")?.let(::normalizeCardHttpUrl)
                    ?: subObj?.optNullableText("docurl")?.let(::normalizeCardHttpUrl)
                    ?: subObj?.optNullableText("appurl")?.let(::normalizeCardHttpUrl)
                    ?: subObj?.optNullableText("url")?.let(::normalizeCardHttpUrl)
                    ?: root.optNullableText("pcJumpUrl")?.let(::normalizeCardHttpUrl)
                    ?: root.optNullableText("url")?.let(::normalizeCardHttpUrl)

            if (title.isEmpty() && summaryCandidate.isEmpty() && sourceTag.isNullOrEmpty()) {
                return null
            }
            val appLabel = sourceTag ?: mapAppNameToLabel(appName)
            return RichCardInfo(
                appLabel = appLabel,
                title = title.ifEmpty { appLabel },
                desc = summaryCandidate,
                previewUrl = previewCandidate,
                jumpUrl = jumpUrl,
                iconUrl = iconUrl,
                sourceTag = sourceTag,
            )
        }

        if (cleanCode.contains("<")) {
            val rawTitle = XML_TITLE_REGEX.find(cleanCode)?.groupValues?.getOrNull(1)
                ?.let { decodeXmlEntities(unwrapCdata(it)).trim() }
                .orEmpty()
            val rawSummary = XML_SUMMARY_REGEX.find(cleanCode)?.groupValues?.getOrNull(1)
                ?.let { decodeXmlEntities(unwrapCdata(it)).trim() }
                .orEmpty()
            val brief = XML_BRIEF_REGEX.find(cleanCode)?.groupValues?.getOrNull(2)
                ?.let { cleanCardPrompt(decodeXmlEntities(unwrapCdata(it))) }
                .orEmpty()
            val sourceName = XML_SOURCE_NAME_REGEX.find(cleanCode)?.groupValues?.getOrNull(2)
                ?.let { decodeXmlEntities(unwrapCdata(it)).trim() }
                .orEmpty()
            val iconUrl = XML_SOURCE_ICON_REGEX.find(cleanCode)?.groupValues?.getOrNull(2)
                ?.let { decodeXmlEntities(it).trim() }
                ?.let(::normalizeCardAssetUrl)
            val previewUrl = XML_PICTURE_COVER_REGEX.find(cleanCode)?.groupValues?.getOrNull(2)
                ?.let { decodeXmlEntities(it).trim() }
                ?.let(::normalizeCardAssetUrl)
                ?: iconUrl
            val jumpUrl = XML_URL_ATTR_REGEX.find(cleanCode)?.groupValues?.getOrNull(2)
                ?.let { decodeXmlEntities(it).trim() }
                ?.let(::normalizeCardHttpUrl)

            val title = rawTitle.ifEmpty { brief }
            val desc = rawSummary.takeIf { it != title }.orEmpty()
            val sourceTag = sourceName.ifEmpty { brief.takeIf { it.isNotEmpty() && it != title } }.orEmpty().ifEmpty { null }
            if (title.isEmpty() && desc.isEmpty() && sourceTag == null) return null
            val appLabel = sourceTag ?: "卡片分享"
            return RichCardInfo(
                appLabel = appLabel,
                title = title.ifEmpty { appLabel },
                desc = desc,
                previewUrl = previewUrl,
                jumpUrl = jumpUrl,
                iconUrl = iconUrl,
                sourceTag = sourceTag,
            )
        }
        return null
    }

    fun isRedundantCardContent(content: String, richCard: RichCardInfo, code: String? = null): Boolean {
        val trimmed = replaceFacesAndMentionsPlain(content).trim()
        if (trimmed.isEmpty()) return true
        val lines = trimmed.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return true
        val normalizedCode = code?.takeIf { it.isNotBlank() }?.let(::normalizeCodeForUrlSearch)
        val titleBlank = richCard.title.isBlank()
        val descBlank = richCard.desc.isBlank()
        val titleAndDesc = when {
            !titleBlank && !descBlank -> "${richCard.title} ${richCard.desc}".trim()
            !titleBlank -> richCard.title.trim()
            !descBlank -> richCard.desc.trim()
            else -> ""
        }
        val textMatches = HashSet<String>(6).apply {
            if (!titleBlank) add(richCard.title)
            if (!descBlank) add(richCard.desc)
            richCard.sourceTag?.takeIf { it.isNotBlank() }?.let(::add)
            if (richCard.appLabel.isNotBlank()) add(richCard.appLabel)
            if (titleAndDesc.isNotBlank()) add(titleAndDesc)
        }
        val normJump = richCard.jumpUrl?.let(::normalizeComparableUrl)
        var jumpHost: String? = null
        var jumpHostResolved = false
        for (line in lines) {
            val redundant = isRedundantCardLine(
                line = line,
                textMatches = textMatches,
                normJump = normJump,
                normalizedCode = normalizedCode,
                jumpHostProvider = {
                    if (!jumpHostResolved) {
                        jumpHostResolved = true
                        jumpHost = normJump?.let { runCatching { URI(it).host?.lowercase() }.getOrNull() }
                    }
                    jumpHost
                },
            )
            if (!redundant) return false
        }
        return true
    }

    fun filterRedundantCardFiles(
        files: List<im.yunluo7.hikaria.model.MessageFile>,
        richCard: RichCardInfo?,
    ): List<im.yunluo7.hikaria.model.MessageFile> {
        if (richCard == null || files.isEmpty()) return files
        val normPreview = richCard.previewUrl?.let(::normalizeComparableUrl)
        val normIcon = richCard.iconUrl?.let(::normalizeComparableUrl)
        if (normPreview == null && normIcon == null) return files
        return files.filterNot { file ->
            if (!file.isImage || file.url.isBlank()) {
                false
            } else {
                val u = normalizeComparableUrl(file.url)
                u == normPreview || u == normIcon
            }
        }
    }

    private inline fun isRedundantCardLine(
        line: String,
        textMatches: Set<String>,
        normJump: String?,
        normalizedCode: String?,
        jumpHostProvider: () -> String?,
    ): Boolean {
        if (line in CARD_PLACEHOLDER_TEXTS) return true
        if (line.startsWith("[JSON]", ignoreCase = true) || line.startsWith("[XML]", ignoreCase = true)) {
            return true
        }
        if (line in textMatches) return true
        val unbracketed = cleanCardPrompt(line)
        if (unbracketed !== line && unbracketed in textMatches) return true
        if (line.isNotEmpty() && line[0] == '[') {
            val withoutLeadingTag = CARD_LEADING_TAG_REGEX.replaceFirst(line, "").trim()
            if (withoutLeadingTag.isNotEmpty() && withoutLeadingTag in textMatches) {
                return true
            }
        }
        if ((line.startsWith("http://", ignoreCase = true) || line.startsWith("https://", ignoreCase = true)) &&
            !line.any { it.isWhitespace() }
        ) {
            val normLine = normalizeComparableUrl(line)
            if (normJump != null && normLine == normJump) return true
            if (normalizedCode != null &&
                (normLine in normalizedCode || decodeXmlEntities(line).trim() in normalizedCode)
            ) {
                return true
            }
            if (normJump != null) {
                val lineHost = runCatching { URI(normLine).host?.lowercase() }.getOrNull()
                val jumpHost = jumpHostProvider()
                if (!lineHost.isNullOrBlank() && lineHost == jumpHost) return true
            }
        }
        return false
    }

    private fun normalizeCodeForUrlSearch(rawCode: String): String =
        decodeXmlEntities(rawCode)
            .replace("\\/", "/")
            .replace("http://", "https://", ignoreCase = true)

    private fun normalizeComparableUrl(rawUrl: String): String {
        val clean = decodeXmlEntities(rawUrl).trim().replace("\\/", "/")
        return when {
            clean.startsWith("http://", ignoreCase = true) -> "https://" + clean.substring(7)
            clean.startsWith("//") -> "https:$clean"
            else -> clean
        }
    }

    fun parseInlineCommandUrl(rawUrl: String): InlineCommandAction? {
        val clean = rawUrl.trim()
        if (clean.isEmpty()) return null
        val uri = runCatching { URI(clean) }.getOrNull() ?: return null
        if (!uri.scheme.equals("mqqapi", ignoreCase = true) ||
            !uri.host.equals("aio", ignoreCase = true) ||
            uri.path != "/inlinecmd"
        ) {
            return null
        }
        val query = uri.rawQuery ?: return null
        var command = ""
        var reply = false
        for (pair in query.split('&')) {
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            val key = pair.substring(0, eq)
            val valRaw = pair.substring(eq + 1)
            val decoded = runCatching { URLDecoder.decode(valRaw, "UTF-8") }.getOrDefault(valRaw)
            if (key == "command") command = decoded
            else if (key == "reply") reply = decoded.equals("true", ignoreCase = true)
        }
        if (command.isEmpty()) return null
        return InlineCommandAction(command = command, reply = reply)
    }

    fun isExternalHttpUrl(rawUrl: String): Boolean = normalizeCardHttpUrl(rawUrl) != null

    fun formatCardSourcePretty(code: String): String {
        val trimmed = code.trim()
        if (trimmed.startsWith("{")) {
            return runCatching { JSONObject(trimmed).toString(2) }.getOrElse { trimmed }
        }
        return trimmed
    }

    private fun JSONObject.optNullableText(key: String): String? {
        val value = opt(key)
        if (value == null || value === JSONObject.NULL) return null
        val s = (if (value is String) value else value.toString()).trim()
        return s.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
    }

    private fun cleanCardPrompt(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.length >= 2 &&
            trimmed.startsWith('[') &&
            trimmed.endsWith(']') &&
            trimmed.indexOf(']') == trimmed.lastIndex
        ) {
            return trimmed.substring(1, trimmed.length - 1).trim()
        }
        return trimmed
    }

    private fun isCardAssetUrl(raw: String?): Boolean {
        val clean = raw?.trim()?.lowercase().orEmpty()
        return clean.startsWith("http://") || clean.startsWith("https://") || clean.startsWith("//")
    }

    private fun normalizeCardAssetUrl(raw: String): String? {
        val clean = decodeXmlEntities(raw).trim()
        if (clean.isEmpty()) return null
        return when {
            clean.startsWith("https://", ignoreCase = true) || clean.startsWith("http://", ignoreCase = true) -> clean
            clean.startsWith("//") -> "https:$clean"
            looksLikeSchemalessAssetUrl(clean) -> "https://$clean"
            else -> null
        }
    }

    private fun looksLikeSchemalessAssetUrl(clean: String): Boolean {
        val slashIdx = clean.indexOf('/')
        if (slashIdx <= 0) return false
        if (clean.any { it.isWhitespace() }) return false
        val hostPart = clean.substring(0, slashIdx)
        return '.' in hostPart && ':' !in hostPart
    }

    private fun normalizeCardHttpUrl(raw: String): String? {
        val clean = decodeXmlEntities(raw).trim()
        return when {
            clean.startsWith("https://", ignoreCase = true) || clean.startsWith("http://", ignoreCase = true) -> clean
            clean.startsWith("//") -> "https:$clean"
            else -> null
        }
    }

    private fun looksLikeImageUrl(raw: String): Boolean {
        val lower = raw.trim().substringBefore('?').lowercase()
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") ||
            lower.endsWith(".webp") || lower.endsWith(".gif")
    }

    private fun mapAppNameToLabel(appName: String): String {
        val lower = appName.lowercase()
        return when {
            "miniapp" in lower -> "QQ小程序"
            "music" in lower -> "音乐分享"
            "location" in lower || "map" in lower -> "位置分享"
            "structmsg" in lower || "news" in lower -> "链接分享"
            else -> "卡片消息"
        }
    }

    fun toPlainPreviewText(content: String, code: String? = null, isMarkdown: Boolean = false): String {
        if (content.isEmpty() && code.isNullOrBlank()) return ""
        if (content.length <= MAX_CACHEABLE_CONTENT_LEN && (code == null || code.length <= MAX_CACHEABLE_CODE_LEN)) {
            return plainPreviewCache.getOrPut(PreviewCacheKey(content, code, isMarkdown)) {
                toPlainPreviewTextUncached(content, code, isMarkdown)
            }
        }
        return toPlainPreviewTextUncached(content, code, isMarkdown)
    }

    private fun toPlainPreviewTextUncached(content: String, code: String?, isMarkdown: Boolean): String {
        val cleanedContent = MessageMarkdownParser.stripMetadataLines(content)
        val hasCode = !code.isNullOrBlank()
        val card = if (hasCode || "[Forward:" in cleanedContent || "[NestedForward:" in cleanedContent) {
            parseForwardCard(cleanedContent, code)
        } else {
            null
        }
        val base = stripForwardMarkers(cleanedContent)
        val decoded = replaceFacesAndMentionsPlain(base).trim()
        if (card != null) {
            val preview = if (decoded.isBlank()) "[${card.title}]" else "[${card.title}] $decoded"
            return localizePreviewPlaceholders(preview)
        }
        val rich = if (hasCode) parseRichCard(cleanedContent, code) else null
        if (rich != null && (decoded.isBlank() || isRedundantCardContent(decoded, rich, code))) {
            val tag = rich.sourceTag ?: rich.appLabel
            val summary = rich.title.ifBlank { rich.desc }
            val preview = when {
                tag.isNotBlank() && tag != summary && summary.isNotBlank() -> "[$tag] $summary"
                tag.isNotBlank() && tag != summary -> "[$tag]"
                summary.isNotBlank() -> summary
                else -> decoded
            }
            return localizePreviewPlaceholders(preview)
        }
        val plain = if (isMarkdown) {
            MessageMarkdownParser.toPlainText(decoded).trim()
        } else {
            decoded
        }
        return localizePreviewPlaceholders(plain)
    }

    fun parseStandaloneFaceContent(
        content: String,
        allowUnicodeEmoji: Boolean = false,
    ): StandaloneFaceContent? {
        if (content.isEmpty()) return null
        if (content.length <= 256) {
            val cache = if (allowUnicodeEmoji) standaloneFaceWithEmojiCache else standaloneFaceNoEmojiCache
            return cache.getOrPut(content) {
                parseStandaloneFaceContentUncached(content, allowUnicodeEmoji)
            }
        }
        return parseStandaloneFaceContentUncached(content, allowUnicodeEmoji)
    }

    private fun parseStandaloneFaceContentUncached(
        content: String,
        allowUnicodeEmoji: Boolean,
    ): StandaloneFaceContent? {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed[0] == '[' && trimmed[trimmed.lastIndex] == ']') {
            if (trimmed.startsWith("[QLottie:")) {
                val lottieMatch = FULL_QLOTTIE_REGEX.matchEntire(trimmed)
                if (lottieMatch != null) {
                    val packId = lottieMatch.groupValues[1].toIntOrNull() ?: return null
                    val faceId = lottieMatch.groupValues[2].toIntOrNull() ?: return null
                    if (QqFaceCatalog.assetUri(faceId) == null) return null
                    val resultId = lottieMatch.groupValues.getOrNull(3)?.toIntOrNull()
                    return StandaloneFaceContent.SuperEmoji(
                        faceId = faceId,
                        label = QqFaceCatalog.displayName(faceId),
                        packId = packId,
                        resultId = resultId,
                    )
                }
            }
            if (trimmed.startsWith("[Face:")) {
                val faces = parsePureFaceTokens(trimmed)
                if (faces != null) {
                    return StandaloneFaceContent.Faces(faces)
                }
            }
        }
        if (allowUnicodeEmoji) {
            val emojis = AnimatedEmojiCatalog.parseStandaloneEmojis(trimmed)
            if (emojis != null) {
                return StandaloneFaceContent.UnicodeEmojis(emojis)
            }
        }
        return null
    }

    // Zero-regex single-pass parser for 1..3 `[Face: N]` tokens separated only by whitespace.
    private fun parsePureFaceTokens(trimmed: String): List<FormattedSegment.Face>? {
        val len = trimmed.length
        var i = 0
        var faces: ArrayList<FormattedSegment.Face>? = null
        while (i < len) {
            while (i < len && trimmed[i].isWhitespace()) i++
            if (i >= len) break
            if (!trimmed.regionMatches(i, "[Face:", 0, 6)) return null
            i += 6
            while (i < len && trimmed[i].isWhitespace()) i++
            val digitStart = i
            var id = 0
            while (i < len) {
                val c = trimmed[i]
                if (c in '0'..'9') {
                    val next = id * 10 + (c - '0')
                    if (next < id) return null
                    id = next
                    i++
                } else {
                    break
                }
            }
            if (i == digitStart || i >= len || trimmed[i] != ']') return null
            i++
            if (!QqFaceCatalog.hasAsset(id)) return null
            val list = faces ?: ArrayList<FormattedSegment.Face>(3).also { faces = it }
            if (list.size >= 3) return null
            list.add(FormattedSegment.Face(id = id, label = QqFaceCatalog.displayName(id)))
        }
        return faces?.takeIf { it.isNotEmpty() }
    }

    fun tokenizeRichText(
        content: String,
        tokenizeUnicodeEmoji: Boolean = false,
    ): List<FormattedSegment> {
        if (content.isEmpty()) return emptyList()
        if (content.length <= MAX_CACHEABLE_CONTENT_LEN) {
            val cache = if (tokenizeUnicodeEmoji) richTextWithEmojiCache else richTextNoEmojiCache
            return cache.getOrPut(content) {
                tokenizeRichTextUncached(content, tokenizeUnicodeEmoji)
            }
        }
        return tokenizeRichTextUncached(content, tokenizeUnicodeEmoji)
    }

    private fun tokenizeRichTextUncached(
        content: String,
        tokenizeUnicodeEmoji: Boolean,
    ): List<FormattedSegment> {
        var hasLt = false
        var hasBracket = false
        var hasColon = false
        for (i in 0 until content.length) {
            when (content[i]) {
                '<' -> hasLt = true
                '[' -> hasBracket = true
                ':' -> hasColon = true
            }
        }

        if (!hasLt && !hasBracket) {
            val baseSegments = if (hasColon) {
                tokenizeUrls(content)
            } else {
                listOf(FormattedSegment.Plain(content))
            }
            return if (tokenizeUnicodeEmoji) expandAnimatedEmojis(baseSegments) else baseSegments
        }

        var normalized = content
        if (hasLt && normalized.contains("IcalinguaAt", ignoreCase = true)) {
            normalized = LEGACY_AT_REGEX.replace(normalized) { match ->
                val qq = match.groupValues[1]
                val decoded = runCatching { URLDecoder.decode(match.groupValues[2], "UTF-8") }
                    .getOrDefault(match.groupValues[2])
                "<IcaAt qq=$qq>${encodeXmlEntities(decoded)}</IcaAt>"
            }
        }
        if (hasBracket && normalized.contains("[QLottie:")) {
            normalized = QLOTTIE_REGEX.replace(normalized) { m -> "[Face: ${m.groupValues[1]}]" }
        }
        val baseSegments = run {
            val firstMatch = INLINE_TOKEN_REGEX.find(normalized)
            if (firstMatch == null) {
                if (hasColon) tokenizeUrls(normalized) else listOf(FormattedSegment.Plain(normalized))
            } else {
                val segments = ArrayList<FormattedSegment>(6)
                var cursor = 0
                var match: MatchResult? = firstMatch
                while (match != null) {
                    if (match.range.first > cursor) {
                        appendUrlSegments(normalized, cursor, match.range.first, segments)
                    }
                    val rawQq = match.groupValues[1]
                    if (rawQq.isNotEmpty()) {
                        val qq = if (isAllMentionToken(rawQq)) 0L else (rawQq.toLongOrNull() ?: 0L)
                        val name = normalizeAtDisplay(decodeXmlEntities(match.groupValues[2]))
                        segments.add(FormattedSegment.Mention(qq = qq, display = name))
                    } else {
                        val faceId = match.groupValues[3].toIntOrNull() ?: 0
                        segments.add(FormattedSegment.Face(id = faceId, label = QqFaceCatalog.displayName(faceId)))
                    }
                    cursor = match.range.last + 1
                    match = match.next()
                }
                if (cursor < normalized.length) {
                    appendUrlSegments(normalized, cursor, normalized.length, segments)
                }
                segments
            }
        }
        return if (tokenizeUnicodeEmoji) expandAnimatedEmojis(baseSegments) else baseSegments
    }

    private fun expandAnimatedEmojis(baseSegments: List<FormattedSegment>): List<FormattedSegment> {
        if (baseSegments.isEmpty()) return baseSegments
        var anyPlainHasEmoji = false
        for (segment in baseSegments) {
            if (segment is FormattedSegment.Plain && AnimatedEmojiCatalog.mayContainEmoji(segment.text)) {
                anyPlainHasEmoji = true
                break
            }
        }
        if (!anyPlainHasEmoji) return baseSegments
        var remainingBudget = AnimatedEmojiLayoutPolicy.MAX_INLINE_ANIMATED_EMOJIS_PER_MESSAGE
        var expanded: ArrayList<FormattedSegment>? = null
        for (i in baseSegments.indices) {
            val segment = baseSegments[i]
            if (segment is FormattedSegment.Plain && remainingBudget > 0 && AnimatedEmojiCatalog.mayContainEmoji(segment.text)) {
                val pieces = AnimatedEmojiCatalog.tokenizeAnimatedEmojis(segment.text, remainingBudget)
                val changed = pieces.size != 1 || pieces[0] !is FormattedSegment.Plain
                if (changed) {
                    val out = expanded ?: ArrayList<FormattedSegment>(baseSegments.size + pieces.size).also { list ->
                        for (j in 0 until i) list.add(baseSegments[j])
                        expanded = list
                    }
                    for (piece in pieces) {
                        if (piece is FormattedSegment.UnicodeEmoji) remainingBudget--
                        out.add(piece)
                    }
                    continue
                }
            }
            expanded?.add(segment)
        }
        return expanded ?: baseSegments
    }

    private fun appendUrlSegments(
        source: String,
        start: Int,
        end: Int,
        out: MutableList<FormattedSegment>,
    ) {
        if (start >= end) return
        val slice = if (start == 0 && end == source.length) source else source.substring(start, end)
        if (slice.indexOf("http") < 0 || (!slice.contains("http://") && !slice.contains("https://"))) {
            out.add(FormattedSegment.Plain(slice))
            return
        }
        var cursor = 0
        for (match in URL_REGEX.findAll(slice)) {
            val raw = match.value
            val clean = raw.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}')
            if (clean.length <= 8) continue
            if (match.range.first > cursor) {
                out.add(FormattedSegment.Plain(slice.substring(cursor, match.range.first)))
            }
            out.add(FormattedSegment.Link(clean))
            cursor = match.range.first + clean.length
        }
        if (cursor < slice.length) {
            out.add(FormattedSegment.Plain(slice.substring(cursor)))
        }
    }

    private fun tokenizeUrls(text: String): List<FormattedSegment> {
        if (text.isEmpty()) return emptyList()
        if (text.indexOf("http") < 0 || (!text.contains("http://") && !text.contains("https://"))) {
            return listOf(FormattedSegment.Plain(text))
        }
        val result = ArrayList<FormattedSegment>(4)
        appendUrlSegments(text, 0, text.length, result)
        return result
    }

    fun formatOutgoingWithMentions(rawText: String, mentions: List<AtMention>): String {
        val validMentions = mentions
            .filter { it.text.isNotEmpty() && (it.isAll || it.userId != null) }
            .distinctBy { it.text }
            .sortedByDescending { it.text.length }
        if (validMentions.isEmpty()) return rawText
        val byText = validMentions.associateBy { it.text }
        val pattern = Regex(validMentions.joinToString("|") { Regex.escape(it.text) })
        return pattern.replace(rawText) { match ->
            val mention = byText[match.value] ?: return@replace match.value
            val qqAttr = if (mention.isAll) "all" else mention.userId.toString()
            "<IcaAt qq=$qqAttr>${encodeXmlEntities(mention.text)}</IcaAt>"
        }
    }

    fun extractEditableTextAndMentions(content: String): Pair<String, List<AtMention>> {
        if (content.isEmpty()) return "" to emptyList()
        var normalized = content
        if (normalized.contains("IcalinguaAt", ignoreCase = true)) {
            normalized = LEGACY_AT_REGEX.replace(normalized) { match ->
                val qq = match.groupValues[1]
                val decoded = runCatching { URLDecoder.decode(match.groupValues[2], "UTF-8") }
                    .getOrDefault(match.groupValues[2])
                "<IcaAt qq=$qq>${encodeXmlEntities(decoded)}</IcaAt>"
            }
        }
        val mentions = mutableListOf<AtMention>()
        val seenKeys = HashSet<String>()
        val editableText = ICA_AT_REGEX.replace(normalized) { match ->
            val rawQq = match.groupValues[1]
            val display = normalizeAtDisplay(decodeXmlEntities(match.groupValues[2]))
            val isAll = isAllMentionToken(rawQq)
            val userId = if (isAll) null else rawQq.toLongOrNull()
            val key = "${if (isAll) "all" else userId?.toString() ?: ""}:$display"
            if ((isAll || userId != null) && seenKeys.add(key)) {
                mentions.add(AtMention(userId = userId, text = display, isAll = isAll))
            }
            display
        }
        return editableText to mentions
    }

    internal fun isAllMentionToken(rawQq: String): Boolean =
        rawQq.equals("all", ignoreCase = true) || rawQq == "0" || rawQq == "1"

    fun detectMentionType(content: String, selfUin: Long): MentionType {
        if (content.isEmpty() || '<' !in content) return MentionType.NONE
        val hasIcaAt = content.contains("IcaAt", ignoreCase = true)
        val hasLegacyAt = content.contains("IcalinguaAt", ignoreCase = true)
        if (!hasIcaAt && !hasLegacyAt) return MentionType.NONE

        val normalized = if (hasLegacyAt) {
            LEGACY_AT_REGEX.replace(content) { match ->
                "<IcaAt qq=${match.groupValues[1]}>${encodeXmlEntities(match.groupValues[2])}</IcaAt>"
            }
        } else {
            content
        }

        var sawAll = false
        for (match in ICA_AT_REGEX.findAll(normalized)) {
            val rawQq = match.groupValues[1]
            if (selfUin > 0L && rawQq.toLongOrNull() == selfUin) {
                return MentionType.ME
            }
            if (isAllMentionToken(rawQq)) {
                sawAll = true
            }
        }
        return if (sawAll) MentionType.ALL else MentionType.NONE
    }

    fun matchesPendingOutgoing(
        pendingContent: String,
        incomingContent: String,
        sentMentions: List<AtMention> = emptyList(),
    ): Boolean {
        if (pendingContent.trim() == incomingContent.trim()) return true
        val normalizedPending = replaceFacesAndMentionsPlain(pendingContent).replace(WHITESPACE_REGEX, " ").trim()
        val normalizedIncoming = replaceFacesAndMentionsPlain(incomingContent).replace(WHITESPACE_REGEX, " ").trim()
        if (normalizedPending.isNotEmpty() && normalizedPending == normalizedIncoming) return true

        val hasMentionSemantics = sentMentions.isNotEmpty() ||
            ICA_AT_REGEX.containsMatchIn(pendingContent) ||
            LEGACY_AT_REGEX.containsMatchIn(pendingContent) ||
            ICA_AT_REGEX.containsMatchIn(incomingContent) ||
            LEGACY_AT_REGEX.containsMatchIn(incomingContent)
        if (!hasMentionSemantics) return false

        val canonPending = canonicalizeWithMentionTokens(pendingContent, sentMentions)
        val canonIncoming = canonicalizeWithMentionTokens(incomingContent, emptyList())
        return canonPending.isNotEmpty() && canonPending == canonIncoming
    }

    private fun canonicalMentionId(rawId: String): String =
        if (isAllMentionToken(rawId)) "all" else rawId

    private fun canonicalizeWithMentionTokens(raw: String, mentions: List<AtMention>): String {
        var working = LEGACY_AT_REGEX.replace(raw) { match ->
            "\u0000AT:${canonicalMentionId(match.groupValues[1])}\u0000"
        }
        working = ICA_AT_REGEX.replace(working) { match ->
            "\u0000AT:${canonicalMentionId(match.groupValues[1])}\u0000"
        }
        if (mentions.isNotEmpty()) {
            val validMentions = mentions
                .filter { it.text.isNotEmpty() && (it.isAll || it.userId != null) }
                .distinctBy { it.text }
                .sortedByDescending { it.text.length }
            if (validMentions.isNotEmpty()) {
                val byText = validMentions.associateBy { it.text }
                val pattern = Regex(validMentions.joinToString("|") { Regex.escape(it.text) })
                working = pattern.replace(working) { match ->
                    val mention = byText[match.value] ?: return@replace match.value
                    val id = canonicalMentionId(if (mention.isAll) "all" else mention.userId.toString())
                    "\u0000AT:$id\u0000"
                }
            }
        }
        val collapsed = replaceFacesAndMentionsPlain(working)
            .replace(WHITESPACE_REGEX, " ")
            .trim()
        return SENTINEL_SPACE_REGEX.replace(collapsed, "\u0000")
    }

    // Zero-regex timestamp validation helpers matching `^(\d{1,2}:\d{2}):\d{2}$` and `^\d{1,2}:\d{2}$`.
    private fun hmsPrefixEnd(s: String): Int {
        val len = s.length
        if (len != 7 && len != 8) return -1
        val colon1 = if (len == 7) 1 else 2
        if (s[colon1] != ':' || s[colon1 + 3] != ':') return -1
        if (s[0] !in '0'..'9') return -1
        if (colon1 == 2 && s[1] !in '0'..'9') return -1
        if (s[colon1 + 1] !in '0'..'9' || s[colon1 + 2] !in '0'..'9') return -1
        if (s[colon1 + 4] !in '0'..'9' || s[colon1 + 5] !in '0'..'9') return -1
        return colon1 + 3
    }

    private fun isHmTimestamp(s: String): Boolean {
        val len = s.length
        if (len != 4 && len != 5) return false
        val colon = if (len == 4) 1 else 2
        if (s[colon] != ':') return false
        if (s[0] !in '0'..'9') return false
        if (colon == 2 && s[1] !in '0'..'9') return false
        return s[colon + 1] in '0'..'9' && s[colon + 2] in '0'..'9'
    }

    internal fun formatHmFast(hour: Int, minute: Int): String {
        val chars = CharArray(5)
        chars[0] = ('0'.code + hour / 10).toChar()
        chars[1] = ('0'.code + hour % 10).toChar()
        chars[2] = ':'
        chars[3] = ('0'.code + minute / 10).toChar()
        chars[4] = ('0'.code + minute % 10).toChar()
        return String(chars)
    }

    private fun formatHmsFast(hour: Int, minute: Int, second: Int): String {
        val chars = CharArray(8)
        chars[0] = ('0'.code + hour / 10).toChar()
        chars[1] = ('0'.code + hour % 10).toChar()
        chars[2] = ':'
        chars[3] = ('0'.code + minute / 10).toChar()
        chars[4] = ('0'.code + minute % 10).toChar()
        chars[5] = ':'
        chars[6] = ('0'.code + second / 10).toChar()
        chars[7] = ('0'.code + second % 10).toChar()
        return String(chars)
    }

    private fun resolveMinuteDateInfo(epochMs: Long, zoneId: ZoneId): RoomMinuteDateInfo {
        if (epochMs >= 0L) {
            val epochMinute = epochMs / 60_000L
            val key = ZoneMinuteKey(zoneId, epochMinute)
            return roomMinuteDateCache.getOrPut(key) {
                val zdt = Instant.ofEpochMilli(epochMs).atZone(zoneId)
                RoomMinuteDateInfo(
                    zoneId = zoneId,
                    epochMinute = epochMinute,
                    year = zdt.year,
                    month = zdt.monthValue,
                    day = zdt.dayOfMonth,
                    hour = zdt.hour,
                    minute = zdt.minute,
                    offsetSeconds = zdt.offset.totalSeconds,
                )
            }
        }
        val zdt = Instant.ofEpochMilli(epochMs).atZone(zoneId)
        return RoomMinuteDateInfo(
            zoneId = zoneId,
            epochMinute = Math.floorDiv(epochMs, 60_000L),
            year = zdt.year,
            month = zdt.monthValue,
            day = zdt.dayOfMonth,
            hour = zdt.hour,
            minute = zdt.minute,
            offsetSeconds = zdt.offset.totalSeconds,
        )
    }

    private fun resolveTodayDate(nowEpochMs: Long, zoneId: ZoneId): LocalDate {
        if (nowEpochMs >= 0L) {
            val epochMinute = nowEpochMs / 60_000L
            val cur = cachedToday
            if (cur != null && cur.epochMinute == epochMinute && cur.zoneId == zoneId) {
                return cur.date
            }
            val date = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
            cachedToday = CachedTodayKey(zoneId, epochMinute, date)
            return date
        }
        return Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
    }

    fun formatMessageTimestamp(
        rawTimestamp: String,
        timeMs: Long,
        showSeconds: Boolean,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val trimmed = rawTimestamp.trim()
        val epochMs = when {
            timeMs <= 0L -> 0L
            timeMs < 10_000_000_000L -> timeMs * 1000L
            else -> timeMs
        }
        val hmsEnd = hmsPrefixEnd(trimmed)
        return if (showSeconds) {
            when {
                hmsEnd > 0 -> trimmed
                epochMs > 0L -> {
                    val info = resolveMinuteDateInfo(epochMs, zoneId)
                    val second = Math.floorMod((epochMs / 1000L) + info.offsetSeconds.toLong(), 60L).toInt()
                    formatHmsFast(info.hour, info.minute, second)
                }
                else -> trimmed
            }
        } else {
            when {
                hmsEnd > 0 -> trimmed.substring(0, hmsEnd)
                isHmTimestamp(trimmed) -> trimmed
                epochMs > 0L -> {
                    val info = resolveMinuteDateInfo(epochMs, zoneId)
                    formatHmFast(info.hour, info.minute)
                }
                else -> trimmed
            }
        }
    }

    fun formatMessageTimestamp(message: Message, showSeconds: Boolean): String =
        formatMessageTimestamp(message.timestamp, message.time, showSeconds)

    fun formatRoomListTimestamp(
        utime: Long,
        rawTimestamp: String = "",
        is24Hour: Boolean = true,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val epochMs = when {
            utime <= 0L -> 0L
            utime < 10_000_000_000L -> utime * 1000L
            else -> utime
        }
        if (epochMs <= 0L) {
            return formatFallbackRoomTime(rawTimestamp, is24Hour)
        }
        val msgInfo = resolveMinuteDateInfo(epochMs, zoneId)
        val today = resolveTodayDate(nowEpochMs, zoneId)
        val timeText = formatClockTime(msgInfo.hour, msgInfo.minute, is24Hour)
        if (msgInfo.year == today.year && msgInfo.month == today.monthValue && msgInfo.day == today.dayOfMonth) {
            return timeText
        }
        return if (msgInfo.year == today.year) {
            buildString(6 + timeText.length) {
                appendTwoDigits(msgInfo.month)
                append('-')
                appendTwoDigits(msgInfo.day)
                append(' ')
                append(timeText)
            }
        } else {
            buildString(11 + timeText.length) {
                appendFourDigits(msgInfo.year)
                append('-')
                appendTwoDigits(msgInfo.month)
                append('-')
                appendTwoDigits(msgInfo.day)
                append(' ')
                append(timeText)
            }
        }
    }

    fun formatRoomListTimestamp(
        room: Room,
        is24Hour: Boolean = true,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String = formatRoomListTimestamp(
        utime = room.utime,
        rawTimestamp = room.lastMessage.timestamp,
        is24Hour = is24Hour,
        nowEpochMs = nowEpochMs,
        zoneId = zoneId,
    )

    private fun StringBuilder.appendTwoDigits(v: Int) {
        append(('0'.code + (v / 10) % 10).toChar())
        append(('0'.code + v % 10).toChar())
    }

    private fun StringBuilder.appendFourDigits(v: Int) {
        if (v in 0..9999) {
            append(('0'.code + v / 1000).toChar())
            append(('0'.code + (v / 100) % 10).toChar())
            append(('0'.code + (v / 10) % 10).toChar())
            append(('0'.code + v % 10).toChar())
        } else {
            append(v)
        }
    }

    private fun formatClockTime(hour: Int, minute: Int, is24Hour: Boolean): String {
        if (is24Hour) {
            return formatHmFast(hour, minute)
        }
        val hour12 = when (val mod = hour % 12) {
            0 -> 12
            else -> mod
        }
        val chars = CharArray(8)
        chars[0] = if (hour < 12) '上' else '下'
        chars[1] = '午'
        chars[2] = ' '
        chars[3] = ('0'.code + hour12 / 10).toChar()
        chars[4] = ('0'.code + hour12 % 10).toChar()
        chars[5] = ':'
        chars[6] = ('0'.code + minute / 10).toChar()
        chars[7] = ('0'.code + minute % 10).toChar()
        return String(chars)
    }

    private fun formatFallbackRoomTime(rawTimestamp: String, is24Hour: Boolean): String {
        val trimmed = rawTimestamp.trim()
        if (trimmed.isEmpty()) return ""
        val hmsEnd = hmsPrefixEnd(trimmed)
        val normalizedHm = if (hmsEnd > 0) trimmed.substring(0, hmsEnd) else trimmed
        if (isHmTimestamp(normalizedHm)) {
            val colon = normalizedHm.indexOf(':')
            val hour = normalizedHm.substring(0, colon).toIntOrNull()
            val minute = normalizedHm.substring(colon + 1).toIntOrNull()
            if (hour != null && minute != null && hour in 0..23 && minute in 0..59) {
                return formatClockTime(hour, minute, is24Hour)
            }
        }
        return trimmed
    }

    private fun unwrapCdata(value: String): String {
        val trimmed = value.trim()
        return if (trimmed.startsWith("<![CDATA[") && trimmed.endsWith("]]>")) {
            trimmed.substring(9, trimmed.length - 3)
        } else {
            trimmed
        }
    }
}
