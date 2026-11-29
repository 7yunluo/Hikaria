// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

private const val SETTLE_MS = 120L

private data class InsetValues(val left: Int, val top: Int, val right: Int, val bottom: Int)

private fun WindowInsets.read(density: Density, direction: LayoutDirection) = InsetValues(
    left = getLeft(density, direction),
    top = getTop(density),
    right = getRight(density, direction),
    bottom = getBottom(density),
)

private class StableWindowInsets(
    private val live: WindowInsets,
    private val frozen: State<InsetValues>,
    private val useLive: State<Boolean>,
) : WindowInsets {
    override fun getLeft(density: Density, layoutDirection: LayoutDirection) =
        if (useLive.value) live.getLeft(density, layoutDirection) else frozen.value.left

    override fun getTop(density: Density) =
        if (useLive.value) live.getTop(density) else frozen.value.top

    override fun getRight(density: Density, layoutDirection: LayoutDirection) =
        if (useLive.value) live.getRight(density, layoutDirection) else frozen.value.right

    override fun getBottom(density: Density) =
        if (useLive.value) live.getBottom(density) else frozen.value.bottom
}

/**
 * 软键盘显示与动画期间保持不变的系统栏 inset。
 * 非键盘态下直接跟随系统栏，避免冷启动或窗口尺寸变化时首帧延迟。
 */
@Composable
fun rememberStableInsets(live: WindowInsets, imeOpen: Boolean, resetKey: Any): WindowInsets {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val frozen = remember(resetKey, density, direction) {
        mutableStateOf(Snapshot.withoutReadObservation { live.read(density, direction) })
    }
    var settling by remember(resetKey, density, direction) { mutableStateOf(false) }
    val open = rememberUpdatedState(imeOpen)
    val useLive = remember(resetKey, density, direction) {
        derivedStateOf { !open.value && !settling }
    }
    LaunchedEffect(live, resetKey, density, direction) {
        snapshotFlow {
            if (open.value) null else live.read(density, direction)
        }
            .distinctUntilChanged()
            .collectLatest { next ->
                if (next == null) {
                    settling = true
                    return@collectLatest
                }
                if (settling) {
                    delay(SETTLE_MS)
                    frozen.value = next
                    settling = false
                } else {
                    frozen.value = next
                }
            }
    }
    return remember(live, frozen, useLive) {
        StableWindowInsets(live = live, frozen = frozen, useLive = useLive)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun rememberImeTargetVisible(): Boolean = WindowInsets.isImeVisible
