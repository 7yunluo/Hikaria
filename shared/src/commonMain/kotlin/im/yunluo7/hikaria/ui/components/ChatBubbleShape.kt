// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import im.yunluo7.hikaria.model.Message
import kotlin.math.min

const val CHAT_BUBBLE_RADIUS_DP = 17f
const val CHAT_BUBBLE_NEAR_RADIUS_DP = 6f
const val CHAT_BUBBLE_TAIL_WIDTH_DP = 6f

@Immutable
data class MessageBubbleGrouping(
    val sameSenderAsPrev: Boolean = false,
    val sameSenderAsNext: Boolean = false,
) {
    val isTopNear: Boolean get() = sameSenderAsPrev
    val isBottomNear: Boolean get() = sameSenderAsNext
    val showTail: Boolean get() = !sameSenderAsNext
}

private val GROUPING_NONE = MessageBubbleGrouping(sameSenderAsPrev = false, sameSenderAsNext = false)
private val GROUPING_PREV_ONLY = MessageBubbleGrouping(sameSenderAsPrev = true, sameSenderAsNext = false)
private val GROUPING_NEXT_ONLY = MessageBubbleGrouping(sameSenderAsPrev = false, sameSenderAsNext = true)
private val GROUPING_BOTH = MessageBubbleGrouping(sameSenderAsPrev = true, sameSenderAsNext = true)

private fun isSameIncomingSender(a: Message, b: Message): Boolean {
    if (a.hasRealSenderId || b.hasRealSenderId) {
        return a.hasRealSenderId && b.hasRealSenderId && a.senderId == b.senderId
    }
    // 合并转发中发送者可能是 1094950020 占位号或 0，改按独立头像与昵称区分不同人
    val aAvatar = a.senderAvatarUrl?.trim().orEmpty()
    val bAvatar = b.senderAvatarUrl?.trim().orEmpty()
    val aName = a.username.trim()
    val bName = b.username.trim()
    return when {
        aAvatar.isNotEmpty() && bAvatar.isNotEmpty() ->
            aAvatar == bAvatar && (aName.isEmpty() || bName.isEmpty() || aName == bName)
        aAvatar.isNotEmpty() || bAvatar.isNotEmpty() -> false
        else -> aName.isNotEmpty() && aName == bName
    }
}

fun computeMessageGrouping(
    prev: Message?,
    current: Message,
    next: Message?,
    isBubble: (Message) -> Boolean,
    showDateHeader: Boolean,
    nextShowsDateHeader: Boolean,
): MessageBubbleGrouping {
    val currentIsBubble = isBubble(current)
    if (!currentIsBubble) return GROUPING_NONE
    val sameSenderAsPrev = prev != null &&
        !showDateHeader &&
        isBubble(prev) &&
        ((prev.isSelf && current.isSelf) || (!prev.isSelf && !current.isSelf && isSameIncomingSender(prev, current)))
    val sameSenderAsNext = next != null &&
        !nextShowsDateHeader &&
        isBubble(next) &&
        ((next.isSelf && current.isSelf) || (!next.isSelf && !current.isSelf && isSameIncomingSender(next, current)))
    return when {
        sameSenderAsPrev && sameSenderAsNext -> GROUPING_BOTH
        sameSenderAsPrev -> GROUPING_PREV_ONLY
        sameSenderAsNext -> GROUPING_NEXT_ONLY
        else -> GROUPING_NONE
    }
}

@Immutable
class ChatBubbleShape(
    val isSelf: Boolean,
    val isTopNear: Boolean,
    val isBottomNear: Boolean,
    val hasTail: Boolean = !isBottomNear,
    val cornerRadius: Dp = CHAT_BUBBLE_RADIUS_DP.dp,
    val nearCornerRadius: Dp = CHAT_BUBBLE_NEAR_RADIUS_DP.dp,
    val tailWidth: Dp = CHAT_BUBBLE_TAIL_WIDTH_DP.dp,
) : Shape {

    private class CachedOutline(
        val width: Float,
        val height: Float,
        val density: Float,
        val outline: Outline,
    )

    @Volatile
    private var cachedOutline: CachedOutline? = null

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return EMPTY_OUTLINE

        val d = density.density
        val cached = cachedOutline
        if (cached != null && cached.width == w && cached.height == h && cached.density == d) {
            return cached.outline
        }

        val tailW = (tailWidth.value * d).coerceIn(0f, w * 0.25f)
        val bodyW = (w - tailW).coerceAtLeast(1f)
        val maxR = min(bodyW * 0.5f, h * 0.5f)
        val rad = (cornerRadius.value * d).coerceIn(0f, maxR)
        val nearRad = (nearCornerRadius.value * d).coerceIn(0f, maxR)

        val bodyLeft = if (isSelf) 0f else tailW
        val bodyRight = if (isSelf) w - tailW else w

        val outline: Outline = if (!hasTail || tailW <= 0.5f) {
            val tl = if (!isSelf && isTopNear) nearRad else rad
            val tr = if (isSelf && isTopNear) nearRad else rad
            val br = if (isSelf && isBottomNear) nearRad else rad
            val bl = if (!isSelf && isBottomNear) nearRad else rad
            val roundRect = RoundRect(
                left = bodyLeft,
                top = 0f,
                right = bodyRight,
                bottom = h,
                topLeftCornerRadius = CornerRadius(tl),
                topRightCornerRadius = CornerRadius(tr),
                bottomRightCornerRadius = CornerRadius(br),
                bottomLeftCornerRadius = CornerRadius(bl),
            )
            // Compose Foundation's Modifier.border assumes Outline.Rounded spans [0..width, 0..height]
            // (createInsetRoundedRect drops roundRect.left/top and uses width/height as right/bottom,
            // and the uniform-radius branch strokes DrawScope.size). Whenever the bubble body is inset
            // to align with tailed bubbles in the same group, return Outline.Generic so borders use
            // exact path bounds without painting a tailWidth-wide crescent on the opposite edge.
            if (bodyLeft == 0f && bodyRight == w) {
                Outline.Rounded(roundRect)
            } else {
                Outline.Generic(Path().apply { addRoundRect(roundRect) })
            }
        } else {
            val path = Path()
            val tipDrop = min(0.5f * d, h * 0.05f)
            val tipInset = min(0.9f * d, tailW * 0.25f)
            val tailSideTopR = if (isTopNear) nearRad else rad
            val rx = tailW
            val ry = min(10f * d, (h - tailSideTopR - tipDrop).coerceAtLeast(0f))

            if (isSelf) {
                val tl = rad
                val tr = if (isTopNear) nearRad else rad
                val bl = rad

                path.moveTo(w - tipInset, h)
                path.lineTo(bodyLeft + bl, h)
                if (bl > 0f) {
                    path.arcTo(
                        rect = Rect(bodyLeft, h - bl * 2f, bodyLeft + bl * 2f, h),
                        startAngleDegrees = 90f,
                        sweepAngleDegrees = 90f,
                        forceMoveTo = false,
                    )
                }
                path.lineTo(bodyLeft, tl)
                if (tl > 0f) {
                    path.arcTo(
                        rect = Rect(bodyLeft, 0f, bodyLeft + tl * 2f, tl * 2f),
                        startAngleDegrees = 180f,
                        sweepAngleDegrees = 90f,
                        forceMoveTo = false,
                    )
                }
                path.lineTo(bodyRight - tr, 0f)
                if (tr > 0f) {
                    path.arcTo(
                        rect = Rect(bodyRight - tr * 2f, 0f, bodyRight, tr * 2f),
                        startAngleDegrees = 270f,
                        sweepAngleDegrees = 90f,
                        forceMoveTo = false,
                    )
                }
                path.lineTo(bodyRight, h - ry - tipDrop)
                if (ry > 0.5f) {
                    path.arcTo(
                        rect = Rect(bodyRight, h - ry * 2f - tipDrop, bodyRight + rx * 2f, h - tipDrop),
                        startAngleDegrees = 180f,
                        sweepAngleDegrees = -84f,
                        forceMoveTo = false,
                    )
                }
                path.quadraticTo(w, h, w - tipInset, h)
                path.close()
            } else {
                val tl = if (isTopNear) nearRad else rad
                val tr = rad
                val br = rad

                path.moveTo(tipInset, h)
                path.lineTo(bodyRight - br, h)
                if (br > 0f) {
                    path.arcTo(
                        rect = Rect(bodyRight - br * 2f, h - br * 2f, bodyRight, h),
                        startAngleDegrees = 90f,
                        sweepAngleDegrees = -90f,
                        forceMoveTo = false,
                    )
                }
                path.lineTo(bodyRight, tr)
                if (tr > 0f) {
                    path.arcTo(
                        rect = Rect(bodyRight - tr * 2f, 0f, bodyRight, tr * 2f),
                        startAngleDegrees = 0f,
                        sweepAngleDegrees = -90f,
                        forceMoveTo = false,
                    )
                }
                path.lineTo(bodyLeft + tl, 0f)
                if (tl > 0f) {
                    path.arcTo(
                        rect = Rect(bodyLeft, 0f, bodyLeft + tl * 2f, tl * 2f),
                        startAngleDegrees = 270f,
                        sweepAngleDegrees = -90f,
                        forceMoveTo = false,
                    )
                }
                path.lineTo(bodyLeft, h - ry - tipDrop)
                if (ry > 0.5f) {
                    path.arcTo(
                        rect = Rect(bodyLeft - rx * 2f, h - ry * 2f - tipDrop, bodyLeft, h - tipDrop),
                        startAngleDegrees = 0f,
                        sweepAngleDegrees = 84f,
                        forceMoveTo = false,
                    )
                }
                path.quadraticTo(0f, h, tipInset, h)
                path.close()
            }
            Outline.Generic(path)
        }

        cachedOutline = CachedOutline(w, h, d, outline)
        return outline
    }

    companion object {
        private val EMPTY_OUTLINE: Outline = Outline.Rectangle(Rect.Zero)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ChatBubbleShape) return false
        return isSelf == other.isSelf &&
            isTopNear == other.isTopNear &&
            isBottomNear == other.isBottomNear &&
            hasTail == other.hasTail &&
            cornerRadius == other.cornerRadius &&
            nearCornerRadius == other.nearCornerRadius &&
            tailWidth == other.tailWidth
    }

    override fun hashCode(): Int {
        var result = isSelf.hashCode()
        result = 31 * result + isTopNear.hashCode()
        result = 31 * result + isBottomNear.hashCode()
        result = 31 * result + hasTail.hashCode()
        result = 31 * result + cornerRadius.hashCode()
        result = 31 * result + nearCornerRadius.hashCode()
        result = 31 * result + tailWidth.hashCode()
        return result
    }
}

private val ChatPhotoShapeCache: Array<RoundedCornerShape> = Array(8) { bits ->
    val isSelf = (bits and 4) != 0
    val isTopNear = (bits and 2) != 0
    val isBottomNear = (bits and 1) != 0
    val far = 16.dp
    val nearTop = if (isTopNear) CHAT_BUBBLE_NEAR_RADIUS_DP.dp else far
    val nearBottom = if (isBottomNear) CHAT_BUBBLE_NEAR_RADIUS_DP.dp else far
    if (isSelf) {
        RoundedCornerShape(topStart = far, topEnd = nearTop, bottomStart = far, bottomEnd = nearBottom)
    } else {
        RoundedCornerShape(topStart = nearTop, topEnd = far, bottomStart = nearBottom, bottomEnd = far)
    }
}

fun chatPhotoShape(
    isSelf: Boolean,
    isTopNear: Boolean,
    isBottomNear: Boolean,
): RoundedCornerShape {
    val index = (if (isSelf) 4 else 0) or (if (isTopNear) 2 else 0) or (if (isBottomNear) 1 else 0)
    return ChatPhotoShapeCache[index]
}

private val ChatSenderColorsLight = listOf(
    Color(0xFFCC2929),
    Color(0xFFD96B16),
    Color(0xFF7B47D6),
    Color(0xFF288C3B),
    Color(0xFF158A99),
    Color(0xFF2672C7),
    Color(0xFFC7387E),
)

private val ChatSenderColorsDark = listOf(
    Color(0xFFFF8A80),
    Color(0xFFFFB74D),
    Color(0xFFC5A3FF),
    Color(0xFF81C784),
    Color(0xFF64D8E5),
    Color(0xFF7BB8FF),
    Color(0xFFF48FB1),
)

fun chatSenderColorIndex(senderId: Long): Int =
    ((senderId xor (senderId ushr 32)).toInt() and 0x7FFFFFFF) % 7

fun chatSenderNameColor(senderId: Long, isDark: Boolean): Color {
    val index = chatSenderColorIndex(senderId)
    return if (isDark) ChatSenderColorsDark[index] else ChatSenderColorsLight[index]
}
