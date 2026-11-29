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

const val TELEGRAM_BUBBLE_RADIUS_DP = 17f
const val TELEGRAM_BUBBLE_NEAR_RADIUS_DP = 6f
const val TELEGRAM_BUBBLE_TAIL_WIDTH_DP = 6f

@Immutable
data class MessageBubbleGrouping(
    val sameSenderAsPrev: Boolean = false,
    val sameSenderAsNext: Boolean = false,
) {
    val isTopNear: Boolean get() = sameSenderAsPrev
    val isBottomNear: Boolean get() = sameSenderAsNext
    val showTail: Boolean get() = !sameSenderAsNext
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
    val sameSenderAsPrev = prev != null &&
        !showDateHeader &&
        currentIsBubble &&
        isBubble(prev) &&
        ((prev.isSelf && current.isSelf) || (!prev.isSelf && !current.isSelf && prev.senderId == current.senderId))
    val sameSenderAsNext = next != null &&
        !nextShowsDateHeader &&
        currentIsBubble &&
        isBubble(next) &&
        ((next.isSelf && current.isSelf) || (!next.isSelf && !current.isSelf && next.senderId == current.senderId))
    return MessageBubbleGrouping(
        sameSenderAsPrev = sameSenderAsPrev,
        sameSenderAsNext = sameSenderAsNext,
    )
}

@Immutable
class TelegramBubbleShape(
    val isSelf: Boolean,
    val isTopNear: Boolean,
    val isBottomNear: Boolean,
    val hasTail: Boolean = !isBottomNear,
    val cornerRadius: Dp = TELEGRAM_BUBBLE_RADIUS_DP.dp,
    val nearCornerRadius: Dp = TELEGRAM_BUBBLE_NEAR_RADIUS_DP.dp,
    val tailWidth: Dp = TELEGRAM_BUBBLE_TAIL_WIDTH_DP.dp,
) : Shape {

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return Outline.Generic(Path())

        val tailW = with(density) { tailWidth.toPx() }.coerceIn(0f, w * 0.25f)
        val bodyW = (w - tailW).coerceAtLeast(1f)
        val maxR = min(bodyW * 0.5f, h * 0.5f)
        val rad = with(density) { cornerRadius.toPx() }.coerceIn(0f, maxR)
        val nearRad = with(density) { nearCornerRadius.toPx() }.coerceIn(0f, maxR)

        val bodyLeft = if (isSelf) 0f else tailW
        val bodyRight = if (isSelf) w - tailW else w

        val path = Path()
        if (!hasTail || tailW <= 0.5f) {
            val tl = if (!isSelf && isTopNear) nearRad else rad
            val tr = if (isSelf && isTopNear) nearRad else rad
            val br = if (isSelf && isBottomNear) nearRad else rad
            val bl = if (!isSelf && isBottomNear) nearRad else rad
            path.addRoundRect(
                RoundRect(
                    rect = Rect(bodyLeft, 0f, bodyRight, h),
                    topLeft = CornerRadius(tl),
                    topRight = CornerRadius(tr),
                    bottomRight = CornerRadius(br),
                    bottomLeft = CornerRadius(bl),
                ),
            )
            return Outline.Generic(path)
        }

        val tipDrop = min(with(density) { 0.5.dp.toPx() }, h * 0.05f)
        val tipInset = min(with(density) { 0.9.dp.toPx() }, tailW * 0.25f)
        val tailSideTopR = if (isTopNear) nearRad else rad
        val rx = tailW
        val ry = min(with(density) { 10.dp.toPx() }, (h - tailSideTopR - tipDrop).coerceAtLeast(0f))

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

        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TelegramBubbleShape) return false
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

fun telegramPhotoShape(
    isSelf: Boolean,
    isTopNear: Boolean,
    isBottomNear: Boolean,
): RoundedCornerShape {
    val far = 16.dp
    val nearTop = if (isTopNear) TELEGRAM_BUBBLE_NEAR_RADIUS_DP.dp else far
    val nearBottom = if (isBottomNear) TELEGRAM_BUBBLE_NEAR_RADIUS_DP.dp else far
    return if (isSelf) {
        RoundedCornerShape(topStart = far, topEnd = nearTop, bottomStart = far, bottomEnd = nearBottom)
    } else {
        RoundedCornerShape(topStart = nearTop, topEnd = far, bottomStart = nearBottom, bottomEnd = far)
    }
}

private val TelegramSenderColorsLight = listOf(
    Color(0xFFCC2929),
    Color(0xFFD96B16),
    Color(0xFF7B47D6),
    Color(0xFF288C3B),
    Color(0xFF158A99),
    Color(0xFF2672C7),
    Color(0xFFC7387E),
)

private val TelegramSenderColorsDark = listOf(
    Color(0xFFFF8A80),
    Color(0xFFFFB74D),
    Color(0xFFC5A3FF),
    Color(0xFF81C784),
    Color(0xFF64D8E5),
    Color(0xFF7BB8FF),
    Color(0xFFF48FB1),
)

fun telegramSenderColorIndex(senderId: Long): Int =
    ((senderId xor (senderId ushr 32)).toInt() and 0x7FFFFFFF) % 7

fun telegramSenderNameColor(senderId: Long, isDark: Boolean): Color {
    val index = telegramSenderColorIndex(senderId)
    return if (isDark) TelegramSenderColorsDark[index] else TelegramSenderColorsLight[index]
}
