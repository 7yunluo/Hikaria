// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.model.Message

@Immutable
data class VisibleMessageMetric(
    val lazyIndex: Int,
    val offset: Int,
    val size: Int,
)

@Immutable
data class MultiSelectToHerePlan(
    val anchorIndex: Int,
    val cutoffIndex: Int,
    val newlyAddedCount: Int,
    val totalSelectedCountAfterApply: Int,
)

/**
 * Pure range-selection math for the multi-select "选到这里（xx 条）" indicator bar.
 *
 * The horizontal indicator line is anchored near the bottom of the chat viewport (above the
 * multi-select action bar). As the user scrolls, [resolveCutoffIndexFromLayout] identifies the
 * bottommost message framed above that line, and [resolvePlan] computes the downward selection
 * range from the nearest already-checked message above the line ("上一条打钩的消息") down to
 * the cutoff message.
 */
object MultiSelectRangePolicy {

    fun formatSelectToHereLabel(count: Int): String = "选到这里（$count 条）"

    fun isItemAboveCutoffReversed(
        offset: Int,
        size: Int,
        lineThresholdOffset: Int,
        viewportAboveLinePx: Int,
    ): Boolean {
        if (offset >= lineThresholdOffset) return true
        val topEdge = offset + size
        if (topEdge <= lineThresholdOffset) return false
        val aboveLinePx = topEdge - lineThresholdOffset
        val requiredPx = minOf(size / 2, viewportAboveLinePx.coerceAtLeast(1) / 2)
        return aboveLinePx >= requiredPx
    }

    fun isItemAboveCutoffNormal(
        offset: Int,
        size: Int,
        lineThresholdOffset: Int,
        viewportAboveLinePx: Int,
    ): Boolean {
        val bottomEdge = offset + size
        if (bottomEdge <= lineThresholdOffset) return true
        if (offset >= lineThresholdOffset) return false
        val aboveLinePx = lineThresholdOffset - offset
        val requiredPx = minOf(size / 2, viewportAboveLinePx.coerceAtLeast(1) / 2)
        return aboveLinePx >= requiredPx
    }

    /**
     * Resolves the message index of the bottommost message framed above the cutoff line in a
     * `reverseLayout = true` LazyColumn (chronological oldest-to-newest list rendered bottom-up).
     */
    fun resolveCutoffIndexReversed(
        visibleItems: List<VisibleMessageMetric>,
        messageCount: Int,
        bottomOffset: Int,
        beforeContentPadding: Int,
        viewportHeightPx: Int,
        lineFromContainerBottomPx: Int,
    ): Int {
        if (messageCount <= 0 || visibleItems.isEmpty() || viewportHeightPx <= 0) return -1
        val clampedLineFromBottom = lineFromContainerBottomPx.coerceIn(0, viewportHeightPx)
        val viewportAboveLinePx = (viewportHeightPx - clampedLineFromBottom).coerceAtLeast(1)
        val lineThresholdOffset = clampedLineFromBottom - beforeContentPadding
        val maxLazyIdx = bottomOffset + messageCount
        for (i in visibleItems.indices) {
            val item = visibleItems[i]
            val lazyIdx = item.lazyIndex
            if (lazyIdx !in bottomOffset until maxLazyIdx) continue
            if (isItemAboveCutoffReversed(item.offset, item.size, lineThresholdOffset, viewportAboveLinePx)) {
                return messageCount - 1 - (lazyIdx - bottomOffset)
            }
        }
        return -1
    }

    /**
     * Resolves the message index of the bottommost message framed above the cutoff line in a
     * `reverseLayout = false` LazyColumn (top-to-bottom list, e.g. search results list view).
     */
    fun resolveCutoffIndexNormal(
        visibleItems: List<VisibleMessageMetric>,
        messageCount: Int,
        viewportEndOffset: Int,
        viewportHeightPx: Int,
        lineFromContainerBottomPx: Int,
    ): Int {
        if (messageCount <= 0 || visibleItems.isEmpty() || viewportHeightPx <= 0) return -1
        val clampedLineFromBottom = lineFromContainerBottomPx.coerceIn(0, viewportHeightPx)
        val viewportAboveLinePx = (viewportHeightPx - clampedLineFromBottom).coerceAtLeast(1)
        val lineThresholdOffset = viewportEndOffset - clampedLineFromBottom
        for (i in visibleItems.lastIndex downTo 0) {
            val item = visibleItems[i]
            val idx = item.lazyIndex
            if (idx !in 0 until messageCount) continue
            if (isItemAboveCutoffNormal(item.offset, item.size, lineThresholdOffset, viewportAboveLinePx)) {
                return idx
            }
        }
        return -1
    }

    /**
     * Zero-allocation overload operating directly on Compose [LazyListLayoutInfo].
     */
    fun resolveCutoffIndexFromLayout(
        layoutInfo: LazyListLayoutInfo,
        messageCount: Int,
        bottomOffset: Int,
        lineFromContainerBottomPx: Int,
        reverseLayout: Boolean = true,
    ): Int {
        if (messageCount <= 0) return -1
        val items = layoutInfo.visibleItemsInfo
        if (items.isEmpty()) return -1
        val viewportHeightPx = layoutInfo.viewportSize.height
        if (viewportHeightPx <= 0) return -1
        val clampedLineFromBottom = lineFromContainerBottomPx.coerceIn(0, viewportHeightPx)
        val viewportAboveLinePx = (viewportHeightPx - clampedLineFromBottom).coerceAtLeast(1)

        return if (reverseLayout) {
            val lineThresholdOffset = clampedLineFromBottom - layoutInfo.beforeContentPadding
            val maxLazyIdx = bottomOffset + messageCount
            for (i in items.indices) {
                val item = items[i]
                val lazyIdx = item.index
                if (lazyIdx !in bottomOffset until maxLazyIdx) continue
                if (isItemAboveCutoffReversed(item.offset, item.size, lineThresholdOffset, viewportAboveLinePx)) {
                    return messageCount - 1 - (lazyIdx - bottomOffset)
                }
            }
            -1
        } else {
            val lineThresholdOffset = layoutInfo.viewportEndOffset - clampedLineFromBottom
            for (i in items.lastIndex downTo 0) {
                val item = items[i]
                val idx = item.index
                if (idx !in 0 until messageCount) continue
                if (isItemAboveCutoffNormal(item.offset, item.size, lineThresholdOffset, viewportAboveLinePx)) {
                    return idx
                }
            }
            -1
        }
    }

    /**
     * Resolves a downward range-selection plan from the nearest already-checked message at or
     * above [cutoffIndex] down to [cutoffIndex]. Returns `null` when there is no checked anchor
     * above [cutoffIndex], when the cutoff message itself is already checked, or when there are
     * no unchecked selectable messages in `(anchorIndex..cutoffIndex]`.
     */
    fun resolvePlan(
        messages: List<Message>,
        cutoffIndex: Int,
        currentSelectedCount: Int,
        isSelected: (String) -> Boolean,
    ): MultiSelectToHerePlan? {
        if (messages.isEmpty() || currentSelectedCount <= 0) return null
        val clampedCutoff = cutoffIndex.coerceAtMost(messages.lastIndex)
        if (clampedCutoff <= 0) return null

        var anchorIndex = -1
        for (i in clampedCutoff downTo 0) {
            val id = messages[i].id
            if (id.isNotBlank() && isSelected(id)) {
                anchorIndex = i
                break
            }
        }
        if (anchorIndex < 0 || anchorIndex >= clampedCutoff) return null

        var newlyAddedCount = 0
        var seenNewIds: HashSet<String>? = null
        for (i in (anchorIndex + 1)..clampedCutoff) {
            val id = messages[i].id
            if (id.isBlank() || isSelected(id)) continue
            val set = seenNewIds ?: HashSet<String>().also { seenNewIds = it }
            if (set.add(id)) {
                newlyAddedCount += 1
            }
        }
        if (newlyAddedCount <= 0) return null

        return MultiSelectToHerePlan(
            anchorIndex = anchorIndex,
            cutoffIndex = clampedCutoff,
            newlyAddedCount = newlyAddedCount,
            totalSelectedCountAfterApply = currentSelectedCount + newlyAddedCount,
        )
    }

    fun resolvePlan(
        messages: List<Message>,
        cutoffIndex: Int,
        selectedIds: Set<String>,
    ): MultiSelectToHerePlan? = resolvePlan(
        messages = messages,
        cutoffIndex = cutoffIndex,
        currentSelectedCount = selectedIds.size,
        isSelected = { it in selectedIds },
    )

    /**
     * Collects the ordered, deduplicated list of currently-unselected message IDs between
     * `anchorIndex + 1` and `cutoffIndex` (inclusive) to add when applying a [MultiSelectToHerePlan].
     */
    fun collectRangeIdsToSelect(
        messages: List<Message>,
        anchorIndex: Int,
        cutoffIndex: Int,
        isSelected: (String) -> Boolean,
    ): List<String> {
        if (messages.isEmpty()) return emptyList()
        val start = (anchorIndex + 1).coerceAtLeast(0)
        val end = cutoffIndex.coerceAtMost(messages.lastIndex)
        if (start > end) return emptyList()

        val result = ArrayList<String>(end - start + 1)
        val seen = HashSet<String>()
        for (i in start..end) {
            val id = messages[i].id
            if (id.isBlank() || isSelected(id)) continue
            if (seen.add(id)) {
                result.add(id)
            }
        }
        return result
    }

    fun collectRangeIdsToSelect(
        messages: List<Message>,
        anchorIndex: Int,
        cutoffIndex: Int,
        selectedIds: Set<String>,
    ): List<String> = collectRangeIdsToSelect(
        messages = messages,
        anchorIndex = anchorIndex,
        cutoffIndex = cutoffIndex,
        isSelected = { it in selectedIds },
    )
}
