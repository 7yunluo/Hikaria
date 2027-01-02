// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.model.Message
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

const val ANONYMOUS_SELF_SENDER_ID: Long = 1_000_000L

@Immutable
data class ChatScreenshotModel(
    val headerTitle: String?,
    val messages: List<Message>,
    val originalReplyByMessageId: Map<String, Message>,
    val effectiveSelfUin: Long,
    val effectiveSelfNick: String,
)

@Immutable
data class ScreenshotSliceSize(
    val width: Int,
    val height: Int,
)

@Immutable
data class ScreenshotSliceRect(
    val sourceIndex: Int,
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
)

@Immutable
data class ScreenshotStitchPlan(
    val outputWidth: Int,
    val outputHeight: Int,
    val scale: Float,
    val topPaddingPx: Int,
    val bottomPaddingPx: Int,
    val sliceRects: List<ScreenshotSliceRect>,
)

object ChatScreenshotFormatter {

    private const val DEFAULT_MAX_OUTPUT_HEIGHT_PX = 24_000
    private const val DEFAULT_MAX_OUTPUT_PIXELS = 36_000_000L
    private const val ANONYMOUS_MENTION_ID_OFFSET = 100L
    private const val MENTION_BOUNDARY_CHARS = ",，.。!！?？:：;；(（)）\\[【】\"'<>@\n\r\t "

    private val ICA_AT_REGEX = Regex("""<IcaAt\s+qq=["']?(\d+|all)["']?>([^<]*)</IcaAt>""", RegexOption.IGNORE_CASE)
    private val ANY_AT_TAG_REGEX = Regex(
        """<IcaAt\s+qq=["']?(\d+|all)["']?>([^<]*)</IcaAt>|<IcalinguaAt\s+qq=["']?(\d+|all)["']?>([\s\S]*?)</IcalinguaAt>""",
        RegexOption.IGNORE_CASE,
    )
    private val URL_REGEX = Regex("""https?://[^\s<>"'\u4e00-\u9fff\u3000-\u303f\uff00-\uffef]+""")
    private val PLAIN_AT_FALLBACK_REGEX = Regex("""@([^\s@<>,，.。!！?？:：;；(（)）\[\]【"'/\\]+)""")
    private val FORWARD_LINE_SENDER_REGEX = Regex("""^([^:：\r\n]{1,40})([:：]\s*)(.*)$""")
    private val INVALID_FILENAME_CHARS_REGEX = Regex("""[\\/:*?"<>|\r\n\t]+""")

    /**
     * 将 0-based 序号转为 A..Z、AA..AZ 等匿名代号。
     */
    fun alphabetLabelForIndex(index: Int): String {
        var current = index.coerceAtLeast(0)
        val sb = StringBuilder()
        while (true) {
            val rem = current % 26
            sb.append(('A'.code + rem).toChar())
            current = (current / 26) - 1
            if (current < 0) break
        }
        return sb.reverse().toString()
    }

    /**
     * 基于已选消息构建截图渲染模型，按需隐藏会话名称并把他人身份映射为 A/B/C。
     */
    fun prepare(
        messages: List<Message>,
        allMessagesById: Map<String, Message>,
        roomName: String,
        isGroup: Boolean,
        selfUin: Long,
        selfNick: String,
        anonymize: Boolean,
        senderDisplayNameByUin: Map<Long, String> = emptyMap(),
        knownMemberNamesByUin: Map<Long, List<String>> = emptyMap(),
    ): ChatScreenshotModel {
        if (!anonymize) {
            val header = roomName.trim().ifBlank { if (isGroup) "群聊记录" else "聊天记录" }
            val replyMap = HashMap<String, Message>(messages.size)
            for (msg in messages) {
                val replyId = msg.replyTo?.messageId?.takeIf { it.isNotBlank() } ?: continue
                val orig = resolveOriginalMessage(replyId, allMessagesById)
                if (orig != null) {
                    replyMap[msg.id] = orig
                }
            }
            return ChatScreenshotModel(
                headerTitle = header,
                messages = messages,
                originalReplyByMessageId = replyMap,
                effectiveSelfUin = selfUin,
                effectiveSelfNick = selfNick,
            )
        }

        // 汇总所有已知成员昵称/群名片/备注，确保无 senderId 的回复与 @提及能对齐到同一位用户
        val knownNamesByUin = LinkedHashMap<Long, LinkedHashSet<String>>()
        fun addKnownName(uin: Long, rawName: String?) {
            if (uin <= 0L) return
            val clean = rawName?.trim().orEmpty()
            if (clean.isEmpty() || clean == "全体成员" || clean == "所有人") return
            knownNamesByUin.getOrPut(uin) { LinkedHashSet() }.add(clean)
        }

        for ((uin, names) in knownMemberNamesByUin) {
            for (n in names) addKnownName(uin, n)
        }
        for ((uin, name) in senderDisplayNameByUin) {
            addKnownName(uin, name)
        }
        for (m in allMessagesById.values) {
            addKnownName(m.senderId, m.username)
        }
        for (m in messages) {
            addKnownName(m.senderId, m.username)
        }

        val selfNames = LinkedHashSet<String>()
        fun addSelfName(raw: String?) {
            val clean = raw?.trim().orEmpty()
            if (clean.isEmpty() || clean == "全体成员" || clean == "所有人") return
            selfNames.add(clean)
        }
        addSelfName(selfNick)
        addSelfName("我")
        addSelfName("You")
        if (selfUin > 0L) {
            knownNamesByUin[selfUin]?.forEach { addSelfName(it) }
        }
        for (m in allMessagesById.values) {
            if (m.isSelf) addSelfName(m.username)
        }
        for (m in messages) {
            if (m.isSelf) addSelfName(m.username)
        }

        fun isSelfName(raw: String): Boolean {
            val clean = raw.trim()
            if (clean.isEmpty()) return false
            return clean.equals("You", ignoreCase = true) || clean in selfNames
        }

        val knownUinByLowerName = LinkedHashMap<String, Long>()
        for ((uin, names) in knownNamesByUin) {
            if (selfUin > 0L && uin == selfUin) continue
            for (name in names) {
                if (!isSelfName(name)) {
                    knownUinByLowerName.putIfAbsent(name.lowercase(), uin)
                }
            }
        }

        val participants = LinkedHashMap<String, Pair<Long, String>>()
        val aliasToEntry = LinkedHashMap<String, Pair<Long, String>>()
        val realNameToAlias = LinkedHashMap<String, String>()
        val allocatedAliases = HashSet<String>()
        var candidateKnownNamesCache: List<String>? = null

        fun registerRealName(rawName: String?, alias: String) {
            val clean = rawName?.trim().orEmpty()
            if (clean.isEmpty() || clean == "全体成员" || clean == "所有人") return
            if (realNameToAlias.putIfAbsent(clean, alias) == null) {
                candidateKnownNamesCache = null
            }
        }

        fun ensureAlias(senderId: Long, username: String): Pair<Long, String> {
            val cleanName = username.trim()
            if ((selfUin > 0L && senderId == selfUin) || (senderId <= 0L && isSelfName(cleanName))) {
                return ANONYMOUS_SELF_SENDER_ID to "我"
            }

            val effectiveUid = when {
                senderId > 0L -> senderId
                else -> cleanName.toLongOrNull()?.takeIf { it > 0L }
                    ?: knownUinByLowerName[cleanName.lowercase()]
                    ?: 0L
            }
            if (effectiveUid > 0L && selfUin > 0L && effectiveUid == selfUin) {
                return ANONYMOUS_SELF_SENDER_ID to "我"
            }

            if (effectiveUid <= 0L && cleanName.isNotEmpty()) {
                val mappedAlias = realNameToAlias[cleanName]
                val mappedEntry = mappedAlias?.let { aliasToEntry[it] }
                if (mappedEntry != null) {
                    return mappedEntry
                }
            }

            val key = if (effectiveUid > 0L) {
                "uid:$effectiveUid"
            } else {
                "name:${cleanName.lowercase()}"
            }
            val existing = participants[key]
            if (existing != null) {
                registerRealName(cleanName, existing.second)
                if (effectiveUid > 0L) {
                    knownNamesByUin[effectiveUid]?.forEach { registerRealName(it, existing.second) }
                }
                return existing
            }

            val index = participants.size
            val syntheticId = index.toLong() + 1L
            val label = alphabetLabelForIndex(index)
            val entry = syntheticId to label
            participants[key] = entry
            aliasToEntry[label] = entry
            allocatedAliases.add(label)
            registerRealName(cleanName, label)
            if (effectiveUid > 0L) {
                knownNamesByUin[effectiveUid]?.forEach { registerRealName(it, label) }
            }
            return entry
        }

        // 1. 先按出现顺序为选中消息中的非本人发送者分配 A/B/C
        for (msg in messages) {
            if (!msg.isSelf) {
                ensureAlias(msg.senderId, msg.username)
            }
        }

        // 2. 再为被回复但未出现在选中消息里的发送者分配代号
        for (msg in messages) {
            val reply = msg.replyTo ?: continue
            val orig = reply.messageId.takeIf { it.isNotBlank() }?.let { resolveOriginalMessage(it, allMessagesById) }
            val enriched = ReplyPreviewFormatter.enrich(reply, orig)
            val replyIsSelf = orig?.isSelf == true ||
                (selfUin > 0L && (orig?.senderId == selfUin || enriched.senderId == selfUin)) ||
                (orig == null && enriched.senderId == null && isSelfName(enriched.username))
            if (!replyIsSelf) {
                val replyUid = orig?.senderId ?: enriched.senderId ?: 0L
                val replyName = orig?.username?.takeIf { it.isNotBlank() } ?: enriched.username
                ensureAlias(replyUid, replyName)
            }
        }

        // 构建用于纯文本 @提及 匹配的全局已知姓名池（含群成员列表中未发言者）
        fun lookupUinForKnownName(name: String): Long =
            knownUinByLowerName[name.lowercase()] ?: 0L

        fun resolveKnownPlainMentionReplacement(name: String): String {
            if (isSelfName(name)) return "@我"
            val mappedAlias = realNameToAlias[name]
            if (mappedAlias != null) return "@$mappedAlias"
            val uid = lookupUinForKnownName(name)
            return "@${ensureAlias(uid, name).second}"
        }

        fun collectCandidateKnownNames(): List<String> {
            candidateKnownNamesCache?.let { return it }
            val set = LinkedHashSet<String>()
            set.addAll(realNameToAlias.keys)
            set.addAll(selfNames)
            for ((uid, names) in knownNamesByUin) {
                if (selfUin > 0L && uid == selfUin) continue
                set.addAll(names)
            }
            return set.filter { it.isNotEmpty() && it != "全体成员" && it != "所有人" }
                .sortedByDescending { it.length }
                .also { candidateKnownNamesCache = it }
        }

        fun sanitizePlainFallbackSegment(segment: String): String {
            if (segment.isEmpty() || '@' !in segment) return segment
            val sb = StringBuilder(segment.length)
            var cursor = 0
            for (match in PLAIN_AT_FALLBACK_REGEX.findAll(segment)) {
                val atPos = match.range.first
                val prevInvalid = atPos > 0 && (segment[atPos - 1] == '/' || segment[atPos - 1] == ':' || isPartOfEmailPrefix(segment, atPos))
                if (prevInvalid) continue
                val rawTarget = match.groupValues[1].trim()
                if (rawTarget.isEmpty()) continue
                val lowerTarget = rawTarget.lowercase()
                if (lowerTarget in RESERVED_PLAIN_AT_TOKENS || rawTarget in allocatedAliases) continue

                sb.append(segment, cursor, atPos)
                val replacement = if (isSelfName(rawTarget)) {
                    "@我"
                } else {
                    "@${ensureAlias(0L, rawTarget).second}"
                }
                sb.append(replacement)
                cursor = match.range.last + 1
            }
            if (cursor < segment.length) {
                sb.append(segment, cursor, segment.length)
            }
            return sb.toString()
        }

        fun sanitizePlainSpan(span: String): String {
            if (span.isEmpty() || '@' !in span) return span
            val candidateNames = collectCandidateKnownNames()
            if (candidateNames.isEmpty()) {
                return sanitizePlainFallbackSegment(span)
            }
            val out = StringBuilder(span.length)
            var unmatchedStart = 0
            var idx = 0
            while (idx < span.length) {
                val atPos = span.indexOf('@', idx)
                if (atPos < 0) break
                val prevValid = atPos == 0 || !isPartOfEmailPrefix(span, atPos)
                var matchedName: String? = null
                if (prevValid) {
                    val nameStart = atPos + 1
                    for (name in candidateNames) {
                        val afterIdx = nameStart + name.length
                        if (afterIdx <= span.length && span.regionMatches(nameStart, name, 0, name.length)) {
                            val nextValid = afterIdx >= span.length ||
                                span[afterIdx].isWhitespace() ||
                                span[afterIdx] in MENTION_BOUNDARY_CHARS
                            if (nextValid) {
                                matchedName = name
                                break
                            }
                        }
                    }
                }
                if (matchedName != null) {
                    if (atPos > unmatchedStart) {
                        out.append(sanitizePlainFallbackSegment(span.substring(unmatchedStart, atPos)))
                    }
                    out.append(resolveKnownPlainMentionReplacement(matchedName))
                    idx = atPos + 1 + matchedName.length
                    unmatchedStart = idx
                } else {
                    idx = atPos + 1
                }
            }
            if (unmatchedStart < span.length) {
                out.append(sanitizePlainFallbackSegment(span.substring(unmatchedStart)))
            }
            return out.toString()
        }

        fun replaceAtTag(rawQq: String, rawInnerText: String, preserveAtMarkup: Boolean): String {
            if (MessageFormatter.isAllMentionToken(rawQq)) {
                return if (preserveAtMarkup) "<IcaAt qq=all>@全体成员</IcaAt>" else "@全体成员"
            }
            val cleanMentionName = rawInnerText.trim().removePrefix("@").trim()
            val mentionQq = rawQq.toLongOrNull() ?: 0L
            val (synId, alias) = ensureAlias(mentionQq, cleanMentionName)
            if (!preserveAtMarkup) {
                return "@$alias"
            }
            val synQq = if (synId == ANONYMOUS_SELF_SENDER_ID) {
                ANONYMOUS_SELF_SENDER_ID
            } else {
                ANONYMOUS_MENTION_ID_OFFSET + synId
            }
            return "<IcaAt qq=$synQq>${MessageFormatter.encodeXmlEntities("@$alias")}</IcaAt>"
        }

        fun sanitizeStructuredAndPlainMentions(
            text: String,
            preserveAtMarkup: Boolean,
        ): String {
            if (text.isEmpty()) return text
            var working = text
            if (working.contains("IcaAt", ignoreCase = true) || working.contains("IcalinguaAt", ignoreCase = true)) {
                working = ANY_AT_TAG_REGEX.replace(working) { match ->
                    if (match.groupValues[1].isNotEmpty()) {
                        val decoded = MessageFormatter.decodeXmlEntities(match.groupValues[2])
                        replaceAtTag(match.groupValues[1], decoded, preserveAtMarkup)
                    } else {
                        val decoded = runCatching { URLDecoder.decode(match.groupValues[4], "UTF-8") }
                            .getOrDefault(match.groupValues[4])
                        replaceAtTag(match.groupValues[3], decoded, preserveAtMarkup)
                    }
                }
            }

            if ('@' !in working) return working
            // 保护已生成的新 <IcaAt> 标签与 URL，仅对其余纯文本段做 @提及脱敏
            val protectedMatches = buildList {
                addAll(ICA_AT_REGEX.findAll(working))
                addAll(URL_REGEX.findAll(working))
            }.sortedBy { it.range.first }

            if (protectedMatches.isEmpty()) {
                return sanitizePlainSpan(working)
            }

            val out = StringBuilder(working.length)
            var cursor = 0
            for (pm in protectedMatches) {
                if (pm.range.first < cursor) continue
                if (pm.range.first > cursor) {
                    out.append(sanitizePlainSpan(working.substring(cursor, pm.range.first)))
                }
                val token = working.substring(pm.range.first, pm.range.last + 1)
                if (!preserveAtMarkup && ICA_AT_REGEX.matches(token)) {
                    val m = ICA_AT_REGEX.matchEntire(token)!!
                    out.append(MessageFormatter.normalizeAtDisplay(MessageFormatter.decodeXmlEntities(m.groupValues[2])))
                } else {
                    out.append(token)
                }
                cursor = pm.range.last + 1
            }
            if (cursor < working.length) {
                out.append(sanitizePlainSpan(working.substring(cursor)))
            }
            return out.toString()
        }

        fun sanitizeSystemNoticeText(text: String): String {
            val working = sanitizeStructuredAndPlainMentions(text, preserveAtMarkup = false)
            val candidates = collectCandidateKnownNames().filter { it.length >= 2 && working.contains(it) }
            if (candidates.isEmpty()) return working
            val pattern = Regex(candidates.joinToString("|") { Regex.escape(it) })
            return pattern.replace(working) { match ->
                val name = match.value
                if (isSelfName(name)) {
                    "我"
                } else {
                    realNameToAlias[name] ?: ensureAlias(lookupUinForKnownName(name), name).second
                }
            }
        }

        fun sanitizeForwardCardCode(content: String, code: String?): String? {
            val card = MessageFormatter.parseForwardCard(content, code) ?: return code
            val sanitizedLines = card.previewLines.map { line ->
                val match = FORWARD_LINE_SENDER_REGEX.matchEntire(line)
                if (match != null) {
                    val rawSender = match.groupValues[1].trim()
                    val separator = match.groupValues[2]
                    val body = match.groupValues[3]
                    if (!rawSender.equals("http", ignoreCase = true) &&
                        !rawSender.equals("https", ignoreCase = true) &&
                        rawSender.isNotEmpty()
                    ) {
                        val senderAlias = if (isSelfName(rawSender)) {
                            "我"
                        } else {
                            ensureAlias(lookupUinForKnownName(rawSender), rawSender).second
                        }
                        "$senderAlias$separator${sanitizeStructuredAndPlainMentions(body, preserveAtMarkup = false)}"
                    } else {
                        sanitizeStructuredAndPlainMentions(line, preserveAtMarkup = false)
                    }
                } else {
                    sanitizeStructuredAndPlainMentions(line, preserveAtMarkup = false)
                }
            }
            val newsArr = JSONArray().apply {
                sanitizedLines.forEach { put(JSONObject().put("text", it)) }
            }
            val detailObj = JSONObject().apply {
                put("resid", card.resId)
                put("uniseq", card.fileName)
                put("source", "聊天记录")
                put("summary", card.footer.ifBlank { "聊天记录" })
                put("news", newsArr)
            }
            return JSONObject()
                .put("app", "com.tencent.multimsg")
                .put("meta", JSONObject().put("detail", detailObj))
                .toString()
        }

        val anonymizedOriginalReplies = HashMap<String, Message>(messages.size)
        val anonymizedMessages = messages.map { msg ->
            val (effectiveSenderId, effectiveUsername) = if (msg.isSelf) {
                ANONYMOUS_SELF_SENDER_ID to "我"
            } else {
                ensureAlias(msg.senderId, msg.username)
            }

            val sanitizedReply = msg.replyTo?.let { reply ->
                val orig = reply.messageId.takeIf { it.isNotBlank() }?.let { resolveOriginalMessage(it, allMessagesById) }
                val enriched = ReplyPreviewFormatter.enrich(reply, orig)
                val replyIsSelf = orig?.isSelf == true ||
                    (selfUin > 0L && (orig?.senderId == selfUin || enriched.senderId == selfUin)) ||
                    (orig == null && enriched.senderId == null && isSelfName(enriched.username))
                val (replySenderId, replyUsername) = if (replyIsSelf) {
                    ANONYMOUS_SELF_SENDER_ID to "我"
                } else {
                    val uid = orig?.senderId ?: enriched.senderId ?: 0L
                    val name = orig?.username?.takeIf { it.isNotBlank() } ?: enriched.username
                    ensureAlias(uid, name)
                }
                val sanitizedReplyContent = sanitizeStructuredAndPlainMentions(
                    text = enriched.content,
                    preserveAtMarkup = false,
                )
                val sanitizedReplyCode = sanitizeForwardCardCode(enriched.content, enriched.code)
                if (orig != null) {
                    anonymizedOriginalReplies[msg.id] = orig.copy(
                        senderId = replySenderId,
                        username = replyUsername,
                        content = sanitizeStructuredAndPlainMentions(orig.content, preserveAtMarkup = !orig.system),
                        role = null,
                        title = null,
                        roomName = null,
                        recallInfo = null,
                        code = sanitizeForwardCardCode(orig.content, orig.code),
                        senderAvatarUrl = null,
                    )
                }
                enriched.copy(
                    username = replyUsername,
                    senderId = replySenderId,
                    content = sanitizedReplyContent,
                    code = sanitizedReplyCode,
                )
            }

            val sanitizedContent = if (msg.system) {
                sanitizeSystemNoticeText(msg.content)
            } else {
                sanitizeStructuredAndPlainMentions(msg.content, preserveAtMarkup = true)
            }

            msg.copy(
                senderId = effectiveSenderId,
                username = effectiveUsername,
                content = sanitizedContent,
                role = null,
                title = null,
                roomName = null,
                recallInfo = null,
                code = sanitizeForwardCardCode(msg.content, msg.code),
                replyTo = sanitizedReply,
                senderAvatarUrl = null,
            )
        }

        return ChatScreenshotModel(
            headerTitle = null,
            messages = anonymizedMessages,
            originalReplyByMessageId = anonymizedOriginalReplies,
            effectiveSelfUin = 0L,
            effectiveSelfNick = "我",
        )
    }

    /**
     * 计算多块截图切片纵向拼接的目标尺寸与缩放置放矩形，确保超长图不超出安全像素预算。
     */
    fun computeStitchPlan(
        slices: List<ScreenshotSliceSize>,
        topPaddingPx: Int,
        bottomPaddingPx: Int,
        maxHeightPx: Int = DEFAULT_MAX_OUTPUT_HEIGHT_PX,
        maxTotalPixels: Long = DEFAULT_MAX_OUTPUT_PIXELS,
    ): ScreenshotStitchPlan? {
        val valid = slices.mapIndexedNotNull { index, size ->
            if (size.width > 0 && size.height > 0) index to size else null
        }
        if (valid.isEmpty()) return null

        val cleanTopPad = topPaddingPx.coerceAtLeast(0)
        val cleanBottomPad = bottomPaddingPx.coerceAtLeast(0)
        val rawWidth = valid.maxOf { it.second.width }.coerceAtLeast(1)
        val rawSlicesHeight = valid.sumOf { it.second.height.toLong() }
        val rawHeight = (cleanTopPad.toLong() + rawSlicesHeight + cleanBottomPad.toLong())
            .coerceAtLeast(1L)

        val totalPixels = rawWidth.toLong() * rawHeight
        val scale = if (rawHeight <= maxHeightPx && totalPixels <= maxTotalPixels) {
            1f
        } else {
            val heightScale = maxHeightPx.toDouble() / rawHeight.toDouble()
            val pixelScale = sqrt(maxTotalPixels.toDouble() / totalPixels.toDouble())
            min(heightScale, pixelScale).toFloat().coerceIn(0.1f, 1f)
        }

        val scaledTopPad = (cleanTopPad * scale).roundToInt().coerceAtLeast(0)
        val scaledBottomPad = (cleanBottomPad * scale).roundToInt().coerceAtLeast(0)
        val outputWidth = (rawWidth * scale).roundToInt().coerceAtLeast(1)

        var cursorY = scaledTopPad
        val rects = ArrayList<ScreenshotSliceRect>(valid.size)
        for ((sourceIndex, size) in valid) {
            val scaledW = (size.width * scale).roundToInt().coerceIn(1, outputWidth)
            val scaledH = (size.height * scale).roundToInt().coerceAtLeast(1)
            val left = ((outputWidth - scaledW) / 2).coerceAtLeast(0)
            rects.add(
                ScreenshotSliceRect(
                    sourceIndex = sourceIndex,
                    left = left,
                    top = cursorY,
                    width = scaledW,
                    height = scaledH,
                ),
            )
            cursorY += scaledH
        }

        val outputHeight = max(cursorY + scaledBottomPad, 1)
        return ScreenshotStitchPlan(
            outputWidth = outputWidth,
            outputHeight = outputHeight,
            scale = scale,
            topPaddingPx = scaledTopPad,
            bottomPaddingPx = scaledBottomPad,
            sliceRects = rects,
        )
    }

    /**
     * 生成导出截图文件名，抹除用户信息时不包含会话名称。
     */
    fun buildScreenshotFileName(
        roomName: String,
        anonymize: Boolean,
        timestampMs: Long,
    ): String {
        if (anonymize) {
            return "hikaria_chat_${timestampMs}.png"
        }
        val safeName = roomName
            .replace(INVALID_FILENAME_CHARS_REGEX, "_")
            .trim()
            .trim('_')
            .take(24)
        return if (safeName.isBlank()) {
            "hikaria_chat_${timestampMs}.png"
        } else {
            "hikaria_${safeName}_${timestampMs}.png"
        }
    }

    private fun resolveOriginalMessage(
        replyId: String,
        allMessagesById: Map<String, Message>,
    ): Message? {
        allMessagesById[replyId]?.let { return it }
        if (!MessageIdMatcher.isBase64MessageId(replyId)) return null
        return allMessagesById.values.firstOrNull { MessageIdMatcher.isEquivalent(it.id, replyId) }
    }

    private fun isAsciiEmailLocalChar(ch: Char): Boolean =
        ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch == '.' || ch == '_' || ch == '+' || ch == '-'

    private fun isPartOfEmailPrefix(text: String, atIndex: Int): Boolean {
        if (atIndex <= 0 || !isAsciiEmailLocalChar(text[atIndex - 1])) return false
        var i = atIndex - 1
        while (i >= 0 && isAsciiEmailLocalChar(text[i])) {
            i--
        }
        // 若连续 ASCII 片段之前紧接 '@'，说明是 "@A@B" 连续提及而非邮箱前缀
        return i < 0 || text[i] != '@'
    }

    private val RESERVED_PLAIN_AT_TOKENS = setOf(
        "全体成员",
        "所有人",
        "all",
        "everyone",
        "here",
        "我",
    )
}
