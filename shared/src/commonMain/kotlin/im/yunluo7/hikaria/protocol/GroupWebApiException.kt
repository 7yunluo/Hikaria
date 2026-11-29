// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

class GroupWebApiException(
    val code: Int,
    message: String,
    val isAuthError: Boolean = false,
) : IllegalStateException(message)
