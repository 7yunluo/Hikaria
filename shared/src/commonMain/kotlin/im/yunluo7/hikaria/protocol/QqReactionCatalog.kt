// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import androidx.compose.runtime.Immutable

@Immutable
data class ReactionChoice(
    val id: String,
    val type: Int,
) {
    val key: String = "$type:$id"

    val faceId: Int? = if (type == 1) id.toIntOrNull() else null

    val isSuperEmoji: Boolean = faceId?.let { QqFaceCatalog.isSuperEmoji(it) } == true

    val unicodeEmoji: String? = if (type == 2) {
        val cp = id.toIntOrNull()
        if (cp != null && cp in 1..0x10FFFF && cp !in 0xD800..0xDFFF) {
            runCatching { String(Character.toChars(cp)) }.getOrNull()
        } else {
            null
        }
    } else {
        null
    }

    val displayText: String = if (type == 2) {
        unicodeEmoji ?: "[$id]"
    } else {
        when (id) {
            "76" -> "👍"
            "66" -> "❤️"
            "175" -> "🎉"
            "181" -> "🔥"
            "63" -> "🌹"
            else -> faceId?.let { QqFaceCatalog.nameById[it] }?.let { "[$it]" } ?: "[$id]"
        }
    }

    val label: String = if (type == 1) {
        faceId?.let { QqFaceCatalog.displayName(it) } ?: "表情#$id"
    } else {
        unicodeEmoji ?: id
    }
}

enum class ReactionPickerCategory(val label: String) {
    ALL("全部"),
    SUPER("超级表情"),
    QQ_FACE("QQ表情"),
    EMOJI("Emoji"),
}

object QqReactionCatalog {

    const val QUICK_BAR_LIMIT = 7
    const val MAX_RECENT_REACTIONS = 48

    // QQNT official face_config.json type-2 Unicode emoji QCids (without QHide).
    val unicodeReactionCodePoints: List<Int> = listOf(
        9728, 9749, 9786, 10024, 10060, 10068, 127801, 127817, 127822, 127827, 127836, 127838, 127847, 127866,
        127867, 127881, 127978, 128014, 128020, 128027, 128046, 128051, 128053, 128054, 128055, 128056, 128064,
        128070, 128074, 128076, 128077, 128078, 128079, 128089, 128098, 128102, 128103, 128104, 128123, 128137,
        128147, 128157, 128163, 128164, 128166, 128168, 128169, 128170, 128235, 128293, 128299, 128513, 128514,
        128516, 128522, 128524, 128525, 128527, 128530, 128531, 128532, 128536, 128538, 128540, 128541, 128557,
        128560, 128561, 128563, 128591, 128684,
    )

    val unicodeChoices: List<ReactionChoice> by lazy {
        unicodeReactionCodePoints.map { cp ->
            ReactionChoice(id = cp.toString(), type = 2)
        }
    }

    val superEmojiChoices: List<ReactionChoice> by lazy {
        QqFaceCatalog.superEmojiIds.map { faceId ->
            ReactionChoice(id = faceId.toString(), type = 1)
        }
    }

    val qqFaceChoices: List<ReactionChoice> by lazy {
        buildList {
            val seen = HashSet<Int>(QqFaceCatalog.availableAssetIds.size)
            val ordered = QqFaceCatalog.commonPickerIds +
                QqFaceCatalog.superEmojiIds +
                QqFaceCatalog.availableAssetIds.sorted()
            ordered.forEach { faceId ->
                if (faceId in QqFaceCatalog.availableAssetIds && seen.add(faceId)) {
                    add(ReactionChoice(id = faceId.toString(), type = 1))
                }
            }
        }
    }

    val defaultQuickChoices: List<ReactionChoice> by lazy {
        listOf(
            ReactionChoice("76", 1), // 赞
            ReactionChoice("66", 1), // 爱心
            ReactionChoice("128514", 2), // 😂
            ReactionChoice("128293", 2), // 🔥
            ReactionChoice("127881", 2), // 🎉
            ReactionChoice("179", 1), // doge
            ReactionChoice("319", 1), // 超级表情：比心
        )
    }

    private val defaultAllChoices: List<ReactionChoice> by lazy {
        val ordered = LinkedHashMap<String, ReactionChoice>(
            defaultQuickChoices.size + superEmojiChoices.size + qqFaceChoices.size + unicodeChoices.size,
        )
        defaultQuickChoices.forEach { ordered.putIfAbsent(it.key, it) }
        superEmojiChoices.forEach { ordered.putIfAbsent(it.key, it) }
        qqFaceChoices.forEach { ordered.putIfAbsent(it.key, it) }
        unicodeChoices.forEach { ordered.putIfAbsent(it.key, it) }
        ordered.values.toList()
    }

    fun normalizeKey(id: String, type: Int): String? {
        if (type != 1 && type != 2) return null
        val trimmed = id.trim()
        if (trimmed.isEmpty()) return null
        val normalizedId = trimmed.toIntOrNull()?.toString() ?: trimmed
        return "$type:$normalizedId"
    }

    fun parseKey(raw: String): ReactionChoice? {
        val idx = raw.indexOf(':')
        if (idx <= 0 || idx >= raw.length - 1) return null
        val type = raw.substring(0, idx).trim().toIntOrNull() ?: return null
        val idPart = raw.substring(idx + 1).trim()
        return when (type) {
            1 -> {
                val faceId = idPart.toIntOrNull()?.takeIf { QqFaceCatalog.hasAsset(it) } ?: return null
                ReactionChoice(id = faceId.toString(), type = 1)
            }
            2 -> {
                val cp = idPart.toIntOrNull()?.takeIf { it in 1..0x10FFFF && it !in 0xD800..0xDFFF } ?: return null
                ReactionChoice(id = cp.toString(), type = 2)
            }
            else -> null
        }
    }

    fun recordRecentKey(
        existing: List<String>,
        id: String,
        type: Int,
        maxCount: Int = MAX_RECENT_REACTIONS,
    ): List<String> {
        val key = normalizeKey(id, type) ?: return existing
        if (maxCount <= 0) return emptyList()
        val cap = minOf(existing.size + 1, maxCount)
        val seen = HashSet<String>(cap)
        seen.add(key)
        return buildList(cap) {
            add(key)
            for (raw in existing) {
                if (size >= maxCount) break
                if (seen.add(raw)) {
                    add(raw)
                }
            }
        }
    }

    fun quickChoices(
        recentKeys: List<String>,
        limit: Int = QUICK_BAR_LIMIT,
    ): List<ReactionChoice> {
        if (limit <= 0) return emptyList()
        if (recentKeys.isEmpty()) {
            return if (limit >= defaultQuickChoices.size) defaultQuickChoices else defaultQuickChoices.take(limit)
        }
        val ordered = LinkedHashMap<String, ReactionChoice>(limit)
        for (raw in recentKeys) {
            if (ordered.size >= limit) break
            val choice = parseKey(raw) ?: continue
            ordered.putIfAbsent(choice.key, choice)
        }
        for (choice in defaultQuickChoices) {
            if (ordered.size >= limit) break
            ordered.putIfAbsent(choice.key, choice)
        }
        return ordered.values.toList()
    }

    fun choicesForCategory(
        category: ReactionPickerCategory,
        recentKeys: List<String>,
    ): List<ReactionChoice> {
        if (recentKeys.isEmpty()) {
            return when (category) {
                ReactionPickerCategory.ALL -> defaultAllChoices
                ReactionPickerCategory.SUPER -> superEmojiChoices
                ReactionPickerCategory.QQ_FACE -> qqFaceChoices
                ReactionPickerCategory.EMOJI -> unicodeChoices
            }
        }
        val recent = recentKeys.mapNotNull(::parseKey)
        val ordered = LinkedHashMap<String, ReactionChoice>()
        when (category) {
            ReactionPickerCategory.ALL -> {
                recent.forEach { ordered.putIfAbsent(it.key, it) }
                defaultAllChoices.forEach { ordered.putIfAbsent(it.key, it) }
            }
            ReactionPickerCategory.SUPER -> {
                recent.forEach { if (it.isSuperEmoji) ordered.putIfAbsent(it.key, it) }
                superEmojiChoices.forEach { ordered.putIfAbsent(it.key, it) }
            }
            ReactionPickerCategory.QQ_FACE -> {
                recent.forEach { if (it.type == 1) ordered.putIfAbsent(it.key, it) }
                qqFaceChoices.forEach { ordered.putIfAbsent(it.key, it) }
            }
            ReactionPickerCategory.EMOJI -> {
                recent.forEach { if (it.type == 2) ordered.putIfAbsent(it.key, it) }
                unicodeChoices.forEach { ordered.putIfAbsent(it.key, it) }
            }
        }
        return ordered.values.toList()
    }
}
