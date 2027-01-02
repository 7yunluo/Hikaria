// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.SendStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.net.URI
import java.util.Locale

interface MediaContentHashLookup {
    fun getOriginalMd5(cacheKey: String?, url: String?): String?
    fun getThumbnailMd5(cacheKey: String?, url: String?): String?
}

object MediaContentHashCache : MediaContentHashLookup {
    private const val MAX_ENTRIES_PER_MAP = 1000
    private const val MAX_BYTES_PER_MAP = 384L * 1024L

    private val origByKey = BoundedLruCache<String, String>(
        maxEntries = MAX_ENTRIES_PER_MAP,
        maxWeightBytes = MAX_BYTES_PER_MAP,
        weightOf = { k, v -> 64L + estimateStringBytes(k) + estimateStringBytes(v) },
    )
    private val origByUrl = BoundedLruCache<String, String>(
        maxEntries = MAX_ENTRIES_PER_MAP,
        maxWeightBytes = MAX_BYTES_PER_MAP,
        weightOf = { k, v -> 64L + estimateStringBytes(k) + estimateStringBytes(v) },
    )
    private val thumbByKey = BoundedLruCache<String, String>(
        maxEntries = MAX_ENTRIES_PER_MAP,
        maxWeightBytes = MAX_BYTES_PER_MAP,
        weightOf = { k, v -> 64L + estimateStringBytes(k) + estimateStringBytes(v) },
    )
    private val thumbByUrl = BoundedLruCache<String, String>(
        maxEntries = MAX_ENTRIES_PER_MAP,
        maxWeightBytes = MAX_BYTES_PER_MAP,
        weightOf = { k, v -> 64L + estimateStringBytes(k) + estimateStringBytes(v) },
    )
    private val _revision = MutableStateFlow(0L)
    val revisionFlow: StateFlow<Long> = _revision.asStateFlow()

    private fun normalizeMd5(md5Hex: String): String? {
        val clean = md5Hex.trim()
        if (clean.length != 32) return null
        var hasUpper = false
        for (i in 0 until 32) {
            val c = clean[i]
            if (c in '0'..'9' || c in 'a'..'f') continue
            if (c in 'A'..'F') {
                hasUpper = true
                continue
            }
            return null
        }
        return if (hasUpper) clean.lowercase(Locale.ROOT) else clean
    }

    private fun indexableUrl(url: String?): String? {
        val trimmed = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return null
        }
        return MediaCacheKey.strictUrlIdentity(trimmed).takeIf { it.isNotBlank() }
    }

    private fun putPair(
        keyMap: BoundedLruCache<String, String>,
        urlMap: BoundedLruCache<String, String>,
        cacheKey: String?,
        url: String?,
        md5Hex: String,
    ) {
        val norm = normalizeMd5(md5Hex) ?: return
        val k = cacheKey?.trim()?.takeIf { it.isNotEmpty() }
        val u = indexableUrl(url)
        if (k == null && u == null) return
        var changed = false
        if (k != null) {
            if (keyMap.get(k) != norm) {
                keyMap.put(k, norm)
                changed = true
            }
        }
        if (u != null) {
            if (urlMap.get(u) != norm) {
                urlMap.put(u, norm)
                changed = true
            }
        }
        if (changed) {
            _revision.update { it + 1L }
        }
    }

    fun putOriginalMd5(cacheKey: String?, url: String?, md5Hex: String) {
        putPair(origByKey, origByUrl, cacheKey, url, md5Hex)
    }

    fun putThumbnailMd5(cacheKey: String?, url: String?, md5Hex: String) {
        putPair(thumbByKey, thumbByUrl, cacheKey, url, md5Hex)
    }

    override fun getOriginalMd5(cacheKey: String?, url: String?): String? {
        cacheKey?.trim()?.takeIf { it.isNotEmpty() }?.let { k ->
            origByKey.get(k)?.let { return it }
        }
        indexableUrl(url)?.let { u ->
            origByUrl.get(u)?.let { return it }
        }
        return null
    }

    override fun getThumbnailMd5(cacheKey: String?, url: String?): String? {
        cacheKey?.trim()?.takeIf { it.isNotEmpty() }?.let { k ->
            thumbByKey.get(k)?.let { return it }
        }
        indexableUrl(url)?.let { u ->
            thumbByUrl.get(u)?.let { return it }
        }
        return null
    }

    fun hasOriginalMd5(cacheKey: String?, url: String?): Boolean =
        getOriginalMd5(cacheKey, url) != null

    fun hasThumbnailMd5(cacheKey: String?, url: String?): Boolean =
        getThumbnailMd5(cacheKey, url) != null

    fun hasAnyMd5(cacheKey: String?, url: String?): Boolean =
        hasOriginalMd5(cacheKey, url) || hasThumbnailMd5(cacheKey, url)

    fun alias(fromKey: String?, fromUrl: String?, toKey: String?, toUrl: String?) {
        getOriginalMd5(fromKey, fromUrl)?.let { md5 ->
            putOriginalMd5(toKey, toUrl, md5)
        }
        getThumbnailMd5(fromKey, fromUrl)?.let { md5 ->
            putThumbnailMd5(toKey, toUrl, md5)
        }
    }

    @JvmOverloads
    fun trim(aggressive: Boolean = false) {
        origByKey.trim(aggressive)
        origByUrl.trim(aggressive)
        thumbByKey.trim(aggressive)
        thumbByUrl.trim(aggressive)
    }

    fun clear() {
        val hadEntries = !origByKey.isEmpty() || !origByUrl.isEmpty() ||
            !thumbByKey.isEmpty() || !thumbByUrl.isEmpty()
        if (hadEntries) {
            origByKey.clear()
            origByUrl.clear()
            thumbByKey.clear()
            thumbByUrl.clear()
            _revision.update { it + 1L }
        }
    }

    fun computeBytesMd5Hex(bytes: ByteArray): String {
        val digest = ThreadLocalDigests.md5().digest(bytes)
        return Ed25519Auth.bytesToHex(digest)
    }

    fun computeFileMd5Hex(
        file: File,
        maxBytes: Long = 32L * 1024L * 1024L,
    ): String? = runCatching {
        if (!file.exists() || !file.isFile) return@runCatching null
        val len = file.length()
        if (len <= 0L || len > maxBytes) return@runCatching null
        val digest = ThreadLocalDigests.md5()
        val buffer = ByteArray(32 * 1024)
        var total = 0L
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (read == 0) continue
                total += read
                if (total > maxBytes) return@runCatching null
                digest.update(buffer, 0, read)
            }
        }
        if (total <= 0L) null else Ed25519Auth.bytesToHex(digest.digest())
    }.getOrNull()
}

object MessageRepeatPolicy {

    private val LEGACY_QPIC_SPEC_REGEX = Regex("""/(?:0|720|198)$""")
    private val ICA_AT_REGEX = Regex("""<IcaAt\s+qq=["']?(\d+|all)["']?>([^<]*)</IcaAt>""", RegexOption.IGNORE_CASE)
    private val LEGACY_AT_REGEX = Regex("""<IcalinguaAt\s+qq=["']?(\d+|all)["']?>([\s\S]*?)</IcalinguaAt>""", RegexOption.IGNORE_CASE)
    private val FACE_TOKEN_REGEX = Regex("""\[Face:\s*(\d+)]""")
    private val QLOTTIE_TOKEN_REGEX = Regex("""\[QLottie:\s*(\d+)\s*,\s*(\d+)(?:\s*,\s*(\d+))?]""")
    private val SENTINEL_HSPACE_REGEX = Regex("""[ \t]*\u0000[ \t]*""")

    private val MEDIA_PLACEHOLDER_CAPTIONS = hashSetOf(
        "[语音]",
        "[audio]",
        "[图片]",
        "[圖片]",
        "[image]",
        "[photo]",
        "[表情]",
        "[动画表情]",
        "[動畫表情]",
        "[sticker]",
    )

    private fun isHexDigit(c: Char): Boolean =
        c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'

    // Zero-regex equivalent of `(?<![0-9a-fA-F])([0-9a-fA-F]{32})(?![0-9a-fA-F])`
    private fun findExactHex32Lower(input: String): String? {
        val len = input.length
        if (len < 32) return null
        var i = 0
        while (i < len) {
            if (isHexDigit(input[i])) {
                val start = i
                var hasUpper = false
                while (i < len && isHexDigit(input[i])) {
                    if (input[i] in 'A'..'F') hasUpper = true
                    i++
                }
                if (i - start == 32) {
                    val token = if (start == 0 && i == len) input else input.substring(start, i)
                    return if (hasUpper) token.lowercase(Locale.ROOT) else token
                }
            } else {
                i++
            }
        }
        return null
    }

    private fun canonicalMentionId(rawId: String): String =
        if (MessageFormatter.isAllMentionToken(rawId)) "all" else rawId

    fun normalizeTextForRepeat(raw: String): String {
        if (raw.isEmpty()) return ""
        var hasCr = false
        var hasSpecialWsOrInvis = false
        var hasLt = false
        var hasBracket = false
        var hasNul = false
        for (i in 0 until raw.length) {
            when (raw[i]) {
                '\r' -> hasCr = true
                '\u200B', '\u200C', '\u200D', '\uFEFF', '\u00A0' -> hasSpecialWsOrInvis = true
                '<' -> hasLt = true
                '[' -> hasBracket = true
                '\u0000' -> hasNul = true
            }
        }
        if (!hasCr && !hasSpecialWsOrInvis && !hasLt && !hasBracket && !hasNul) {
            return raw.trim()
        }
        var working = if (hasCr || hasSpecialWsOrInvis) {
            buildString(raw.length) {
                var i = 0
                val len = raw.length
                while (i < len) {
                    when (val ch = raw[i]) {
                        '\r' -> {
                            append('\n')
                            if (i + 1 < len && raw[i + 1] == '\n') i++
                        }
                        '\u200B', '\u200C', '\u200D', '\uFEFF' -> Unit
                        '\u00A0' -> append(' ')
                        else -> append(ch)
                    }
                    i++
                }
            }
        } else {
            raw
        }
        if (hasLt) {
            if (working.contains("IcalinguaAt", ignoreCase = true)) {
                working = LEGACY_AT_REGEX.replace(working) { match ->
                    "\u0000AT:${canonicalMentionId(match.groupValues[1])}\u0000"
                }
            }
            if (working.contains("IcaAt", ignoreCase = true)) {
                working = ICA_AT_REGEX.replace(working) { match ->
                    "\u0000AT:${canonicalMentionId(match.groupValues[1])}\u0000"
                }
            }
        }
        if (hasNul || '\u0000' in working) {
            working = SENTINEL_HSPACE_REGEX.replace(working, "\u0000")
        }
        if (hasBracket) {
            if ("[Face:" in working) {
                working = FACE_TOKEN_REGEX.replace(working) { match ->
                    "[Face:${match.groupValues[1]}]"
                }
            }
            if ("[QLottie:" in working) {
                working = QLOTTIE_TOKEN_REGEX.replace(working) { match ->
                    val packId = match.groupValues[1]
                    val faceId = match.groupValues[2]
                    val resultId = match.groupValues[3]
                    if (resultId.isNotEmpty()) {
                        "[QLottie:$packId,$faceId,$resultId]"
                    } else {
                        "[QLottie:$packId,$faceId]"
                    }
                }
            }
        }
        return working.trim()
    }

    fun effectiveMediaCaption(message: Message): String {
        val trimmed = normalizeTextForRepeat(message.content)
        if (trimmed.isEmpty()) return ""
        if (MessageVisualClassifier.isQqStickerSummary(trimmed) ||
            MessageVisualClassifier.isQqNormalPhotoSummary(trimmed) ||
            trimmed.lowercase(Locale.ROOT) in MEDIA_PLACEHOLDER_CAPTIONS
        ) {
            return ""
        }
        if (message.files.size == 1) {
            val fileSummary = message.files[0].summary
                ?.let(::normalizeTextForRepeat)
                ?.takeIf { it.isNotEmpty() }
            if (fileSummary != null && fileSummary == trimmed) {
                return ""
            }
        }
        return trimmed
    }

    fun fileIdentityKeys(
        roomId: Long,
        messageId: String,
        file: MessageFile,
        hashLookup: MediaContentHashLookup = MediaContentHashCache,
    ): Set<String> {
        val keys = LinkedHashSet<String>()
        val cacheKey = MediaCacheKey.forMessageFile(roomId, messageId, file)
        hashLookup.getOriginalMd5(cacheKey, file.url)?.let { md5 ->
            keys.add("md5:$md5")
        }
        hashLookup.getThumbnailMd5(cacheKey, file.url)?.let { thumbMd5 ->
            keys.add("thumb-md5:$thumbMd5")
        }
        val cleanName = file.name?.trim().orEmpty()
        if (cleanName.isNotEmpty()) {
            findExactHex32Lower(cleanName)?.let { md5 ->
                keys.add("md5:$md5")
            }
        }
        val fid = file.fid?.trim().orEmpty()
        if (fid.isNotEmpty()) {
            findExactHex32Lower(fid)?.let { md5 ->
                keys.add("md5:$md5")
            }
        }
        val url = file.url.trim()
        if (url.isNotEmpty()) {
            var extractedNtOrQpic = false
            BridgeJsonMapper.extractNtDownloadParams(url)?.fileId?.takeIf { it.isNotBlank() }?.let { fileId ->
                keys.add("nt:$fileId")
                extractedNtOrQpic = true
            }
            extractLegacyQpicRepeatKey(url)?.let { qpicKey ->
                keys.add(qpicKey)
                extractedNtOrQpic = true
            }
            if (!extractedNtOrQpic) {
                val urlPath = url.substringBefore('?').substringBefore('#')
                findExactHex32Lower(urlPath)?.let { md5 ->
                    keys.add("md5:$md5")
                }
                normalizeStaticUrlKey(url)?.let { staticUrl ->
                    keys.add("url:$staticUrl")
                }
            }
        }
        if (fid.isNotEmpty()) {
            keys.add("fid:$fid")
        }
        if (keys.isEmpty()) {
            if (cleanName.isNotEmpty()) {
                keys.add("name:$cleanName:${file.size ?: 0L}")
            } else {
                keys.add("type:${file.type}:${file.size ?: 0L}")
            }
        }
        return keys
    }

    private fun selectPrimaryFileKey(keys: Set<String>): String =
        keys.firstOrNull { it.startsWith("md5:") }
            ?: keys.firstOrNull { it.startsWith("nt:") }
            ?: keys.firstOrNull { it.startsWith("qpic:") }
            ?: keys.firstOrNull { it.startsWith("thumb-md5:") }
            ?: keys.first()

    @JvmOverloads
    fun repeatSignature(
        message: Message,
        hashLookup: MediaContentHashLookup = MediaContentHashCache,
    ): String? {
        if (!BridgeJsonMapper.canRepeatMessage(message)) return null
        val cleanCode = message.code?.trim().orEmpty()
        if (cleanCode.isNotEmpty()) {
            return "card:$cleanCode"
        }
        if (message.files.isEmpty()) {
            val normalizedText = normalizeTextForRepeat(message.content)
            if (normalizedText.isEmpty()) return null
            return "text:$normalizedText"
        }
        val caption = effectiveMediaCaption(message)
        val fileKeys = message.files.map { file ->
            selectPrimaryFileKey(fileIdentityKeys(message.roomId, message.id, file, hashLookup))
        }
        return "media:$caption|${fileKeys.joinToString(",")}"
    }

    private fun normalizeStaticUrlKey(url: String): String? {
        val identity = MediaCacheKey.strictUrlIdentity(url).trim()
        if (identity.isEmpty()) return null
        return if (identity.startsWith("http://")) {
            "https://${identity.substring(7)}"
        } else {
            identity
        }
    }

    private fun extractLegacyQpicRepeatKey(url: String): String? {
        if (!url.contains("qpic.cn", ignoreCase = true)) return null
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.US) ?: return null
        val path = uri.rawPath ?: return null
        val isSupportedPath = (host == "gchat.qpic.cn" && path.startsWith("/gchatpic_new/")) ||
            (host == "c2cpicdw.qpic.cn" && path.startsWith("/offpic_new/"))
        if (!isSupportedPath) return null
        val strippedPath = LEGACY_QPIC_SPEC_REGEX.replace(path, "")
        val md5 = findExactHex32Lower(strippedPath)
        return if (md5 != null) {
            "md5:$md5"
        } else {
            "qpic:$strippedPath"
        }
    }

    private fun senderKey(message: Message): String =
        if (message.isSelf) {
            "self"
        } else if (message.senderId > 0L) {
            "uid:${message.senderId}"
        } else {
            "anon:${message.username.trim()}"
        }

    private fun isFailedPending(message: Message): Boolean =
        message.id.startsWith("pending-") && message.sendStatus == SendStatus.FAILED

    private fun isRepeatQueueEligible(message: Message): Boolean {
        if (!BridgeJsonMapper.canRepeatMessage(message) || message.sendStatus == SendStatus.FAILED) {
            return false
        }
        if (message.id.startsWith("pending-") &&
            message.files.any {
                (it.isImage || it.isAudio) &&
                    (it.url.startsWith("content://", ignoreCase = true) || it.url.startsWith("file://", ignoreCase = true))
            }
        ) {
            return false
        }
        return true
    }

    private fun fileMediaKind(file: MessageFile): String = when {
        file.isImage -> "image"
        file.isAudio -> "audio"
        file.isVideo -> "video"
        else -> "other"
    }

    /**
     * Computes message IDs eligible for the quick "+1" side button:
     * only an active contiguous repeat run at the live tail of the conversation
     * (length >= 2, >= 2 distinct senders) displays "+1" on its latest message,
     * including self-sent or actively sending repeat messages so the queue continues.
     */
    @JvmOverloads
    fun computePlusOneMessageIds(
        messages: List<Message>,
        isAtLiveTail: Boolean = true,
        hashLookup: MediaContentHashLookup = MediaContentHashCache,
    ): Set<String> {
        if (!isAtLiveTail || messages.size < 2) return emptySet()
        var tailIdx = messages.lastIndex
        while (tailIdx >= 0 && isFailedPending(messages[tailIdx])) {
            tailIdx--
        }
        if (tailIdx < 1) return emptySet()
        val tail = messages[tailIdx]
        if (tail.id.isBlank() || !isRepeatQueueEligible(tail)) return emptySet()

        val tailCode = tail.code?.trim().orEmpty()
        val matches: (Message) -> Boolean = when {
            tailCode.isNotEmpty() -> { candidate ->
                candidate.code?.trim() == tailCode
            }
            tail.files.isEmpty() -> {
                val targetText = normalizeTextForRepeat(tail.content)
                if (targetText.isEmpty()) return emptySet()
                val matcher: (Message) -> Boolean = { candidate ->
                    candidate.code.isNullOrBlank() &&
                        candidate.files.isEmpty() &&
                        normalizeTextForRepeat(candidate.content) == targetText
                }
                matcher
            }
            else -> {
                val targetCaption = effectiveMediaCaption(tail)
                val targetKinds = tail.files.map(::fileMediaKind)
                val accSlotKeys = tail.files.map { file ->
                    fileIdentityKeys(tail.roomId, tail.id, file, hashLookup).toMutableSet()
                }
                val matcher: (Message) -> Boolean = { candidate ->
                    if (!candidate.code.isNullOrBlank() ||
                        candidate.files.size != tail.files.size ||
                        effectiveMediaCaption(candidate) != targetCaption
                    ) {
                        false
                    } else {
                        val candidateSlotKeys = ArrayList<Set<String>>(candidate.files.size)
                        var allSlotsMatch = true
                        for (slotIdx in candidate.files.indices) {
                            val candFile = candidate.files[slotIdx]
                            if (fileMediaKind(candFile) != targetKinds[slotIdx]) {
                                allSlotsMatch = false
                                break
                            }
                            val candKeys = fileIdentityKeys(candidate.roomId, candidate.id, candFile, hashLookup)
                            if (candKeys.none { it in accSlotKeys[slotIdx] }) {
                                allSlotsMatch = false
                                break
                            }
                            candidateSlotKeys.add(candKeys)
                        }
                        if (allSlotsMatch) {
                            for (slotIdx in candidateSlotKeys.indices) {
                                accSlotKeys[slotIdx].addAll(candidateSlotKeys[slotIdx])
                            }
                        }
                        allSlotsMatch
                    }
                }
                matcher
            }
        }

        var runCount = 1
        val distinctSenders = HashSet<String>().apply { add(senderKey(tail)) }
        for (i in (tailIdx - 1) downTo 0) {
            val candidate = messages[i]
            if (isFailedPending(candidate)) continue
            if (!isRepeatQueueEligible(candidate)) break
            if (!matches(candidate)) break
            runCount++
            distinctSenders.add(senderKey(candidate))
        }
        return if (runCount >= 2 && distinctSenders.size >= 2) setOf(tail.id) else emptySet()
    }

    fun tailImageMessagesNeedingHash(
        messages: List<Message>,
        maxTrailingMessages: Int = 12,
    ): List<Message> {
        if (messages.isEmpty() || maxTrailingMessages <= 0) return emptyList()
        val collected = ArrayList<Message>(minOf(messages.size, maxTrailingMessages))
        for (i in messages.lastIndex downTo 0) {
            val msg = messages[i]
            if (isFailedPending(msg)) continue
            if (msg.deleted || msg.system || msg.files.none { it.isImage }) break
            collected.add(msg)
            if (collected.size >= maxTrailingMessages) break
        }
        return if (collected.size >= 2) collected else emptyList()
    }
}
