// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import java.io.File

data class PendingShareItem(
    val file: File,
    val mimeType: String,
    val displayName: String,
)

data class PendingSharePayload(
    val text: String? = null,
    val items: List<PendingShareItem> = emptyList(),
)
