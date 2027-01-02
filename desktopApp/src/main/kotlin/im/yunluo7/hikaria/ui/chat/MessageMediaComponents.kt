// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.chat

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import im.yunluo7.hikaria.ui.components.SafeSelectionContainer
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.graphics.graphicsLayer
import im.yunluo7.hikaria.ui.animation.MessageEnterTransitionController
import im.yunluo7.hikaria.ui.animation.isFreshOutgoingMessage
import im.yunluo7.hikaria.ui.animation.rememberMessageBottomEnterModifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.MediaCacheManager
import im.yunluo7.hikaria.data.VideoPlaybackMode
import im.yunluo7.hikaria.model.ForwardCardInfo
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageButton
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.MessageReaction
import im.yunluo7.hikaria.model.ReplyPreview
import im.yunluo7.hikaria.model.RichCardInfo
import im.yunluo7.hikaria.model.SendStatus
import im.yunluo7.hikaria.model.SenderBadge
import im.yunluo7.hikaria.model.SenderBadgeKind
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.model.resolveSenderBadge
import im.yunluo7.hikaria.platform.DesktopAudioDecoder
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.platform.DesktopVideoPosterManager
import im.yunluo7.hikaria.platform.DesktopVideoPosterResult
import im.yunluo7.hikaria.platform.DesktopVoicePlaybackController
import im.yunluo7.hikaria.protocol.AnimatedEmojiCatalog
import im.yunluo7.hikaria.protocol.AnimatedEmojiLayoutPolicy
import im.yunluo7.hikaria.protocol.DecodedMediaMeta
import im.yunluo7.hikaria.protocol.FormattedSegment
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.protocol.ImageVisualKind
import im.yunluo7.hikaria.protocol.MediaVisualMetaCache
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageMarkdownParser
import im.yunluo7.hikaria.protocol.LocalMentionDisplayLookup
import im.yunluo7.hikaria.protocol.MentionDisplayLookup
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.protocol.OutgoingMediaPolicy
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.protocol.RecallInfoFormatter
import im.yunluo7.hikaria.protocol.ReplyDisplayInfo
import im.yunluo7.hikaria.protocol.ReplyMediaKind
import im.yunluo7.hikaria.protocol.ReplyPreviewFormatter
import im.yunluo7.hikaria.protocol.StandaloneFaceContent
import im.yunluo7.hikaria.protocol.VoiceMetadataCache
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.LiuliContextMenuItem
import im.yunluo7.hikaria.ui.components.MessageBubbleGrouping
import im.yunluo7.hikaria.ui.components.buildGroupMuteMenuItems
import im.yunluo7.hikaria.ui.components.CHAT_BUBBLE_TAIL_WIDTH_DP
import im.yunluo7.hikaria.ui.components.ChatBubbleShape
import im.yunluo7.hikaria.ui.components.ChatBubbleWidthPolicy
import im.yunluo7.hikaria.ui.components.ChatBubbleWidthProfile
import im.yunluo7.hikaria.ui.components.chatBubbleMaxWidth
import im.yunluo7.hikaria.ui.components.computeMessageGrouping
import im.yunluo7.hikaria.ui.components.chatPhotoShape
import im.yunluo7.hikaria.ui.components.chatSenderNameColor
import im.yunluo7.hikaria.ui.liquid.liuliBackdropBlur
import im.yunluo7.hikaria.ui.media.BundledQqFace
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.DesktopMediaDecodeClock
import im.yunluo7.hikaria.ui.media.DEFAULT_STATIC_MAX_DIMENSION_PX
import im.yunluo7.hikaria.ui.media.DesktopAnimatedEmojiView
import im.yunluo7.hikaria.ui.media.DesktopInteractiveAnimatedEmoji
import im.yunluo7.hikaria.ui.media.DesktopSuperEmojiView
import im.yunluo7.hikaria.ui.media.LocalLoadOriginalImagesByDefault
import im.yunluo7.hikaria.ui.media.LocalMediaCache
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.media.chatMediaDisplaySize
import im.yunluo7.hikaria.ui.media.mediaFileIoDispatcher
import im.yunluo7.hikaria.ui.media.quantizeDecodeDimensionPx
import im.yunluo7.hikaria.ui.theme.LocalAnimatedEmojiEnabled
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import im.yunluo7.hikaria.ui.theme.LocalChatFontSizeSp
import im.yunluo7.hikaria.ui.theme.LocalChatMediaPreviewScale
import im.yunluo7.hikaria.ui.theme.LocalChatTextDisplayOptions
import im.yunluo7.hikaria.ui.theme.LocalLiuliFontFamily
import im.yunluo7.hikaria.ai.AiAssistantDisplayStyle
import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.ui.components.AiAssistantBubbleFooter
import im.yunluo7.hikaria.ui.components.AiAssistantBubbleHeader
import im.yunluo7.hikaria.ui.components.LocalAiAssistantMessageBridge
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import im.yunluo7.hikaria.ui.theme.LocalShowMessageSeconds
import im.yunluo7.hikaria.ui.theme.OtherBubbleChoice
import im.yunluo7.hikaria.ui.theme.SelfBubbleChoice
import im.yunluo7.hikaria.ui.theme.SenderNameColorMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ContactsCircle
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.File
import top.yukonga.miuix.kmp.icon.extended.Filter
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Messages
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.RemoveContact
import top.yukonga.miuix.kmp.icon.extended.Reply
import top.yukonga.miuix.kmp.icon.extended.Tune
import top.yukonga.miuix.kmp.icon.extended.Unlock
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.net.URI
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

internal enum class MessageVisualMode {
    FRAMELESS_STICKER,
    FRAMELESS_PHOTO,
    FRAMELESS_VIDEO,
    MEDIA_WITH_CAPTION,
    STANDARD_BUBBLE,
}

@Immutable
internal data class BubbleSenderHeader(
    val name: String,
    val senderId: Long,
    val badge: SenderBadge? = null,
    val isMarkdown: Boolean = false,
)

internal data class InlineTimestampLayoutSpec(
    val width: Int,
    val height: Int,
    val timeY: Int,
    val isInline: Boolean,
)

private val HighlightStickerShape = RoundedCornerShape(14.dp)
private val ReplyCardShape = RoundedCornerShape(12.dp)
private val BubbleReplyShape = RoundedCornerShape(8.dp)
private val ReplyThumbShape = RoundedCornerShape(6.dp)
private val AttachmentCardShape = RoundedCornerShape(12.dp)
private val StickerClipShape = RoundedCornerShape(6.dp)
private val InlinePhotoClipShape = RoundedCornerShape(10.dp)
private val CardThumbShape = RoundedCornerShape(10.dp)
private val CardIconShape = RoundedCornerShape(4.dp)
private val BotButtonShape = RoundedCornerShape(10.dp)
private val FailedRetryShape = RoundedCornerShape(6.dp)

private fun computeChatPhotoDecodeMaxDimPx(
    widthDp: Float,
    heightDp: Float,
    isLongImage: Boolean,
    density: Float,
): Int {
    val baseDp = maxOf(widthDp, heightDp)
    val effectiveDp = if (isLongImage) baseDp * 1.6f else baseDp
    return quantizeDecodeDimensionPx(
        targetDp = effectiveDp,
        density = density,
        minPx = 192,
        maxPx = DEFAULT_STATIC_MAX_DIMENSION_PX,
    )
}

internal fun shouldRenderAsRecalledBubble(message: Message, antiRecallEnabled: Boolean): Boolean =
    RecallInfoFormatter.isRecalledContentVisible(message, antiRecallEnabled)

internal fun computeInlineTimestampLayout(
    textWidth: Int,
    textHeight: Int,
    lineCount: Int,
    lastLineWidth: Int,
    lastLineTop: Int,
    lastLineBottom: Int,
    timeWidth: Int,
    timeHeight: Int,
    maxWidth: Int,
    inlineGapPx: Int,
    wrapGapPx: Int,
    baselineOffsetPx: Int,
): InlineTimestampLayoutSpec {
    if (lineCount <= 0) {
        val width = maxOf(textWidth, timeWidth).coerceAtMost(maxWidth)
        val timeY = textHeight + wrapGapPx
        return InlineTimestampLayoutSpec(
            width = width,
            height = timeY + timeHeight,
            timeY = timeY,
            isInline = false,
        )
    }
    val clampedLastLineW = lastLineWidth.coerceIn(0, textWidth)
    val inlineNeededWidth = clampedLastLineW + inlineGapPx + timeWidth
    return if (inlineNeededWidth <= maxWidth) {
        val width = maxOf(textWidth, inlineNeededWidth).coerceAtMost(maxWidth)
        val rawTimeY = (lastLineBottom - timeHeight + baselineOffsetPx).coerceAtLeast(lastLineTop)
        InlineTimestampLayoutSpec(
            width = width,
            height = maxOf(textHeight, rawTimeY + timeHeight),
            timeY = rawTimeY,
            isInline = true,
        )
    } else {
        val width = maxOf(textWidth, timeWidth).coerceAtMost(maxWidth)
        val timeY = textHeight + wrapGapPx
        InlineTimestampLayoutSpec(
            width = width,
            height = timeY + timeHeight,
            timeY = timeY,
            isInline = false,
        )
    }
}

internal fun computeBubbleStretchedWidth(
    baseWidth: Int,
    replyNaturalWidth: Int,
    minWidth: Int,
    maxWidth: Int,
): Int {
    val safeMax = maxWidth.coerceAtLeast(0)
    val clampedReply = replyNaturalWidth.coerceIn(0, safeMax)
    return maxOf(baseWidth, clampedReply, minWidth).coerceIn(0, safeMax)
}

@Composable
private fun BubbleContentWithInlineTimestamp(
    headerContent: (@Composable () -> Unit)? = null,
    replyContent: (@Composable () -> Unit)? = null,
    attachmentsContent: (@Composable () -> Unit)? = null,
    textContent: @Composable (onTextLayout: (TextLayoutResult) -> Unit) -> Unit,
    timestampContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val layoutRef = remember { arrayOfNulls<TextLayoutResult>(1) }
    val density = LocalDensity.current
    val inlineGapPx = with(density) { 8.dp.roundToPx() }
    val wrapGapPx = with(density) { 2.dp.roundToPx() }
    val baselineOffsetPx = with(density) { 1.dp.roundToPx() }
    val hasHeader = headerContent != null
    val hasReply = replyContent != null
    val hasAttachments = attachmentsContent != null
    val measurePolicy = remember(
        hasHeader,
        hasReply,
        hasAttachments,
        inlineGapPx,
        wrapGapPx,
        baselineOffsetPx,
        layoutRef,
    ) {
        MeasurePolicy { measurables, constraints ->
            var cursor = 0
            val headerMeasurable = if (hasHeader) measurables[cursor++] else null
            val replyMeasurable = if (hasReply) measurables[cursor++] else null
            val attachmentsMeasurable = if (hasAttachments) measurables[cursor++] else null
            val textMeasurable = measurables[cursor++]
            val timeMeasurable = measurables[cursor]

            val looseConstraints = constraints.copy(minWidth = 0, minHeight = 0)
            val headerPlaceable = headerMeasurable?.measure(looseConstraints)
            val attachmentsPlaceable = attachmentsMeasurable?.measure(looseConstraints)
            val textPlaceable = textMeasurable.measure(looseConstraints)
            val timePlaceable = timeMeasurable.measure(looseConstraints)

            val textLayout = layoutRef[0]
            val lineCount = textLayout?.lineCount ?: 1
            val lastLine = (lineCount - 1).coerceAtLeast(0)
            val lastLineWidth = if (textLayout != null && lineCount > 0) {
                ceil(textLayout.getLineRight(lastLine) - textLayout.getLineLeft(lastLine)).toInt()
            } else {
                textPlaceable.width
            }
            val lastLineTop = if (textLayout != null && lineCount > 0) {
                textLayout.getLineTop(lastLine).roundToInt()
            } else {
                0
            }
            val lastLineBottom = if (textLayout != null && lineCount > 0) {
                ceil(textLayout.getLineBottom(lastLine)).toInt()
            } else {
                textPlaceable.height
            }

            val spec = computeInlineTimestampLayout(
                textWidth = textPlaceable.width,
                textHeight = textPlaceable.height,
                lineCount = lineCount,
                lastLineWidth = lastLineWidth,
                lastLineTop = lastLineTop,
                lastLineBottom = lastLineBottom,
                timeWidth = timePlaceable.width,
                timeHeight = timePlaceable.height,
                maxWidth = constraints.maxWidth,
                inlineGapPx = inlineGapPx,
                wrapGapPx = wrapGapPx,
                baselineOffsetPx = baselineOffsetPx,
            )

            val headerW = headerPlaceable?.width ?: 0
            val attachmentsW = attachmentsPlaceable?.width ?: 0
            val replyNaturalW = replyMeasurable?.maxIntrinsicWidth(constraints.maxHeight)
                ?.coerceAtMost(constraints.maxWidth) ?: 0
            val finalWidth = computeBubbleStretchedWidth(
                baseWidth = maxOf(headerW, attachmentsW, spec.width),
                replyNaturalWidth = replyNaturalW,
                minWidth = constraints.minWidth,
                maxWidth = constraints.maxWidth,
            )
            val replyPlaceable = replyMeasurable?.measure(
                constraints.copy(minWidth = finalWidth, maxWidth = finalWidth, minHeight = 0),
            )

            val headerH = headerPlaceable?.height ?: 0
            val replyH = replyPlaceable?.height ?: 0
            val attachmentsH = attachmentsPlaceable?.height ?: 0
            val aboveH = headerH + replyH + attachmentsH
            val finalHeight = (aboveH + spec.height).coerceIn(constraints.minHeight, constraints.maxHeight)
            val timeX = (finalWidth - timePlaceable.width).coerceAtLeast(0)

            layout(finalWidth, finalHeight) {
                var y = 0
                headerPlaceable?.let {
                    it.placeRelative(0, y)
                    y += it.height
                }
                replyPlaceable?.let {
                    it.placeRelative(0, y)
                    y += it.height
                }
                attachmentsPlaceable?.let {
                    it.placeRelative(0, y)
                    y += it.height
                }
                textPlaceable.placeRelative(0, aboveH)
                timePlaceable.placeRelative(timeX, aboveH + spec.timeY)
            }
        }
    }

    Layout(
        content = {
            if (headerContent != null) {
                Column { headerContent() }
            }
            if (replyContent != null) {
                replyContent()
            }
            if (attachmentsContent != null) {
                Column { attachmentsContent() }
            }
            textContent { layoutRef[0] = it }
            timestampContent()
        },
        modifier = modifier,
        measurePolicy = measurePolicy,
    )
}

@Composable
private fun BubbleStackedContentLayout(
    headerContent: (@Composable () -> Unit)?,
    replyContent: (@Composable () -> Unit)?,
    bodyContent: (@Composable () -> Unit)?,
    timestampContent: (@Composable () -> Unit)?,
    buttonsContent: (@Composable () -> Unit)? = null,
    defaultButtonsMaxWidth: Dp = 360.dp,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val timeGapPx = with(density) { 3.dp.roundToPx() }
    val defaultButtonsMaxWidthPx = with(density) { defaultButtonsMaxWidth.roundToPx() }
    val hasHeader = headerContent != null
    val hasReply = replyContent != null
    val hasBody = bodyContent != null
    val hasButtons = buttonsContent != null
    val hasTimestamp = timestampContent != null
    val measurePolicy = remember(
        hasHeader,
        hasReply,
        hasBody,
        hasButtons,
        hasTimestamp,
        timeGapPx,
        defaultButtonsMaxWidthPx,
    ) {
        MeasurePolicy { measurables, constraints ->
            var cursor = 0
            val headerMeasurable = if (hasHeader) measurables[cursor++] else null
            val replyMeasurable = if (hasReply) measurables[cursor++] else null
            val bodyMeasurable = if (hasBody) measurables[cursor++] else null
            val buttonsMeasurable = if (hasButtons) measurables[cursor++] else null
            val timeMeasurable = if (hasTimestamp) measurables[cursor] else null

            val looseConstraints = constraints.copy(minWidth = 0, minHeight = 0)
            val headerPlaceable = headerMeasurable?.measure(looseConstraints)
            val bodyPlaceable = bodyMeasurable?.measure(looseConstraints)
            val timePlaceable = timeMeasurable?.measure(looseConstraints)

            val headerW = headerPlaceable?.width ?: 0
            val bodyW = bodyPlaceable?.width ?: 0
            val timeW = timePlaceable?.width ?: 0
            val replyNaturalW = replyMeasurable?.maxIntrinsicWidth(constraints.maxHeight)
                ?.coerceAtMost(constraints.maxWidth) ?: 0
            val contentWidth = computeBubbleStretchedWidth(
                baseWidth = maxOf(headerW, bodyW, timeW),
                replyNaturalWidth = replyNaturalW,
                minWidth = constraints.minWidth,
                maxWidth = constraints.maxWidth,
            )
            val buttonsPlaceable = buttonsMeasurable?.let { measurable ->
                val buttonsMaxW = maxOf(
                    contentWidth,
                    minOf(constraints.maxWidth, defaultButtonsMaxWidthPx),
                ).coerceIn(constraints.minWidth, constraints.maxWidth)
                val buttonsMinW = contentWidth.coerceIn(0, buttonsMaxW)
                measurable.measure(
                    constraints.copy(minWidth = buttonsMinW, maxWidth = buttonsMaxW, minHeight = 0),
                )
            }
            val finalWidth = maxOf(contentWidth, buttonsPlaceable?.width ?: 0)
                .coerceIn(constraints.minWidth, constraints.maxWidth)
            val replyPlaceable = replyMeasurable?.measure(
                constraints.copy(minWidth = finalWidth, maxWidth = finalWidth, minHeight = 0),
            )

            val headerH = headerPlaceable?.height ?: 0
            val replyH = replyPlaceable?.height ?: 0
            val bodyH = bodyPlaceable?.height ?: 0
            val buttonsH = buttonsPlaceable?.height ?: 0
            val timeSectionH = if (timePlaceable != null) timeGapPx + timePlaceable.height else 0
            val finalHeight = (headerH + replyH + bodyH + buttonsH + timeSectionH)
                .coerceIn(constraints.minHeight, constraints.maxHeight)

            layout(finalWidth, finalHeight) {
                var y = 0
                headerPlaceable?.let {
                    it.placeRelative(0, y)
                    y += it.height
                }
                replyPlaceable?.let {
                    it.placeRelative(0, y)
                    y += it.height
                }
                bodyPlaceable?.let {
                    it.placeRelative(0, y)
                    y += it.height
                }
                buttonsPlaceable?.let {
                    it.placeRelative(0, y)
                    y += it.height
                }
                timePlaceable?.let {
                    val timeX = (finalWidth - it.width).coerceAtLeast(0)
                    it.placeRelative(timeX, y + timeGapPx)
                }
            }
        }
    }

    Layout(
        content = {
            if (headerContent != null) {
                Column { headerContent() }
            }
            if (replyContent != null) {
                replyContent()
            }
            if (bodyContent != null) {
                Column { bodyContent() }
            }
            if (buttonsContent != null) {
                buttonsContent()
            }
            if (timestampContent != null) {
                timestampContent()
            }
        },
        modifier = modifier,
        measurePolicy = measurePolicy,
    )
}

private fun Modifier.dashedOutlineBorder(
    width: Dp,
    color: Color,
    shape: Shape,
    dashLength: Dp = 6.dp,
    gapLength: Dp = 4.dp,
): Modifier = this.drawWithCache {
    val strokePx = width.toPx()
    val dashPx = dashLength.toPx()
    val gapPx = gapLength.toPx()
    val insetSize = Size(
        width = (size.width - strokePx).coerceAtLeast(0f),
        height = (size.height - strokePx).coerceAtLeast(0f),
    )
    val outline = shape.createOutline(insetSize, layoutDirection, this)
    val stroke = Stroke(
        width = strokePx,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashPx, gapPx), 0f),
    )
    onDrawWithContent {
        drawContent()
        translate(left = strokePx / 2f, top = strokePx / 2f) {
            drawOutline(
                outline = outline,
                color = color,
                style = stroke,
            )
        }
    }
}

/**
 * 纯矢量气泡表面与边框绘制器，替代 `Modifier.clip(bubbleShape).background(...).border(..., bubbleShape)`。
 *
 * `ChatBubbleShape` 返回 `Outline.Generic(Path)`，标准 `Modifier.border` 会进入 `drawGenericBorder` 慢路径：
 * 每个气泡都会在 CPU 侧分配全尺寸 `Alpha8` `ImageBitmap`、执行 `PathOperation.Difference` 并上传 GPU 纹理。
 * 本修饰符缓存 `Outline` 并直接执行矢量填充与描边：
 * - [clipContent] = true 时通过外层裁剪 + `2x` 宽度矢量描边实现精确内描边；
 * - [clipContent] = false（纯文本气泡）直接矢量填充 + 细线描边，连非矩形 `clipPath` 抗锯齿蒙版也一并省去。
 */
internal fun Modifier.chatBubbleSurface(
    shape: Shape,
    backgroundColor: Color,
    borderColor: Color?,
    borderWidth: Dp,
    clipContent: Boolean,
): Modifier {
    val drawSurface = drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val hasBorder = borderColor != null && borderColor.alpha > 0f && borderWidth > 0.dp
        val borderPx = if (hasBorder) borderWidth.toPx().coerceAtLeast(1f) else 0f
        val stroke = if (hasBorder) {
            Stroke(width = if (clipContent) borderPx * 2f else borderPx)
        } else {
            null
        }
        onDrawWithContent {
            drawOutline(outline = outline, color = backgroundColor)
            drawContent()
            if (stroke != null && borderColor != null) {
                drawOutline(outline = outline, color = borderColor, style = stroke)
            }
        }
    }
    return if (clipContent) {
        this.clip(shape).then(drawSurface)
    } else {
        this.then(drawSurface)
    }
}

internal fun classifyMessageVisualMode(
    message: Message,
    hasCard: Boolean,
    standaloneFace: StandaloneFaceContent?,
    displayBody: String = MessageFormatter.stripForwardMarkers(RecallInfoFormatter.sanitizePreservedBody(message)),
    useMarkdown: Boolean = message.isMarkdown,
    isEffectiveStickerFn: (Int, MessageFile) -> Boolean = { _, f ->
        MessageVisualClassifier.isEffectiveSticker(f, MediaCacheKey.forMessageFile(message.roomId, message.id, f))
    },
): MessageVisualMode {
    if (message.deleted && !RecallInfoFormatter.hasPreservedContent(message)) {
        return MessageVisualMode.STANDARD_BUBBLE
    }
    val hasSpecialBubbleContent = hasCard || message.buttonRows.isNotEmpty() || useMarkdown
    val allImages = message.files.isNotEmpty() && message.files.all { it.isImage }
    val allVideos = message.files.isNotEmpty() && message.files.all { it.isVideo }
    val allEffectiveStickers = allImages && message.files.indices.all { idx ->
        isEffectiveStickerFn(idx, message.files[idx])
    }
    return when {
        (displayBody.isBlank() && !hasSpecialBubbleContent && allEffectiveStickers) ||
            (standaloneFace != null && !hasSpecialBubbleContent) ->
            MessageVisualMode.FRAMELESS_STICKER
        displayBody.isBlank() && !hasSpecialBubbleContent && allImages ->
            MessageVisualMode.FRAMELESS_PHOTO
        allVideos && !hasSpecialBubbleContent &&
            (displayBody.isBlank() || OutgoingMediaPolicy.isRedundantVideoFileNameContent(displayBody, message.files)) ->
            MessageVisualMode.FRAMELESS_VIDEO
        displayBody.isNotBlank() && !hasSpecialBubbleContent && allImages ->
            MessageVisualMode.MEDIA_WITH_CAPTION
        else -> MessageVisualMode.STANDARD_BUBBLE
    }
}

/**
 * Holds per-row Compose state for decoded image metadata so that `onMediaDecoded`
 * compares against the metadata snapshot this row actually composed with rather than
 * live `MediaVisualMetaCache` entries written concurrently or before `onDecoded`.
 */
internal class RowMediaVisualState(
    private val roomId: Long,
    private val messageId: String,
    files: List<MessageFile>,
) {
    val detectedStickerFlags = mutableStateMapOf<Int, Boolean>()
    val detectedAnimatedFlags = mutableStateMapOf<Int, Boolean>()
    val detectedRatios = mutableStateMapOf<Int, Float>()

    private val fileKeys: List<String> = files.map { MediaCacheKey.forMessageFile(roomId, messageId, it) }
    private val initialCachedMetas: List<DecodedMediaMeta?> = files.mapIndexed { idx, file ->
        MediaVisualMetaCache.get(fileKeys[idx], file.url)
    }

    fun isEffectiveSticker(index: Int, file: MessageFile): Boolean =
        detectedStickerFlags[index]
            ?: when {
                MessageVisualClassifier.isDeclaredSticker(file) -> true
                MessageVisualClassifier.isExplicitQqPhoto(file) -> false
                else -> initialCachedMetas.getOrNull(index)?.isSticker ?: false
            }

    fun effectiveRatio(index: Int, file: MessageFile): Float? =
        detectedRatios[index]
            ?: if ((file.width ?: 0) > 0 && (file.height ?: 0) > 0) {
                file.width!!.toFloat() / file.height!!.toFloat()
            } else {
                initialCachedMetas.getOrNull(index)?.let { m ->
                    if (m.width > 0 && m.height > 0) m.width.toFloat() / m.height.toFloat() else null
                }
            }

    fun effectiveAnimated(index: Int, file: MessageFile): Boolean =
        detectedAnimatedFlags[index]
            ?: initialCachedMetas.getOrNull(index)?.isAnimated
            ?: false

    fun onMediaDecoded(index: Int, file: MessageFile, width: Int, height: Int, animated: Boolean) {
        val cacheKey = fileKeys.getOrNull(index) ?: MediaCacheKey.forMessageFile(roomId, messageId, file)
        val existingMeta = MediaVisualMetaCache.get(cacheKey, file.url)
        if (width > 0 && height > 0) {
            val newRatio = width.toFloat() / height.toFloat()
            val oldRatio = effectiveRatio(index, file)
            if (oldRatio == null || abs(newRatio - oldRatio) > 0.01f) {
                detectedRatios[index] = newRatio
            }
        }
        val resolvedAnimated = animated || effectiveAnimated(index, file) || existingMeta?.isAnimated == true
        if (resolvedAnimated != effectiveAnimated(index, file)) {
            detectedAnimatedFlags[index] = resolvedAnimated
        }
        val kind = MessageVisualClassifier.classifyMessageFile(file, width, height, resolvedAnimated)
        val isSticker = kind == ImageVisualKind.STICKER
        if (isSticker != isEffectiveSticker(index, file)) {
            detectedStickerFlags[index] = isSticker
        }
        if (width > 0 && height > 0 &&
            (existingMeta == null ||
                existingMeta.width != width ||
                existingMeta.height != height ||
                existingMeta.isAnimated != resolvedAnimated ||
                existingMeta.isSticker != isSticker)
        ) {
            MediaVisualMetaCache.put(
                cacheKey = cacheKey,
                url = file.url,
                meta = DecodedMediaMeta(
                    width = width,
                    height = height,
                    isAnimated = resolvedAnimated,
                    isSticker = isSticker,
                ),
            )
        }
    }
}

private val EmptyRowMediaVisualState = RowMediaVisualState(0L, "", emptyList())

/**
 * 聊天消息行渲染所需的不可变配置快照：在 ChatPane 外层通过 derivedStateOf 统一推导一次，
 * 避免每条可见消息行直接订阅完整的 `store.prefsState` / `store.selfAccount` / `store.cacheRevision`。
 */
@Immutable
data class DesktopChatRowRenderPrefs(
    val antiRecallEnabled: Boolean,
    val removeGroupEmotes: Boolean,
    val showSelfAvatarInChat: Boolean,
    val markdownEnabled: Boolean,
    val selfBubbleSurface: Boolean,
    val otherBubbleSurface: Boolean,
    val bubbleClear: Boolean,
    val senderNameColorMode: SenderNameColorMode,
    val selfUin: Long,
    val selfNick: String,
    val cacheRevision: Int,
) {
    companion object {
        fun fromStore(store: AppStore): DesktopChatRowRenderPrefs {
            val prefs = store.prefsState
            val selfAccount = store.selfAccount
            return DesktopChatRowRenderPrefs(
                antiRecallEnabled = prefs.antiRecallEnabled,
                removeGroupEmotes = prefs.removeGroupEmotes,
                showSelfAvatarInChat = prefs.showSelfAvatarInChat,
                markdownEnabled = prefs.markdownEnabled,
                selfBubbleSurface = prefs.colorRoles.selfBubble == SelfBubbleChoice.SURFACE,
                otherBubbleSurface = prefs.colorRoles.otherBubble == OtherBubbleChoice.SURFACE,
                bubbleClear = prefs.glassSettings.bubbleClear,
                senderNameColorMode = prefs.senderNameColorMode,
                selfUin = selfAccount?.uin ?: 0L,
                selfNick = selfAccount?.nick.orEmpty(),
                cacheRevision = store.cacheRevision,
            )
        }
    }
}

/**
 * 非快照坐标容器：仅供右键命中查询读取，不参与组合，彻底消除滚动帧上的快照写入与 onGloballyPositioned 回调风暴。
 */
private class RowLayoutCoordsHolder {
    var rowCoords: LayoutCoordinates? = null
    var bubbleCoords: LayoutCoordinates? = null
    var avatarCoords: LayoutCoordinates? = null
    var selectableTextCoords: LayoutCoordinates? = null
    var fileCardCoordsByIndex: HashMap<Int, LayoutCoordinates>? = null

    fun putFileCardCoords(index: Int, coords: LayoutCoordinates) {
        val map = fileCardCoordsByIndex ?: HashMap<Int, LayoutCoordinates>(2).also { fileCardCoordsByIndex = it }
        map[index] = coords
    }
}

private data class RichSegmentCacheKey(
    val body: String,
    val textOptions: im.yunluo7.hikaria.protocol.ChatTextDisplayOptions,
    val animatedEmojiEnabled: Boolean,
)

private object RichTextSegmentLruCache {
    private const val MAX_ENTRIES = 512
    private val map = object : LinkedHashMap<RichSegmentCacheKey, List<FormattedSegment>>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<RichSegmentCacheKey, List<FormattedSegment>>?): Boolean =
            size > MAX_ENTRIES
    }

    fun getOrCompute(
        displayBody: String,
        textOptions: im.yunluo7.hikaria.protocol.ChatTextDisplayOptions,
        animatedEmojiEnabled: Boolean,
    ): List<FormattedSegment> {
        val key = RichSegmentCacheKey(displayBody, textOptions, animatedEmojiEnabled)
        synchronized(map) {
            map[key]?.let { return it }
        }
        val computed = MessageTextPostProcessor.processRichSegments(
            MessageFormatter.tokenizeRichText(
                content = displayBody,
                tokenizeUnicodeEmoji = animatedEmojiEnabled,
            ),
            textOptions,
        )
        synchronized(map) {
            map[key] = computed
        }
        return computed
    }

    fun trim(aggressive: Boolean) {
        synchronized(map) {
            if (aggressive) {
                map.clear()
            } else {
                val target = MAX_ENTRIES / 4
                val it = map.entries.iterator()
                while (map.size > target && it.hasNext()) {
                    it.next()
                    it.remove()
                }
            }
        }
    }
}

internal fun trimRichTextSegmentCache(aggressive: Boolean = false) {
    RichTextSegmentLruCache.trim(aggressive)
}

internal enum class DesktopAvatarMenuAction {
    VIEW_PROFILE,
    MENTION,
    PRIVATE_CHAT,
    POKE,
    FILTER_BY_SENDER,
    COPY_UIN,
    MANAGE_MEMBER,
    MUTE_SUBMENU,
    UNMUTE,
    KICK,
}

internal fun resolveDesktopAvatarMenuActions(
    isGroup: Boolean,
    isSelf: Boolean,
    isAnonymous: Boolean,
    selectionMode: Boolean,
    avatarId: Long,
    selfUin: Long,
    selfRole: GroupRoleRank,
    targetRole: GroupRoleRank,
    isTargetMuted: Boolean,
    isAiAssistantRoom: Boolean = false,
): List<DesktopAvatarMenuAction> {
    if (selectionMode || isAnonymous || avatarId <= 0L) return emptyList()
    if (isAiAssistantRoom || AiAssistantIds.isAiAssistantRoom(avatarId)) {
        return if (AiAssistantIds.isAiAssistantRoom(avatarId)) {
            listOf(DesktopAvatarMenuAction.VIEW_PROFILE)
        } else {
            listOf(DesktopAvatarMenuAction.VIEW_PROFILE, DesktopAvatarMenuAction.COPY_UIN)
        }
    }
    val effectiveIsSelf = isSelf || (selfUin > 0L && avatarId == selfUin)
    return buildList {
        add(DesktopAvatarMenuAction.VIEW_PROFILE)
        if (isGroup && !effectiveIsSelf) {
            add(DesktopAvatarMenuAction.MENTION)
            add(DesktopAvatarMenuAction.PRIVATE_CHAT)
        }
        add(DesktopAvatarMenuAction.POKE)
        if (isGroup) {
            add(DesktopAvatarMenuAction.FILTER_BY_SENDER)
        }
        add(DesktopAvatarMenuAction.COPY_UIN)
        if (isGroup) {
            if (GroupManagementPolicy.canManageAnyMemberAction(selfRole, selfUin, avatarId, targetRole)) {
                add(DesktopAvatarMenuAction.MANAGE_MEMBER)
            }
            if (GroupManagementPolicy.canMuteMember(selfRole, selfUin, avatarId, targetRole)) {
                add(DesktopAvatarMenuAction.MUTE_SUBMENU)
                if (isTargetMuted) {
                    add(DesktopAvatarMenuAction.UNMUTE)
                }
            }
            if (GroupManagementPolicy.canKickMember(selfRole, selfUin, avatarId, targetRole)) {
                add(DesktopAvatarMenuAction.KICK)
            }
        }
    }
}

internal fun canDoubleClickReplyMessage(
    selectionMode: Boolean,
    message: Message,
    isAiAssistantRoom: Boolean = false,
): Boolean = !selectionMode && !isAiAssistantRoom && !AiAssistantIds.isAiAssistantRoom(message.roomId) && !message.deleted && !message.system

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class, ExperimentalLayoutApi::class)
@Composable
fun DesktopMessageRow(
    store: AppStore,
    message: Message,
    prevMessage: Message?,
    nextMessage: Message?,
    isGroup: Boolean,
    showDateHeader: Boolean,
    nextShowsDateHeader: Boolean,
    highlighted: Boolean,
    selectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onEnterSelection: () -> Unit,
    onJumpToMessage: (String) -> Unit,
    onOpenImageViewer: (urls: List<String>, initialIndex: Int) -> Unit,
    onOpenForward: (ForwardCardInfo) -> Unit,
    onOpenForwardTarget: (Message) -> Unit,
    onOpenUserProfile: (UserProfileTarget) -> Unit,
    onOpenContextMenu: (DesktopMessageMenuAnchor) -> Unit,
    onOpenReactionUsers: ((DesktopReactionUsersAnchor) -> Unit)? = null,
    onDoubleClickReply: (Message) -> Unit = { store.startReply(it) },
    onAutoRenewImage: (Message) -> Unit = {},
    onAutoRenewReplyImage: (Message) -> Unit = {},
    onViewCardSource: (Message) -> Unit = {},
    onHandleActionUrl: (Message, String) -> Unit = { _, url -> DesktopPlatform.openUrlInBrowser(url) },
    onReEditRecalled: (Message) -> Unit = {},
    onPreviewMessageImage: ((Message, MessageFile, Boolean) -> Unit)? = null,
    onOpenVideoViewer: (DesktopVideoViewerTarget) -> Unit = {},
    originalReplyMessage: Message? = null,
    senderMember: GroupMember? = null,
    selfGroupRole: GroupRoleRank = GroupRoleRank.MEMBER,
    onMentionMember: (GroupMember) -> Unit = {},
    onFilterBySender: (Long, String) -> Unit = { _, _ -> },
    onManageGroupMember: (Long, GroupMember) -> Unit = { _, _ -> },
    onCustomMuteMember: (Long, GroupMember) -> Unit = { _, _ -> },
    showPlusOne: Boolean = false,
    onRepeatMessage: ((Message) -> Unit)? = null,
    stableKey: String = message.id,
    transitionController: MessageEnterTransitionController? = null,
    rowPrefs: DesktopChatRowRenderPrefs? = null,
    showRawMarkdown: Boolean = false,
) {
    val liuli = LocalLiuliPalette.current
    val chatColors = LocalChatColors.current
    val effectiveRowPrefs = rowPrefs ?: DesktopChatRowRenderPrefs.fromStore(store)
    val selfUin = effectiveRowPrefs.selfUin
    val selfNick = effectiveRowPrefs.selfNick
    val antiRecallEnabled = effectiveRowPrefs.antiRecallEnabled
    val showAsRecalledBubble = shouldRenderAsRecalledBubble(message, antiRecallEnabled)
    val reEditableOriginal = if (message.system) {
        store.reEditableRecalledMessageFor(message.id)
    } else {
        null
    }
    val reEditableTarget = remember(
        message.id,
        message.system,
        message.deleted,
        message.isSelf,
        message.senderId,
        message.content,
        message.recallInfo,
        selfUin,
        reEditableOriginal,
    ) {
        when {
            reEditableOriginal != null -> reEditableOriginal
            message.deleted && RecallInfoFormatter.canReEditRecalledMessage(message, selfUin) -> message
            else -> null
        }
    }
    val canReEditRecalled = reEditableTarget != null

    if (message.system || (message.deleted && !showAsRecalledBubble)) {
        val pillCoordsRef = remember(message.id) { arrayOfNulls<LayoutCoordinates>(1) }
        val sysSelectionMode by rememberUpdatedState(selectionMode)
        val sysOnOpenContextMenu by rememberUpdatedState(onOpenContextMenu)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (selectionMode) Modifier.clickable(onClick = onToggleSelect) else Modifier)
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectionMode) {
                SelectionCheckCircle(
                    selected = isSelected,
                    onClick = onToggleSelect,
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
            val sysText = if (message.deleted) {
                RecallInfoFormatter.formatRecallNotice(message, selfUin)
            } else {
                MessageFormatter.toPlainPreviewText(message.content, message.code, message.isMarkdown)
                    .ifBlank { message.content }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .onPlaced { pillCoordsRef[0] = it }
                    .onPointerEvent(PointerEventType.Press) { event ->
                        if (event.buttons.isSecondaryPressed && !sysSelectionMode) {
                            event.changes.forEach { it.consume() }
                            val coords = pillCoordsRef[0]?.takeIf { it.isAttached }
                            val boundsInRoot = coords?.boundsInRoot() ?: Rect.Zero
                            val localPos = event.changes.firstOrNull()?.position ?: Offset.Zero
                            val pointerInRoot = coords?.localToRoot(localPos) ?: boundsInRoot.center
                            sysOnOpenContextMenu(
                                DesktopMessageMenuAnchor(
                                    message = message,
                                    messageBoundsInRoot = boundsInRoot,
                                    pointerInRoot = pointerInRoot,
                                ),
                            )
                        }
                    }
                    .clip(CircleShape)
                    .background(liuli.acrylicBase.copy(alpha = if (liuli.hasWallpaper) 0.62f else 0.78f))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text(
                    text = sysText,
                    fontSize = 12.sp,
                    color = liuli.onGlassSecondary,
                )
                if (canReEditRecalled && !selectionMode) {
                    Text(
                        text = "重新编辑",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = liuli.brand,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { reEditableTarget?.let(onReEditRecalled) }
                            .padding(horizontal = 2.dp),
                    )
                }
            }
        }
        return
    }

    val mediaVisualState = if (message.files.isEmpty()) {
        EmptyRowMediaVisualState
    } else {
        remember(message.roomId, message.id, message.files) {
            RowMediaVisualState(message.roomId, message.id, message.files)
        }
    }

    val sanitizedContent = remember(message.id, message.content, message.deleted, message.recallInfo) {
        RecallInfoFormatter.sanitizePreservedBody(message)
    }
    val forwardCard = remember(message.id, sanitizedContent, message.code) {
        MessageFormatter.parseForwardCard(sanitizedContent, message.code)
    }
    val richCard = remember(message.id, sanitizedContent, message.code, forwardCard) {
        if (forwardCard == null) MessageFormatter.parseRichCard(sanitizedContent, message.code) else null
    }
    val displayBody = remember(sanitizedContent, forwardCard) {
        if (forwardCard != null) MessageFormatter.stripForwardMarkers(sanitizedContent) else sanitizedContent
    }
    val resolvedReplyTo = remember(message.replyTo, originalReplyMessage) {
        message.replyTo?.let { ReplyPreviewFormatter.enrich(it, originalReplyMessage) }
    }
    val animatedEmojiEnabled = LocalAnimatedEmojiEnabled.current
    val effectiveTextBody = remember(
        message.id,
        message.hikariaMarkdown,
        message.system,
        message.deleted,
        displayBody,
        showAsRecalledBubble,
    ) {
        MessageMarkdownParser.resolveEffectiveMarkdownBody(
            message = message,
            displayBody = displayBody,
            antiRecallEnabled = showAsRecalledBubble,
        )
    }
    val isMarkdownCandidate = remember(
        message.id,
        message.isMarkdown,
        message.hikariaMarkdown,
        message.system,
        message.deleted,
        message.code,
        message.files,
        displayBody,
        richCard,
        showAsRecalledBubble,
    ) {
        MessageMarkdownParser.canRenderMessageAsMarkdown(
            message = message,
            displayBody = displayBody,
            richCard = richCard,
            antiRecallEnabled = showAsRecalledBubble,
        )
    }
    val useMarkdown = isMarkdownCandidate && effectiveRowPrefs.markdownEnabled && !showRawMarkdown
    val standaloneFace = remember(displayBody, message.files.size, forwardCard, useMarkdown, animatedEmojiEnabled) {
        if (!useMarkdown && message.files.isEmpty() && forwardCard == null) {
            MessageFormatter.parseStandaloneFaceContent(
                displayBody,
                allowUnicodeEmoji = animatedEmojiEnabled,
            )
        } else {
            null
        }
    }
    val visualMode = classifyMessageVisualMode(
        message = message,
        hasCard = forwardCard != null || richCard != null,
        standaloneFace = standaloneFace,
        displayBody = displayBody,
        useMarkdown = useMarkdown,
        isEffectiveStickerFn = mediaVisualState::isEffectiveSticker,
    )

    val isBubbleCheck: (Message) -> Boolean = remember(antiRecallEnabled) {
        { m -> !m.system && (!m.deleted || shouldRenderAsRecalledBubble(m, antiRecallEnabled)) }
    }
    val grouping = remember(prevMessage, message, nextMessage, showDateHeader, nextShowsDateHeader, isBubbleCheck) {
        computeMessageGrouping(
            prev = prevMessage,
            current = message,
            next = nextMessage,
            isBubble = isBubbleCheck,
            showDateHeader = showDateHeader,
            nextShowsDateHeader = nextShowsDateHeader,
        )
    }

    var highlightEverActivated by remember(message.id) { mutableStateOf(highlighted) }
    if (highlighted && !highlightEverActivated) {
        highlightEverActivated = true
    }
    val highlightAlpha = if (highlightEverActivated) {
        remember(message.id) { Animatable(if (highlighted) 1f else 0f) }.also { anim ->
            LaunchedEffect(highlighted) {
                val target = if (highlighted) 1f else 0f
                if (anim.value != target) {
                    anim.animateTo(target)
                }
            }
        }
    } else {
        null
    }
    val highlightBaseColor = liuli.brand.copy(alpha = 0.22f)

    val resolvedSenderName = remember(isGroup, senderMember, message.username, message.senderId) {
        val fallbackName = if (message.hasRealSenderId) message.senderId.toString() else "QQ用户"
        if (isGroup) {
            senderMember?.displayName?.takeIf { it.isNotBlank() }
                ?: message.username.ifBlank { fallbackName }
        } else {
            message.username.ifBlank { fallbackName }
        }
    }
    val hideCustomTitle = effectiveRowPrefs.removeGroupEmotes
    val senderBadge = remember(message.role, message.title, senderMember?.role, senderMember?.title, hideCustomTitle) {
        resolveSenderBadge(
            role = message.role ?: senderMember?.role,
            title = message.title?.takeIf { it.isNotBlank() } ?: senderMember?.title,
            hideCustomTitle = hideCustomTitle,
        )
    }

    val allImageUrls = remember(message.files) {
        if (message.files.isEmpty()) {
            emptyList()
        } else {
            message.files.mapNotNull { if (it.isImage && it.url.isNotBlank()) it.url else null }
        }
    }
    val imageUrlIndexMap = remember(message.files, allImageUrls) {
        if (allImageUrls.isEmpty()) {
            emptyMap()
        } else {
            val map = HashMap<Int, Int>(allImageUrls.size)
            var urlCursor = 0
            message.files.forEachIndexed { idx, file ->
                if (file.isImage && file.url.isNotBlank()) {
                    map[idx] = urlCursor
                    urlCursor++
                }
            }
            map
        }
    }

    val topSpacing = if (grouping.isTopNear) 2.dp else 8.dp
    val showSelfAvatarInChat = effectiveRowPrefs.showSelfAvatarInChat
    val showLeftAvatarSlot = (isGroup || showSelfAvatarInChat) && !message.isSelf
    val showLeftAvatar = showLeftAvatarSlot && !grouping.isBottomNear
    val showRightAvatar = message.isSelf && showSelfAvatarInChat
    val showRightAvatarImage = showRightAvatar && !grouping.isBottomNear
    val showSenderHeader = isGroup && !message.isSelf && !grouping.isTopNear
    val senderHeader = if (showSenderHeader) {
        BubbleSenderHeader(
            name = resolvedSenderName,
            senderId = message.senderVisualId,
            badge = senderBadge,
            isMarkdown = useMarkdown,
        )
    } else {
        null
    }

    val coordsHolder = remember(message.id) { RowLayoutCoordsHolder() }
    val needsTextSelection = !selectionMode &&
        effectiveTextBody.isNotBlank() &&
        (visualMode == MessageVisualMode.STANDARD_BUBBLE || visualMode == MessageVisualMode.MEDIA_WITH_CAPTION)
    val textSelectionState = if (needsTextSelection) {
        remember(message.id, visualMode, useMarkdown) { SelectionState() }
    } else {
        null
    }
    val rowInteractionSource = if (selectionMode) remember { MutableInteractionSource() } else null
    val canDoubleClickReply = canDoubleClickReplyMessage(selectionMode, message)
    val currentMessage by rememberUpdatedState(message)
    val currentOnDoubleClickReply by rememberUpdatedState(onDoubleClickReply)
    val currentSelectionMode by rememberUpdatedState(selectionMode)
    val currentTextSelectionState by rememberUpdatedState(textSelectionState)
    val currentOnOpenContextMenu by rememberUpdatedState(onOpenContextMenu)
    val textHitTolerancePx = with(LocalDensity.current) { 8.dp.toPx() }
    val hasVisibleAvatar = (!message.isSelf && showLeftAvatar) || (showRightAvatar && showRightAvatarImage)
    val canOpenAvatarMenu = !selectionMode && hasVisibleAvatar && message.title != "匿名"
    val currentCanOpenAvatarMenu by rememberUpdatedState(canOpenAvatarMenu)

    fun buildAvatarMenuItems(
        avatarId: Long,
        avatarName: String,
        isSelfAvatar: Boolean,
    ): List<LiuliContextMenuItem> {
        val targetMember = senderMember ?: GroupMember(
            userId = avatarId,
            nickname = avatarName.trim().ifBlank { avatarId.toString() },
            role = message.role ?: "member",
            title = message.title,
        )
        val targetRole = GroupRoleRank.from(senderMember?.role ?: message.role)
        val isTargetMuted = targetMember.isMuted()
        val isAiRoom = AiAssistantIds.isAiAssistantRoom(message.roomId)
        val isAiTargetAvatar = AiAssistantIds.isAiAssistantRoom(avatarId)
        val actions = resolveDesktopAvatarMenuActions(
            isGroup = isGroup,
            isSelf = isSelfAvatar,
            isAnonymous = message.title == "匿名",
            selectionMode = selectionMode,
            avatarId = avatarId,
            selfUin = selfUin,
            selfRole = selfGroupRole,
            targetRole = targetRole,
            isTargetMuted = isTargetMuted,
            isAiAssistantRoom = isAiRoom,
        )
        val hasManageAction = DesktopAvatarMenuAction.MANAGE_MEMBER in actions
        return actions.map { action ->
            when (action) {
                DesktopAvatarMenuAction.VIEW_PROFILE -> LiuliContextMenuItem(
                    label = if (isAiTargetAvatar) "打开助手设置" else "查看资料",
                    icon = MiuixIcons.ContactsCircle,
                ) {
                    onOpenUserProfile(
                        UserProfileTarget(
                            userId = avatarId,
                            nameHint = avatarName,
                            sourceGroupId = if (isGroup) message.roomId else null,
                            roleHint = message.role ?: senderMember?.role,
                            titleHint = message.title?.takeIf { it.isNotBlank() } ?: senderMember?.title,
                        ),
                    )
                }
                DesktopAvatarMenuAction.MENTION -> LiuliContextMenuItem(
                    label = "@TA",
                    icon = MiuixIcons.Reply,
                ) {
                    onMentionMember(targetMember)
                }
                DesktopAvatarMenuAction.PRIVATE_CHAT -> LiuliContextMenuItem(
                    label = "发起私聊",
                    icon = MiuixIcons.Messages,
                ) {
                    store.openPrivateChat(avatarId, avatarName)
                }
                DesktopAvatarMenuAction.POKE -> LiuliContextMenuItem(
                    label = "拍一拍",
                    icon = MiuixIcons.Favorites,
                ) {
                    store.sendPoke(message.roomId, avatarId)
                }
                DesktopAvatarMenuAction.FILTER_BY_SENDER -> LiuliContextMenuItem(
                    label = if (isSelfAvatar) "只看我的发言" else "只看TA的发言",
                    icon = MiuixIcons.Filter,
                ) {
                    onFilterBySender(avatarId, avatarName)
                }
                DesktopAvatarMenuAction.COPY_UIN -> LiuliContextMenuItem(
                    label = "复制 QQ 号",
                    icon = MiuixIcons.Copy,
                ) {
                    if (DesktopPlatform.copyTextToClipboard(avatarId.toString())) {
                        store.emitLocalToast("已复制 QQ 号")
                    }
                }
                DesktopAvatarMenuAction.MANAGE_MEMBER -> LiuliContextMenuItem(
                    label = when {
                        !isSelfAvatar -> "管理群成员…"
                        selfGroupRole == GroupRoleRank.OWNER -> "修改我的群名片/头衔"
                        else -> "修改我的群名片"
                    },
                    icon = MiuixIcons.Tune,
                    dividerBefore = true,
                ) {
                    onManageGroupMember(message.roomId, targetMember)
                }
                DesktopAvatarMenuAction.MUTE_SUBMENU -> buildGroupMuteMenuItems(
                    isMuted = false,
                    dividerBefore = !hasManageAction,
                    onMuteDuration = { sec -> store.banGroupMember(message.roomId, avatarId, sec) },
                    onCustomMute = { onCustomMuteMember(message.roomId, targetMember) },
                    onUnmute = { store.banGroupMember(message.roomId, avatarId, 0) },
                ).first()
                DesktopAvatarMenuAction.UNMUTE -> LiuliContextMenuItem(
                    label = "解除禁言",
                    icon = MiuixIcons.Unlock,
                ) {
                    store.banGroupMember(message.roomId, avatarId, 0)
                }
                DesktopAvatarMenuAction.KICK -> LiuliContextMenuItem(
                    label = "移出群聊…",
                    icon = MiuixIcons.RemoveContact,
                    isDanger = true,
                ) {
                    onManageGroupMember(message.roomId, targetMember)
                }
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onPlaced { coordsHolder.rowCoords = it }
            .then(
                if (highlightAlpha != null) {
                    Modifier.drawBehind {
                        val a = highlightAlpha.value
                        if (a > 0.001f) {
                            val r = 10.dp.toPx()
                            drawRoundRect(
                                color = highlightBaseColor.copy(alpha = highlightBaseColor.alpha * a),
                                cornerRadius = CornerRadius(r, r),
                            )
                        }
                    }
                } else {
                    Modifier
                },
            )
            .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { event ->
                if (event.buttons.isSecondaryPressed) {
                    val change = event.changes.firstOrNull() ?: return@onPointerEvent
                    if (change.isConsumed) return@onPointerEvent
                    val pointerInRoot = coordsHolder.rowCoords?.takeIf { it.isAttached }?.localToRoot(change.position) ?: change.position
                    val hitAvatar = currentCanOpenAvatarMenu &&
                        coordsHolder.avatarCoords?.takeIf { it.isAttached }?.boundsInRoot()?.contains(pointerInRoot) == true
                    if (hitAvatar) return@onPointerEvent
                    val hitAttachmentFile = coordsHolder.fileCardCoordsByIndex?.entries
                        ?.firstOrNull { (_, coords) ->
                            coords.isAttached && coords.boundsInRoot().contains(pointerInRoot)
                        }
                        ?.key
                        ?.let { currentMessage.files.getOrNull(it) }
                    val bubbleBoundsInRoot = coordsHolder.bubbleCoords?.takeIf { it.isAttached }?.boundsInRoot()
                    val hitBubble = bubbleBoundsInRoot?.contains(pointerInRoot) == true
                    // 仅在右键点击到真实消息气泡或附件卡片时弹出消息菜单；空白聊天背景区域不触发
                    if (!hitBubble && hitAttachmentFile == null) {
                        return@onPointerEvent
                    }
                    change.consume()
                    val boundsInRoot = bubbleBoundsInRoot
                        ?: coordsHolder.rowCoords?.takeIf { it.isAttached }?.boundsInRoot()
                        ?: Rect(
                            pointerInRoot,
                            Size.Zero,
                        )
                    val selState = currentTextSelectionState
                    val selectedText = if (!currentSelectionMode && selState != null) {
                        extractSelectedText(selState.selectedTexts.map { it.text })
                    } else {
                        null
                    }
                    val hitSelectableText = selectedText != null && isPointerInSelectableText(
                        pointerInRoot = pointerInRoot,
                        textBoundsInRoot = coordsHolder.selectableTextCoords?.takeIf { it.isAttached }?.boundsInRoot(),
                        bubbleBoundsInRoot = bubbleBoundsInRoot,
                        tolerancePx = textHitTolerancePx,
                    )
                    if (hitAttachmentFile == null && selectedText != null && selState != null && hitSelectableText) {
                        val canSelectAll = !isEntireSelectableTextSelected(
                            selectedText = selectedText,
                            selectableTexts = selState.getSelectableTexts().map { it.text },
                        )
                        currentOnOpenContextMenu(
                            DesktopMessageMenuAnchor(
                                message = currentMessage,
                                messageBoundsInRoot = boundsInRoot,
                                pointerInRoot = pointerInRoot,
                                selectedText = selectedText,
                                canSelectAllText = canSelectAll,
                                onSelectAllText = { selState.selectAll() },
                            ),
                        )
                    } else {
                        if (selectedText != null) {
                            selState?.clear()
                        }
                        currentOnOpenContextMenu(
                            DesktopMessageMenuAnchor(
                                message = currentMessage,
                                messageBoundsInRoot = boundsInRoot,
                                pointerInRoot = pointerInRoot,
                                targetAttachmentFile = hitAttachmentFile,
                            ),
                        )
                    }
                }
            }
            .then(
                when {
                    selectionMode && rowInteractionSource != null -> Modifier.clickable(
                        interactionSource = rowInteractionSource,
                        indication = null,
                        onClick = onToggleSelect,
                    )
                    canDoubleClickReply -> Modifier.pointerInput(message.id, canDoubleClickReply) {
                        detectTapGestures(
                            onDoubleTap = { currentOnDoubleClickReply(currentMessage) },
                        )
                    }
                    else -> Modifier
                },
            )
            .padding(
                top = topSpacing,
                bottom = if (grouping.isBottomNear) 1.dp else 4.dp,
                start = 10.dp,
                end = 10.dp,
            ),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = if (message.isSelf) Arrangement.End else Arrangement.Start,
    ) {
        if (selectionMode) {
            SelectionCheckCircle(
                selected = isSelected,
                onClick = onToggleSelect,
                modifier = Modifier.padding(end = 8.dp, bottom = 6.dp),
            )
        }

        val aiBridgeRow = LocalAiAssistantMessageBridge.current
        val aiMsgRow = aiBridgeRow?.messageById?.invoke(message.id)
        val isAiIncoming = aiBridgeRow != null && aiMsgRow != null && !message.isSelf && !message.system
        val isAiFullscreen = aiBridgeRow?.displayStyle == AiAssistantDisplayStyle.FULLSCREEN
        val isAiFullscreenReply = isAiIncoming && isAiFullscreen
        val isAiFullscreenUser = aiBridgeRow != null && isAiFullscreen && message.isSelf && !message.system
        var aiFooterHeightPx by remember(message.id) { mutableIntStateOf(0) }
        val aiFooterBottomPaddingDp = with(LocalDensity.current) { aiFooterHeightPx.toDp() }

        if (!message.isSelf && showLeftAvatarSlot && !isAiFullscreenReply) {
            if (showLeftAvatar) {
                val realIncomingAvatarId = message.senderId.takeIf { message.hasRealSenderId } ?: message.roomId.takeIf { it > 0L } ?: 0L
                val visualAvatarId = if (realIncomingAvatarId != 0L) realIncomingAvatarId else message.senderVisualId
                val incomingAvatarUrl = message.resolveSenderAvatarUrl(fallbackUserId = realIncomingAvatarId)
                val isAiAvatar = AiAssistantIds.isAiAssistantRoom(realIncomingAvatarId)
                ContextMenuArea(
                    items = {
                        if (isAiAvatar || realIncomingAvatarId <= 0L) {
                            emptyList()
                        } else {
                            buildAvatarMenuItems(
                                avatarId = realIncomingAvatarId,
                                avatarName = resolvedSenderName,
                                isSelfAvatar = false,
                            )
                        }
                    },
                ) {
                    ChatAvatar(
                        id = visualAvatarId,
                        name = resolvedSenderName,
                        isGroup = false,
                        size = 34.dp,
                        avatarUrl = incomingAvatarUrl.ifBlank { null },
                        onClick = {
                            if (selectionMode) {
                                onToggleSelect()
                            } else if (!isAiAvatar && realIncomingAvatarId > 0L && message.title != "匿名") {
                                onOpenUserProfile(
                                    UserProfileTarget(
                                        userId = realIncomingAvatarId,
                                        nameHint = resolvedSenderName,
                                        sourceGroupId = if (isGroup) message.roomId else null,
                                        roleHint = message.role ?: senderMember?.role,
                                        titleHint = message.title?.takeIf { it.isNotBlank() } ?: senderMember?.title,
                                    ),
                                )
                            }
                        },
                        onDoubleClick = if (selectionMode || isAiAvatar || realIncomingAvatarId <= 0L) {
                            null
                        } else {
                            {
                                if (realIncomingAvatarId > 0L) {
                                    store.sendPoke(message.roomId, realIncomingAvatarId)
                                }
                            }
                        },
                        modifier = Modifier
                            .padding(bottom = aiFooterBottomPaddingDp)
                            .onPlaced { coordsHolder.avatarCoords = it },
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(34.dp))
            }
            Spacer(modifier = Modifier.width(4.dp))
        }

        if (showPlusOne && !selectionMode && message.isSelf && onRepeatMessage != null) {
            MessagePlusOneButton(
                onClick = { onRepeatMessage(message) },
                modifier = Modifier.padding(bottom = if (message.reactions.isNotEmpty()) 30.dp else 4.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
        }

        val hasOwnSideAvatar = (!message.isSelf && showLeftAvatarSlot) || showRightAvatar
        val hasOwnSideSelection = selectionMode && !message.isSelf
        val hasOppositeSelection = selectionMode && message.isSelf
        val hasOppositePlusOne = showPlusOne && !selectionMode && onRepeatMessage != null
        val ownSideOccupiedDp = (if (hasOwnSideAvatar) 38f else 0f) +
            (if (hasOwnSideSelection) 28f else 0f)
        val oppositeSideOccupiedDp = (if (hasOppositeSelection) 28f else 0f) +
            (if (hasOppositePlusOne) 34f else 0f)
        val chatFontSizeSp = LocalChatFontSizeSp.current

        val aiBubbleEndSafePaddingDp = when {
            isAiFullscreenReply -> 0.dp
            showSelfAvatarInChat -> 44.dp
            else -> 24.dp
        }

        Column(
            horizontalAlignment = if (message.isSelf) Alignment.End else Alignment.Start,
            modifier = if (isAiIncoming) {
                Modifier
                    .weight(1f, fill = true)
                    .padding(end = aiBubbleEndSafePaddingDp)
            } else {
                Modifier
                    .weight(1f, fill = false)
                    .chatBubbleMaxWidth(
                        profile = ChatBubbleWidthProfile.DESKTOP,
                        rowHorizontalPaddingDp = 10f,
                        ownSideOccupiedDp = ownSideOccupiedDp,
                        oppositeSideOccupiedDp = oppositeSideOccupiedDp,
                        fontSizeSp = chatFontSizeSp,
                    )
            },
        ) {
            if (isAiFullscreenUser) {
                Row(
                    modifier = Modifier.padding(end = 6.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Text(
                        text = resolvedSenderName.ifBlank { "我" },
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (liuli.isDark) Color(0xFFCBD5E1) else Color(0xFF334155),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    ChatAvatar(
                        id = selfUin,
                        name = resolvedSenderName.ifBlank { "我" },
                        isGroup = false,
                        size = 24.dp,
                    )
                }
            }
            val openImageByFileIndex: (Int) -> Unit = { fileIdx ->
                if (selectionMode) {
                    onToggleSelect()
                } else {
                    val tapped = message.files.getOrNull(fileIdx)
                    if (onPreviewMessageImage != null && tapped != null && tapped.isImage && tapped.url.isNotBlank()) {
                        onPreviewMessageImage(message, tapped, mediaVisualState.isEffectiveSticker(fileIdx, tapped))
                    } else if (allImageUrls.isNotEmpty()) {
                        val viewerIdx = (imageUrlIndexMap[fileIdx] ?: 0).coerceIn(0, allImageUrls.lastIndex)
                        onOpenImageViewer(allImageUrls, viewerIdx)
                    }
                }
            }
            val openSenderProfile: () -> Unit = {
                if (selectionMode) {
                    onToggleSelect()
                } else if (message.hasRealSenderId && message.title != "匿名") {
                    onOpenUserProfile(
                        UserProfileTarget(
                            userId = message.senderId,
                            nameHint = resolvedSenderName,
                            sourceGroupId = if (isGroup) message.roomId else null,
                            roleHint = message.role ?: senderMember?.role,
                            titleHint = message.title?.takeIf { it.isNotBlank() } ?: senderMember?.title,
                        ),
                    )
                }
            }

            val isTrackingGeometry = transitionController?.isTracking(stableKey) == true
            val bottomEnterModifier = rememberMessageBottomEnterModifier(
                controller = transitionController,
                stableKey = stableKey,
                eligibleByAge = remember(message.id) {
                    isFreshOutgoingMessage(
                        message.id,
                        message.isSelf,
                        store.pendingCreatedAtMs(message.id) ?: message.time,
                        System.currentTimeMillis(),
                    )
                },
            )
            Box(
                modifier = Modifier
                    .then(if (isAiIncoming) Modifier.fillMaxWidth() else Modifier)
                    .then(bottomEnterModifier)
                    .then(
                        if (isTrackingGeometry) {
                            Modifier.graphicsLayer {
                                alpha = if (transitionController.isBubbleHidden(stableKey)) 0f else 1f
                            }
                        } else {
                            Modifier
                        },
                    )
                    .onPlaced { coordsHolder.bubbleCoords = it }
                    .then(
                        if (isTrackingGeometry) {
                            Modifier.onGloballyPositioned { coords ->
                                coordsHolder.bubbleCoords = coords
                                transitionController.relativeRectOf(coords)?.let {
                                    transitionController.reportTargetBubble(stableKey, it, grouping)
                                }
                            }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                DesktopMessageVisualContent(
                    store = store,
                    rowPrefs = effectiveRowPrefs,
                    message = message,
                    visualMode = visualMode,
                    grouping = grouping,
                    senderHeader = senderHeader,
                    forwardCard = forwardCard,
                    richCard = richCard,
                    displayBody = effectiveTextBody,
                    rawContentBody = displayBody,
                    useMarkdown = useMarkdown,
                    resolvedReplyTo = resolvedReplyTo,
                    standaloneFace = standaloneFace,
                    isHighlighted = highlighted,
                    isRecalled = showAsRecalledBubble,
                    selectionMode = selectionMode,
                    selfUin = selfUin,
                    detectedAnimatedFlags = mediaVisualState.detectedAnimatedFlags,
                    isEffectiveSticker = mediaVisualState::isEffectiveSticker,
                    effectiveRatio = mediaVisualState::effectiveRatio,
                    effectiveAnimated = mediaVisualState::effectiveAnimated,
                    onMediaDecoded = mediaVisualState::onMediaDecoded,
                    onToggleSelect = onToggleSelect,
                    onJumpToMessage = onJumpToMessage,
                    onOpenImageAtIndex = openImageByFileIndex,
                    onOpenImageUrls = onOpenImageViewer,
                    onOpenForward = onOpenForward,
                    onViewCardSource = { onViewCardSource(message) },
                    onHandleActionUrl = { url -> onHandleActionUrl(message, url) },
                    onOpenUserProfile = onOpenUserProfile,
                    onClickSenderHeader = openSenderProfile,
                    onAutoRenewImage = { onAutoRenewImage(message) },
                    onAutoRenewReplyImage = { onAutoRenewReplyImage(message) },
                    onOpenVideoViewer = onOpenVideoViewer,
                    onRetryPending = { store.retryPendingMessage(message.roomId, message.id) },
                    textSelectionState = textSelectionState,
                    onSelectionContainerPositioned = { coordsHolder.selectableTextCoords = it },
                    onFileCardPositioned = { idx, coords -> coordsHolder.putFileCardCoords(idx, coords) },
                    onTextPositioned = if (isTrackingGeometry) {
                        { coords ->
                            transitionController.relativeRectOf(coords)?.let {
                                transitionController.reportTargetText(stableKey, it)
                            }
                        }
                    } else {
                        null
                    },
                    onReplyPositioned = if (isTrackingGeometry) {
                        { coords ->
                            transitionController.relativeRectOf(coords)?.let {
                                transitionController.reportTargetReply(stableKey, it)
                            }
                        }
                    } else {
                        null
                    },
                    onVoicePlayButtonPositioned = if (isTrackingGeometry) {
                        { coords ->
                            transitionController.relativeRectOf(coords)?.let {
                                transitionController.reportTargetVoicePlayCircle(stableKey, it)
                            }
                        }
                    } else {
                        null
                    },
                )
            }

            val belowBubbleStart = if (message.isSelf) 0.dp else CHAT_BUBBLE_TAIL_WIDTH_DP.dp
            val belowBubbleEnd = if (message.isSelf) CHAT_BUBBLE_TAIL_WIDTH_DP.dp else 0.dp

            if (showAsRecalledBubble) {
                val recallBadgeText = remember(message.id, message.recallInfo, message.senderId, selfUin) {
                    RecallInfoFormatter.formatAntiRecallBadge(message, selfUin)
                }
                Row(
                    modifier = Modifier.padding(start = belowBubbleStart, end = belowBubbleEnd, top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(chatColors.mentionAccent.copy(alpha = if (liuli.isDark) 0.16f else 0.11f))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = recallBadgeText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = chatColors.mentionAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (canReEditRecalled) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(liuli.brand.copy(alpha = if (liuli.isDark) 0.18f else 0.12f))
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable { reEditableTarget?.let(onReEditRecalled) }
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "重新编辑",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = liuli.brand,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            if (aiBridgeRow != null && aiMsgRow != null && !selectionMode) {
                AiAssistantBubbleFooter(
                    aiMsg = aiMsgRow,
                    isDark = aiBridgeRow.isDark,
                    onJumpToRef = aiBridgeRow.onJumpToRef,
                    onRegenerate = aiBridgeRow.onRegenerate,
                    onCopyMarkdown = aiBridgeRow.onCopyMarkdown,
                    onDeleteMessage = aiBridgeRow.onDeleteMessage,
                    borderless = isAiFullscreenReply,
                    modifier = Modifier
                        .onSizeChanged { sz ->
                            if (sz.height != aiFooterHeightPx) aiFooterHeightPx = sz.height
                        }
                        .padding(
                            start = if (isAiFullscreenReply) 6.dp else belowBubbleStart,
                            end = if (isAiFullscreenReply) 6.dp else belowBubbleEnd,
                            top = if (isAiFullscreenReply) 6.dp else 5.dp,
                        ),
                )
            } else if (aiFooterHeightPx != 0) {
                aiFooterHeightPx = 0
            }

            if (message.reactions.isNotEmpty()) {
                ReactionBar(
                    roomId = message.roomId,
                    messageId = message.id,
                    reactions = message.reactions,
                    interactive = selectionMode || canShowDesktopMessageReactions(
                        isGroup = isGroup,
                        message = message,
                        canSetMessageReaction = store.canSetMessageReaction,
                    ),
                    onToggle = { r ->
                        if (selectionMode) onToggleSelect() else store.toggleReaction(message.roomId, message.id, r)
                    },
                    onOpenUsers = if (selectionMode) null else onOpenReactionUsers,
                    modifier = Modifier.padding(start = belowBubbleStart, end = belowBubbleEnd, top = 4.dp),
                )
            }
        }

        if (showPlusOne && !selectionMode && !message.isSelf && onRepeatMessage != null) {
            Spacer(modifier = Modifier.width(6.dp))
            MessagePlusOneButton(
                onClick = { onRepeatMessage(message) },
                modifier = Modifier.padding(bottom = if (message.reactions.isNotEmpty()) 30.dp else 4.dp),
            )
        }

        if (showRightAvatar && !isAiFullscreenUser) {
            Spacer(modifier = Modifier.width(4.dp))
            if (showRightAvatarImage) {
                val rightUid = message.senderId.takeIf { it > 0L } ?: selfUin
                val rightName = message.username
                    .takeIf { it.isNotBlank() && it != "我" && it != "You" }
                    ?: selfNick.takeIf { it.isNotBlank() }
                    ?: message.username.ifBlank { "我" }
                ContextMenuArea(
                    items = {
                        buildAvatarMenuItems(
                            avatarId = rightUid,
                            avatarName = rightName,
                            isSelfAvatar = true,
                        )
                    },
                ) {
                    ChatAvatar(
                        id = rightUid,
                        name = rightName,
                        isGroup = false,
                        size = 34.dp,
                        avatarUrl = message.resolveSenderAvatarUrl(fallbackUserId = rightUid).ifBlank { null },
                        onClick = {
                            if (selectionMode) {
                                onToggleSelect()
                            } else if (rightUid > 0L) {
                                onOpenUserProfile(
                                    UserProfileTarget(
                                        userId = rightUid,
                                        nameHint = rightName,
                                        sourceGroupId = if (isGroup) message.roomId else null,
                                        roleHint = message.role ?: senderMember?.role,
                                        titleHint = message.title?.takeIf { it.isNotBlank() } ?: senderMember?.title,
                                    ),
                                )
                            }
                        },
                        onDoubleClick = if (selectionMode || AiAssistantIds.isAiAssistantRoom(message.roomId)) {
                            null
                        } else {
                            {
                                if (rightUid > 0L) {
                                    store.sendPoke(message.roomId, rightUid)
                                }
                            }
                        },
                        modifier = Modifier.onPlaced { coordsHolder.avatarCoords = it },
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(34.dp))
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun MessagePlusOneButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    var hovered by remember { mutableStateOf(false) }
    val bg = if (hovered) {
        liuli.brand.copy(alpha = 0.22f).compositeOver(liuli.acrylicElevated.copy(alpha = 0.88f))
    } else {
        liuli.acrylicElevated.copy(alpha = if (liuli.hasWallpaper) 0.72f else 0.82f)
    }
    val borderColor = if (hovered) liuli.brand.copy(alpha = 0.55f) else liuli.hairline
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 28.dp, minHeight = 28.dp)
            .clip(CircleShape)
            .background(bg)
            .border(0.75.dp, borderColor, CircleShape)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "+1",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (hovered) liuli.brand else liuli.onGlass,
            maxLines = 1,
        )
    }
}

@Composable
private fun SelectionCheckCircle(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    Box(
        modifier = modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(if (selected) liuli.brand else Color.Transparent)
            .border(1.5.dp, if (selected) liuli.brand else liuli.onGlassSecondary, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                imageVector = MiuixIcons.Ok,
                contentDescription = "已选",
                tint = liuli.onBrand,
                modifier = Modifier.size(13.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopMessageVisualContent(
    store: AppStore,
    rowPrefs: DesktopChatRowRenderPrefs,
    message: Message,
    visualMode: MessageVisualMode,
    grouping: MessageBubbleGrouping,
    senderHeader: BubbleSenderHeader?,
    forwardCard: ForwardCardInfo?,
    richCard: RichCardInfo?,
    displayBody: String,
    rawContentBody: String = displayBody,
    useMarkdown: Boolean,
    resolvedReplyTo: ReplyPreview?,
    standaloneFace: StandaloneFaceContent?,
    isHighlighted: Boolean,
    isRecalled: Boolean,
    selectionMode: Boolean,
    selfUin: Long,
    detectedAnimatedFlags: Map<Int, Boolean>,
    isEffectiveSticker: (Int, MessageFile) -> Boolean,
    effectiveRatio: (Int, MessageFile) -> Float?,
    effectiveAnimated: (Int, MessageFile) -> Boolean,
    onMediaDecoded: (Int, MessageFile, Int, Int, Boolean) -> Unit,
    onToggleSelect: () -> Unit,
    onJumpToMessage: (String) -> Unit,
    onOpenImageAtIndex: (Int) -> Unit,
    onOpenImageUrls: (List<String>, Int) -> Unit,
    onOpenForward: (ForwardCardInfo) -> Unit,
    onViewCardSource: () -> Unit,
    onHandleActionUrl: (String) -> Unit,
    onOpenUserProfile: (UserProfileTarget) -> Unit,
    onClickSenderHeader: () -> Unit,
    onAutoRenewImage: () -> Unit,
    onAutoRenewReplyImage: () -> Unit,
    onOpenVideoViewer: (DesktopVideoViewerTarget) -> Unit = {},
    onRetryPending: () -> Unit,
    textSelectionState: SelectionState? = null,
    onSelectionContainerPositioned: ((LayoutCoordinates) -> Unit)? = null,
    onFileCardPositioned: ((Int, LayoutCoordinates) -> Unit)? = null,
    onTextPositioned: ((LayoutCoordinates) -> Unit)? = null,
    onReplyPositioned: ((LayoutCoordinates) -> Unit)? = null,
    onVoicePlayButtonPositioned: ((LayoutCoordinates) -> Unit)? = null,
) {
    val liuli = LocalLiuliPalette.current
    val chatColors = LocalChatColors.current
    val bubbleShape = remember(message.isSelf, grouping) {
        ChatBubbleShape(
            isSelf = message.isSelf,
            isTopNear = grouping.isTopNear,
            isBottomNear = grouping.isBottomNear,
            hasTail = grouping.showTail,
        )
    }
    val tailInsetStart = if (message.isSelf) 0.dp else CHAT_BUBBLE_TAIL_WIDTH_DP.dp
    val tailInsetEnd = if (message.isSelf) CHAT_BUBBLE_TAIL_WIDTH_DP.dp else 0.dp
    val bubbleBg = if (message.isSelf) liuli.selfBubble else liuli.otherBubble
    val effectiveBubbleBg = if (isRecalled) {
        bubbleBg.copy(alpha = (bubbleBg.alpha * if (liuli.isDark) 0.78f else 0.86f).coerceIn(0.20f, 1f))
    } else {
        bubbleBg
    }
    val bubbleFg = if (message.isSelf) liuli.onSelfBubble else liuli.onOtherBubble
    val isSending = message.isSelf && message.sendStatus == SendStatus.SENDING
    val linkColor = if (message.isSelf) liuli.selfBubbleLink else liuli.otherBubbleLink
    val recallBorderColor = chatColors.mentionAccent.copy(alpha = if (liuli.isDark) 0.78f else 0.72f)
    val isSurfaceBubble = (!message.isSelf && rowPrefs.otherBubbleSurface) ||
        (message.isSelf && rowPrefs.selfBubbleSurface) ||
        rowPrefs.bubbleClear
    val subtleHairlineColor = when {
        isHighlighted || isRecalled -> null
        isSurfaceBubble -> liuli.hairline
        !liuli.isDark -> Color.Black.copy(alpha = 0.06f)
        else -> null
    }
    val senderNameColorMode = rowPrefs.senderNameColorMode
    val cacheRevision = rowPrefs.cacheRevision
    val mediaPreviewScale = LocalChatMediaPreviewScale.current
    val bubbleSelectionColors = remember(message.isSelf, isSurfaceBubble, bubbleFg, liuli.brand) {
        val accent = if (message.isSelf && !isSurfaceBubble) bubbleFg else liuli.brand
        TextSelectionColors(
            handleColor = accent,
            backgroundColor = accent.copy(alpha = 0.30f),
        )
    }

    when (visualMode) {
        MessageVisualMode.FRAMELESS_STICKER -> {
            Column(
                modifier = Modifier.padding(start = tailInsetStart, end = tailInsetEnd),
                horizontalAlignment = if (message.isSelf) Alignment.End else Alignment.Start,
            ) {
                senderHeader?.let { header ->
                    FramelessSenderHeader(
                        header = header,
                        senderNameColorMode = senderNameColorMode,
                        onClickName = onClickSenderHeader,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
                resolvedReplyTo?.let { reply ->
                    StandaloneReplyCard(
                        roomId = message.roomId,
                        reply = reply,
                        isSelf = message.isSelf,
                        cacheRevision = cacheRevision,
                        onAutoRenewReplyImage = onAutoRenewReplyImage,
                        onClick = { if (selectionMode) onToggleSelect() else onJumpToMessage(reply.messageId) },
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }

                Box(
                    modifier = Modifier.then(
                        when {
                            isHighlighted -> Modifier
                                .clip(HighlightStickerShape)
                                .border(2.dp, liuli.brand, HighlightStickerShape)
                                .padding(2.dp)
                            isRecalled -> Modifier
                                .dashedOutlineBorder(1.5.dp, recallBorderColor, HighlightStickerShape)
                                .padding(4.dp)
                            else -> Modifier
                        },
                    ),
                ) {
                    when (standaloneFace) {
                        is StandaloneFaceContent.SuperEmoji -> {
                            val canDragSuper = !selectionMode && !message.deleted
                            DesktopSuperEmojiView(
                                faceId = standaloneFace.faceId,
                                resultId = standaloneFace.resultId,
                                label = standaloneFace.label,
                                replayEnabled = !selectionMode,
                                modifier = Modifier
                                    .size(132.dp)
                                    .desktopInAppDraggable(
                                        enabled = canDragSuper,
                                        key = "${message.id}_super_${standaloneFace.faceId}",
                                    ) {
                                        val token = QqFaceCatalog.buildSuperEmojiMessage(standaloneFace.faceId)
                                            ?: displayBody.trim()
                                        DesktopDragPayload.FaceToken(
                                            token = token,
                                            faceIds = listOf(standaloneFace.faceId),
                                            displayLabel = standaloneFace.label,
                                        )
                                    },
                            )
                        }

                        is StandaloneFaceContent.Faces -> {
                            val faceSize = if (standaloneFace.faces.size == 1) 88.dp else 48.dp
                            val canDragFaces = !selectionMode && !message.deleted
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                standaloneFace.faces.forEachIndexed { fIdx, face ->
                                    val singleFaceDrag = Modifier.desktopInAppDraggable(
                                        enabled = canDragFaces,
                                        key = "${message.id}_face_${fIdx}_${face.id}",
                                    ) {
                                        DesktopDragPayload.FaceToken(
                                            token = "[Face: ${face.id}]",
                                            faceIds = listOf(face.id),
                                            displayLabel = face.label,
                                        )
                                    }
                                    if (face.id in QqFaceCatalog.availableAssetIds) {
                                        BundledQqFace(
                                            faceId = face.id,
                                            contentDescription = face.label,
                                            animated = true,
                                            targetSizeDp = faceSize,
                                            modifier = Modifier
                                                .size(faceSize)
                                                .then(singleFaceDrag),
                                        )
                                    } else {
                                        Text(
                                            text = "[${face.label}]",
                                            fontSize = 18.sp,
                                            color = liuli.onGlass,
                                            modifier = singleFaceDrag,
                                        )
                                    }
                                }
                            }
                        }

                        is StandaloneFaceContent.UnicodeEmojis -> {
                            val items = standaloneFace.items
                            val canDragEmoji = !selectionMode && !message.deleted
                            val isSingleAnimated = items.size == 1 && items[0].codepoint != null
                            val sizeDp = AnimatedEmojiLayoutPolicy.standaloneEmojiSizeDp(
                                count = items.size,
                                isSingleAnimated = isSingleAnimated,
                            ).dp
                            if (items.size == 1) {
                                val item = items[0]
                                val cp = item.codepoint
                                val singleEmojiDrag = Modifier.desktopInAppDraggable(
                                    enabled = canDragEmoji,
                                    key = "${message.id}_uemoji_0_${item.emoji}",
                                ) {
                                    DesktopDragPayload.Text(
                                        text = item.emoji,
                                        labelOverride = item.emoji,
                                    )
                                }
                                if (cp != null) {
                                    DesktopInteractiveAnimatedEmoji(
                                        codepoint = cp,
                                        fallbackEmoji = item.emoji,
                                        sizeDp = sizeDp,
                                        interactive = !selectionMode,
                                        modifier = singleEmojiDrag,
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(sizeDp)
                                            .then(singleEmojiDrag),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(text = item.emoji, fontSize = 52.sp, color = liuli.onGlass)
                                    }
                                }
                            } else {
                                FlowRow(
                                    modifier = Modifier.widthIn(max = 320.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    items.forEachIndexed { uIdx, item ->
                                        val cp = item.codepoint
                                        val itemEmojiDrag = Modifier.desktopInAppDraggable(
                                            enabled = canDragEmoji,
                                            key = "${message.id}_uemoji_${uIdx}_${item.emoji}",
                                        ) {
                                            DesktopDragPayload.Text(
                                                text = item.emoji,
                                                labelOverride = item.emoji,
                                            )
                                        }
                                        if (cp != null) {
                                            DesktopInteractiveAnimatedEmoji(
                                                codepoint = cp,
                                                fallbackEmoji = item.emoji,
                                                sizeDp = sizeDp,
                                                interactive = !selectionMode,
                                                modifier = itemEmojiDrag,
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(sizeDp)
                                                    .then(itemEmojiDrag),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = item.emoji,
                                                    fontSize = (sizeDp.value * 0.80f).sp,
                                                    color = liuli.onGlass,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        null -> {
                            val maxStickerDim = if (message.files.size == 1) 148f else 112f
                            val canDragMedia = !selectionMode && !message.deleted
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                message.files.forEachIndexed { idx, file ->
                                    DesktopChatStickerItem(
                                        roomId = message.roomId,
                                        messageId = message.id,
                                        cacheRevision = cacheRevision,
                                        file = file,
                                        ratio = effectiveRatio(idx, file),
                                        maxDimDp = maxStickerDim,
                                        isSending = isSending,
                                        dragEnabled = canDragMedia,
                                        onDecoded = { w, h, anim -> onMediaDecoded(idx, file, w, h, anim) },
                                        onClick = { onOpenImageAtIndex(idx) },
                                        onErrorRetry = onAutoRenewImage,
                                    )
                                }
                            }
                        }
                    }

                    val timestampInset = if (standaloneFace == null) 6.dp else 4.dp
                    MediaTimestampPill(
                        message = message,
                        containerAlpha = 0.50f,
                        showSendingSpinner = standaloneFace != null,
                        onRetryPending = onRetryPending,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = timestampInset, bottom = timestampInset),
                    )
                }
            }
        }

        MessageVisualMode.FRAMELESS_PHOTO -> {
            Column(
                modifier = Modifier.padding(start = tailInsetStart, end = tailInsetEnd),
                horizontalAlignment = if (message.isSelf) Alignment.End else Alignment.Start,
            ) {
                senderHeader?.let { header ->
                    FramelessSenderHeader(
                        header = header,
                        senderNameColorMode = senderNameColorMode,
                        onClickName = onClickSenderHeader,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
                resolvedReplyTo?.let { reply ->
                    StandaloneReplyCard(
                        roomId = message.roomId,
                        reply = reply,
                        isSelf = message.isSelf,
                        cacheRevision = cacheRevision,
                        onAutoRenewReplyImage = onAutoRenewReplyImage,
                        onClick = { if (selectionMode) onToggleSelect() else onJumpToMessage(reply.messageId) },
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }

                val mediaShape = remember(message.isSelf, grouping) {
                    chatPhotoShape(
                        isSelf = message.isSelf,
                        isTopNear = grouping.isTopNear,
                        isBottomNear = grouping.isBottomNear,
                    )
                }

                Box(
                    modifier = Modifier
                        .then(
                            if (!isHighlighted && isRecalled) {
                                Modifier.dashedOutlineBorder(1.5.dp, recallBorderColor, mediaShape)
                            } else {
                                Modifier
                            },
                        )
                        .clip(mediaShape)
                        .then(
                            when {
                                isHighlighted -> Modifier.border(2.dp, liuli.brand, mediaShape)
                                !isRecalled -> Modifier.border(0.5.dp, liuli.hairline, mediaShape)
                                else -> Modifier
                            },
                        ),
                ) {
                    val canDragMedia = !selectionMode && !message.deleted
                    if (message.files.size == 1) {
                        val file = message.files[0]
                        val ratio = effectiveRatio(0, file)
                        val displaySize = remember(ratio, mediaPreviewScale) {
                            MessageVisualClassifier.computePhotoDisplaySize(
                                ratio,
                                previewScale = mediaPreviewScale,
                            )
                        }
                        val photoMaxDimPx = computeChatPhotoDecodeMaxDimPx(
                            widthDp = displaySize.widthDp,
                            heightDp = displaySize.heightDp,
                            isLongImage = displaySize.isLongImage,
                            density = LocalDensity.current.density,
                        )
                        DesktopChatPhotoTile(
                            roomId = message.roomId,
                            messageId = message.id,
                            cacheRevision = cacheRevision,
                            file = file,
                            isLongImage = displaySize.isLongImage,
                            isAnimated = effectiveAnimated(0, file),
                            maxDimensionPx = photoMaxDimPx,
                            isSending = isSending,
                            dragEnabled = canDragMedia,
                            onDecoded = { w, h, anim -> onMediaDecoded(0, file, w, h, anim) },
                            onClick = { onOpenImageAtIndex(0) },
                            onErrorRetry = onAutoRenewImage,
                            modifier = Modifier.chatMediaDisplaySize(displaySize.widthDp, displaySize.heightDp),
                        )
                    } else {
                        PhotoAlbumGrid(
                            roomId = message.roomId,
                            messageId = message.id,
                            files = message.files,
                            cacheRevision = cacheRevision,
                            animatedFlags = detectedAnimatedFlags,
                            isSending = isSending,
                            dragEnabled = canDragMedia,
                            onDecoded = { idx, f, w, h, anim -> onMediaDecoded(idx, f, w, h, anim) },
                            onClickFile = { idx, _ -> onOpenImageAtIndex(idx) },
                            onErrorRetry = onAutoRenewImage,
                        )
                    }

                    MediaTimestampPill(
                        message = message,
                        containerAlpha = 0.50f,
                        showSendingSpinner = false,
                        onRetryPending = onRetryPending,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 6.dp, bottom = 6.dp),
                    )
                }
            }
        }

        MessageVisualMode.FRAMELESS_VIDEO -> {
            Column(
                modifier = Modifier.padding(start = tailInsetStart, end = tailInsetEnd),
                horizontalAlignment = if (message.isSelf) Alignment.End else Alignment.Start,
            ) {
                senderHeader?.let { header ->
                    FramelessSenderHeader(
                        header = header,
                        senderNameColorMode = senderNameColorMode,
                        onClickName = onClickSenderHeader,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
                resolvedReplyTo?.let { reply ->
                    StandaloneReplyCard(
                        roomId = message.roomId,
                        reply = reply,
                        isSelf = message.isSelf,
                        cacheRevision = cacheRevision,
                        onAutoRenewReplyImage = onAutoRenewReplyImage,
                        onClick = { if (selectionMode) onToggleSelect() else onJumpToMessage(reply.messageId) },
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }

                val mediaShape = remember(message.isSelf, grouping) {
                    chatPhotoShape(
                        isSelf = message.isSelf,
                        isTopNear = grouping.isTopNear,
                        isBottomNear = grouping.isBottomNear,
                    )
                }

                Box(
                    modifier = Modifier
                        .then(
                            if (!isHighlighted && isRecalled) {
                                Modifier.dashedOutlineBorder(1.5.dp, recallBorderColor, mediaShape)
                            } else {
                                Modifier
                            },
                        )
                        .clip(mediaShape)
                        .then(
                            when {
                                isHighlighted -> Modifier.border(2.dp, liuli.brand, mediaShape)
                                !isRecalled -> Modifier.border(0.5.dp, liuli.hairline, mediaShape)
                                else -> Modifier
                            },
                        ),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        message.files.forEach { file ->
                            DesktopChatVideoTile(
                                message = message,
                                file = file,
                                store = store,
                                selectionMode = selectionMode,
                                onToggleSelect = onToggleSelect,
                                onOpenVideoViewer = onOpenVideoViewer,
                            )
                        }
                    }

                    MediaTimestampPill(
                        message = message,
                        containerAlpha = 0.50f,
                        showSendingSpinner = false,
                        onRetryPending = onRetryPending,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 6.dp, bottom = 6.dp),
                    )
                }
            }
        }

        MessageVisualMode.MEDIA_WITH_CAPTION -> {
            val canDragMedia = !selectionMode && !message.deleted
            val captionBorderColor = when {
                isHighlighted -> liuli.brand
                subtleHairlineColor != null -> subtleHairlineColor
                else -> null
            }
            val captionBorderWidth = if (isHighlighted) 1.5.dp else 0.6.dp
            Box(
                modifier = Modifier
                    .then(
                        if (isRecalled && !isHighlighted) {
                            Modifier.dashedOutlineBorder(1.5.dp, recallBorderColor, bubbleShape)
                        } else {
                            Modifier
                        },
                    )
                    .liuliBackdropBlur(shape = bubbleShape, enabled = liuli.bubbleClear)
                    .chatBubbleSurface(
                        shape = bubbleShape,
                        backgroundColor = effectiveBubbleBg,
                        borderColor = captionBorderColor,
                        borderWidth = captionBorderWidth,
                        clipContent = true,
                    ),
            ) {
                val hasHeader = senderHeader != null
                val hasReply = resolvedReplyTo != null
                val hasSticker = message.files.indices.any { idx -> isEffectiveSticker(idx, message.files[idx]) }
                val minMediaCaptionWidthPx = with(LocalDensity.current) {
                    ChatBubbleWidthPolicy.MEDIA_CAPTION_MIN_WIDTH_DP.dp.roundToPx()
                }
                val mediaCaptionMeasurePolicy = remember(hasHeader, hasReply, hasSticker, minMediaCaptionWidthPx) {
                    MeasurePolicy { measurables, constraints ->
                        var cursor = 0
                        val headerMeasurable = if (hasHeader) measurables[cursor++] else null
                        val replyMeasurable = if (hasReply) measurables[cursor++] else null
                        val mediaMeasurable = measurables[cursor++]
                        val captionMeasurable = measurables[cursor]

                        val looseConstraints = constraints.copy(minWidth = 0, minHeight = 0)
                        val mediaPlaceable = mediaMeasurable.measure(looseConstraints)
                        val mediaW = mediaPlaceable.width
                        val mediaBubbleMaxW = ChatBubbleWidthPolicy.computeMediaCaptionMaxWidthPx(
                            mediaWidthPx = mediaW,
                            maxBubbleContentWidthPx = constraints.maxWidth,
                            minCaptionWidthPx = minMediaCaptionWidthPx,
                            allowExpandBeyondMedia = hasSticker,
                        )
                        val mediaBoundConstraints = constraints.copy(
                            minWidth = 0,
                            maxWidth = mediaBubbleMaxW,
                            minHeight = 0,
                        )
                        val headerPlaceable = headerMeasurable?.measure(mediaBoundConstraints)
                        val headerW = headerPlaceable?.width ?: 0
                        val replyNaturalW = replyMeasurable?.maxIntrinsicWidth(constraints.maxHeight)
                            ?.coerceAtMost(mediaBubbleMaxW) ?: 0
                        val captionMinWidth = maxOf(headerW, replyNaturalW, mediaW).coerceIn(0, mediaBubbleMaxW)
                        val captionPlaceable = captionMeasurable.measure(
                            constraints.copy(minWidth = captionMinWidth, maxWidth = mediaBubbleMaxW, minHeight = 0),
                        )
                        val totalWidth = computeBubbleStretchedWidth(
                            baseWidth = maxOf(headerW, mediaW, captionPlaceable.width),
                            replyNaturalWidth = replyNaturalW,
                            minWidth = constraints.minWidth.coerceAtMost(mediaBubbleMaxW),
                            maxWidth = mediaBubbleMaxW,
                        )
                        val replyPlaceable = replyMeasurable?.measure(
                            constraints.copy(minWidth = totalWidth, maxWidth = totalWidth, minHeight = 0),
                        )
                        val headerH = headerPlaceable?.height ?: 0
                        val replyH = replyPlaceable?.height ?: 0
                        val totalHeight = (headerH + replyH + mediaPlaceable.height + captionPlaceable.height)
                            .coerceIn(constraints.minHeight, constraints.maxHeight)
                        layout(totalWidth, totalHeight) {
                            var y = 0
                            headerPlaceable?.let {
                                it.placeRelative(0, y)
                                y += it.height
                            }
                            replyPlaceable?.let {
                                it.placeRelative(0, y)
                                y += it.height
                            }
                            val mediaX = if (!hasSticker && totalWidth > mediaW) (totalWidth - mediaW) / 2 else 0
                            mediaPlaceable.placeRelative(mediaX, y)
                            y += mediaPlaceable.height
                            captionPlaceable.placeRelative(0, y)
                        }
                    }
                }
                Layout(
                    modifier = Modifier.padding(start = tailInsetStart, end = tailInsetEnd),
                    measurePolicy = mediaCaptionMeasurePolicy,
                    content = {
                        if (senderHeader != null) {
                            InlineBubbleSenderHeader(
                                header = senderHeader,
                                isDarkBubble = liuli.isDark,
                                senderNameColorMode = senderNameColorMode,
                                onClickName = onClickSenderHeader,
                                modifier = Modifier.padding(start = 11.dp, end = 11.dp, top = 7.dp, bottom = 5.dp),
                            )
                        }
                        if (resolvedReplyTo != null) {
                            Box(modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 4.dp)) {
                                BubbleReplyBlock(
                                    roomId = message.roomId,
                                    reply = resolvedReplyTo,
                                    bubbleFg = bubbleFg,
                                    cacheRevision = cacheRevision,
                                    onAutoRenewReplyImage = onAutoRenewReplyImage,
                                    onClick = { if (selectionMode) onToggleSelect() else onJumpToMessage(resolvedReplyTo.messageId) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        Column {
                            if (hasSticker) {
                                Column(
                                    modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    message.files.forEachIndexed { idx, file ->
                                        val isSticker = isEffectiveSticker(idx, file)
                                        val ratio = effectiveRatio(idx, file)
                                        if (isSticker) {
                                            DesktopChatStickerItem(
                                                roomId = message.roomId,
                                                messageId = message.id,
                                                cacheRevision = cacheRevision,
                                                file = file,
                                                ratio = ratio,
                                                maxDimDp = 136f,
                                                isSending = isSending,
                                                dragEnabled = canDragMedia,
                                                onDecoded = { w, h, anim -> onMediaDecoded(idx, file, w, h, anim) },
                                                onClick = { onOpenImageAtIndex(idx) },
                                                onErrorRetry = onAutoRenewImage,
                                            )
                                        } else {
                                            val displaySize = remember(ratio, mediaPreviewScale) {
                                                MessageVisualClassifier.computePhotoDisplaySize(
                                                    ratio,
                                                    maxWidthDp = 240f,
                                                    maxHeightDp = 260f,
                                                    previewScale = mediaPreviewScale,
                                                )
                                            }
                                            val photoMaxDimPx = computeChatPhotoDecodeMaxDimPx(
                                                widthDp = displaySize.widthDp,
                                                heightDp = displaySize.heightDp,
                                                isLongImage = displaySize.isLongImage,
                                                density = LocalDensity.current.density,
                                            )
                                            DesktopChatPhotoTile(
                                                roomId = message.roomId,
                                                messageId = message.id,
                                                cacheRevision = cacheRevision,
                                                file = file,
                                                isLongImage = displaySize.isLongImage,
                                                isAnimated = effectiveAnimated(idx, file),
                                                maxDimensionPx = photoMaxDimPx,
                                                isSending = isSending,
                                                dragEnabled = canDragMedia,
                                                onDecoded = { w, h, anim -> onMediaDecoded(idx, file, w, h, anim) },
                                                onClick = { onOpenImageAtIndex(idx) },
                                                onErrorRetry = onAutoRenewImage,
                                                modifier = Modifier
                                                    .chatMediaDisplaySize(displaySize.widthDp, displaySize.heightDp)
                                                    .clip(InlinePhotoClipShape),
                                            )
                                        }
                                    }
                                }
                            } else if (message.files.size == 1) {
                                val file = message.files[0]
                                val ratio = effectiveRatio(0, file)
                                val displaySize = remember(ratio, mediaPreviewScale) {
                                    MessageVisualClassifier.computePhotoDisplaySize(
                                        ratio,
                                        previewScale = mediaPreviewScale,
                                    )
                                }
                                val photoMaxDimPx = computeChatPhotoDecodeMaxDimPx(
                                    widthDp = displaySize.widthDp,
                                    heightDp = displaySize.heightDp,
                                    isLongImage = displaySize.isLongImage,
                                    density = LocalDensity.current.density,
                                )
                                DesktopChatPhotoTile(
                                    roomId = message.roomId,
                                    messageId = message.id,
                                    cacheRevision = cacheRevision,
                                    file = file,
                                    isLongImage = displaySize.isLongImage,
                                    isAnimated = effectiveAnimated(0, file),
                                    maxDimensionPx = photoMaxDimPx,
                                    isSending = isSending,
                                    dragEnabled = canDragMedia,
                                    onDecoded = { w, h, anim -> onMediaDecoded(0, file, w, h, anim) },
                                    onClick = { onOpenImageAtIndex(0) },
                                    onErrorRetry = onAutoRenewImage,
                                    modifier = Modifier.chatMediaDisplaySize(displaySize.widthDp, displaySize.heightDp),
                                )
                            } else {
                                PhotoAlbumGrid(
                                    roomId = message.roomId,
                                    messageId = message.id,
                                    files = message.files,
                                    cacheRevision = cacheRevision,
                                    animatedFlags = detectedAnimatedFlags,
                                    isSending = isSending,
                                    dragEnabled = canDragMedia,
                                    onDecoded = { idx, f, w, h, anim -> onMediaDecoded(idx, f, w, h, anim) },
                                    onClickFile = { idx, _ -> onOpenImageAtIndex(idx) },
                                    onErrorRetry = onAutoRenewImage,
                                )
                            }
                        }

                        Box(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        ) {
                            BubbleContentWithInlineTimestamp(
                                textContent = { onTextLayout ->
                                    DesktopRichMessageText(
                                        displayBody = displayBody,
                                        textColor = bubbleFg,
                                        linkColor = linkColor,
                                        selectionColors = bubbleSelectionColors,
                                        selectionState = textSelectionState,
                                        onSelectionContainerPositioned = onSelectionContainerPositioned,
                                        selfUin = selfUin,
                                        roomId = message.roomId,
                                        selectionMode = selectionMode,
                                        onToggleSelect = onToggleSelect,
                                        onOpenLink = onHandleActionUrl,
                                        onOpenUserProfile = onOpenUserProfile,
                                        onTextLayout = onTextLayout,
                                    )
                                },
                                timestampContent = {
                                    BubbleTimestampRow(
                                        message = message,
                                        bubbleFg = bubbleFg,
                                        showSendingSpinner = false,
                                        onRetryPending = onRetryPending,
                                    )
                                },
                            )
                        }
                    },
                )
            }
        }

        MessageVisualMode.STANDARD_BUBBLE -> {
            val isRedundantVideoCaption = message.files.any { it.isVideo } &&
                OutgoingMediaPolicy.isRedundantVideoFileNameContent(rawContentBody, message.files)
            val showTextBody = displayBody.isNotBlank() &&
                !isRedundantVideoCaption &&
                (richCard == null || !MessageFormatter.isRedundantCardContent(rawContentBody, richCard, message.code))
            val indexedVisibleFiles = remember(message.files, richCard) {
                if (message.files.isEmpty()) {
                    emptyList()
                } else {
                    val visible = MessageFormatter.filterRedundantCardFiles(message.files, richCard)
                    if (visible.size == message.files.size) {
                        message.files.mapIndexed { idx, file -> idx to file }
                    } else {
                        val visibleSet = visible.toSet()
                        message.files.mapIndexedNotNull { idx, file ->
                            if (file in visibleSet) idx to file else null
                        }
                    }
                }
            }
            val hasVisibleButtons = message.buttonRows.isNotEmpty() && !message.deleted
            val useInlineTimestamp = showTextBody && !useMarkdown && !hasVisibleButtons
            val isPureVoiceMessage = !showTextBody &&
                indexedVisibleFiles.size == 1 &&
                indexedVisibleFiles[0].second.isAudio &&
                forwardCard == null &&
                richCard == null &&
                !hasVisibleButtons &&
                !isRecalled
            val hasAttachmentsContent = indexedVisibleFiles.isNotEmpty() ||
                forwardCard != null ||
                richCard != null

            val headerSlot: (@Composable () -> Unit)? = senderHeader?.let { header ->
                {
                    InlineBubbleSenderHeader(
                        header = header,
                        isDarkBubble = liuli.isDark,
                        senderNameColorMode = senderNameColorMode,
                        onClickName = onClickSenderHeader,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
            }
            val replySlot: (@Composable () -> Unit)? = resolvedReplyTo?.let { reply ->
                {
                    Box(
                        modifier = Modifier
                            .padding(bottom = 6.dp)
                            .then(
                                if (onReplyPositioned != null) Modifier.onGloballyPositioned(onReplyPositioned) else Modifier,
                            ),
                    ) {
                        BubbleReplyBlock(
                            roomId = message.roomId,
                            reply = reply,
                            bubbleFg = bubbleFg,
                            cacheRevision = cacheRevision,
                            onAutoRenewReplyImage = onAutoRenewReplyImage,
                            onClick = { if (selectionMode) onToggleSelect() else onJumpToMessage(reply.messageId) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            val attachmentsSlot: (@Composable () -> Unit)? = if (hasAttachmentsContent) {
                {

                indexedVisibleFiles.forEachIndexed { visiblePos, (idx, file) ->
                    val bottomGap = if (showTextBody || richCard != null || visiblePos < indexedVisibleFiles.lastIndex) 6.dp else 0.dp
                    val canDragMedia = !selectionMode && !message.deleted
                    when {
                        file.isImage -> {
                            val isSticker = isEffectiveSticker(idx, file)
                            val ratio = effectiveRatio(idx, file)
                            if (isSticker) {
                                DesktopChatStickerItem(
                                    roomId = message.roomId,
                                    messageId = message.id,
                                    cacheRevision = cacheRevision,
                                    file = file,
                                    ratio = ratio,
                                    maxDimDp = 136f,
                                    isSending = isSending,
                                    dragEnabled = canDragMedia,
                                    onDecoded = { w, h, anim -> onMediaDecoded(idx, file, w, h, anim) },
                                    onClick = { onOpenImageAtIndex(idx) },
                                    onErrorRetry = onAutoRenewImage,
                                    modifier = Modifier.padding(bottom = bottomGap),
                                )
                            } else {
                                val displaySize = remember(ratio, mediaPreviewScale) {
                                    MessageVisualClassifier.computePhotoDisplaySize(
                                        ratio,
                                        maxWidthDp = 232f,
                                        maxHeightDp = 280f,
                                        previewScale = mediaPreviewScale,
                                    )
                                }
                                val photoMaxDimPx = computeChatPhotoDecodeMaxDimPx(
                                    widthDp = displaySize.widthDp,
                                    heightDp = displaySize.heightDp,
                                    isLongImage = displaySize.isLongImage,
                                    density = LocalDensity.current.density,
                                )
                                DesktopChatPhotoTile(
                                    roomId = message.roomId,
                                    messageId = message.id,
                                    cacheRevision = cacheRevision,
                                    file = file,
                                    isLongImage = displaySize.isLongImage,
                                    isAnimated = effectiveAnimated(idx, file),
                                    maxDimensionPx = photoMaxDimPx,
                                    isSending = isSending,
                                    dragEnabled = canDragMedia,
                                    onDecoded = { w, h, anim -> onMediaDecoded(idx, file, w, h, anim) },
                                    onClick = { onOpenImageAtIndex(idx) },
                                    onErrorRetry = onAutoRenewImage,
                                    modifier = Modifier
                                        .padding(bottom = bottomGap)
                                        .chatMediaDisplaySize(displaySize.widthDp, displaySize.heightDp)
                                        .clip(AttachmentCardShape),
                                )
                            }
                        }

                        file.isAudio -> {
                            VoiceAudioBar(
                                message = message,
                                file = file,
                                store = store,
                                bubbleBg = effectiveBubbleBg,
                                fgColor = bubbleFg,
                                showInlineTimestamp = isPureVoiceMessage,
                                onRetryPending = onRetryPending,
                                onPlayButtonPositioned = onVoicePlayButtonPositioned,
                                modifier = Modifier.padding(bottom = bottomGap, top = 2.dp),
                            )
                        }

                        file.isVideo -> {
                            DesktopChatVideoTile(
                                message = message,
                                file = file,
                                store = store,
                                selectionMode = selectionMode,
                                onToggleSelect = onToggleSelect,
                                onOpenVideoViewer = onOpenVideoViewer,
                                modifier = Modifier
                                    .padding(bottom = bottomGap)
                                    .clip(AttachmentCardShape),
                            )
                        }

                        else -> {
                            FileAttachmentCard(
                                message = message,
                                file = file,
                                store = store,
                                bubbleFg = bubbleFg,
                                selectionMode = selectionMode,
                                onToggleSelect = onToggleSelect,
                                onRetryPending = onRetryPending,
                                modifier = Modifier
                                    .padding(bottom = bottomGap)
                                    .then(
                                        if (onFileCardPositioned != null) {
                                            Modifier.onPlaced { coords ->
                                                onFileCardPositioned(idx, coords)
                                            }
                                        } else {
                                            Modifier
                                        },
                                    ),
                            )
                        }
                    }
                }

                if (forwardCard != null) {
                    ForwardMessageCard(
                        card = forwardCard,
                        fgColor = bubbleFg,
                        accentColor = liuli.brand,
                        onClick = { if (selectionMode) onToggleSelect() else onOpenForward(forwardCard) },
                    )
                } else if (richCard != null) {
                    RichAppCard(
                        card = richCard,
                        fgColor = bubbleFg,
                        accentColor = liuli.brand,
                        cacheRevision = cacheRevision,
                        onViewSource = { if (selectionMode) onToggleSelect() else onViewCardSource() },
                        onClick = {
                            val jumpUrl = richCard.jumpUrl?.takeIf { it.isNotBlank() }
                            if (selectionMode) {
                                onToggleSelect()
                            } else if (jumpUrl != null) {
                                onHandleActionUrl(jumpUrl)
                            } else {
                                onViewCardSource()
                            }
                        },
                    )
                }
            }
            } else {
                null
            }

            val aiBridge = LocalAiAssistantMessageBridge.current
            val aiMsg = aiBridge?.messageById?.invoke(message.id)
            val isAiReply = aiBridge != null && aiMsg != null && !message.isSelf && !message.system
            val isAiFullscreenReply = isAiReply && aiBridge.displayStyle == AiAssistantDisplayStyle.FULLSCREEN

            if (isAiFullscreenReply && aiBridge != null && aiMsg != null) {
                val fsTitleColor = if (aiBridge.isDark) Color(0xFFF1F5F9) else Color(0xFF0F172A)
                val fsBodyColor = if (aiBridge.isDark) Color(0xFFE8EEF5) else Color(0xFF111827)
                val fsMutedColor = if (aiBridge.isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (isHighlighted) {
                                Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.5.dp, liuli.brand, RoundedCornerShape(12.dp))
                            } else {
                                Modifier
                            },
                        )
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ChatAvatar(
                            id = message.roomId,
                            name = aiBridge.assistantName.ifBlank { message.username },
                            isGroup = false,
                            size = 28.dp,
                        )
                        Text(
                            text = aiBridge.assistantName.ifBlank { message.username },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = fsTitleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (message.timestamp.isNotBlank()) {
                            Text(
                                text = message.timestamp,
                                fontSize = 11.sp,
                                color = fsMutedColor,
                                maxLines = 1,
                            )
                        }
                    }

                    AiAssistantBubbleHeader(
                        aiMsg = aiMsg,
                        statusHint = aiBridge.statusHint,
                        isDark = aiBridge.isDark,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    attachmentsSlot?.invoke()

                    if (showTextBody) {
                        if (useMarkdown) {
                            CompositionLocalProvider(LocalTextSelectionColors provides bubbleSelectionColors) {
                                MarkdownMessageContent(
                                    content = displayBody,
                                    textColor = fsBodyColor,
                                    selfUin = selfUin,
                                    roomId = message.roomId,
                                    isStreaming = aiMsg.isStreaming,
                                    onOpenUserProfile = onOpenUserProfile,
                                    selectable = !selectionMode,
                                    selectionState = textSelectionState,
                                    onSelectionContainerPositioned = onSelectionContainerPositioned,
                                    onLinkClick = { url -> if (selectionMode) onToggleSelect() else onHandleActionUrl(url) },
                                    onImageClick = { url, _ ->
                                        if (selectionMode) onToggleSelect() else onOpenImageUrls(listOf(url), 0)
                                    },
                                )
                            }
                        } else {
                            DesktopRichMessageText(
                                displayBody = displayBody,
                                textColor = fsBodyColor,
                                linkColor = linkColor,
                                selectionColors = bubbleSelectionColors,
                                selectionState = textSelectionState,
                                onSelectionContainerPositioned = onSelectionContainerPositioned,
                                selfUin = selfUin,
                                roomId = message.roomId,
                                selectionMode = selectionMode,
                                onToggleSelect = onToggleSelect,
                                onOpenLink = onHandleActionUrl,
                                onOpenUserProfile = onOpenUserProfile,
                            )
                        }
                    }

                    if (hasVisibleButtons) {
                        BotButtonGrid(
                            messageId = message.id,
                            rows = message.buttonRows,
                            fgColor = fsBodyColor,
                            accentColor = liuli.brand,
                            selectionMode = selectionMode,
                            onClickButton = { btn ->
                                if (selectionMode) onToggleSelect() else onHandleActionUrl(btn.url)
                            },
                        )
                    }
                }
            } else {
            val bubbleBorderColor = when {
                isHighlighted -> liuli.brand
                subtleHairlineColor != null -> subtleHairlineColor
                else -> null
            }
            val bubbleBorderWidth = if (isHighlighted) 1.5.dp else 0.6.dp
            val needsBubbleClip = liuli.bubbleClear ||
                isHighlighted ||
                hasAttachmentsContent ||
                resolvedReplyTo != null ||
                hasVisibleButtons
            Column(
                modifier = Modifier
                    .then(if (isAiReply) Modifier.fillMaxWidth() else Modifier)
                    .then(
                        if (isRecalled && !isHighlighted) {
                            Modifier.dashedOutlineBorder(1.5.dp, recallBorderColor, bubbleShape)
                        } else {
                            Modifier
                        },
                    )
                    .liuliBackdropBlur(shape = bubbleShape, enabled = liuli.bubbleClear)
                    .chatBubbleSurface(
                        shape = bubbleShape,
                        backgroundColor = effectiveBubbleBg,
                        borderColor = bubbleBorderColor,
                        borderWidth = bubbleBorderWidth,
                        clipContent = needsBubbleClip,
                    )
                    .padding(
                        start = if (message.isSelf) 11.dp else 17.dp,
                        end = if (message.isSelf) 17.dp else 11.dp,
                        top = 7.dp,
                        bottom = 7.dp,
                    ),
            ) {
                if (useInlineTimestamp) {
                    BubbleContentWithInlineTimestamp(
                        headerContent = headerSlot,
                        replyContent = replySlot,
                        attachmentsContent = attachmentsSlot,
                        modifier = if (onTextPositioned != null) Modifier.onGloballyPositioned(onTextPositioned) else Modifier,
                        textContent = { onTextLayout ->
                            DesktopRichMessageText(
                                displayBody = displayBody,
                                textColor = bubbleFg,
                                linkColor = linkColor,
                                selectionColors = bubbleSelectionColors,
                                selectionState = textSelectionState,
                                onSelectionContainerPositioned = onSelectionContainerPositioned,
                                selfUin = selfUin,
                                roomId = message.roomId,
                                selectionMode = selectionMode,
                                onToggleSelect = onToggleSelect,
                                onOpenLink = onHandleActionUrl,
                                onOpenUserProfile = onOpenUserProfile,
                                onTextLayout = onTextLayout,
                            )
                        },
                        timestampContent = {
                            BubbleTimestampRow(
                                message = message,
                                bubbleFg = bubbleFg,
                                showSendingSpinner = !message.files.any { !it.isAudio },
                                onRetryPending = onRetryPending,
                            )
                        },
                    )
                } else {
                    val hasBodyContent = attachmentsSlot != null || showTextBody || aiMsg != null
                    val bodySlot: (@Composable () -> Unit)? = if (hasBodyContent) {
                        {
                            Column(
                                modifier = if (isAiReply) Modifier.fillMaxWidth() else Modifier,
                            ) {
                            if (aiBridge != null && aiMsg != null) {
                                AiAssistantBubbleHeader(
                                    aiMsg = aiMsg,
                                    statusHint = aiBridge.statusHint,
                                    isDark = aiBridge.isDark,
                                )
                            }

                            attachmentsSlot?.invoke()

                            if (showTextBody) {
                                if (useMarkdown) {
                                    CompositionLocalProvider(LocalTextSelectionColors provides bubbleSelectionColors) {
                                        MarkdownMessageContent(
                                            content = displayBody,
                                            textColor = bubbleFg,
                                            linkColor = linkColor,
                                            selfUin = selfUin,
                                            roomId = message.roomId,
                                            isStreaming = aiMsg?.isStreaming == true,
                                            onOpenUserProfile = onOpenUserProfile,
                                            selectable = !selectionMode,
                                            selectionState = textSelectionState,
                                            onSelectionContainerPositioned = onSelectionContainerPositioned,
                                            onLinkClick = { url -> if (selectionMode) onToggleSelect() else onHandleActionUrl(url) },
                                            onImageClick = { url, _ ->
                                                if (selectionMode) onToggleSelect() else onOpenImageUrls(listOf(url), 0)
                                            },
                                        )
                                    }
                                } else {
                                    DesktopRichMessageText(
                                        displayBody = displayBody,
                                        textColor = bubbleFg,
                                        linkColor = linkColor,
                                        selectionColors = bubbleSelectionColors,
                                        selectionState = textSelectionState,
                                        onSelectionContainerPositioned = onSelectionContainerPositioned,
                                        selfUin = selfUin,
                                        roomId = message.roomId,
                                        selectionMode = selectionMode,
                                        onToggleSelect = onToggleSelect,
                                        onOpenLink = onHandleActionUrl,
                                        onOpenUserProfile = onOpenUserProfile,
                                    )
                                }
                            }
                            }
                        }
                    } else {
                        null
                    }
                    val buttonsSlot: (@Composable () -> Unit)? = if (hasVisibleButtons) {
                        {
                            BotButtonGrid(
                                messageId = message.id,
                                rows = message.buttonRows,
                                fgColor = bubbleFg,
                                accentColor = liuli.brand,
                                selectionMode = selectionMode,
                                onClickButton = { btn ->
                                    if (selectionMode) {
                                        onToggleSelect()
                                    } else {
                                        onHandleActionUrl(btn.url)
                                    }
                                },
                            )
                        }
                    } else {
                        null
                    }
                    BubbleStackedContentLayout(
                        headerContent = headerSlot,
                        replyContent = replySlot,
                        bodyContent = bodySlot,
                        buttonsContent = buttonsSlot,
                        modifier = if (isAiReply) Modifier.fillMaxWidth() else Modifier,
                        timestampContent = if (!isPureVoiceMessage) {
                            {
                                BubbleTimestampRow(
                                    message = message,
                                    bubbleFg = bubbleFg,
                                    showSendingSpinner = !message.files.any { !it.isAudio },
                                    onRetryPending = onRetryPending,
                                )
                            }
                        } else {
                            null
                        },
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun DesktopChatStickerItem(
    roomId: Long,
    messageId: String,
    cacheRevision: Int,
    file: MessageFile,
    ratio: Float?,
    maxDimDp: Float,
    isSending: Boolean = false,
    dragEnabled: Boolean = true,
    onDecoded: (width: Int, height: Int, isAnimated: Boolean) -> Unit,
    onClick: () -> Unit,
    onErrorRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cacheKey = remember(roomId, messageId, file.fid, file.order, file.url) {
        MediaCacheKey.forMessageFile(roomId, messageId, file)
    }
    val mediaPreviewScale = LocalChatMediaPreviewScale.current
    val displaySize = remember(ratio, maxDimDp, mediaPreviewScale) {
        MessageVisualClassifier.computeStickerDisplaySize(
            ratio,
            maxDimDp = maxDimDp,
            previewScale = mediaPreviewScale,
        )
    }
    val stickerMaxDimPx = quantizeDecodeDimensionPx(
        targetDp = maxOf(displaySize.widthDp, displaySize.heightDp),
        density = LocalDensity.current.density,
        minPx = 128,
        maxPx = 720,
    )
    Box(
        modifier = modifier
            .chatMediaDisplaySize(displaySize.widthDp, displaySize.heightDp)
            .clip(StickerClipShape)
            .desktopInAppDraggable(
                enabled = dragEnabled && file.url.isNotBlank(),
                key = "${roomId}_${messageId}_${file.fid}_${file.order}_${file.url}",
            ) {
                DesktopDragPayload.MessageImage(
                    roomId = roomId,
                    messageId = messageId,
                    file = file,
                    isSticker = true,
                    isAnimated = file.type.equals("image/gif", ignoreCase = true),
                )
            }
            .clickable(enabled = file.url.isNotBlank(), onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (file.url.isNotBlank()) {
            CachedMediaImage(
                cacheKey = cacheKey,
                roomId = roomId,
                messageId = messageId,
                category = MediaCacheCategory.STICKERS,
                url = file.url,
                suggestedName = file.name,
                mimeType = file.type,
                contentScale = ContentScale.Fit,
                animated = true,
                refreshToken = cacheRevision.toLong(),
                maxDimensionPx = stickerMaxDimPx,
                showLoadingSpinner = !isSending,
                spinnerSize = 30.dp,
                onDecoded = onDecoded,
                onError = onErrorRetry,
                errorContent = { retry ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
                            .clickable {
                                retry()
                                onErrorRetry()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        MediaErrorPlaceholder(label = "刷新表情")
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                MediaErrorPlaceholder(label = "表情")
            }
        }
        if (isSending) {
            MediaLoadingSpinner(
                progress = null,
                size = 30.dp,
            )
        }
    }
}

@Composable
private fun DesktopChatPhotoTile(
    roomId: Long,
    messageId: String,
    cacheRevision: Int,
    file: MessageFile,
    isLongImage: Boolean,
    isAnimated: Boolean,
    contentScale: ContentScale = ContentScale.Fit,
    maxDimensionPx: Int = DEFAULT_STATIC_MAX_DIMENSION_PX,
    spinnerSize: Dp = 42.dp,
    isSending: Boolean = false,
    dragEnabled: Boolean = true,
    onDecoded: (width: Int, height: Int, isAnimated: Boolean) -> Unit,
    onClick: () -> Unit,
    onErrorRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cacheKey = remember(roomId, messageId, file.fid, file.order, file.url) {
        MediaCacheKey.forMessageFile(roomId, messageId, file)
    }
    Box(
        modifier = modifier
            .background(LocalLiuliPalette.current.acrylicBase.copy(alpha = 0.55f))
            .desktopInAppDraggable(
                enabled = dragEnabled && file.url.isNotBlank(),
                key = "${roomId}_${messageId}_${file.fid}_${file.order}_${file.url}",
            ) {
                DesktopDragPayload.MessageImage(
                    roomId = roomId,
                    messageId = messageId,
                    file = file,
                    isSticker = false,
                    isAnimated = isAnimated || file.type.equals("image/gif", ignoreCase = true),
                )
            }
            .clickable(enabled = file.url.isNotBlank(), onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (file.url.isNotBlank()) {
            val loadOriginalByDefault = LocalLoadOriginalImagesByDefault.current
            CachedMediaImage(
                cacheKey = cacheKey,
                roomId = roomId,
                messageId = messageId,
                category = MediaCacheCategory.PHOTOS,
                url = file.url,
                suggestedName = file.name,
                mimeType = file.type,
                preferThumbnail = !loadOriginalByDefault,
                contentScale = contentScale,
                animated = true,
                refreshToken = cacheRevision.toLong(),
                maxDimensionPx = maxDimensionPx,
                showLoadingSpinner = !isSending,
                spinnerSize = spinnerSize,
                onDecoded = onDecoded,
                onError = onErrorRetry,
                errorContent = { retry ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable {
                                retry()
                                onErrorRetry()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        MediaErrorPlaceholder(label = "点击刷新图片")
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            val badgeText = when {
                isLongImage && contentScale != ContentScale.Fit -> "长图"
                isAnimated || file.type.equals("image/gif", ignoreCase = true) -> "GIF"
                else -> null
            }
            if (badgeText != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.50f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = badgeText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        } else {
            MediaErrorPlaceholder(label = file.name ?: "图片")
        }
        if (isSending) {
            MediaLoadingSpinner(
                progress = null,
                size = spinnerSize,
            )
        }
    }
}

@Composable
private fun PhotoAlbumGrid(
    roomId: Long,
    messageId: String,
    files: List<MessageFile>,
    cacheRevision: Int,
    animatedFlags: Map<Int, Boolean>,
    isSending: Boolean = false,
    dragEnabled: Boolean = true,
    onDecoded: (index: Int, file: MessageFile, width: Int, height: Int, isAnimated: Boolean) -> Unit,
    onClickFile: (index: Int, file: MessageFile) -> Unit,
    onErrorRetry: () -> Unit,
) {
    val density = LocalDensity.current.density
    val mediaPreviewScale = LocalChatMediaPreviewScale.current
    val metrics = remember(mediaPreviewScale) {
        MessageVisualClassifier.computeAlbumGridDisplayMetrics(mediaPreviewScale)
    }
    val twoPhotoTileMaxDimPx = quantizeDecodeDimensionPx(metrics.twoPhotoRowHeightDp, density, minPx = 192, maxPx = 768)
    val fullTopTileMaxDimPx = quantizeDecodeDimensionPx(metrics.gridWidthDp, density, minPx = 256, maxPx = 960)
    val gridCellMaxDimPx = quantizeDecodeDimensionPx(metrics.gridWidthDp * 0.5f, density, minPx = 192, maxPx = 576)
    Column(
        modifier = Modifier.width(metrics.gridWidthDp.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (files.size == 2) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(260f / 160f),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                files.forEachIndexed { idx, file ->
                    DesktopChatPhotoTile(
                        roomId = roomId,
                        messageId = messageId,
                        cacheRevision = cacheRevision,
                        file = file,
                        isLongImage = false,
                        isAnimated = animatedFlags[idx] == true,
                        contentScale = ContentScale.Crop,
                        maxDimensionPx = twoPhotoTileMaxDimPx,
                        spinnerSize = 32.dp,
                        isSending = isSending,
                        dragEnabled = dragEnabled,
                        onDecoded = { w, h, anim -> onDecoded(idx, file, w, h, anim) },
                        onClick = { onClickFile(idx, file) },
                        onErrorRetry = onErrorRetry,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        } else {
            val hasFullTopRow = files.size % 2 == 1
            var startIndex = 0
            if (hasFullTopRow) {
                val topFile = files[0]
                DesktopChatPhotoTile(
                    roomId = roomId,
                    messageId = messageId,
                    cacheRevision = cacheRevision,
                    file = topFile,
                    isLongImage = false,
                    isAnimated = animatedFlags[0] == true,
                    contentScale = ContentScale.Crop,
                    maxDimensionPx = fullTopTileMaxDimPx,
                    spinnerSize = 36.dp,
                    isSending = isSending,
                    dragEnabled = dragEnabled,
                    onDecoded = { w, h, anim -> onDecoded(0, topFile, w, h, anim) },
                    onClick = { onClickFile(0, topFile) },
                    onErrorRetry = onErrorRetry,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(260f / 148f),
                )
                startIndex = 1
            }
            var rowCursor = startIndex
            while (rowCursor < files.size) {
                val leftIdx = rowCursor
                val rightIdx = rowCursor + 1
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(260f / 129f),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val leftFile = files[leftIdx]
                    DesktopChatPhotoTile(
                        roomId = roomId,
                        messageId = messageId,
                        cacheRevision = cacheRevision,
                        file = leftFile,
                        isLongImage = false,
                        isAnimated = animatedFlags[leftIdx] == true,
                        contentScale = ContentScale.Crop,
                        maxDimensionPx = gridCellMaxDimPx,
                        spinnerSize = 32.dp,
                        isSending = isSending,
                        dragEnabled = dragEnabled,
                        onDecoded = { w, h, anim -> onDecoded(leftIdx, leftFile, w, h, anim) },
                        onClick = { onClickFile(leftIdx, leftFile) },
                        onErrorRetry = onErrorRetry,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    if (rightIdx < files.size) {
                        val rightFile = files[rightIdx]
                        DesktopChatPhotoTile(
                            roomId = roomId,
                            messageId = messageId,
                            cacheRevision = cacheRevision,
                            file = rightFile,
                            isLongImage = false,
                            isAnimated = animatedFlags[rightIdx] == true,
                            contentScale = ContentScale.Crop,
                            maxDimensionPx = gridCellMaxDimPx,
                            spinnerSize = 32.dp,
                            isSending = isSending,
                            dragEnabled = dragEnabled,
                            onDecoded = { w, h, anim -> onDecoded(rightIdx, rightFile, w, h, anim) },
                            onClick = { onClickFile(rightIdx, rightFile) },
                            onErrorRetry = onErrorRetry,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }
                rowCursor += 2
            }
        }
    }
}

@Composable
private fun MediaErrorPlaceholder(label: String) {
    val liuli = LocalLiuliPalette.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(10.dp),
    ) {
        Icon(
            imageVector = MiuixIcons.Image,
            contentDescription = null,
            tint = liuli.brand,
            modifier = Modifier.size(28.dp),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            color = liuli.onGlassSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun DesktopRichMessageText(
    displayBody: String,
    textColor: Color,
    linkColor: Color,
    selectionColors: TextSelectionColors = LocalTextSelectionColors.current,
    selectionState: SelectionState? = null,
    onSelectionContainerPositioned: ((LayoutCoordinates) -> Unit)? = null,
    selfUin: Long,
    roomId: Long,
    selectionMode: Boolean,
    onToggleSelect: () -> Unit,
    onOpenLink: (String) -> Unit,
    onOpenUserProfile: (UserProfileTarget) -> Unit,
    onTextLayout: (TextLayoutResult) -> Unit = {},
) {
    val liuli = LocalLiuliPalette.current
    val chatFontSizeSp = LocalChatFontSizeSp.current
    val fontFamily = LocalLiuliFontFamily.current
    val textOptions = LocalChatTextDisplayOptions.current
    val animatedEmojiEnabled = LocalAnimatedEmojiEnabled.current
    val segments = remember(displayBody, textOptions, animatedEmojiEnabled) {
        RichTextSegmentLruCache.getOrCompute(displayBody, textOptions, animatedEmojiEnabled)
    }
    val plainTextOnly: String? = remember(segments) {
        when {
            segments.isEmpty() -> ""
            segments.size == 1 && segments[0] is FormattedSegment.Plain -> (segments[0] as FormattedSegment.Plain).text
            else -> null
        }
    }
    val textStyle = remember(textColor, chatFontSizeSp, fontFamily) {
        TextStyle(
            color = textColor,
            fontSize = chatFontSizeSp.sp,
            lineHeight = (chatFontSizeSp * 1.4f).sp,
            fontFamily = fontFamily,
        )
    }

    if (plainTextOnly != null) {
        // 纯文本快速路径：走 BasicText(String) 的 TextStringSimpleNode，避免 AnnotatedString / InlineContent / MultiParagraph 开销
        if (selectionMode) {
            BasicText(
                text = plainTextOnly,
                style = textStyle,
                onTextLayout = onTextLayout,
            )
        } else {
            val lastTextLayoutRef = remember(plainTextOnly) { arrayOfNulls<TextLayoutResult>(1) }
            CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
                val baseModifier = if (onSelectionContainerPositioned != null) {
                    Modifier.onPlaced(onSelectionContainerPositioned)
                } else {
                    Modifier
                }
                val containerModifier = baseModifier.desktopSelectedTextDraggable(
                    enabled = selectionState != null,
                    key = plainTextOnly,
                    selectionState = selectionState,
                    textLayoutProvider = { lastTextLayoutRef[0] },
                    fullTextProvider = { plainTextOnly },
                )
                if (selectionState != null) {
                    SafeSelectionContainer(
                        state = selectionState,
                        modifier = containerModifier,
                    ) {
                        BasicText(
                            text = plainTextOnly,
                            style = textStyle,
                            onTextLayout = {
                                lastTextLayoutRef[0] = it
                                onTextLayout(it)
                            },
                        )
                    }
                } else {
                    SafeSelectionContainer(modifier = containerModifier) {
                        BasicText(
                            text = plainTextOnly,
                            style = textStyle,
                            onTextLayout = {
                                lastTextLayoutRef[0] = it
                                onTextLayout(it)
                            },
                        )
                    }
                }
            }
        }
        return
    }

    val hasPlaceholderMention = remember(segments) {
        segments.any { it is FormattedSegment.Mention && MessageFormatter.isPlaceholderAtDisplay(it.display, it.qq) }
    }
    val mentionLookup = if (hasPlaceholderMention) LocalMentionDisplayLookup.current else MentionDisplayLookup.Empty
    val currentOnMentionClick by rememberUpdatedState(onOpenUserProfile)
    val (annotated, inlineContent) = remember(
        segments,
        mentionLookup,
        textColor,
        linkColor,
        selfUin,
        chatFontSizeSp,
        selectionMode,
        liuli.mentionAtMeBg,
        liuli.mentionAtMeFg,
        liuli.brand,
    ) {
        buildBubbleRichText(
            segments = segments,
            mentionLookup = mentionLookup,
            textColor = textColor,
            linkColor = linkColor,
            selfUin = selfUin,
            mentionAtMeBg = liuli.mentionAtMeBg,
            mentionAtMeFg = liuli.mentionAtMeFg,
            brandColor = liuli.brand,
            fontSizeSp = chatFontSizeSp,
            onOpenLink = { url -> if (selectionMode) onToggleSelect() else onOpenLink(url) },
            onClickMention = { uid, label ->
                if (selectionMode) {
                    onToggleSelect()
                } else if (uid != null && uid > 0L) {
                    currentOnMentionClick(
                        UserProfileTarget(
                            userId = uid,
                            nameHint = label.removePrefix("@"),
                            sourceGroupId = roomId.takeIf { it < 0L },
                        ),
                    )
                }
            },
        )
    }
    if (selectionMode) {
        BasicText(
            text = annotated,
            inlineContent = inlineContent,
            style = textStyle,
            onTextLayout = onTextLayout,
        )
    } else {
        val lastTextLayoutRef = remember(annotated) { arrayOfNulls<TextLayoutResult>(1) }
        CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
            val baseModifier = if (onSelectionContainerPositioned != null) {
                Modifier.onPlaced(onSelectionContainerPositioned)
            } else {
                Modifier
            }
            val containerModifier = baseModifier.desktopSelectedTextDraggable(
                enabled = selectionState != null,
                key = annotated.text,
                selectionState = selectionState,
                textLayoutProvider = { lastTextLayoutRef[0] },
                fullTextProvider = { annotated.text },
            )
            if (selectionState != null) {
                SafeSelectionContainer(
                    state = selectionState,
                    modifier = containerModifier,
                ) {
                    BasicText(
                        text = annotated,
                        inlineContent = inlineContent,
                        style = textStyle,
                        onTextLayout = {
                            lastTextLayoutRef[0] = it
                            onTextLayout(it)
                        },
                    )
                }
            } else {
                SafeSelectionContainer(modifier = containerModifier) {
                    BasicText(
                        text = annotated,
                        inlineContent = inlineContent,
                        style = textStyle,
                        onTextLayout = {
                            lastTextLayoutRef[0] = it
                            onTextLayout(it)
                        },
                    )
                }
            }
        }
    }
}

private fun buildBubbleRichText(
    segments: List<FormattedSegment>,
    mentionLookup: MentionDisplayLookup,
    textColor: Color,
    linkColor: Color,
    selfUin: Long,
    mentionAtMeBg: Color,
    mentionAtMeFg: Color,
    brandColor: Color,
    fontSizeSp: Float,
    onOpenLink: (String) -> Unit,
    onClickMention: (Long?, String) -> Unit,
): Pair<androidx.compose.ui.text.AnnotatedString, Map<String, InlineTextContent>> {
    val inlineMap = HashMap<String, InlineTextContent>()
    val faceSizeSp = (fontSizeSp * 1.4f).sp
    val annotated = buildAnnotatedString {
        segments.forEachIndexed { idx, seg ->
            when (seg) {
                is FormattedSegment.Plain -> append(seg.text)
                is FormattedSegment.Mention -> {
                    val resolvedDisplay = if (mentionLookup.isEmpty) {
                        seg.display
                    } else {
                        MessageFormatter.resolveMentionDisplay(seg.qq, seg.display, mentionLookup::resolve)
                    }
                    val isMe = seg.qq == 0L || (selfUin > 0L && seg.qq == selfUin)
                    val style = if (isMe) {
                        SpanStyle(
                            color = mentionAtMeFg,
                            background = mentionAtMeBg,
                            fontWeight = FontWeight.SemiBold,
                        )
                    } else {
                        SpanStyle(
                            color = brandColor,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = "mention_$idx",
                            styles = TextLinkStyles(style = style),
                            linkInteractionListener = { onClickMention(seg.qq, resolvedDisplay) },
                        ),
                    ) {
                        append(resolvedDisplay)
                    }
                }

                is FormattedSegment.Link -> {
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = "url_$idx",
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = linkColor,
                                    textDecoration = TextDecoration.Underline,
                                ),
                            ),
                            linkInteractionListener = { onOpenLink(seg.url) },
                        ),
                    ) {
                        append(seg.url)
                    }
                }

                is FormattedSegment.UnicodeEmoji -> {
                    val key = "uemoji_${seg.codepoint}"
                    if (!inlineMap.containsKey(key)) {
                        inlineMap[key] = InlineTextContent(
                            Placeholder(
                                width = faceSizeSp,
                                height = faceSizeSp,
                                placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
                            ),
                        ) {
                            DesktopAnimatedEmojiView(
                                codepoint = seg.codepoint,
                                fallbackEmoji = seg.emoji,
                                fallbackFontSizeSp = fontSizeSp,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    appendInlineContent(key, seg.emoji)
                }

                is FormattedSegment.Face -> {
                    if (seg.id in QqFaceCatalog.availableAssetIds) {
                        val key = "face_${seg.id}"
                        if (!inlineMap.containsKey(key)) {
                            inlineMap[key] = InlineTextContent(
                                Placeholder(
                                    width = faceSizeSp,
                                    height = faceSizeSp,
                                    placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
                                ),
                            ) {
                                BundledQqFace(
                                    faceId = seg.id,
                                    contentDescription = seg.label,
                                    animated = true,
                                    targetSizeDp = with(LocalDensity.current) { faceSizeSp.toDp() },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        appendInlineContent(key, "[${seg.label}]")
                    } else {
                        withStyle(SpanStyle(color = textColor.copy(alpha = 0.85f))) {
                            append("[${seg.label}]")
                        }
                    }
                }
            }
        }
    }
    return annotated to inlineMap
}

@Composable
private fun InlineBubbleSenderHeader(
    header: BubbleSenderHeader,
    isDarkBubble: Boolean,
    senderNameColorMode: SenderNameColorMode,
    onClickName: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val nameColor = remember(header.senderId, isDarkBubble, senderNameColorMode, liuli.tertiary) {
        when (senderNameColorMode) {
            SenderNameColorMode.ANDROID_SEVEN_COLOR -> chatSenderNameColor(header.senderId, isDarkBubble)
            SenderNameColorMode.LIULI_TERTIARY -> liuli.tertiary
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        Text(
            text = header.name,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = nameColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f, fill = false)
                .clickable(onClick = onClickName),
        )
        if (header.badge != null) {
            Spacer(modifier = Modifier.width(5.dp))
            SenderBadgePill(badge = header.badge, onDarkSurface = isDarkBubble)
        }
        if (header.isMarkdown) {
            Spacer(modifier = Modifier.width(5.dp))
            MarkdownBadgePill(
                backgroundColor = if (isDarkBubble) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.07f),
                textColor = if (isDarkBubble) Color.White.copy(alpha = 0.80f) else Color.Black.copy(alpha = 0.65f),
            )
        }
    }
}

@Composable
private fun FramelessSenderHeader(
    header: BubbleSenderHeader,
    senderNameColorMode: SenderNameColorMode,
    onClickName: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val hasScrim = liuli.hasWallpaper
    val senderNameColor = when (senderNameColorMode) {
        SenderNameColorMode.ANDROID_SEVEN_COLOR -> if (hasScrim) Color.White.copy(alpha = 0.92f) else liuli.onGlassSecondary
        SenderNameColorMode.LIULI_TERTIARY -> liuli.tertiary
    }
    val onDarkSurface = if (hasScrim) true else liuli.isDark
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.then(
            if (hasScrim) {
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.36f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            } else {
                Modifier
            },
        ),
    ) {
        if (header.badge != null) {
            SenderBadgePill(badge = header.badge, onDarkSurface = onDarkSurface)
            Spacer(modifier = Modifier.width(5.dp))
        }
        Text(
            text = header.name,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = senderNameColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f, fill = false)
                .clickable(onClick = onClickName),
        )
        if (header.isMarkdown) {
            Spacer(modifier = Modifier.width(5.dp))
            MarkdownBadgePill(
                backgroundColor = if (hasScrim) Color.White.copy(alpha = 0.16f) else liuli.onGlass.copy(alpha = 0.12f),
                textColor = if (hasScrim) Color.White.copy(alpha = 0.90f) else liuli.onGlassSecondary,
            )
        }
    }
}

@Composable
private fun SenderBadgePill(
    badge: SenderBadge,
    onDarkSurface: Boolean,
) {
    val liuli = LocalLiuliPalette.current
    val (bgColor, fgColor) = when (badge.kind) {
        SenderBadgeKind.OWNER -> if (onDarkSurface) {
            Color(0xFFFFB74D).copy(alpha = 0.22f) to Color(0xFFFFCA7A)
        } else {
            Color(0xFFF5A623).copy(alpha = 0.18f) to Color(0xFFC67100)
        }
        SenderBadgeKind.ADMIN -> if (onDarkSurface) {
            Color(0xFF4DD0C1).copy(alpha = 0.20f) to Color(0xFF70E0D3)
        } else {
            Color(0xFF1DB5A3).copy(alpha = 0.16f) to Color(0xFF0C8577)
        }
        SenderBadgeKind.TITLE -> if (onDarkSurface) {
            Color(0xFFB78AFF).copy(alpha = 0.22f) to Color(0xFFD2B8FF)
        } else {
            Color(0xFF9C5BFF).copy(alpha = 0.15f) to Color(0xFF773AE0)
        }
        SenderBadgeKind.ANONYMOUS -> if (onDarkSurface == liuli.isDark) {
            liuli.onGlassSecondary.copy(alpha = 0.14f) to liuli.onGlassSecondary
        } else if (onDarkSurface) {
            Color.White.copy(alpha = 0.16f) to Color.White.copy(alpha = 0.88f)
        } else {
            Color(0xFF1F242D).copy(alpha = 0.12f) to Color(0xFF1F242D).copy(alpha = 0.82f)
        }
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(bgColor)
            .padding(horizontal = 5.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = badge.text,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = fgColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 104.dp),
        )
    }
}

@Composable
private fun MarkdownBadgePill(
    backgroundColor: Color,
    textColor: Color,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(backgroundColor)
            .padding(horizontal = 5.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "Markdown",
            fontSize = 10.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Medium,
            color = textColor,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun StandaloneReplyCard(
    roomId: Long,
    reply: ReplyPreview,
    isSelf: Boolean,
    cacheRevision: Int,
    onAutoRenewReplyImage: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val chatColors = LocalChatColors.current
    val textOptions = LocalChatTextDisplayOptions.current
    val mentionLookup = if (MessageFormatter.hasAtMarkup(reply.content)) {
        LocalMentionDisplayLookup.current
    } else {
        MentionDisplayLookup.Empty
    }
    val cardBg = if (isSelf) liuli.selfBubble else liuli.otherBubble
    val fg = if (isSelf) liuli.onSelfBubble else liuli.onOtherBubble
    val displayInfo = remember(reply, textOptions, mentionLookup) {
        val effectiveReply = if (!mentionLookup.isEmpty && MessageFormatter.hasAtMarkup(reply.content)) {
            val resolvedContent = MessageFormatter.resolvePlaceholderMentions(reply.content, mentionLookup::resolve)
            if (resolvedContent == reply.content) reply else reply.copy(content = resolvedContent)
        } else {
            reply
        }
        val resolved = ReplyPreviewFormatter.resolve(effectiveReply)
        resolved.copy(text = MessageTextPostProcessor.processPlainPreviewText(resolved.text, textOptions))
    }
    Row(
        modifier = modifier
            .widthIn(min = 120.dp, max = 260.dp)
            .liuliBackdropBlur(shape = ReplyCardShape, enabled = liuli.bubbleClear)
            .clip(ReplyCardShape)
            .background(cardBg)
            .clickable(enabled = reply.messageId.isNotBlank(), onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(chatColors.replyBar),
        )
        if (displayInfo.hasThumbnail) {
            Spacer(modifier = Modifier.width(8.dp))
            DesktopReplyThumbnailBox(
                roomId = roomId,
                replyMessageId = reply.messageId,
                displayInfo = displayInfo,
                cacheRevision = cacheRevision,
                tintColor = fg,
                containerColor = fg.copy(alpha = 0.12f),
                onAutoRenewReplyImage = onAutoRenewReplyImage,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = displayInfo.username,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = liuli.brand,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = displayInfo.text,
                fontSize = 12.sp,
                color = fg.copy(alpha = 0.82f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BubbleReplyBlock(
    roomId: Long,
    reply: ReplyPreview,
    bubbleFg: Color,
    cacheRevision: Int,
    onAutoRenewReplyImage: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val chatColors = LocalChatColors.current
    val textOptions = LocalChatTextDisplayOptions.current
    val mentionLookup = if (MessageFormatter.hasAtMarkup(reply.content)) {
        LocalMentionDisplayLookup.current
    } else {
        MentionDisplayLookup.Empty
    }
    val displayInfo = remember(reply, textOptions, mentionLookup) {
        val effectiveReply = if (!mentionLookup.isEmpty && MessageFormatter.hasAtMarkup(reply.content)) {
            val resolvedContent = MessageFormatter.resolvePlaceholderMentions(reply.content, mentionLookup::resolve)
            if (resolvedContent == reply.content) reply else reply.copy(content = resolvedContent)
        } else {
            reply
        }
        val resolved = ReplyPreviewFormatter.resolve(effectiveReply)
        resolved.copy(text = MessageTextPostProcessor.processPlainPreviewText(resolved.text, textOptions))
    }
    Row(
        modifier = modifier
            .clip(BubbleReplyShape)
            .background(bubbleFg.copy(alpha = 0.08f))
            .clickable(enabled = reply.messageId.isNotBlank(), onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(chatColors.replyBar),
        )
        if (displayInfo.hasThumbnail) {
            Spacer(modifier = Modifier.width(8.dp))
            DesktopReplyThumbnailBox(
                roomId = roomId,
                replyMessageId = reply.messageId,
                displayInfo = displayInfo,
                cacheRevision = cacheRevision,
                tintColor = bubbleFg,
                containerColor = bubbleFg.copy(alpha = 0.12f),
                onAutoRenewReplyImage = onAutoRenewReplyImage,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = displayInfo.username,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = liuli.brand,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = displayInfo.text,
                fontSize = 12.sp,
                color = bubbleFg.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DesktopReplyThumbnailBox(
    roomId: Long,
    replyMessageId: String,
    displayInfo: ReplyDisplayInfo,
    cacheRevision: Int,
    tintColor: Color,
    containerColor: Color,
    onAutoRenewReplyImage: () -> Unit = {},
    size: Dp = 36.dp,
) {
    val liuli = LocalLiuliPalette.current
    val primaryColor = liuli.brand
    val thumbMaxDimPx = quantizeDecodeDimensionPx(size.value, LocalDensity.current.density, minPx = 64, maxPx = 192)
    Box(
        modifier = Modifier
            .size(size)
            .clip(ReplyThumbShape)
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        when (displayInfo.mediaKind) {
            ReplyMediaKind.IMAGE,
            ReplyMediaKind.STICKER,
            -> {
                val file = displayInfo.thumbnailFile
                if (file != null && file.url.isNotBlank()) {
                    val loadOriginalByDefault = LocalLoadOriginalImagesByDefault.current
                    val cacheKey = remember(roomId, replyMessageId, file.fid, file.order, file.url) {
                        MediaCacheKey.forMessageFile(roomId, replyMessageId, file)
                    }
                    CachedMediaImage(
                        cacheKey = cacheKey,
                        roomId = roomId,
                        messageId = replyMessageId,
                        category = MediaCacheKey.categoryForFile(file),
                        url = file.url,
                        suggestedName = file.name,
                        mimeType = file.type,
                        preferThumbnail = !loadOriginalByDefault,
                        contentDescription = displayInfo.text,
                        contentScale = if (displayInfo.isStickerThumbnail) ContentScale.Fit else ContentScale.Crop,
                        animated = false,
                        refreshToken = cacheRevision.toLong(),
                        maxDimensionPx = thumbMaxDimPx,
                        showLoadingSpinner = false,
                        onError = onAutoRenewReplyImage,
                        errorContent = { _ ->
                            Icon(
                                imageVector = MiuixIcons.Image,
                                contentDescription = null,
                                tint = tintColor.copy(alpha = 0.72f),
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = MiuixIcons.Image,
                        contentDescription = null,
                        tint = tintColor.copy(alpha = 0.72f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            ReplyMediaKind.FACE -> {
                val faceId = remember(displayInfo.thumbnailUrl) {
                    displayInfo.thumbnailUrl
                        ?.substringAfterLast('/')
                        ?.substringBefore('.')
                        ?.toIntOrNull()
                }
                if (faceId != null && faceId in QqFaceCatalog.availableAssetIds) {
                    BundledQqFace(
                        faceId = faceId,
                        contentDescription = displayInfo.text,
                        animated = false,
                        targetSizeDp = (size - 6.dp).coerceAtLeast(16.dp),
                        modifier = Modifier.fillMaxSize().padding(3.dp),
                    )
                } else {
                    Icon(
                        imageVector = MiuixIcons.Image,
                        contentDescription = null,
                        tint = tintColor.copy(alpha = 0.72f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            ReplyMediaKind.CARD -> {
                val thumbUrl = displayInfo.thumbnailUrl?.takeIf { it.isNotBlank() }
                if (thumbUrl != null) {
                    CachedMediaImage(
                        cacheKey = MediaCacheKey.forUrl(thumbUrl),
                        roomId = 0L,
                        messageId = "",
                        category = MediaCacheCategory.PHOTOS,
                        url = thumbUrl,
                        contentDescription = displayInfo.text,
                        contentScale = ContentScale.Crop,
                        animated = false,
                        refreshToken = cacheRevision.toLong(),
                        maxDimensionPx = thumbMaxDimPx,
                        showLoadingSpinner = false,
                        errorContent = { _ ->
                            Icon(
                                imageVector = MiuixIcons.Info,
                                contentDescription = null,
                                tint = primaryColor,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = MiuixIcons.Info,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            ReplyMediaKind.VIDEO -> {
                val mediaCache = LocalMediaCache.current
                val scrollMotion = LocalChatScrollMotion.current
                val videoFile = displayInfo.thumbnailFile
                val posterUiKey = remember(roomId, replyMessageId, videoFile?.fid, videoFile?.url) {
                    videoFile?.let { MediaCacheKey.videoPosterKeyFor(MediaCacheKey.forMessageFile(roomId, replyMessageId, it)) }
                }
                // Preserve non-null poster across unrelated cacheRevision bumps.
                var poster by remember(posterUiKey) {
                    mutableStateOf(posterUiKey?.let { DesktopVideoPosterManager.peekCachedPosterByKey(it) })
                }
                LaunchedEffect(posterUiKey, cacheRevision, scrollMotion) {
                    if (videoFile == null || poster != null || posterUiKey == null) return@LaunchedEffect
                    val cached = DesktopVideoPosterManager.peekCachedPosterByKey(posterUiKey)
                        ?: DesktopVideoPosterManager.loadCachedDiskPosterOnly(
                            mediaCache = mediaCache,
                            roomId = roomId,
                            messageId = replyMessageId,
                            file = videoFile,
                        )
                    if (cached != null) {
                        poster = cached
                        DesktopMediaDecodeClock.bump()
                        return@LaunchedEffect
                    }
                    scrollMotion?.awaitSettled()
                    val loaded = DesktopVideoPosterManager.loadOrExtractPoster(
                        mediaCache = mediaCache,
                        roomId = roomId,
                        messageId = replyMessageId,
                        file = videoFile,
                    )
                    if (loaded != null) {
                        poster = loaded
                        DesktopMediaDecodeClock.bump()
                    }
                }
                val posterBmp = poster?.bitmap
                if (posterBmp != null) {
                    Image(
                        bitmap = posterBmp,
                        contentDescription = displayInfo.text,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                val playTint = if (posterBmp != null) Color.White else tintColor.copy(alpha = 0.88f)
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(if (posterBmp != null) Color.Black.copy(alpha = 0.48f) else Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.size(14.dp)) {
                        val left = this.size.width * 0.28f
                        val right = this.size.width * 0.82f
                        val top = this.size.height * 0.18f
                        val bottom = this.size.height * 0.82f
                        val path = Path().apply {
                            moveTo(left, top)
                            lineTo(right, this@Canvas.size.height * 0.5f)
                            lineTo(left, bottom)
                            close()
                        }
                        drawPath(path = path, color = playTint)
                    }
                }
            }

            ReplyMediaKind.AUDIO -> {
                Canvas(modifier = Modifier.size(18.dp)) {
                    val barWidth = this.size.width * 0.14f
                    val gap = (this.size.width - barWidth * 4f) / 3f
                    val heights = floatArrayOf(0.38f, 0.78f, 0.56f, 0.88f)
                    val radius = CornerRadius(barWidth * 0.5f, barWidth * 0.5f)
                    for (i in heights.indices) {
                        val h = this.size.height * heights[i]
                        val x = i * (barWidth + gap)
                        val y = (this.size.height - h) * 0.5f
                        drawRoundRect(
                            color = primaryColor,
                            topLeft = Offset(x, y),
                            size = Size(barWidth, h),
                            cornerRadius = radius,
                        )
                    }
                }
            }

            ReplyMediaKind.FILE -> {
                Icon(
                    imageVector = MiuixIcons.File,
                    contentDescription = null,
                    tint = primaryColor,
                    modifier = Modifier.size(18.dp),
                )
            }

            ReplyMediaKind.FORWARD -> {
                Icon(
                    imageVector = MiuixIcons.Messages,
                    contentDescription = null,
                    tint = primaryColor,
                    modifier = Modifier.size(18.dp),
                )
            }

            ReplyMediaKind.NONE -> Unit
        }
    }
}

@Composable
private fun MediaTimestampPill(
    message: Message,
    containerAlpha: Float,
    showSendingSpinner: Boolean = true,
    onRetryPending: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val showSeconds = LocalShowMessageSeconds.current
    val formattedTimestamp = remember(message.timestamp, message.time, showSeconds) {
        MessageFormatter.formatMessageTimestamp(message, showSeconds)
    }
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = containerAlpha))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (showSendingSpinner && message.isSelf && message.sendStatus == SendStatus.SENDING) {
            MediaLoadingSpinner(
                progress = null,
                size = 12.dp,
                strokeWidth = 1.5.dp,
                showBackdrop = false,
                ringColor = Color.White.copy(alpha = 0.92f),
                trackColor = Color.White.copy(alpha = 0.22f),
            )
        } else if (message.isSelf && message.sendStatus == SendStatus.FAILED) {
            Text(
                text = "! 重试",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFFFCDD2),
                modifier = Modifier.clickable(onClick = onRetryPending),
            )
        }
        Text(
            text = formattedTimestamp,
            fontSize = 10.sp,
            color = Color.White.copy(alpha = 0.94f),
            maxLines = 1,
        )
    }
}

@Composable
private fun BubbleTimestampRow(
    message: Message,
    bubbleFg: Color,
    showSendingSpinner: Boolean = true,
    onRetryPending: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val showSeconds = LocalShowMessageSeconds.current
    val formattedTimestamp = remember(message.timestamp, message.time, showSeconds) {
        MessageFormatter.formatMessageTimestamp(message, showSeconds)
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (showSendingSpinner && message.isSelf && message.sendStatus == SendStatus.SENDING) {
            MediaLoadingSpinner(
                progress = null,
                size = 12.dp,
                strokeWidth = 1.5.dp,
                showBackdrop = false,
                ringColor = bubbleFg.copy(alpha = 0.68f),
                trackColor = bubbleFg.copy(alpha = 0.18f),
            )
        } else if (message.isSelf && message.sendStatus == SendStatus.FAILED) {
            val onDarkBubble = bubbleFg.luminance() > 0.5f
            val retryBg = Color(0xFFE53935).copy(alpha = if (onDarkBubble) 0.24f else 0.14f)
            val retryFg = if (onDarkBubble) Color(0xFFFFCDD2) else Color(0xFFC62828)
            Box(
                modifier = Modifier
                    .clip(FailedRetryShape)
                    .background(retryBg)
                    .clickable(onClick = onRetryPending)
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            ) {
                Text(
                    text = "! 点击重试",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = retryFg,
                )
            }
        }
        Text(
            text = formattedTimestamp,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            color = bubbleFg.copy(alpha = 0.52f),
            maxLines = 1,
        )
    }
}

@Composable
private fun VoiceAudioBar(
    message: Message,
    file: MessageFile,
    store: AppStore,
    bubbleBg: Color,
    fgColor: Color,
    showInlineTimestamp: Boolean,
    onRetryPending: () -> Unit,
    onPlayButtonPositioned: ((LayoutCoordinates) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val scope = rememberCoroutineScope()
    val scrollMotion = LocalChatScrollMotion.current
    val cacheKey = remember(message.roomId, message.id, file) {
        MediaCacheKey.forMessageFile(message.roomId, message.id, file)
    }
    val metaRev = VoiceMetadataCache.revision
    val cachedMeta = remember(cacheKey, file.url, metaRev) {
        VoiceMetadataCache.get(cacheKey, file.url)
    }

    LaunchedEffect(cacheKey, file.url, scrollMotion) {
        val cleanUrl = file.url.trim()
        if (cleanUrl.isBlank() || cleanUrl.equals("decoding", ignoreCase = true)) return@LaunchedEffect
        val existing = VoiceMetadataCache.get(cacheKey, cleanUrl)
        if (existing != null && existing.waveform.isNotEmpty() && existing.durationMs > 0L) {
            return@LaunchedEffect
        }
        val fileSize = file.size
        val sizeLimitOk = fileSize == null || fileSize <= 3L * 1024L * 1024L
        if (!sizeLimitOk) return@LaunchedEffect
        scrollMotion?.awaitSettled()
        withContext(Dispatchers.IO) {
            val localFile = store.ensureVoiceFileCached(message.roomId, message.id, file)
            if (localFile != null && localFile.exists()) {
                DesktopAudioDecoder.analyzeFile(cacheKey, cleanUrl, localFile)
            }
        }
    }

    val isCurrent = !DesktopVoicePlaybackController.isPreviewMode &&
        DesktopVoicePlaybackController.activeMessageId == message.id
    val isPreparing = DesktopVoicePlaybackController.preparingMessageId == message.id
    val isPlaying = isCurrent && DesktopVoicePlaybackController.isPlaying
    val isPaused = isCurrent && DesktopVoicePlaybackController.isPaused

    VoiceMessageContent(
        message = message,
        file = file,
        waveform = cachedMeta?.waveform ?: file.waveform,
        durationMs = cachedMeta?.durationMs ?: 0L,
        isPreparing = isPreparing,
        isPlaying = isPlaying,
        isPaused = isPaused,
        progress = if (isCurrent) DesktopVoicePlaybackController.progress else 0f,
        currentPositionMs = if (isCurrent) DesktopVoicePlaybackController.currentPositionMs else 0L,
        isPlayed = store.isVoicePlayed(message.id),
        bubbleBg = bubbleBg,
        fgColor = fgColor,
        accentColor = liuli.brand,
        downloadProgress = store.fileDownloadProgress[cacheKey],
        showInlineTimestamp = showInlineTimestamp,
        onPlayButtonPositioned = onPlayButtonPositioned,
        inlineTimestampContent = if (showInlineTimestamp) {
            {
                BubbleTimestampRow(
                    message = message,
                    bubbleFg = fgColor,
                    onRetryPending = onRetryPending,
                )
            }
        } else {
            null
        },
        onTogglePlay = {
            DesktopVoicePlaybackController.togglePlay(
                roomId = message.roomId,
                message = message,
                file = file,
                store = store,
                scope = scope,
            )
        },
        onSeek = { frac ->
            DesktopVoicePlaybackController.seekTo(
                roomId = message.roomId,
                message = message,
                file = file,
                fraction = frac,
                store = store,
                scope = scope,
            )
        },
        modifier = modifier,
    )
}

@Composable
private fun DesktopChatVideoTile(
    message: Message,
    file: MessageFile,
    store: AppStore,
    selectionMode: Boolean,
    onToggleSelect: () -> Unit,
    onOpenVideoViewer: (DesktopVideoViewerTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val mediaCache = LocalMediaCache.current
    val scrollMotion = LocalChatScrollMotion.current
    val cacheRevision = store.cacheRevision
    val cacheKey = remember(message.roomId, message.id, file.fid, file.order, file.url) {
        MediaCacheKey.forMessageFile(message.roomId, message.id, file)
    }

    val posterUiKey = remember(cacheKey) { MediaCacheKey.videoPosterKeyFor(cacheKey) }
    // Preserve already-loaded non-null poster across unrelated cacheRevision bumps.
    var poster by remember(posterUiKey) {
        mutableStateOf(DesktopVideoPosterManager.peekCachedPosterByKey(posterUiKey))
    }

    LaunchedEffect(posterUiKey, cacheRevision, scrollMotion) {
        if (poster == null) {
            val fastPoster = DesktopVideoPosterManager.peekCachedPosterByKey(posterUiKey)
                ?: DesktopVideoPosterManager.loadCachedDiskPosterOnly(
                    mediaCache = mediaCache,
                    roomId = message.roomId,
                    messageId = message.id,
                    file = file,
                )
            if (fastPoster != null) {
                poster = fastPoster
                DesktopMediaDecodeClock.bump()
                return@LaunchedEffect
            }
            // Gate ONLY expensive ffmpeg extraction / remote probe behind scroll settle.
            scrollMotion?.awaitSettled()
            val loaded = DesktopVideoPosterManager.loadOrExtractPoster(
                mediaCache = mediaCache,
                roomId = message.roomId,
                messageId = message.id,
                file = file,
                resolveUrl = { store.resolveVideoPlaybackUrl(message.roomId, message.id, file) },
                resolveFreshUrl = { failedUrl ->
                    store.refreshRemoteMediaUrl(
                        roomId = message.roomId,
                        messageId = message.id,
                        file = file,
                        previousUrl = failedUrl,
                        persistToMessage = true,
                    )
                },
            )
            if (loaded != null) {
                poster = loaded
                DesktopMediaDecodeClock.bump()
            }
        }
    }

    val cachedMeta = remember(cacheKey, file.url, poster) {
        MediaVisualMetaCache.get(cacheKey, file.url)
    }
    val w = file.width?.takeIf { it > 0 } ?: poster?.width?.takeIf { it > 0 } ?: cachedMeta?.width
    val h = file.height?.takeIf { it > 0 } ?: poster?.height?.takeIf { it > 0 } ?: cachedMeta?.height
    val aspectRatio = if (w != null && h != null && h > 0) w.toFloat() / h.toFloat() else null
    val displaySize = remember(aspectRatio) {
        MessageVisualClassifier.computeVideoDisplaySize(aspectRatio)
    }

    val isSending = message.isSelf && message.sendStatus == SendStatus.SENDING
    val pendingProg = store.pendingVideoProgress[message.id]
    val fileProg = store.pendingFileProgress[message.id]
    val dlProgress = store.fileDownloadProgress[cacheKey]
    var localResolving by remember(cacheKey) { mutableStateOf(false) }

    val durationMs = poster?.durationMs?.takeIf { it > 0L }
        ?: cachedMeta?.durationMs?.takeIf { it > 0L }
        ?: ((file.durationSec ?: 0) * 1000L)
    val badgeParts = buildList {
        if (pendingProg != null) {
            val pct = pendingProg.progress?.takeIf { it < 0.999f }?.let { " ${(it * 100).roundToInt()}%" }.orEmpty()
            add("${pendingProg.stageLabel}$pct")
        } else if (dlProgress != null) {
            add("下载中 ${(dlProgress * 100).roundToInt()}%")
        } else if (localResolving) {
            add("打开中…")
        } else {
            if (durationMs > 0L) add(OutgoingMediaPolicy.formatDurationClock(durationMs))
            file.size?.takeIf { it > 0L }?.let { add(formatMediaBytes(it)) }
            if (isEmpty()) add(if (isSending) "发送中…" else "视频")
        }
    }

    val isBusy = pendingProg != null || dlProgress != null || localResolving || isSending
    val busyProgress = pendingProg?.progress?.takeIf { it < 0.999f }
        ?: fileProg?.takeIf { it < 0.999f }
        ?: dlProgress

    Box(
        modifier = modifier
            .size(displaySize.widthDp.dp, displaySize.heightDp.dp)
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF1A2230), Color(0xFF10151F)),
                ),
            )
            .desktopInAppDraggable(
                enabled = !selectionMode && !message.deleted,
                key = "${message.id}_${file.fid}_${file.url}",
            ) {
                DesktopDragPayload.MessageVideo(
                    roomId = message.roomId,
                    messageId = message.id,
                    file = file,
                )
            }
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(enabled = selectionMode || (!isSending && pendingProg == null)) {
                if (selectionMode) {
                    onToggleSelect()
                } else if (store.prefsState.videoPlaybackMode == VideoPlaybackMode.EXTERNAL) {
                    if (!localResolving) {
                        localResolving = true
                        scope.launch {
                            try {
                                store.resolveAndCacheVideoFile(message.roomId, message.id, file)
                                    .onSuccess { localFile ->
                                        if (!DesktopPlatform.openFileWithSystem(localFile)) {
                                            DesktopPlatform.openDirectoryInFileManager(localFile)
                                        }
                                    }
                                    .onFailure { err ->
                                        store.emitLocalToast(err.message ?: "无法打开视频")
                                    }
                            } finally {
                                localResolving = false
                            }
                        }
                    }
                } else {
                    onOpenVideoViewer(DesktopVideoViewerTarget(message.roomId, message.id, file))
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val posterBmp = poster?.bitmap
        if (posterBmp != null) {
            Image(
                bitmap = posterBmp,
                contentDescription = file.name ?: "视频",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Top-left duration/size/stage pill
        Text(
            text = badgeParts.joinToString(" · "),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(7.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.Black.copy(alpha = 0.56f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )

        // Centered play button or progress spinner
        if (isBusy) {
            MediaLoadingSpinner(
                progress = busyProgress,
                size = 46.dp,
            )
        } else {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.54f))
                    .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                VideoVectorPlayIcon(
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

internal fun resolveCachedMessageFile(
    mediaCache: MediaCacheManager?,
    roomId: Long,
    messageId: String,
    file: MessageFile,
): java.io.File? {
    if (file.url.startsWith("file://")) {
        val path = DesktopPlatform.fileUriToPath(file.url) ?: file.url.removePrefix("file://")
        val local = java.io.File(path)
        if (local.exists() && local.isFile) return local
    }
    if (mediaCache == null) return null
    val cacheKey = MediaCacheKey.forMessageFile(roomId, messageId, file)
    return mediaCache.getCachedFile(cacheKey, touchAccess = false)
        ?: file.url.takeIf { it.isNotBlank() }?.let { mediaCache.getCachedFileByUrl(it, touchAccess = false) }
}

@Composable
private fun FileAttachmentCard(
    message: Message,
    file: MessageFile,
    store: AppStore,
    bubbleFg: Color,
    selectionMode: Boolean,
    onToggleSelect: () -> Unit,
    onRetryPending: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val cacheKey = remember(message.roomId, message.id, file.fid, file.order, file.url) {
        MediaCacheKey.forMessageFile(message.roomId, message.id, file)
    }
    val isSending = message.isSelf && message.sendStatus == SendStatus.SENDING
    val isFailed = message.isSelf && message.sendStatus == SendStatus.FAILED
    val uploadProgress = if (isSending) store.pendingFileProgress[message.id] else null
    val dlProgress = store.fileDownloadProgress[cacheKey]
    var cached by remember(cacheKey, file.url, store.cacheRevision) {
        mutableStateOf(store.mediaCache?.isCached(cacheKey) == true)
    }
    LaunchedEffect(cacheKey, file.url, store.cacheRevision, dlProgress == null) {
        val resolved = withContext(mediaFileIoDispatcher) {
            resolveCachedMessageFile(store.mediaCache, message.roomId, message.id, file) != null
        }
        if (cached != resolved) {
            cached = resolved
        }
    }
    val fileSizeText = file.size?.takeIf { it > 0L }?.let(::formatMediaBytes)
    val subText = when {
        isSending && uploadProgress != null && uploadProgress < 0.999f ->
            listOfNotNull(fileSizeText, "上传中 ${(uploadProgress * 100).roundToInt().coerceIn(0, 100)}%").joinToString(" · ")
        isSending ->
            listOfNotNull(fileSizeText, "发送中…").joinToString(" · ")
        isFailed ->
            listOfNotNull(fileSizeText, "发送失败，点击重试").joinToString(" · ")
        dlProgress != null -> "下载中 ${(dlProgress * 100).roundToInt()}%"
        cached -> listOfNotNull(fileSizeText, "已缓存").joinToString(" · ")
        else -> listOfNotNull(fileSizeText, "点击下载").joinToString(" · ")
    }
    Row(
        modifier = modifier
            .widthIn(max = 340.dp)
            .fillMaxWidth()
            .clip(AttachmentCardShape)
            .background(bubbleFg.copy(alpha = 0.08f))
            .desktopInAppDraggable(
                enabled = !selectionMode && !message.deleted && !isSending,
                key = "${message.id}_${file.fid}_${file.url}",
            ) {
                DesktopDragPayload.MessageAttachmentFile(
                    roomId = message.roomId,
                    messageId = message.id,
                    file = file,
                )
            }
            .clickable(enabled = selectionMode || isFailed || !isSending) {
                when {
                    selectionMode -> onToggleSelect()
                    isFailed -> onRetryPending()
                    !isSending -> store.downloadAndOpenFile(message.roomId, message.id, file) { localFile, _ ->
                        if (!DesktopPlatform.openFileWithSystem(localFile)) {
                            DesktopPlatform.openDirectoryInFileManager(localFile)
                        }
                    }
                }
            }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(34.dp),
            contentAlignment = Alignment.Center,
        ) {
            when {
                isSending -> MediaLoadingSpinner(
                    progress = uploadProgress?.takeIf { it < 0.999f },
                    size = 34.dp,
                    strokeWidth = 2.5.dp,
                    showBackdrop = true,
                )
                dlProgress != null -> MediaLoadingSpinner(
                    progress = dlProgress,
                    size = 34.dp,
                    strokeWidth = 2.5.dp,
                    showBackdrop = true,
                )
                else -> Icon(
                    imageVector = MiuixIcons.File,
                    contentDescription = null,
                    tint = liuli.brand,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.name?.takeIf { it.isNotBlank() } ?: "未知文件",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = bubbleFg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subText,
                fontSize = 11.sp,
                color = bubbleFg.copy(alpha = 0.68f),
            )
        }
    }
}

private fun formatMediaBytes(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
    else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}

@Composable
private fun ForwardMessageCard(
    card: ForwardCardInfo,
    fgColor: Color,
    accentColor: Color,
    onClick: () -> Unit,
) {
    val textOptions = LocalChatTextDisplayOptions.current
    val hasAt = remember(card.previewLines) { card.previewLines.any { MessageFormatter.hasAtMarkup(it) } }
    val mentionLookup = if (hasAt) LocalMentionDisplayLookup.current else MentionDisplayLookup.Empty
    val previewLines = remember(card.previewLines, textOptions, mentionLookup) {
        card.previewLines.map { line ->
            val resolvedLine = if (mentionLookup.isEmpty) {
                line
            } else {
                MessageFormatter.resolvePlaceholderMentions(line, mentionLookup::resolve)
            }
            MessageTextPostProcessor.processPlainPreviewText(
                MessageFormatter.toPlainPreviewText(resolvedLine),
                textOptions,
            )
        }
    }
    Column(
        modifier = Modifier
            .widthIn(max = 360.dp)
            .fillMaxWidth()
            .padding(bottom = 4.dp)
            .clip(AttachmentCardShape)
            .background(fgColor.copy(alpha = 0.08f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            text = card.title.ifBlank { "合并转发记录" },
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = fgColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (previewLines.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            previewLines.forEach { plainLine ->
                Text(
                    text = plainLine,
                    fontSize = 12.sp,
                    color = fgColor.copy(alpha = 0.76f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(fgColor.copy(alpha = 0.16f)),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = card.footer.ifBlank { "点击查看详情" },
            fontSize = 11.sp,
            color = accentColor,
        )
    }
}

@Composable
private fun RichAppCard(
    card: RichCardInfo,
    fgColor: Color,
    accentColor: Color,
    cacheRevision: Int,
    onViewSource: () -> Unit,
    onClick: () -> Unit,
) {
    var thumbFailed by remember(card.previewUrl, cacheRevision) { mutableStateOf(false) }
    var iconFailed by remember(card.iconUrl, cacheRevision) { mutableStateOf(false) }
    val hostHint = remember(card.jumpUrl) {
        card.jumpUrl?.let { raw ->
            runCatching { URI(raw).host?.removePrefix("www.")?.takeIf { it.isNotBlank() } }.getOrNull()
        }
    }

    Column(
        modifier = Modifier
            .widthIn(min = 210.dp, max = 360.dp)
            .fillMaxWidth()
            .padding(bottom = 4.dp)
            .clip(AttachmentCardShape)
            .background(fgColor.copy(alpha = 0.08f))
            .border(0.5.dp, fgColor.copy(alpha = 0.10f), AttachmentCardShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 9.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val iconUrl = card.iconUrl?.takeIf { it.isNotBlank() }
            if (iconUrl != null && !iconFailed) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CardIconShape),
                ) {
                    val cardIconMaxDimPx = quantizeDecodeDimensionPx(18f, LocalDensity.current.density, minPx = 48, maxPx = 96)
                    CachedMediaImage(
                        cacheKey = MediaCacheKey.forUrl(iconUrl),
                        roomId = 0L,
                        messageId = "",
                        category = MediaCacheCategory.PHOTOS,
                        url = iconUrl,
                        contentScale = ContentScale.Crop,
                        animated = false,
                        refreshToken = cacheRevision.toLong(),
                        maxDimensionPx = cardIconMaxDimPx,
                        showLoadingSpinner = false,
                        onError = { iconFailed = true },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = card.sourceTag ?: card.appLabel,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (!card.jumpUrl.isNullOrBlank()) "打开 ↗" else "详情",
                fontSize = 11.sp,
                color = fgColor.copy(alpha = 0.6f),
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable {
                        if (!card.jumpUrl.isNullOrBlank()) onClick() else onViewSource()
                    }
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(fgColor.copy(alpha = 0.08f)),
        )
        Spacer(modifier = Modifier.height(7.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = card.title.ifBlank { "分享卡片" },
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = fgColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (card.desc.isNotBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = card.desc,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = fgColor.copy(alpha = 0.76f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!hostHint.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = hostHint,
                        fontSize = 11.sp,
                        color = fgColor.copy(alpha = 0.52f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val previewUrl = card.previewUrl?.takeIf { it.isNotBlank() }
            if (previewUrl != null && !thumbFailed) {
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CardThumbShape)
                        .background(fgColor.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center,
                ) {
                    val cardPreviewMaxDimPx = quantizeDecodeDimensionPx(72f, LocalDensity.current.density, minPx = 128, maxPx = 256)
                    CachedMediaImage(
                        cacheKey = MediaCacheKey.forUrl(previewUrl),
                        roomId = 0L,
                        messageId = "",
                        category = MediaCacheCategory.PHOTOS,
                        url = previewUrl,
                        contentDescription = card.title,
                        contentScale = ContentScale.Crop,
                        animated = false,
                        refreshToken = cacheRevision.toLong(),
                        maxDimensionPx = cardPreviewMaxDimPx,
                        spinnerSize = 24.dp,
                        onError = { thumbFailed = true },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun BotButtonGrid(
    messageId: String,
    rows: List<List<MessageButton>>,
    fgColor: Color,
    accentColor: Color,
    selectionMode: Boolean,
    onClickButton: (MessageButton) -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val visitedKeys = remember(messageId) { mutableStateMapOf<String, Boolean>() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        rows.forEachIndexed { rIdx, row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                row.forEachIndexed { bIdx, button ->
                    val key = "$rIdx:$bIdx"
                    val isVisited = visitedKeys[key] == true
                    val visitedLabel = button.visitedLabel?.takeIf { it.isNotBlank() }
                    val label = if (isVisited && visitedLabel != null) {
                        visitedLabel
                    } else {
                        button.label
                    }
                    val isExternal = MessageFormatter.isExternalHttpUrl(button.url)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(BotButtonShape)
                            .background(accentColor.copy(alpha = 0.14f))
                            .border(
                                width = 0.75.dp,
                                color = accentColor.copy(alpha = 0.34f),
                                shape = BotButtonShape,
                            )
                            .clickable(enabled = button.url.isNotBlank()) {
                                if (!selectionMode) {
                                    visitedKeys[key] = true
                                }
                                onClickButton(button)
                            }
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (isExternal) "$label ↗" else label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (fgColor == liuli.onBrand) fgColor else accentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun ReactionBar(
    roomId: Long,
    messageId: String,
    reactions: List<MessageReaction>,
    onToggle: (MessageReaction) -> Unit,
    onOpenUsers: ((DesktopReactionUsersAnchor) -> Unit)? = null,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
) {
    val liuli = LocalLiuliPalette.current
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        reactions.forEach { reaction ->
            val bg = if (reaction.isClicked) {
                liuli.brand.copy(alpha = 0.24f)
            } else {
                liuli.acrylicElevated.copy(alpha = 0.72f)
            }
            val border = if (reaction.isClicked) liuli.brand else liuli.hairline
            val pillCoordsRef = remember(messageId, reaction.type, reaction.id) { arrayOf<LayoutCoordinates?>(null) }
            Row(
                modifier = Modifier
                    .onPlaced { pillCoordsRef[0] = it }
                    .then(
                        if (onOpenUsers != null) {
                            Modifier.onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { event ->
                                if (event.buttons.isSecondaryPressed) {
                                    val change = event.changes.firstOrNull() ?: return@onPointerEvent
                                    if (change.isConsumed) return@onPointerEvent
                                    change.consume()
                                    val coords = pillCoordsRef[0]?.takeIf { it.isAttached }
                                    val pointerInRoot = coords?.localToRoot(change.position) ?: change.position
                                    val pillBoundsInRoot = coords?.boundsInRoot() ?: Rect(pointerInRoot, Size.Zero)
                                    onOpenUsers(
                                        DesktopReactionUsersAnchor(
                                            roomId = roomId,
                                            messageId = messageId,
                                            reaction = reaction,
                                            pillBoundsInRoot = pillBoundsInRoot,
                                            pointerInRoot = pointerInRoot,
                                        ),
                                    )
                                }
                            }
                        } else {
                            Modifier
                        },
                    )
                    .clip(CircleShape)
                    .background(bg)
                    .border(1.dp, border, CircleShape)
                    .then(if (interactive) Modifier.clickable { onToggle(reaction) } else Modifier)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val faceId = if (reaction.type == 1) reaction.id.trim().toIntOrNull() else null
                val animatedCodepoint = if (faceId == null && LocalAnimatedEmojiEnabled.current) {
                    AnimatedEmojiCatalog.resolveReactionCodepoint(reaction.id, reaction.type, reaction.emoji)
                } else {
                    null
                }
                when {
                    faceId != null && faceId in QqFaceCatalog.availableAssetIds -> {
                        BundledQqFace(
                            faceId = faceId,
                            contentDescription = QqFaceCatalog.reactionContentDescription(
                                reaction.id,
                                reaction.type,
                                reaction.emoji,
                            ),
                            animated = true,
                            targetSizeDp = 16.dp,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = reaction.count.toString(),
                            fontSize = 12.sp,
                            color = if (reaction.isClicked) liuli.brand else liuli.onGlassSecondary,
                        )
                    }

                    animatedCodepoint != null -> {
                        DesktopAnimatedEmojiView(
                            codepoint = animatedCodepoint,
                            fallbackEmoji = reaction.emoji,
                            fallbackFontSizeSp = 12f,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = reaction.count.toString(),
                            fontSize = 12.sp,
                            color = if (reaction.isClicked) liuli.brand else liuli.onGlassSecondary,
                        )
                    }

                    else -> {
                        Text(
                            text = "${reaction.emoji} ${reaction.count}",
                            fontSize = 12.sp,
                            color = if (reaction.isClicked) liuli.brand else liuli.onGlassSecondary,
                        )
                    }
                }
            }
        }
    }
}
