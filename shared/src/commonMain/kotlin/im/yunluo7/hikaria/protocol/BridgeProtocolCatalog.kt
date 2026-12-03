// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import org.json.JSONObject

data class BridgeProtocolOption(
    val code: Int,
    val label: String,
)

data class BridgeProtocolCategory(
    val id: String,
    val label: String,
    val defaultCode: Int,
    val protocols: List<BridgeProtocolOption>,
)

data class ResolvedProtocolSelection(
    val category: BridgeProtocolCategory,
    val option: BridgeProtocolOption?,
)

object BridgeProtocolCatalog {
    val CUSTOM_CATEGORY = BridgeProtocolCategory(
        id = "custom",
        label = "自定义 (Custom)",
        defaultCode = -1,
        protocols = listOf(BridgeProtocolOption(-1, "自定义 APK Info (-1)")),
    )

    val categories: List<BridgeProtocolCategory> = listOf(
        BridgeProtocolCategory(
            id = "android_phone",
            label = "Android Phone",
            defaultCode = 63,
            protocols = listOf(
                BridgeProtocolOption(10001, "8.2.11"),
                BridgeProtocolOption(6, "8.8.88"),
                BridgeProtocolOption(7, "8.9.33"),
                BridgeProtocolOption(1, "8.9.50"),
                BridgeProtocolOption(11, "8.9.58"),
                BridgeProtocolOption(13, "8.9.63"),
                BridgeProtocolOption(15, "8.9.68"),
                BridgeProtocolOption(17, "8.9.70"),
                BridgeProtocolOption(23, "8.9.71"),
                BridgeProtocolOption(19, "8.9.73"),
                BridgeProtocolOption(21, "8.9.75"),
                BridgeProtocolOption(25, "8.9.76"),
                BridgeProtocolOption(27, "8.9.78"),
                BridgeProtocolOption(29, "8.9.80"),
                BridgeProtocolOption(31, "8.9.83"),
                BridgeProtocolOption(33, "8.9.85"),
                BridgeProtocolOption(35, "8.9.88"),
                BridgeProtocolOption(37, "8.9.93"),
                BridgeProtocolOption(39, "9.0.0"),
                BridgeProtocolOption(41, "9.0.8"),
                BridgeProtocolOption(43, "9.0.17"),
                BridgeProtocolOption(45, "9.0.25"),
                BridgeProtocolOption(47, "9.0.35"),
                BridgeProtocolOption(49, "9.0.50"),
                BridgeProtocolOption(51, "9.0.56"),
                BridgeProtocolOption(53, "9.0.70"),
                BridgeProtocolOption(55, "9.0.95"),
                BridgeProtocolOption(57, "9.1.0"),
                BridgeProtocolOption(59, "9.1.20"),
                BridgeProtocolOption(63, "9.2.0"),
                BridgeProtocolOption(61, "9.2.80"),
                BridgeProtocolOption(65, "9.3.50"),
            ),
        ),
        BridgeProtocolCategory(
            id = "android_pad",
            label = "Android Pad",
            defaultCode = 64,
            protocols = listOf(
                BridgeProtocolOption(8, "8.9.33"),
                BridgeProtocolOption(2, "8.9.50"),
                BridgeProtocolOption(12, "8.9.58"),
                BridgeProtocolOption(14, "8.9.63"),
                BridgeProtocolOption(16, "8.9.68"),
                BridgeProtocolOption(18, "8.9.70"),
                BridgeProtocolOption(24, "8.9.71"),
                BridgeProtocolOption(20, "8.9.73"),
                BridgeProtocolOption(22, "8.9.75"),
                BridgeProtocolOption(26, "8.9.76"),
                BridgeProtocolOption(28, "8.9.78"),
                BridgeProtocolOption(30, "8.9.80"),
                BridgeProtocolOption(32, "8.9.83"),
                BridgeProtocolOption(34, "8.9.85"),
                BridgeProtocolOption(36, "8.9.88"),
                BridgeProtocolOption(38, "8.9.93"),
                BridgeProtocolOption(40, "9.0.0"),
                BridgeProtocolOption(42, "9.0.8"),
                BridgeProtocolOption(44, "9.0.17"),
                BridgeProtocolOption(46, "9.0.25"),
                BridgeProtocolOption(48, "9.0.35"),
                BridgeProtocolOption(50, "9.0.50"),
                BridgeProtocolOption(52, "9.0.56"),
                BridgeProtocolOption(54, "9.0.70"),
                BridgeProtocolOption(56, "9.0.95"),
                BridgeProtocolOption(58, "9.1.0"),
                BridgeProtocolOption(60, "9.1.20"),
                BridgeProtocolOption(64, "9.2.0"),
                BridgeProtocolOption(62, "9.2.80"),
                BridgeProtocolOption(66, "9.3.50"),
            ),
        ),
        BridgeProtocolCategory(
            id = "android_watch",
            label = "Android Watch",
            defaultCode = 30003,
            protocols = listOf(
                BridgeProtocolOption(30002, "2.0.5"),
                BridgeProtocolOption(30001, "2.0.8"),
                BridgeProtocolOption(3, "9.0.1"),
                BridgeProtocolOption(30003, "9.0.3"),
            ),
        ),
        BridgeProtocolCategory(
            id = "ipad",
            label = "iPad",
            defaultCode = 5,
            protocols = listOf(
                BridgeProtocolOption(9, "8.9.33"),
                BridgeProtocolOption(5, "8.9.50"),
            ),
        ),
        BridgeProtocolCategory(
            id = "macos",
            label = "macOS",
            defaultCode = 4,
            protocols = listOf(
                BridgeProtocolOption(4, "6.8.2"),
            ),
        ),
        BridgeProtocolCategory(
            id = "android_tim",
            label = "Android TIM",
            defaultCode = 10,
            protocols = listOf(
                BridgeProtocolOption(10, "3.5.1"),
            ),
        ),
        CUSTOM_CATEGORY,
    )

    private val signOptionalProtocols = setOf(
        64, 63, // 9.2.0 signless
        30001, 30002, 30003, 3, // Watch
        5, 9, // iPad
        4, // macOS
        10, // TIM
        10001, 6, 7, 8, 1, 2, // legacy pre-sign Android builds
    )

    fun resolveSelection(protocolCode: Int): ResolvedProtocolSelection {
        for (category in categories) {
            val match = category.protocols.firstOrNull { it.code == protocolCode }
            if (match != null) {
                return ResolvedProtocolSelection(category = category, option = match)
            }
        }
        return ResolvedProtocolSelection(category = CUSTOM_CATEGORY, option = null)
    }

    fun describeProtocol(protocolCode: Int): String {
        val resolved = resolveSelection(protocolCode)
        val option = resolved.option
        return when {
            protocolCode == -1 -> "自定义 APK (-1)"
            option != null -> "${resolved.category.label} ${option.label}"
            else -> "自定义协议号 ($protocolCode)"
        }
    }

    fun likelyNeedsSignApi(protocolCode: Int): Boolean = protocolCode !in signOptionalProtocols

    fun validateApkInfoJson(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return runCatching {
            JSONObject(trimmed)
            null
        }.getOrElse { err ->
            "APK Info JSON 格式错误: ${err.message ?: "无法解析"}"
        }
    }
}
