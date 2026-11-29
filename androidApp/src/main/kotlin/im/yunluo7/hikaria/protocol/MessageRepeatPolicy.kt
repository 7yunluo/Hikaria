// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import java.net.URI
import java.util.Locale

object MessageRepeatPolicy {

    private val MD5_STEM_REGEX = Regex("""([0-9a-fA-F]{32})""")
    private val LEGACY_QPIC_SPEC_REGEX = Regex("""/(?:0|720|198)$""")

    fun repeatSignature(message: Message): String? {
        if (!BridgeJsonMapper.canRepeatMessage(message)) return null
        val cleanCode = message.code?.trim().orEmpty()
        if (cleanCode.isNotEmpty()) {
            return "card:$cleanCode"
        }
        val trimmedContent = message.content.trim()
        if (message.files.isEmpty()) {
            if (trimmedContent.isEmpty()) return null
            return "text:$trimmedContent"
        }
        val fileKeys = message.files.map(::fileRepeatKey)
        return "media:$trimmedContent|${fileKeys.joinToString(",")}"
    }

    private fun fileRepeatKey(file: MessageFile): String {
        val cleanName = file.name?.trim().orEmpty()
        if (cleanName.isNotEmpty()) {
            MD5_STEM_REGEX.find(cleanName)?.groupValues?.getOrNull(1)?.let { md5 ->
                return "md5:${md5.lowercase(Locale.ROOT)}"
            }
        }
        val url = file.url.trim()
        if (url.isNotEmpty()) {
            BridgeJsonMapper.extractNtPicParams(url)?.fileId?.takeIf { it.isNotBlank() }?.let { fileId ->
                return "nt:$fileId"
            }
            extractLegacyQpicRepeatKey(url)?.let { return it }
        }
        val fid = file.fid?.trim().orEmpty()
        if (fid.isNotEmpty()) {
            return "fid:$fid"
        }
        if (url.isNotEmpty()) {
            return "url:${url.substringBefore('?')}"
        }
        if (cleanName.isNotEmpty()) {
            return "name:$cleanName:${file.size ?: 0L}"
        }
        return "type:${file.type}:${file.size ?: 0L}"
    }

    private fun extractLegacyQpicRepeatKey(url: String): String? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.US) ?: return null
        val path = uri.rawPath ?: return null
        val isSupportedPath = (host == "gchat.qpic.cn" && path.startsWith("/gchatpic_new/")) ||
            (host == "c2cpicdw.qpic.cn" && path.startsWith("/offpic_new/"))
        if (!isSupportedPath) return null
        val strippedPath = LEGACY_QPIC_SPEC_REGEX.replace(path, "")
        val md5 = MD5_STEM_REGEX.find(strippedPath)?.groupValues?.getOrNull(1)
        return if (md5 != null) {
            "md5:${md5.lowercase(Locale.ROOT)}"
        } else {
            "qpic:$strippedPath"
        }
    }

    private fun senderKey(message: Message): String =
        if (message.senderId > 0L) {
            "uid:${message.senderId}"
        } else {
            "anon:${message.isSelf}:${message.username.trim()}"
        }

    /**
     * Computes message IDs eligible for the Telegram-style "+1" side button:
     * for each maximal contiguous run of identical repeatable messages (length >= 2,
     * >= 2 distinct senders), only the latest message in that run shows "+1"
     * provided it is not self-sent and not a pending local message.
     */
    fun computePlusOneMessageIds(messages: List<Message>): Set<String> {
        if (messages.size < 2) return emptySet()
        val result = HashSet<String>()
        var idx = 0
        while (idx < messages.size) {
            val sig = repeatSignature(messages[idx])
            if (sig == null) {
                idx++
                continue
            }
            var end = idx
            while (end + 1 < messages.size && repeatSignature(messages[end + 1]) == sig) {
                end++
            }
            if (end - idx + 1 >= 2) {
                val distinctSenders = HashSet<String>(end - idx + 1)
                for (i in idx..end) {
                    distinctSenders.add(senderKey(messages[i]))
                }
                val last = messages[end]
                if (distinctSenders.size >= 2 &&
                    !last.isSelf &&
                    last.id.isNotBlank() &&
                    !last.id.startsWith("pending-")
                ) {
                    result.add(last.id)
                }
            }
            idx = end + 1
        }
        return result
    }
}
