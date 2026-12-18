// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.liquid

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import im.yunluo7.hikaria.ui.theme.LocalChatColors

/** 当前主题是不是深色（直接读取主题已缓存的极性，避免每次重组重复计算 luminance）。 */
@Composable
@ReadOnlyComposable
internal fun isInDarkTheme(): Boolean = LocalChatColors.current.isDark
