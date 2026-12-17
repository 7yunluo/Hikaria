// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.model.AtMention
import im.yunluo7.hikaria.model.ForwardCardInfo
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
import java.time.ZoneId
import java.time.format.DateTimeFormatter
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

object MessageFormatter {

    private val ICA_AT_REGEX = Regex("""<IcaAt\s+qq=["']?(\d+|all)["']?>([^<]*)</IcaAt>""", RegexOption.IGNORE_CASE)
    private val LEGACY_AT_REGEX = Regex("""<IcalinguaAt\s+qq=["']?(\d+|all)["']?>([\s\S]*?)</IcalinguaAt>""", RegexOption.IGNORE_CASE)
    private val QLOTTIE_REGEX = Regex("""\[QLottie:\s*\d+\s*,\s*(\d+)(?:\s*,\s*\d+)?]""")
    private val FULL_QLOTTIE_REGEX = Regex("""^\[QLottie:\s*(\d+)\s*,\s*(\d+)(?:\s*,\s*(\d+))?]$""")
    private val FACE_REGEX = Regex("""\[Face:\s*(\d+)]""")
    private val PURE_FACES_TOKEN_REGEX = Regex("""\[Face:\s*(\d+)]""")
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
    private val CARD_PLACEHOLDER_TEXTS = setOf(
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
    private val XML_ENTITY_REGEX = Regex("""&(?:amp|lt|gt|quot|apos);""")
    private val HMS_TIMESTAMP_REGEX = Regex("""^(\d{1,2}:\d{2}):\d{2}$""")
    private val HM_TIMESTAMP_REGEX = Regex("""^\d{1,2}:\d{2}$""")
    private val MESSAGE_TIME_HMS_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.getDefault())
    private val MESSAGE_TIME_HM_FORMATTER = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
    private val ROOM_DATE_SAME_YEAR_FORMATTER = DateTimeFormatter.ofPattern("MM-dd", Locale.US)
    private val ROOM_DATE_OTHER_YEAR_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

    fun encodeXmlEntities(value: String): String = buildString(value.length) {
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

    fun decodeXmlEntities(value: String): String {
        if ('&' !in value) return value
        return value.replace(XML_ENTITY_REGEX) { match ->
            when (match.value) {
                "&amp;" -> "&"
                "&lt;" -> "<"
                "&gt;" -> ">"
                "&quot;" -> "\""
                "&apos;" -> "'"
                else -> match.value
            }
        }
    }

    fun normalizeAtDisplay(decodedName: String): String {
        val trimmed = decodedName.trim()
        return when {
            trimmed.isEmpty() -> "@"
            trimmed.startsWith("@") -> trimmed
            else -> "@$trimmed"
        }
    }

    fun formatFaceId(id: Int): String = "[${QqFaceCatalog.displayName(id)}]"

    fun localizeLastMessageUsername(username: String): String {
        val trimmed = username.trim()
        return if (trimmed.equals("You", ignoreCase = true)) "您" else username
    }

    fun localizePreviewPlaceholders(text: String): String {
        if (text.isEmpty() || '[' !in text) return text
        var current = text
            .replace("[Image]", "[图片]")
            .replace("[Sticker]", "[表情]")
            .replace("[Video]", "[视频]")
            .replace("[Audio]", "[语音]")
            .replace("[File]", "[文件]")
            .replace("[Link]", "[链接]")
            .replace("[Forward multiple messages]", "[合并转发]")
        if ("[sFace:" in current) {
            current = PREVIEW_SFACE_REGEX.replace(current) { match ->
                val name = match.groupValues[1].trim()
                if (name.isNotEmpty()) "[$name]" else "[表情]"
            }
        }
        if ("[JSON]" in current || "[XML]" in current) {
            current = PREVIEW_CARD_BEFORE_TAG_REGEX.replace(current, "")
            current = PREVIEW_CARD_WITH_TEXT_REGEX.replace(current, "[卡片] ")
            current = PREVIEW_CARD_BARE_REGEX.replace(current, "[卡片消息]")
        }
        return current
    }

    fun replaceFacesAndMentionsPlain(raw: String): String {
        if (raw.isEmpty()) return ""
        var current = raw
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
        val forwardMatch = FORWARD_MARKER_REGEX.find(content)
        val nestedMatch = NESTED_FORWARD_MARKER_REGEX.find(content)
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

    fun parseRichCard(content: String, code: String?): RichCardInfo? =
        parseRichCardInternal(content, code, checkForward = true)

    private fun parseRichCardInternal(
        content: String,
        code: String?,
        checkForward: Boolean,
    ): RichCardInfo? {
        val cleanCode = code?.trim().orEmpty()
        if (cleanCode.isEmpty()) return null
        if (checkForward && parseForwardCard(content, cleanCode) != null) return null

        if (cleanCode.startsWith("{")) {
            val root = runCatching { JSONObject(cleanCode) }.getOrNull() ?: return null
            val prompt = cleanCardPrompt(root.optNullableText("prompt").orEmpty())
            val rootDesc = root.optNullableText("desc").orEmpty()
            val appName = root.optNullableText("app").orEmpty()
            val meta = root.optJSONObject("meta")

            val preferredKeys = listOf("detail_1", "news", "music", "miniapp", "contact", "location", "detail")
            var subKey: String? = null
            var subObj: JSONObject? = null
            if (meta != null) {
                for (candidate in preferredKeys) {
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

            val isMiniAppDetail = subKey == "detail_1" && rawSubTag.isEmpty() && rawSubTitle.isNotEmpty() && rawSubDesc.isNotEmpty()
            val title = if (isMiniAppDetail) {
                rawSubDesc
            } else {
                listOf(rawSubTitle, rawSubName, rawSubDesc, decodeXmlEntities(rootDesc), decodeXmlEntities(prompt))
                    .firstOrNull { it.isNotEmpty() }
                    .orEmpty()
            }
            val rawPreviewField = subObj?.optNullableText("preview").orEmpty()
            val summaryCandidate = listOfNotNull(
                if (isMiniAppDetail) decodeXmlEntities(rootDesc).takeIf { it.isNotEmpty() } else rawSubDesc.takeIf { it.isNotEmpty() },
                subObj?.optNullableText("summary")?.let(::decodeXmlEntities),
                rawSubAddress.takeIf { it.isNotEmpty() },
                rawPreviewField.takeIf { it.isNotEmpty() && !isCardAssetUrl(it) }?.let(::decodeXmlEntities),
                decodeXmlEntities(rootDesc).takeIf { it.isNotEmpty() },
            ).firstOrNull { it != title }.orEmpty()

            val sourceTag = listOfNotNull(
                rawSubTag.takeIf { it.isNotEmpty() },
                if (isMiniAppDetail) rawSubTitle else null,
                nestedAppTitle.takeIf { it.isNotEmpty() },
                decodeXmlEntities(prompt).takeIf { it.isNotEmpty() && it != title && it != summaryCandidate },
            ).firstOrNull()

            val iconUrl = listOfNotNull(
                subObj?.optNullableText("icon"),
                subObj?.optNullableText("appicon"),
                subObj?.optNullableText("tagIcon"),
                subObj?.optNullableText("tag_icon"),
                root.optNullableText("icon"),
            ).firstNotNullOfOrNull(::normalizeCardAssetUrl)

            val previewCandidate = listOfNotNull(
                subObj?.optNullableText("preview"),
                subObj?.optNullableText("pic"),
                subObj?.optNullableText("cover"),
                subObj?.optNullableText("qqdocurl")?.takeIf(::looksLikeImageUrl),
            ).firstNotNullOfOrNull(::normalizeCardAssetUrl) ?: iconUrl

            val jumpUrl = listOfNotNull(
                subObj?.optNullableText("jumpUrl"),
                subObj?.optNullableText("pcJumpUrl"),
                subObj?.optNullableText("contentJumpUrl"),
                subObj?.optNullableText("qqdocurl"),
                subObj?.optNullableText("musicUrl"),
                subObj?.optNullableText("docurl"),
                subObj?.optNullableText("appurl"),
                subObj?.optNullableText("url"),
                root.optNullableText("pcJumpUrl"),
                root.optNullableText("url"),
            ).firstNotNullOfOrNull(::normalizeCardHttpUrl)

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
        return lines.all { line -> isRedundantCardLine(line, richCard, normalizedCode) }
    }

    fun filterRedundantCardFiles(
        files: List<im.yunluo7.hikaria.model.MessageFile>,
        richCard: RichCardInfo?,
    ): List<im.yunluo7.hikaria.model.MessageFile> {
        if (richCard == null || files.isEmpty()) return files
        val cardAssetUrls = buildSet {
            richCard.previewUrl?.let(::normalizeComparableUrl)?.let(::add)
            richCard.iconUrl?.let(::normalizeComparableUrl)?.let(::add)
        }
        if (cardAssetUrls.isEmpty()) return files
        return files.filterNot { file ->
            file.isImage && file.url.isNotBlank() && normalizeComparableUrl(file.url) in cardAssetUrls
        }
    }

    private fun isRedundantCardLine(
        line: String,
        richCard: RichCardInfo,
        normalizedCode: String?,
    ): Boolean {
        if (line in CARD_PLACEHOLDER_TEXTS) return true
        if (line.startsWith("[JSON]", ignoreCase = true) || line.startsWith("[XML]", ignoreCase = true)) {
            return true
        }
        val unbracketed = cleanCardPrompt(line)
        val withoutLeadingTag = CARD_LEADING_TAG_REGEX.replaceFirst(line, "").trim()
        val titleAndDesc = listOf(richCard.title, richCard.desc)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .trim()
        val textMatches = setOfNotNull(
            richCard.title.takeIf { it.isNotBlank() },
            richCard.desc.takeIf { it.isNotBlank() },
            richCard.sourceTag?.takeIf { it.isNotBlank() },
            richCard.appLabel.takeIf { it.isNotBlank() },
            titleAndDesc.takeIf { it.isNotBlank() },
        )
        if (line in textMatches || unbracketed in textMatches ||
            (withoutLeadingTag.isNotEmpty() && withoutLeadingTag in textMatches)
        ) {
            return true
        }
        if ((line.startsWith("http://", ignoreCase = true) || line.startsWith("https://", ignoreCase = true)) &&
            !line.any { it.isWhitespace() }
        ) {
            val normLine = normalizeComparableUrl(line)
            val normJump = richCard.jumpUrl?.let(::normalizeComparableUrl)
            if (normJump != null && normLine == normJump) return true
            if (normalizedCode != null &&
                (normLine in normalizedCode || decodeXmlEntities(line).trim() in normalizedCode)
            ) {
                return true
            }
            if (normJump != null) {
                val lineHost = runCatching { URI(normLine).host?.lowercase() }.getOrNull()
                val jumpHost = runCatching { URI(normJump).host?.lowercase() }.getOrNull()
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
        if (!has(key) || isNull(key)) return null
        val s = optString(key, "").trim()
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
        val cleanedContent = MessageMarkdownParser.stripMetadataLines(content)
        val card = parseForwardCard(cleanedContent, code)
        val base = stripForwardMarkers(cleanedContent)
        val decoded = replaceFacesAndMentionsPlain(base).trim()
        if (card != null) {
            val preview = if (decoded.isBlank()) "[${card.title}]" else "[${card.title}] $decoded"
            return localizePreviewPlaceholders(preview)
        }
        val rich = parseRichCardInternal(cleanedContent, code, checkForward = false)
        if (rich != null && (decoded.isBlank() || isRedundantCardContent(decoded, rich, code))) {
            val tag = rich.sourceTag ?: rich.appLabel
            val summary = rich.title.ifBlank { rich.desc }
            val preview = listOfNotNull(
                tag.takeIf { it.isNotBlank() && it != summary }?.let { "[$it]" },
                summary.takeIf { it.isNotBlank() },
            ).joinToString(" ").ifBlank { decoded }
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
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed[0] == '[' && trimmed.last() == ']') {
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
            val stripped = PURE_FACES_TOKEN_REGEX.replace(trimmed, "")
            if (stripped.isBlank()) {
                val faces = PURE_FACES_TOKEN_REGEX.findAll(trimmed)
                    .mapNotNull { match ->
                        val id = match.groupValues[1].toIntOrNull() ?: return@mapNotNull null
                        FormattedSegment.Face(id = id, label = QqFaceCatalog.displayName(id))
                    }
                    .toList()
                if (faces.size in 1..3 && faces.all { QqFaceCatalog.assetUri(it.id) != null }) {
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

    fun tokenizeRichText(
        content: String,
        tokenizeUnicodeEmoji: Boolean = false,
    ): List<FormattedSegment> {
        if (content.isEmpty()) return emptyList()
        var normalized = content
        if (normalized.contains("IcalinguaAt", ignoreCase = true)) {
            normalized = LEGACY_AT_REGEX.replace(normalized) { match ->
                val qq = match.groupValues[1]
                val decoded = runCatching { URLDecoder.decode(match.groupValues[2], "UTF-8") }
                    .getOrDefault(match.groupValues[2])
                "<IcaAt qq=$qq>${encodeXmlEntities(decoded)}</IcaAt>"
            }
        }
        if (normalized.contains("[QLottie:")) {
            normalized = QLOTTIE_REGEX.replace(normalized) { m -> "[Face: ${m.groupValues[1]}]" }
        }
        val baseSegments = if ('<' !in normalized && '[' !in normalized) {
            tokenizeUrls(normalized)
        } else {
            val segments = mutableListOf<FormattedSegment>()
            var cursor = 0
            for (match in INLINE_TOKEN_REGEX.findAll(normalized)) {
                if (match.range.first > cursor) {
                    segments.addAll(tokenizeUrls(normalized.substring(cursor, match.range.first)))
                }
                if (match.groupValues[1].isNotEmpty()) {
                    val rawQq = match.groupValues[1]
                    val qq = if (isAllMentionToken(rawQq)) 0L else (rawQq.toLongOrNull() ?: 0L)
                    val name = normalizeAtDisplay(decodeXmlEntities(match.groupValues[2]))
                    segments.add(FormattedSegment.Mention(qq = qq, display = name))
                } else {
                    val faceId = match.groupValues[3].toIntOrNull() ?: 0
                    segments.add(FormattedSegment.Face(id = faceId, label = QqFaceCatalog.displayName(faceId)))
                }
                cursor = match.range.last + 1
            }
            if (cursor < normalized.length) {
                segments.addAll(tokenizeUrls(normalized.substring(cursor)))
            }
            segments
        }
        if (!tokenizeUnicodeEmoji || baseSegments.isEmpty()) return baseSegments
        var remainingBudget = AnimatedEmojiLayoutPolicy.MAX_INLINE_ANIMATED_EMOJIS_PER_MESSAGE
        val expanded = ArrayList<FormattedSegment>(baseSegments.size)
        for (segment in baseSegments) {
            if (segment is FormattedSegment.Plain && remainingBudget > 0) {
                val pieces = AnimatedEmojiCatalog.tokenizeAnimatedEmojis(segment.text, remainingBudget)
                for (piece in pieces) {
                    if (piece is FormattedSegment.UnicodeEmoji) remainingBudget--
                    expanded.add(piece)
                }
            } else {
                expanded.add(segment)
            }
        }
        return expanded
    }

    private fun tokenizeUrls(text: String): List<FormattedSegment> {
        if (text.isEmpty()) return emptyList()
        if (!text.contains("http://") && !text.contains("https://")) {
            return listOf(FormattedSegment.Plain(text))
        }
        val result = mutableListOf<FormattedSegment>()
        var cursor = 0
        for (match in URL_REGEX.findAll(text)) {
            val raw = match.value
            val clean = raw.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}')
            if (clean.length <= 8) continue
            if (match.range.first > cursor) {
                result.add(FormattedSegment.Plain(text.substring(cursor, match.range.first)))
            }
            result.add(FormattedSegment.Link(clean))
            cursor = match.range.first + clean.length
        }
        if (cursor < text.length) {
            result.add(FormattedSegment.Plain(text.substring(cursor)))
        }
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
        if (content.isEmpty()) return MentionType.NONE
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
        return if (showSeconds) {
            when {
                HMS_TIMESTAMP_REGEX.matches(trimmed) -> trimmed
                epochMs > 0L -> Instant.ofEpochMilli(epochMs).atZone(zoneId).format(MESSAGE_TIME_HMS_FORMATTER)
                else -> trimmed
            }
        } else {
            val hmsMatch = HMS_TIMESTAMP_REGEX.matchEntire(trimmed)
            when {
                hmsMatch != null -> hmsMatch.groupValues[1]
                HM_TIMESTAMP_REGEX.matches(trimmed) -> trimmed
                epochMs > 0L -> Instant.ofEpochMilli(epochMs).atZone(zoneId).format(MESSAGE_TIME_HM_FORMATTER)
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
        val msgZoned = Instant.ofEpochMilli(epochMs).atZone(zoneId)
        val nowZoned = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId)
        val timeText = formatClockTime(msgZoned.hour, msgZoned.minute, is24Hour)
        val msgDate = msgZoned.toLocalDate()
        val today = nowZoned.toLocalDate()
        if (msgDate == today) {
            return timeText
        }
        val dateText = if (msgDate.year == today.year) {
            msgDate.format(ROOM_DATE_SAME_YEAR_FORMATTER)
        } else {
            msgDate.format(ROOM_DATE_OTHER_YEAR_FORMATTER)
        }
        return "$dateText $timeText"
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

    private fun formatClockTime(hour: Int, minute: Int, is24Hour: Boolean): String {
        if (is24Hour) {
            return "%02d:%02d".format(Locale.US, hour, minute)
        }
        val period = if (hour < 12) "上午" else "下午"
        val hour12 = when (val mod = hour % 12) {
            0 -> 12
            else -> mod
        }
        return "$period %02d:%02d".format(Locale.US, hour12, minute)
    }

    private fun formatFallbackRoomTime(rawTimestamp: String, is24Hour: Boolean): String {
        val trimmed = rawTimestamp.trim()
        if (trimmed.isEmpty()) return ""
        val normalizedHm = HMS_TIMESTAMP_REGEX.matchEntire(trimmed)?.groupValues?.get(1) ?: trimmed
        if (HM_TIMESTAMP_REGEX.matches(normalizedHm)) {
            val parts = normalizedHm.split(':')
            val hour = parts[0].toIntOrNull()
            val minute = parts[1].toIntOrNull()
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
