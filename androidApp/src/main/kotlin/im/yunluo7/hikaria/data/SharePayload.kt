// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable
data class PendingShareItem(
    val uri: Uri,
    val mimeType: String,
    val displayName: String,
)

@Immutable
data class PendingSharePayload(
    val text: String? = null,
    val items: List<PendingShareItem> = emptyList(),
)
