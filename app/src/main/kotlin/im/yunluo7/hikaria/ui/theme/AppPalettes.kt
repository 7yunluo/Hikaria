// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.theme

import android.content.Context
import android.os.Build

enum class ThemeMode(val id: String, val label: String) {
    SYSTEM("system", "跟随系统"),
    LIGHT("light", "浅色"),
    DARK("dark", "深色");

    companion object {
        fun fromId(id: String?): ThemeMode = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

enum class ColorSource(val id: String, val label: String) {
    SYSTEM("system", "跟随系统主题色"),
    CUSTOM("custom", "自选颜色");

    companion object {
        fun fromId(id: String?): ColorSource = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

object AppPalettes {

    fun scheme(context: Context, source: ColorSource, customSeed: Int, dark: Boolean): MaterialScheme {
        val seed = if (source == ColorSource.CUSTOM) customSeed else systemSeed(context)
        return MaterialSchemes.tonalSpot(seed, dark)
    }

    fun systemSeed(context: Context): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return PaletteSeeds.DEFAULT
        val ramps = intArrayOf(
            android.R.color.system_accent1_100,
            android.R.color.system_accent1_200,
            android.R.color.system_accent1_300,
            android.R.color.system_accent1_400,
            android.R.color.system_accent1_500,
            android.R.color.system_accent1_600,
            android.R.color.system_accent1_700,
        )
        val colors = ramps.toList().mapNotNull { id -> runCatching { context.getColor(id) }.getOrNull() }
        return if (colors.isEmpty()) PaletteSeeds.DEFAULT else MaterialSchemes.seedOf(colors)
    }
}
