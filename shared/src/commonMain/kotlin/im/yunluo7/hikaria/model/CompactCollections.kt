// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.model

import androidx.compose.runtime.Immutable

/**
 * Memory-compact immutable [List] of [Long] values backed by a primitive [LongArray].
 *
 * Avoids per-element boxed `java.lang.Long` allocations (8 bytes/element instead of ~28 bytes/element)
 * while preserving the exact [List] `equals`/`hashCode`/`RandomAccess` and Compose `@Immutable` contract.
 */
@Immutable
class CompactLongList(
    private val data: LongArray,
) : AbstractList<Long>(), RandomAccess {

    override val size: Int
        get() = data.size

    override fun isEmpty(): Boolean = data.isEmpty()

    override fun get(index: Int): Long = data[index]

    override fun contains(element: Long): Boolean = indexOf(element) >= 0

    override fun indexOf(element: Long): Int {
        for (i in data.indices) {
            if (data[i] == element) return i
        }
        return -1
    }

    override fun lastIndexOf(element: Long): Int {
        for (i in data.lastIndex downTo 0) {
            if (data[i] == element) return i
        }
        return -1
    }

    fun toLongArray(): LongArray = data.copyOf()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other is CompactLongList) return data.contentEquals(other.data)
        return super.equals(other)
    }

    override fun hashCode(): Int {
        var result = 1
        for (i in data.indices) {
            val v = data[i]
            result = 31 * result + (v xor (v ushr 32)).toInt()
        }
        return result
    }

    companion object {
        val EMPTY: CompactLongList = CompactLongList(LongArray(0))

        fun wrap(array: LongArray): CompactLongList =
            if (array.isEmpty()) EMPTY else CompactLongList(array)

        fun copyOf(array: LongArray, length: Int = array.size): CompactLongList =
            if (length <= 0) EMPTY else CompactLongList(array.copyOf(length))

        fun from(values: Collection<Long>): List<Long> {
            if (values.isEmpty()) return emptyList()
            if (values is CompactLongList) return values
            val arr = LongArray(values.size)
            var idx = 0
            for (v in values) {
                arr[idx++] = v
            }
            return CompactLongList(arr)
        }
    }
}

/**
 * Lock-free static protocol string canonicalizer plus a lightweight, non-retained per-batch
 * [SessionInterner] for deduplicating repetitive strings across JSON/SQLite decode batches
 * without pinning a global static cache.
 */
object ProtocolStringPool {
    const val EMPTY: String = ""

    const val ROLE_MEMBER: String = "member"
    const val ROLE_ADMIN: String = "admin"
    const val ROLE_OWNER: String = "owner"

    const val SEX_MALE: String = "male"
    const val SEX_FEMALE: String = "female"
    const val SEX_UNKNOWN: String = "unknown"

    const val CATEGORY_FRIEND: String = "好友"
    const val CATEGORY_GROUP: String = "群聊"

    const val MIME_OCTET_STREAM: String = "application/octet-stream"
    const val MIME_IMAGE_JPEG: String = "image/jpeg"
    const val MIME_IMAGE_JPG: String = "image/jpg"
    const val MIME_IMAGE_PNG: String = "image/png"
    const val MIME_IMAGE_GIF: String = "image/gif"
    const val MIME_IMAGE_WEBP: String = "image/webp"
    const val MIME_IMAGE_BMP: String = "image/bmp"
    const val MIME_IMAGE_HEIC: String = "image/heic"
    const val MIME_IMAGE_AVIF: String = "image/avif"
    const val MIME_VIDEO_MP4: String = "video/mp4"
    const val MIME_VIDEO_QUICKTIME: String = "video/quicktime"
    const val MIME_VIDEO_WEBM: String = "video/webm"
    const val MIME_AUDIO_MPEG: String = "audio/mpeg"
    const val MIME_AUDIO_MP3: String = "audio/mp3"
    const val MIME_AUDIO_MP4: String = "audio/mp4"
    const val MIME_AUDIO_OGG: String = "audio/ogg"
    const val MIME_AUDIO_OPUS: String = "audio/opus"
    const val MIME_AUDIO_WAV: String = "audio/wav"
    const val MIME_AUDIO_AMR: String = "audio/amr"
    const val MIME_AUDIO_SILK: String = "audio/silk"
    const val MIME_AUDIO_AAC: String = "audio/aac"
    const val MIME_APPLICATION_PDF: String = "application/pdf"
    const val MIME_APPLICATION_ZIP: String = "application/zip"
    const val MIME_TEXT_PLAIN: String = "text/plain"

    const val SUMMARY_IMAGE: String = "[图片]"
    const val SUMMARY_STICKER: String = "[表情]"
    const val SUMMARY_ANIMATED_STICKER: String = "[动画表情]"
    const val SUMMARY_ANIMATED_STICKER_TRAD: String = "[動畫表情]"
    const val SUMMARY_VOICE: String = "[语音]"
    const val SUMMARY_VIDEO: String = "[视频]"
    const val SUMMARY_FILE: String = "[文件]"
    const val SUMMARY_FORWARD: String = "[聊天记录]"
    const val SUMMARY_CARD: String = "[卡片]"
    const val SUMMARY_LINK: String = "[链接]"

    const val DATE_TODAY: String = "今天"
    const val DATE_YESTERDAY: String = "昨天"
    const val SELF_USERNAME: String = "我"

    private val LEVEL_STRINGS: Array<String> = Array(101) { it.toString() }

    private val STATIC_TABLE: HashMap<String, String> = HashMap<String, String>(96).apply {
        fun register(s: String) {
            put(s, s)
        }
        register(EMPTY)
        register(ROLE_MEMBER)
        register(ROLE_ADMIN)
        register(ROLE_OWNER)
        register(SEX_MALE)
        register(SEX_FEMALE)
        register(SEX_UNKNOWN)
        register(CATEGORY_FRIEND)
        register(CATEGORY_GROUP)
        register(MIME_OCTET_STREAM)
        register(MIME_IMAGE_JPEG)
        register(MIME_IMAGE_JPG)
        register(MIME_IMAGE_PNG)
        register(MIME_IMAGE_GIF)
        register(MIME_IMAGE_WEBP)
        register(MIME_IMAGE_BMP)
        register(MIME_IMAGE_HEIC)
        register(MIME_IMAGE_AVIF)
        register(MIME_VIDEO_MP4)
        register(MIME_VIDEO_QUICKTIME)
        register(MIME_VIDEO_WEBM)
        register(MIME_AUDIO_MPEG)
        register(MIME_AUDIO_MP3)
        register(MIME_AUDIO_MP4)
        register(MIME_AUDIO_OGG)
        register(MIME_AUDIO_OPUS)
        register(MIME_AUDIO_WAV)
        register(MIME_AUDIO_AMR)
        register(MIME_AUDIO_SILK)
        register(MIME_AUDIO_AAC)
        register(MIME_APPLICATION_PDF)
        register(MIME_APPLICATION_ZIP)
        register(MIME_TEXT_PLAIN)
        register(SUMMARY_IMAGE)
        register(SUMMARY_STICKER)
        register(SUMMARY_ANIMATED_STICKER)
        register(SUMMARY_ANIMATED_STICKER_TRAD)
        register(SUMMARY_VOICE)
        register(SUMMARY_VIDEO)
        register(SUMMARY_FILE)
        register(SUMMARY_FORWARD)
        register(SUMMARY_CARD)
        register(SUMMARY_LINK)
        register(DATE_TODAY)
        register(DATE_YESTERDAY)
        register(SELF_USERNAME)
        register("76")
        register("66")
        register("175")
        register("181")
        register("63")
        register("128077")
        register("10084")
        register("128293")
        register("👍")
        register("❤️")
        register("🎉")
        register("🔥")
        register("🌹")
        for (i in 1..100) {
            register(LEVEL_STRINGS[i])
        }
    }

    fun canonicalRole(raw: String?): String? = when (raw) {
        null -> null
        ROLE_MEMBER -> ROLE_MEMBER
        ROLE_ADMIN -> ROLE_ADMIN
        ROLE_OWNER -> ROLE_OWNER
        EMPTY -> EMPTY
        else -> raw
    }

    fun canonicalRoleOrDefault(raw: String?, default: String = ROLE_MEMBER): String {
        if (raw.isNullOrBlank()) return default
        return when (raw) {
            ROLE_MEMBER -> ROLE_MEMBER
            ROLE_ADMIN -> ROLE_ADMIN
            ROLE_OWNER -> ROLE_OWNER
            else -> raw
        }
    }

    fun canonicalSex(raw: String): String = when (raw) {
        EMPTY -> EMPTY
        SEX_MALE -> SEX_MALE
        SEX_FEMALE -> SEX_FEMALE
        SEX_UNKNOWN -> SEX_UNKNOWN
        else -> raw
    }

    fun canonicalMime(raw: String): String = when (raw) {
        EMPTY -> EMPTY
        MIME_IMAGE_JPEG -> MIME_IMAGE_JPEG
        MIME_IMAGE_PNG -> MIME_IMAGE_PNG
        MIME_IMAGE_GIF -> MIME_IMAGE_GIF
        MIME_IMAGE_WEBP -> MIME_IMAGE_WEBP
        MIME_IMAGE_JPG -> MIME_IMAGE_JPG
        MIME_VIDEO_MP4 -> MIME_VIDEO_MP4
        MIME_AUDIO_OGG -> MIME_AUDIO_OGG
        MIME_AUDIO_OPUS -> MIME_AUDIO_OPUS
        MIME_AUDIO_MP4 -> MIME_AUDIO_MP4
        MIME_AUDIO_MPEG -> MIME_AUDIO_MPEG
        MIME_AUDIO_MP3 -> MIME_AUDIO_MP3
        MIME_AUDIO_WAV -> MIME_AUDIO_WAV
        MIME_AUDIO_AMR -> MIME_AUDIO_AMR
        MIME_AUDIO_SILK -> MIME_AUDIO_SILK
        MIME_AUDIO_AAC -> MIME_AUDIO_AAC
        MIME_OCTET_STREAM -> MIME_OCTET_STREAM
        MIME_APPLICATION_PDF -> MIME_APPLICATION_PDF
        MIME_APPLICATION_ZIP -> MIME_APPLICATION_ZIP
        MIME_TEXT_PLAIN -> MIME_TEXT_PLAIN
        MIME_IMAGE_BMP -> MIME_IMAGE_BMP
        MIME_IMAGE_HEIC -> MIME_IMAGE_HEIC
        MIME_IMAGE_AVIF -> MIME_IMAGE_AVIF
        MIME_VIDEO_QUICKTIME -> MIME_VIDEO_QUICKTIME
        MIME_VIDEO_WEBM -> MIME_VIDEO_WEBM
        else -> raw
    }

    fun canonicalSummary(raw: String?): String? = when (raw) {
        null -> null
        EMPTY -> EMPTY
        SUMMARY_IMAGE -> SUMMARY_IMAGE
        SUMMARY_STICKER -> SUMMARY_STICKER
        SUMMARY_ANIMATED_STICKER -> SUMMARY_ANIMATED_STICKER
        SUMMARY_ANIMATED_STICKER_TRAD -> SUMMARY_ANIMATED_STICKER_TRAD
        SUMMARY_VOICE -> SUMMARY_VOICE
        SUMMARY_VIDEO -> SUMMARY_VIDEO
        SUMMARY_FILE -> SUMMARY_FILE
        SUMMARY_FORWARD -> SUMMARY_FORWARD
        SUMMARY_CARD -> SUMMARY_CARD
        SUMMARY_LINK -> SUMMARY_LINK
        else -> raw
    }

    fun canonicalLevel(raw: String): String {
        if (raw.isEmpty()) return EMPTY
        val n = raw.toIntOrNull()
        if (n != null && n in 0..100 && LEVEL_STRINGS[n] == raw) {
            return LEVEL_STRINGS[n]
        }
        return raw
    }

    fun canonicalCategory(raw: String): String = when (raw) {
        EMPTY -> EMPTY
        CATEGORY_FRIEND -> CATEGORY_FRIEND
        CATEGORY_GROUP -> CATEGORY_GROUP
        else -> raw
    }

    fun canonicalDate(raw: String): String = when (raw) {
        EMPTY -> EMPTY
        DATE_TODAY -> DATE_TODAY
        DATE_YESTERDAY -> DATE_YESTERDAY
        else -> raw
    }

    fun canonicalStaticOrNull(raw: String): String? {
        if (raw.isEmpty()) return EMPTY
        if (raw.length > 32) return null
        return STATIC_TABLE[raw]
    }

    fun canonicalStatic(raw: String): String = canonicalStaticOrNull(raw) ?: raw

    /**
     * Scoped, single-batch string deduplicator designed to live only for the duration of a single
     * parse/decode batch (e.g., `parseMessagesArray`, `parseGroupMembersArray`, `parseRoomsArray`,
     * or a `LocalCacheStore` query) and be garbage-collected immediately afterward.
     */
    class SessionInterner(
        private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
        private val maxStringLength: Int = DEFAULT_MAX_STRING_LENGTH,
    ) {
        private val table = HashMap<String, String>(minOf(64, maxEntries.coerceAtLeast(16)))

        fun intern(value: String): String {
            if (value.isEmpty()) return EMPTY
            canonicalStaticOrNull(value)?.let { return it }
            if (value.length > maxStringLength) return value
            val existing = table[value]
            if (existing != null) return existing
            if (table.size < maxEntries) {
                table[value] = value
            }
            return value
        }

        fun internNullable(value: String?): String? =
            if (value == null) null else intern(value)

        fun size(): Int = table.size

        fun clear() {
            table.clear()
        }

        companion object {
            const val DEFAULT_MAX_ENTRIES: Int = 2048
            const val DEFAULT_MAX_STRING_LENGTH: Int = 128
        }
    }
}
