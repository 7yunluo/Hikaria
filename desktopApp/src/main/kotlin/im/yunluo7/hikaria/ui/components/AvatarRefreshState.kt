// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.mutableLongStateOf
import java.util.concurrent.ConcurrentHashMap

object AvatarRefreshState {
    private val versions = ConcurrentHashMap<Long, MutableLongState>()

    private fun stateFor(entityId: Long): MutableLongState =
        versions.computeIfAbsent(entityId) { mutableLongStateOf(0L) }

    fun versionFor(entityId: Long): Long = stateFor(entityId).longValue

    fun bump(entityId: Long) {
        if (entityId == 0L) return
        val state = stateFor(entityId)
        state.longValue = state.longValue + 1L
    }

    fun clear() {
        versions.clear()
    }
}
