// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.menu

import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Region chosen for the message action menu relative to the focused message bubble.
 */
enum class MessageMenuPlacementRegion {
    BELOW,
    RIGHT,
    LEFT,
    ABOVE,
    FALLBACK,
}

/**
 * Horizontal anchoring strategy when the action menu is stacked above or below a message.
 */
enum class MessageMenuHorizontalAnchorMode {
    /** Touch / mobile: center the menu horizontally on the finger press X. */
    CENTER_ON_POINTER,

    /** Mouse / desktop: open the menu from the cursor X (flipping left near the right edge). */
    START_AT_POINTER,
}

/**
 * Inputs for computing a non-obscuring reaction bar + action menu layout along with the
 * focused message vertical shift and neighbor push distances.
 */
data class MessageFocusMenuRequest(
    val overlayWidth: Int,
    val overlayHeight: Int,
    val bubbleLeft: Int,
    val bubbleTop: Int,
    val bubbleRight: Int,
    val bubbleBottom: Int,
    val pointerX: Int,
    val pointerY: Int,
    val reactionW: Int,
    val reactionH: Int,
    val menuW: Int,
    val menuH: Int,
    val isSelf: Boolean,
    val sidePadPx: Int,
    val marginPx: Int,
    val gapPx: Int,
    val pushBreathingPx: Int = gapPx,
    val minScrollableMenuHeightPx: Int = 180,
    val focusSafeTopPx: Int = marginPx,
    val focusSafeBottomPx: Int = overlayHeight - marginPx,
    val horizontalAnchorMode: MessageMenuHorizontalAnchorMode = MessageMenuHorizontalAnchorMode.CENTER_ON_POINTER,
    val preferSideForTallOrBottom: Boolean = false,
    val sidePreferenceShiftThresholdPx: Int = 96,
    /** Whether to avoid covering the message bubble bounds (false for selected-text copy menus). */
    val avoidBubble: Boolean = true,
    /** Whether focus shifting and neighbor pushing are enabled (false when list cannot push rows). */
    val enableFocusShift: Boolean = true,
)

/**
 * Resolved coordinates, pivots, and neighbor push distances for a focused message menu session.
 */
data class MessageFocusMenuPlacement(
    val reactionX: Int,
    val reactionY: Int,
    val menuX: Int,
    val menuY: Int,
    val menuMaxHeight: Int,
    val reactionAbove: Boolean,
    val menuAbove: Boolean,
    val reactionPivotX: Float,
    val menuPivotX: Float,
    /** Vertical translation applied to the focused message itself (negative = lift up, positive = nudge down). */
    val focusShiftY: Int,
    /** Upward push distance (>= 0) applied to messages visually above the focused message. */
    val pushAbovePx: Int,
    /** Downward push distance (>= 0) applied to messages visually below the focused message. */
    val pushBelowPx: Int,
    val menuRegion: MessageMenuPlacementRegion,
    val effectiveBubbleTop: Int,
    val effectiveBubbleBottom: Int,
)

private data class MenuPlacementCandidate(
    val region: MessageMenuPlacementRegion,
    val reactionX: Int,
    val reactionY: Int,
    val reactionAbove: Boolean,
    val menuX: Int,
    val menuY: Int,
    val menuMaxHeight: Int,
    val menuAbove: Boolean,
    val focusShiftY: Int,
    val effectiveBubbleTop: Int,
    val effectiveBubbleBottom: Int,
    val needsScroll: Boolean,
)

/**
 * Computes a single-pass height constraint for measuring the action menu before full placement,
 * so tall messages automatically receive a clean scrollable height budget below the bubble without
 * overlapping the message body or requiring a second Compose measure pass.
 */
fun computeMessageMenuMaxHeightBudget(
    overlayWidth: Int,
    overlayHeight: Int,
    bubbleLeft: Int,
    bubbleTop: Int,
    bubbleRight: Int,
    bubbleBottom: Int,
    reactionH: Int,
    estimatedMenuW: Int,
    sidePadPx: Int,
    marginPx: Int,
    gapPx: Int,
    minScrollableMenuHeightPx: Int = 180,
    enableFocusShift: Boolean = true,
): Int {
    val safeLeft = sidePadPx.coerceAtLeast(0)
    val safeRight = (overlayWidth - safeLeft).coerceAtLeast(safeLeft)
    val safeTop = marginPx.coerceAtLeast(0)
    val safeBottom = (overlayHeight - safeTop).coerceAtLeast(safeTop)
    val availableH = (safeBottom - safeTop).coerceAtLeast(1)

    val bubbleW = (bubbleRight - bubbleLeft).coerceAtLeast(0)
    val bubbleH = (bubbleBottom - bubbleTop).coerceAtLeast(0)
    if (!enableFocusShift || bubbleW <= 0 || bubbleH <= 0) {
        val reactionSpace = if (reactionH > 0) reactionH + gapPx else 0
        return (availableH - reactionSpace).coerceAtLeast(1)
    }

    val rightFits = estimatedMenuW > 0 && bubbleRight + gapPx + estimatedMenuW <= safeRight
    val leftFits = estimatedMenuW > 0 && bubbleLeft - gapPx - estimatedMenuW >= safeLeft
    if (rightFits || leftFits) {
        return availableH
    }

    val reactionSpace = if (reactionH > 0) reactionH + gapPx else 0
    val verticalRemaining = availableH - reactionSpace - bubbleH - gapPx
    if (verticalRemaining >= minScrollableMenuHeightPx) {
        return verticalRemaining.coerceIn(1, availableH)
    }

    val fallbackMax = max(minScrollableMenuHeightPx, (availableH * 0.44f).roundToInt())
    return fallbackMax.coerceIn(1, availableH)
}

/**
 * Computes non-obscuring positions for the reaction capsule bar (always preferred above the message)
 * and the action menu (adaptively placed below, beside, or above the message without covering it),
 * anchored to the user's finger or mouse position, together with focus shift and neighbor push
 * distances for messages above and below.
 */
fun computeMessageFocusMenuPlacement(req: MessageFocusMenuRequest): MessageFocusMenuPlacement {
    val safeLeft = req.sidePadPx.coerceAtLeast(0)
    val safeRight = (req.overlayWidth - safeLeft).coerceAtLeast(safeLeft)
    val safeTop = req.marginPx.coerceAtLeast(0)
    val safeBottom = (req.overlayHeight - safeTop).coerceAtLeast(safeTop)
    val availableH = (safeBottom - safeTop).coerceAtLeast(1)

    val maxMenuX = (safeRight - req.menuW).coerceAtLeast(safeLeft)
    val maxReactionX = (safeRight - req.reactionW).coerceAtLeast(safeLeft)
    val bubbleW = (req.bubbleRight - req.bubbleLeft).coerceAtLeast(0)
    val bubbleH = (req.bubbleBottom - req.bubbleTop).coerceAtLeast(0)
    val hasBubbleBounds = bubbleW > 0 && bubbleH > 0
    val hasReaction = req.reactionW > 0 && req.reactionH > 0
    val reactionSpace = if (hasReaction) req.reactionH + req.gapPx else 0
    val focusSafeTop = req.focusSafeTopPx.coerceIn(safeTop, safeBottom)
    val minUsableMenuH = min(req.menuH.coerceAtLeast(1), req.minScrollableMenuHeightPx.coerceAtLeast(1))
        .coerceAtMost(availableH)

    fun computeReactionX(): Int {
        if (!hasReaction) return safeLeft
        return when (req.horizontalAnchorMode) {
            MessageMenuHorizontalAnchorMode.START_AT_POINTER -> {
                if (hasBubbleBounds) {
                    val desired = if (bubbleW > req.reactionW) {
                        (req.pointerX - req.reactionW / 2).coerceIn(req.bubbleLeft, req.bubbleRight - req.reactionW)
                    } else if (req.isSelf) {
                        req.bubbleRight - req.reactionW
                    } else {
                        req.bubbleLeft
                    }
                    desired.coerceIn(safeLeft, maxReactionX)
                } else {
                    (req.pointerX - req.reactionW / 2).coerceIn(safeLeft, maxReactionX)
                }
            }
            MessageMenuHorizontalAnchorMode.CENTER_ON_POINTER -> {
                (req.pointerX - req.reactionW / 2).coerceIn(safeLeft, maxReactionX)
            }
        }
    }

    fun computeVerticalMenuX(): Int = when (req.horizontalAnchorMode) {
        MessageMenuHorizontalAnchorMode.START_AT_POINTER -> {
            val raw = if (req.pointerX + req.menuW <= safeRight) req.pointerX else req.pointerX - req.menuW
            raw.coerceIn(safeLeft, maxMenuX)
        }
        MessageMenuHorizontalAnchorMode.CENTER_ON_POINTER -> {
            (req.pointerX - req.menuW / 2).coerceIn(safeLeft, maxMenuX)
        }
    }

    // Degenerate or non-avoidance mode (e.g., selected-text copy menu on desktop or avatar/finger-only menus).
    if (!hasBubbleBounds || !req.avoidBubble) {
        val menuX = computeVerticalMenuX()
        val maxMenuY = (safeBottom - req.menuH).coerceAtLeast(safeTop)
        var reactionX = computeReactionX()
        var reactionY: Int
        var reactionAbove: Boolean
        var menuY: Int
        var menuAbove: Boolean

        if (req.horizontalAnchorMode == MessageMenuHorizontalAnchorMode.CENTER_ON_POINTER) {
            val spaceAbove = req.pointerY - req.gapPx - safeTop
            val spaceBelow = safeBottom - (req.pointerY + req.gapPx)
            if (!hasReaction) {
                reactionY = safeTop
                reactionAbove = true
                when {
                    spaceBelow >= req.menuH -> {
                        menuY = req.pointerY + req.gapPx
                        menuAbove = false
                    }
                    spaceAbove >= req.menuH -> {
                        menuY = req.pointerY - req.gapPx - req.menuH
                        menuAbove = true
                    }
                    else -> {
                        val desired = if (spaceBelow >= spaceAbove) req.pointerY + req.gapPx else req.pointerY - req.gapPx - req.menuH
                        menuY = desired.coerceIn(safeTop, maxMenuY)
                        menuAbove = (menuY + req.menuH * 0.5f) < req.pointerY
                    }
                }
            } else {
                when {
                    spaceAbove >= req.reactionH && spaceBelow >= req.menuH -> {
                        reactionY = req.pointerY - req.gapPx - req.reactionH
                        menuY = req.pointerY + req.gapPx
                        reactionAbove = true
                        menuAbove = false
                    }
                    spaceAbove >= req.menuH + req.gapPx + req.reactionH -> {
                        menuY = req.pointerY - req.gapPx - req.menuH
                        reactionY = menuY - req.gapPx - req.reactionH
                        reactionAbove = true
                        menuAbove = true
                    }
                    spaceBelow >= req.reactionH + req.gapPx + req.menuH -> {
                        reactionY = req.pointerY + req.gapPx
                        menuY = reactionY + req.reactionH + req.gapPx
                        reactionAbove = false
                        menuAbove = false
                    }
                    else -> {
                        val minMenuYWithReaction = (safeTop + req.reactionH + req.gapPx).coerceAtMost(maxMenuY)
                        val desiredMenuY = if (spaceBelow >= spaceAbove) req.pointerY + req.gapPx else req.pointerY - req.gapPx - req.menuH
                        menuY = desiredMenuY.coerceIn(minMenuYWithReaction, maxMenuY)
                        reactionY = (menuY - req.gapPx - req.reactionH).coerceAtLeast(safeTop)
                        menuAbove = (menuY + req.menuH * 0.5f) < req.pointerY
                        reactionAbove = (reactionY + req.reactionH * 0.5f) < req.pointerY
                    }
                }
            }
        } else {
            reactionY = if (hasReaction) {
                val anchorTop = if (hasBubbleBounds) req.bubbleTop else req.pointerY
                (anchorTop - req.gapPx - req.reactionH).coerceIn(safeTop, (safeBottom - req.reactionH).coerceAtLeast(safeTop))
            } else {
                safeTop
            }
            reactionAbove = !hasBubbleBounds || reactionY < req.bubbleTop

            if (req.pointerY + req.menuH <= safeBottom) {
                menuY = req.pointerY.coerceAtLeast(safeTop)
                menuAbove = false
            } else if (req.pointerY - req.menuH >= safeTop) {
                menuY = req.pointerY - req.menuH
                menuAbove = true
            } else {
                menuY = req.pointerY.coerceIn(safeTop, maxMenuY)
                menuAbove = (menuY + req.menuH * 0.5f) < req.pointerY
            }

            if (hasReaction) {
                val overlapX = menuX < reactionX + req.reactionW + 4 && menuX + req.menuW > reactionX - 4
                val overlapY = menuY < reactionY + req.reactionH + req.gapPx && menuY + req.menuH > reactionY - req.gapPx
                if (overlapX && overlapY) {
                    val belowReactionY = reactionY + req.reactionH + req.gapPx
                    if (belowReactionY + req.menuH <= safeBottom) {
                        menuY = belowReactionY
                    } else {
                        val aboveMenuY = menuY - req.gapPx - req.reactionH
                        if (aboveMenuY >= safeTop) {
                            reactionY = aboveMenuY
                            reactionAbove = true
                        }
                    }
                }
            }
        }

        val menuPivotX = computePivotX(req.pointerX, menuX, req.menuW)
        val reactionPivotX = computePivotX(req.pointerX, reactionX, req.reactionW)
        return MessageFocusMenuPlacement(
            reactionX = reactionX,
            reactionY = reactionY,
            menuX = menuX,
            menuY = menuY,
            menuMaxHeight = req.menuH.coerceAtMost(availableH),
            reactionAbove = reactionAbove,
            menuAbove = menuAbove,
            reactionPivotX = reactionPivotX,
            menuPivotX = menuPivotX,
            focusShiftY = 0,
            pushAbovePx = 0,
            pushBelowPx = 0,
            menuRegion = MessageMenuPlacementRegion.FALLBACK,
            effectiveBubbleTop = req.bubbleTop,
            effectiveBubbleBottom = req.bubbleBottom,
        )
    }

    val baseReactionX = computeReactionX()
    val verticalMenuX = computeVerticalMenuX()

    // 1. Candidate BELOW: [Reaction Bar] -> [Focused Message] -> [Action Menu]
    val candidateBelow: MenuPlacementCandidate? = run {
        if (!req.enableFocusShift) {
            val effTop = req.bubbleTop
            val effBottom = req.bubbleBottom
            val reactionFits = !hasReaction || effTop - req.gapPx - req.reactionH >= safeTop
            val remainingBelow = safeBottom - (effBottom + req.gapPx)
            if (!reactionFits || remainingBelow < minUsableMenuH) {
                return@run null
            }
            val effMenuH = remainingBelow.coerceIn(minUsableMenuH, req.menuH)
            val reactionY = if (hasReaction) (effTop - req.gapPx - req.reactionH).coerceAtLeast(safeTop) else safeTop
            return@run MenuPlacementCandidate(
                region = MessageMenuPlacementRegion.BELOW,
                reactionX = baseReactionX,
                reactionY = reactionY,
                reactionAbove = true,
                menuX = verticalMenuX,
                menuY = effBottom + req.gapPx,
                menuMaxHeight = effMenuH,
                menuAbove = false,
                focusShiftY = 0,
                effectiveBubbleTop = effTop,
                effectiveBubbleBottom = effBottom,
                needsScroll = effMenuH < req.menuH,
            )
        }
        val minEffTopStrict = safeTop + reactionSpace
        val preferredMinEffTop = max(minEffTopStrict, focusSafeTop)
        val maxEffTopFull = safeBottom - req.menuH - req.gapPx - bubbleH

        val effTop: Int
        val effMenuH: Int
        val needsScroll: Boolean
        when {
            preferredMinEffTop <= maxEffTopFull -> {
                effTop = req.bubbleTop.coerceIn(preferredMinEffTop, maxEffTopFull)
                effMenuH = req.menuH
                needsScroll = false
            }
            minEffTopStrict <= maxEffTopFull -> {
                effTop = req.bubbleTop.coerceIn(minEffTopStrict, maxEffTopFull)
                effMenuH = req.menuH
                needsScroll = false
            }
            else -> {
                val remainingAtMinTop = safeBottom - (minEffTopStrict + bubbleH + req.gapPx)
                if (remainingAtMinTop < minUsableMenuH) {
                    return@run null
                }
                val preferredRemaining = safeBottom - (preferredMinEffTop + bubbleH + req.gapPx)
                effTop = if (preferredRemaining >= req.menuH) {
                    req.bubbleTop.coerceIn(preferredMinEffTop, safeBottom - req.menuH - req.gapPx - bubbleH)
                } else if (preferredRemaining >= minUsableMenuH && preferredRemaining >= remainingAtMinTop - 24) {
                    preferredMinEffTop
                } else {
                    minEffTopStrict
                }
                val effBottom = effTop + bubbleH
                effMenuH = (safeBottom - (effBottom + req.gapPx)).coerceIn(minUsableMenuH, req.menuH)
                needsScroll = effMenuH < req.menuH
            }
        }
        val effBottom = effTop + bubbleH
        val reactionY = if (hasReaction) (effTop - req.gapPx - req.reactionH).coerceAtLeast(safeTop) else safeTop
        MenuPlacementCandidate(
            region = MessageMenuPlacementRegion.BELOW,
            reactionX = baseReactionX,
            reactionY = reactionY,
            reactionAbove = true,
            menuX = verticalMenuX,
            menuY = effBottom + req.gapPx,
            menuMaxHeight = effMenuH,
            menuAbove = false,
            focusShiftY = effTop - req.bubbleTop,
            effectiveBubbleTop = effTop,
            effectiveBubbleBottom = effBottom,
            needsScroll = needsScroll,
        )
    }

    // 2. Side Candidates (RIGHT / LEFT): Reaction Bar above bubble, Action Menu beside bubble (zero bubble overlap)
    fun buildSideCandidate(region: MessageMenuPlacementRegion): MenuPlacementCandidate? {
        val menuX = when (region) {
            MessageMenuPlacementRegion.RIGHT -> {
                val x = req.bubbleRight + req.gapPx
                if (x + req.menuW > safeRight) return null
                x
            }
            MessageMenuPlacementRegion.LEFT -> {
                val x = req.bubbleLeft - req.gapPx - req.menuW
                if (x < safeLeft) return null
                x
            }
            else -> return null
        }

        val effTop = if (req.enableFocusShift) {
            val minEffTop = safeTop + reactionSpace
            val maxEffTop = (safeBottom - bubbleH).coerceAtLeast(minEffTop)
            req.bubbleTop.coerceIn(minEffTop, maxEffTop)
        } else {
            req.bubbleTop
        }
        val focusShiftY = effTop - req.bubbleTop
        val effBottom = effTop + bubbleH
        var reactionX = baseReactionX
        val reactionY = if (hasReaction) (effTop - req.gapPx - req.reactionH).coerceAtLeast(safeTop) else safeTop

        val effPointerY = req.pointerY + focusShiftY
        var effMenuH = req.menuH.coerceAtMost(availableH)
        var menuY: Int
        var menuAbove: Boolean
        when {
            effPointerY + effMenuH <= safeBottom -> {
                menuY = effPointerY.coerceAtLeast(safeTop)
                menuAbove = false
            }
            effPointerY - effMenuH >= safeTop -> {
                menuY = effPointerY - effMenuH
                menuAbove = true
            }
            else -> {
                menuY = (safeBottom - effMenuH).coerceAtLeast(safeTop)
                menuAbove = (menuY + effMenuH * 0.5f) < effPointerY
            }
        }

        if (hasReaction) {
            val overlapX = menuX < reactionX + req.reactionW + req.gapPx && menuX + req.menuW > reactionX - req.gapPx
            val overlapY = menuY < reactionY + req.reactionH + req.gapPx && menuY + effMenuH > reactionY - req.gapPx
            if (overlapX && overlapY) {
                val belowReactionY = reactionY + req.reactionH + req.gapPx
                if (belowReactionY + effMenuH <= safeBottom) {
                    menuY = belowReactionY
                    menuAbove = false
                } else {
                    // Try nudging reaction bar away horizontally while keeping it over the bubble.
                    val shiftedReactionX = if (region == MessageMenuPlacementRegion.RIGHT) {
                        (menuX - req.gapPx - req.reactionW).coerceIn(safeLeft, maxReactionX)
                    } else {
                        (menuX + req.menuW + req.gapPx).coerceIn(safeLeft, maxReactionX)
                    }
                    val stillOverlapsX = menuX < shiftedReactionX + req.reactionW + req.gapPx &&
                        menuX + req.menuW > shiftedReactionX - req.gapPx
                    if (!stillOverlapsX) {
                        reactionX = shiftedReactionX
                    } else if (safeBottom - belowReactionY >= minUsableMenuH) {
                        menuY = belowReactionY
                        effMenuH = (safeBottom - belowReactionY).coerceIn(minUsableMenuH, req.menuH)
                        menuAbove = false
                    } else {
                        return null
                    }
                }
            }
        }

        return MenuPlacementCandidate(
            region = region,
            reactionX = reactionX,
            reactionY = reactionY,
            reactionAbove = true,
            menuX = menuX,
            menuY = menuY,
            menuMaxHeight = effMenuH,
            menuAbove = menuAbove,
            focusShiftY = focusShiftY,
            effectiveBubbleTop = effTop,
            effectiveBubbleBottom = effBottom,
            needsScroll = effMenuH < req.menuH,
        )
    }

    val candidateRight = buildSideCandidate(MessageMenuPlacementRegion.RIGHT)
    val candidateLeft = buildSideCandidate(MessageMenuPlacementRegion.LEFT)
    val preferredSide: MenuPlacementCandidate? = when {
        candidateRight == null -> candidateLeft
        candidateLeft == null -> candidateRight
        candidateRight.needsScroll != candidateLeft.needsScroll ->
            if (!candidateRight.needsScroll) candidateRight else candidateLeft
        else -> {
            // Prefer the natural open side (right for incoming, left for self), unless pointer is much closer to the opposite side.
            val distRight = abs(candidateRight.menuX - req.pointerX)
            val distLeft = abs((candidateLeft.menuX + req.menuW) - req.pointerX)
            if (req.isSelf) {
                if (distRight + 48 < distLeft) candidateRight else candidateLeft
            } else {
                if (distLeft + 48 < distRight) candidateLeft else candidateRight
            }
        }
    }

    // 3. Candidate ABOVE: menu above focused message (reaction bar above menu if reactions exist)
    val candidateAbove: MenuPlacementCandidate? = run {
        val aboveOverhead = reactionSpace + req.menuH + req.gapPx
        if (!req.enableFocusShift) {
            val effTop = req.bubbleTop
            val effBottom = req.bubbleBottom
            if (effTop - aboveOverhead >= safeTop) {
                val menuY = effTop - req.gapPx - req.menuH
                val reactionY = if (hasReaction) (menuY - req.gapPx - req.reactionH).coerceAtLeast(safeTop) else safeTop
                return@run MenuPlacementCandidate(
                    region = MessageMenuPlacementRegion.ABOVE,
                    reactionX = baseReactionX,
                    reactionY = reactionY,
                    reactionAbove = true,
                    menuX = verticalMenuX,
                    menuY = menuY,
                    menuMaxHeight = req.menuH,
                    menuAbove = true,
                    focusShiftY = 0,
                    effectiveBubbleTop = effTop,
                    effectiveBubbleBottom = effBottom,
                    needsScroll = false,
                )
            }
            return@run null
        }
        val minEffTop = safeTop + aboveOverhead
        val maxEffTop = safeBottom - bubbleH
        if (minEffTop <= maxEffTop) {
            val effTop = req.bubbleTop.coerceIn(minEffTop, maxEffTop)
            val effBottom = effTop + bubbleH
            val menuY = effTop - req.gapPx - req.menuH
            val reactionY = if (hasReaction) (menuY - req.gapPx - req.reactionH).coerceAtLeast(safeTop) else safeTop
            MenuPlacementCandidate(
                region = MessageMenuPlacementRegion.ABOVE,
                reactionX = baseReactionX,
                reactionY = reactionY,
                reactionAbove = true,
                menuX = verticalMenuX,
                menuY = menuY,
                menuMaxHeight = req.menuH,
                menuAbove = true,
                focusShiftY = effTop - req.bubbleTop,
                effectiveBubbleTop = effTop,
                effectiveBubbleBottom = effBottom,
                needsScroll = false,
            )
        } else {
            null
        }
    }

    // 4. Select the winning non-overlapping candidate
    val chosen: MenuPlacementCandidate = if (!hasReaction) {
        when {
            candidateBelow != null && candidateBelow.focusShiftY == 0 && !candidateBelow.needsScroll -> candidateBelow
            candidateAbove != null && candidateAbove.focusShiftY == 0 && !candidateAbove.needsScroll -> candidateAbove
            req.preferSideForTallOrBottom && preferredSide != null && !preferredSide.needsScroll -> preferredSide
            candidateBelow != null && !candidateBelow.needsScroll -> candidateBelow
            preferredSide != null && !preferredSide.needsScroll -> preferredSide
            candidateAbove != null -> candidateAbove
            candidateBelow != null -> candidateBelow
            preferredSide != null -> preferredSide
            else -> buildFallbackCandidate(
                req = req,
                safeTop = safeTop,
                safeBottom = safeBottom,
                availableH = availableH,
                bubbleH = bubbleH,
                hasReaction = false,
                reactionSpace = 0,
                reactionX = baseReactionX,
                menuX = verticalMenuX,
                minUsableMenuH = minUsableMenuH,
            )
        }
    } else if (req.preferSideForTallOrBottom) {
        val preferSide = preferredSide != null &&
            !preferredSide.needsScroll &&
            (
                candidateBelow == null ||
                    candidateBelow.needsScroll ||
                    abs(candidateBelow.focusShiftY) > req.sidePreferenceShiftThresholdPx ||
                    bubbleH > (req.menuH * 0.72f).roundToInt()
                )
        when {
            preferSide -> preferredSide
            candidateBelow != null && !candidateBelow.needsScroll -> candidateBelow
            preferredSide != null && !preferredSide.needsScroll -> preferredSide
            candidateBelow != null -> candidateBelow
            preferredSide != null -> preferredSide
            candidateAbove != null -> candidateAbove
            else -> buildFallbackCandidate(
                req = req,
                safeTop = safeTop,
                safeBottom = safeBottom,
                availableH = availableH,
                bubbleH = bubbleH,
                hasReaction = true,
                reactionSpace = reactionSpace,
                reactionX = baseReactionX,
                menuX = verticalMenuX,
                minUsableMenuH = minUsableMenuH,
            )
        }
    } else {
        // Mobile / narrow portrait: prefer [Reaction] -> [Message] -> [Menu] stack; use side for narrow tall media.
        when {
            candidateBelow != null && !candidateBelow.needsScroll -> candidateBelow
            preferredSide != null && !preferredSide.needsScroll -> preferredSide
            candidateBelow != null -> candidateBelow
            preferredSide != null -> preferredSide
            candidateAbove != null -> candidateAbove
            else -> buildFallbackCandidate(
                req = req,
                safeTop = safeTop,
                safeBottom = safeBottom,
                availableH = availableH,
                bubbleH = bubbleH,
                hasReaction = true,
                reactionSpace = reactionSpace,
                reactionX = baseReactionX,
                menuX = verticalMenuX,
                minUsableMenuH = minUsableMenuH,
            )
        }
    }

    // 5. Compute neighbor push distances so messages above and below glide out of the way cleanly.
    val pushAbovePx: Int
    val pushBelowPx: Int
    if (!req.enableFocusShift) {
        pushAbovePx = 0
        pushBelowPx = 0
    } else {
        val baseBreath = req.pushBreathingPx.coerceAtLeast(req.gapPx)
        var topClearanceLine = chosen.effectiveBubbleTop - baseBreath
        if (hasReaction && chosen.reactionAbove) {
            topClearanceLine = min(topClearanceLine, chosen.reactionY - baseBreath)
        }
        if (chosen.region == MessageMenuPlacementRegion.ABOVE) {
            topClearanceLine = min(topClearanceLine, chosen.menuY - baseBreath)
        }
        val rawPushAbove = (req.bubbleTop - topClearanceLine).coerceAtLeast(0)
        val maxUsefulPushAbove = req.bubbleTop.coerceAtLeast(0) + baseBreath * 2
        pushAbovePx = rawPushAbove.coerceAtMost(maxUsefulPushAbove)

        var bottomClearanceLine = chosen.effectiveBubbleBottom + baseBreath
        if (chosen.region == MessageMenuPlacementRegion.BELOW ||
            chosen.region == MessageMenuPlacementRegion.RIGHT ||
            chosen.region == MessageMenuPlacementRegion.LEFT ||
            chosen.region == MessageMenuPlacementRegion.FALLBACK
        ) {
            bottomClearanceLine = max(bottomClearanceLine, chosen.menuY + chosen.menuMaxHeight + baseBreath)
        }
        val rawPushBelow = (bottomClearanceLine - req.bubbleBottom).coerceAtLeast(0)
        val maxUsefulPushBelow = (req.overlayHeight - req.bubbleBottom).coerceAtLeast(0) + baseBreath * 2
        pushBelowPx = rawPushBelow.coerceAtMost(maxUsefulPushBelow)
    }

    val menuPivotX = computePivotX(req.pointerX, chosen.menuX, req.menuW)
    val reactionPivotX = computePivotX(req.pointerX, chosen.reactionX, req.reactionW)

    return MessageFocusMenuPlacement(
        reactionX = chosen.reactionX,
        reactionY = chosen.reactionY,
        menuX = chosen.menuX,
        menuY = chosen.menuY,
        menuMaxHeight = chosen.menuMaxHeight,
        reactionAbove = chosen.reactionAbove,
        menuAbove = chosen.menuAbove,
        reactionPivotX = reactionPivotX,
        menuPivotX = menuPivotX,
        focusShiftY = chosen.focusShiftY,
        pushAbovePx = pushAbovePx,
        pushBelowPx = pushBelowPx,
        menuRegion = chosen.region,
        effectiveBubbleTop = chosen.effectiveBubbleTop,
        effectiveBubbleBottom = chosen.effectiveBubbleBottom,
    )
}

private fun buildFallbackCandidate(
    req: MessageFocusMenuRequest,
    safeTop: Int,
    safeBottom: Int,
    availableH: Int,
    bubbleH: Int,
    hasReaction: Boolean,
    reactionSpace: Int,
    reactionX: Int,
    menuX: Int,
    minUsableMenuH: Int,
): MenuPlacementCandidate {
    val desiredMenuH = min(
        req.menuH.coerceAtLeast(1),
        max(minUsableMenuH, (availableH * 0.44f).roundToInt()),
    ).coerceAtMost(availableH)
    val minEffTop = safeTop + reactionSpace
    // Keep the top of giant messages cleanly below the reaction bar without pushing them down offscreen unnecessarily.
    val effTop = if (!req.enableFocusShift) {
        req.bubbleTop
    } else if (req.bubbleTop < minEffTop && req.bubbleBottom > safeBottom) {
        req.bubbleTop
    } else {
        req.bubbleTop.coerceIn(minEffTop, max(minEffTop, safeBottom - bubbleH))
    }
    val effBottom = effTop + bubbleH
    val reactionY = if (hasReaction) safeTop else safeTop
    val menuY = (safeBottom - desiredMenuH).coerceAtLeast(
        if (hasReaction) safeTop + req.reactionH + req.gapPx else safeTop,
    )
    return MenuPlacementCandidate(
        region = MessageMenuPlacementRegion.FALLBACK,
        reactionX = reactionX,
        reactionY = reactionY,
        reactionAbove = true,
        menuX = menuX,
        menuY = menuY,
        menuMaxHeight = (safeBottom - menuY).coerceIn(1, desiredMenuH),
        menuAbove = (menuY + desiredMenuH * 0.5f) < (req.pointerY + (effTop - req.bubbleTop)),
        focusShiftY = effTop - req.bubbleTop,
        effectiveBubbleTop = effTop,
        effectiveBubbleBottom = effBottom,
        needsScroll = desiredMenuH < req.menuH,
    )
}

private fun computePivotX(pointerX: Int, panelX: Int, panelW: Int): Float =
    if (panelW > 0) {
        ((pointerX - panelX).toFloat() / panelW.toFloat()).coerceIn(0.06f, 0.94f)
    } else {
        0.5f
    }

/**
 * Builds a compact root-space spawn anchor rect near the finger/cursor position, clamped close to
 * the target panel edge so water-droplet morph expansion always radiates from the pointer side
 * without over-stretching across tall images.
 */
fun buildClampedPointerAnchorRectInRoot(
    originLeft: Float,
    originTop: Float,
    pointerX: Int,
    pointerY: Int,
    panelX: Int,
    panelY: Int,
    panelW: Int,
    panelH: Int,
    radiusPx: Float,
    maxHorizontalOffsetPx: Float,
    maxVerticalOffsetPx: Float,
): Rect {
    val safeRadius = radiusPx.coerceAtLeast(1f)
    val safeMaxH = maxHorizontalOffsetPx.coerceAtLeast(0f)
    val safeMaxV = maxVerticalOffsetPx.coerceAtLeast(0f)
    val minX = panelX.toFloat() - safeMaxH
    val maxX = panelX.toFloat() + panelW.coerceAtLeast(0).toFloat() + safeMaxH
    val minY = panelY.toFloat() - safeMaxV
    val maxY = panelY.toFloat() + panelH.coerceAtLeast(0).toFloat() + safeMaxV
    val localX = pointerX.toFloat().coerceIn(minX, maxX)
    val localY = pointerY.toFloat().coerceIn(minY, maxY)
    val cx = originLeft + localX
    val cy = originTop + localY
    return Rect(
        left = cx - safeRadius,
        top = cy - safeRadius,
        right = cx + safeRadius,
        bottom = cy + safeRadius,
    )
}
