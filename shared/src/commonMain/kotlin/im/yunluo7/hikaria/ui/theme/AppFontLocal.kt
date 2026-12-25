// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontFamily

/** 当前应用全局自定义字体族（未设置或跟随系统时为 [FontFamily.Default]）。 */
val LocalAppFontFamily = staticCompositionLocalOf<FontFamily> { FontFamily.Default }
