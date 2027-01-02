// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.graphics.drawable.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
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
import coil3.DrawableImage
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.transitionFactory
import coil3.size.Precision
import coil3.size.Scale
import coil3.transition.Transition
import im.yunluo7.hikaria.HikariaApplication
import im.yunluo7.hikaria.data.ImageContainerInspector
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.formatStorageSize
import im.yunluo7.hikaria.model.ForwardCardInfo
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageButton
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.ReplyPreview
import im.yunluo7.hikaria.model.RichCardInfo
import im.yunluo7.hikaria.model.SendStatus
import im.yunluo7.hikaria.model.SenderBadge
import im.yunluo7.hikaria.protocol.AnimatedEmojiCatalog
import im.yunluo7.hikaria.protocol.AnimatedEmojiLayoutPolicy
import im.yunluo7.hikaria.protocol.DecodedMediaMeta
import im.yunluo7.hikaria.protocol.FormattedSegment
import im.yunluo7.hikaria.protocol.ImageVisualKind
import im.yunluo7.hikaria.protocol.LocalMentionDisplayLookup
import im.yunluo7.hikaria.protocol.MediaVisualMetaCache
import im.yunluo7.hikaria.protocol.MentionDisplayLookup
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageMarkdownParser
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.protocol.OutgoingMediaPolicy
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import im.yunluo7.hikaria.protocol.ReplyDisplayInfo
import im.yunluo7.hikaria.protocol.ReplyMediaKind
import im.yunluo7.hikaria.protocol.ReplyPreviewFormatter
import im.yunluo7.hikaria.protocol.StandaloneFaceContent
import im.yunluo7.hikaria.protocol.VoiceMetadataCache
import im.yunluo7.hikaria.ui.components.LocalChatWallpaperStyle
import im.yunluo7.hikaria.ui.components.MessageBubbleGrouping
import im.yunluo7.hikaria.ui.components.CHAT_BUBBLE_TAIL_WIDTH_DP
import im.yunluo7.hikaria.ui.components.ChatBubbleShape
import im.yunluo7.hikaria.ui.components.ChatBubbleWidthPolicy
import im.yunluo7.hikaria.ui.components.chatPhotoShape
import im.yunluo7.hikaria.ui.components.chatSenderNameColor
import im.yunluo7.hikaria.ui.media.AnimatedEmojiLottie
import im.yunluo7.hikaria.ui.media.AnimatedMediaImage
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.InteractiveAnimatedEmoji
import im.yunluo7.hikaria.ui.media.QqSuperEmojiLottie
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.media.StaticOnlyCrossfadeTransitionFactory
import im.yunluo7.hikaria.ui.media.VideoPosterManager
import im.yunluo7.hikaria.ui.media.chatMediaDisplaySize
import im.yunluo7.hikaria.ui.theme.LocalAnimatedEmojiEnabled
import im.yunluo7.hikaria.ui.theme.LocalAnimationsActive
import im.yunluo7.hikaria.ui.theme.LocalAppFontFamily
import im.yunluo7.hikaria.ui.theme.LocalCacheRevisionProvider
import im.yunluo7.hikaria.ai.AiAssistantDisplayStyle
import im.yunluo7.hikaria.ui.components.AiAssistantBubbleFooter
import im.yunluo7.hikaria.ui.components.AiAssistantBubbleHeader
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.LocalAiAssistantMessageBridge
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import im.yunluo7.hikaria.ui.theme.LocalChatFontSizeSp
import im.yunluo7.hikaria.ui.theme.LocalChatMediaPreviewScale
import im.yunluo7.hikaria.ui.theme.LocalChatTextDisplayOptions
import im.yunluo7.hikaria.ui.theme.LocalIsOnWifiNetwork
import im.yunluo7.hikaria.ui.theme.LocalLoadOriginalImagesByDefault
import im.yunluo7.hikaria.ui.theme.LocalShowMessageSeconds
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.File
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Messages
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.net.URI
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

internal data class InlineTimestampLayoutSpec(
    val width: Int,
    val height: Int,
    val timeY: Int,
    val isInline: Boolean,
)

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
    ) { measurables, constraints ->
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

@Composable
private fun BubbleStackedContentLayout(
    headerContent: (@Composable () -> Unit)?,
    replyContent: (@Composable () -> Unit)?,
    bodyContent: (@Composable () -> Unit)?,
    timestampContent: (@Composable () -> Unit)?,
    buttonsContent: (@Composable () -> Unit)? = null,
    defaultButtonsMaxWidth: Dp = 320.dp,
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
    ) { measurables, constraints ->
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

private val HighlightStickerShape = RoundedCornerShape(14.dp)
private const val MAX_INLINE_ANIMATED_DECODE_PX = 720
private const val MAX_INLINE_STATIC_DECODE_PX = 1280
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
private val FramelessHeaderScrimShape = RoundedCornerShape(8.dp)
private val VideoPlaceholderBrush = Brush.verticalGradient(
    colors = listOf(Color(0xFF1B2230), Color(0xFF10141D)),
)
private val ReplyAudioBarHeights = floatArrayOf(0.38f, 0.78f, 0.56f, 0.88f)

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

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun MessageVisualContent(
    message: Message,
    forwardCard: ForwardCardInfo?,
    richCard: RichCardInfo? = null,
    displayBody: String,
    resolvedReplyTo: ReplyPreview? = message.replyTo,
    isHighlighted: Boolean,
    isRecalled: Boolean = false,
    isSearchActive: Boolean,
    multiSelectMode: Boolean,
    isVoicePreparing: Boolean,
    isVoicePlaying: Boolean,
    isVoicePaused: Boolean = false,
    voiceProgress: Float = 0f,
    voicePositionMs: Long = 0L,
    isVoicePlayed: Boolean = true,
    cacheRevision: Int,
    fileDownloadProgressFor: (String) -> Float? = { null },
    videoStageProgress: Pair<String, Float>? = null,
    fileUploadProgress: Float? = null,
    onResolveFileUrl: (MessageFile, (String) -> Unit) -> Unit = { _, _ -> },
    isFileCached: (MessageFile) -> Boolean,
    onToggleSelect: () -> Unit,
    onLocateInContext: () -> Unit,
    onToggleVoice: (MessageFile) -> Unit,
    onSeekVoice: (MessageFile, Float) -> Unit = { _, _ -> },
    onPrefetchVoice: (MessageFile) -> Unit = {},
    onPreviewImage: (MessageFile, Boolean) -> Unit,
    onOpenFile: (MessageFile) -> Unit,
    onOpenForward: (ForwardCardInfo) -> Unit,
    onOpenCardUrl: (String) -> Unit = {},
    onViewCardSource: () -> Unit = {},
    onButtonClick: (MessageButton) -> Unit = {},
    onMarkdownLinkClick: (String) -> Unit = {},
    onAutoRenewImage: () -> Unit,
    onAutoRenewReplyImage: () -> Unit = {},
    onJumpToReply: (String) -> Unit,
    onRetryPending: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    previewMode: Boolean = false,
    isFocusedForTextSelection: Boolean = false,
    focusedTextSelectionHost: FocusedMessageTextSelectionHost? = null,
    grouping: MessageBubbleGrouping = MessageBubbleGrouping(),
    senderHeader: BubbleSenderHeader? = null,
    showRawMarkdown: Boolean = false,
    onTextPositioned: ((LayoutCoordinates) -> Unit)? = null,
    onReplyPositioned: ((LayoutCoordinates) -> Unit)? = null,
    onVoicePlayButtonPositioned: ((LayoutCoordinates) -> Unit)? = null,
) {
    val chatColors = LocalChatColors.current
    val mediaPreviewScale = LocalChatMediaPreviewScale.current
    val bubbleShape = remember(message.isSelf, grouping) {
        ChatBubbleShape(
            isSelf = message.isSelf,
            isTopNear = grouping.isTopNear,
            isBottomNear = grouping.isBottomNear,
        )
    }
    val tailInsetStart = if (message.isSelf) 0.dp else CHAT_BUBBLE_TAIL_WIDTH_DP.dp
    val tailInsetEnd = if (message.isSelf) CHAT_BUBBLE_TAIL_WIDTH_DP.dp else 0.dp
    val bubbleBg = if (message.isSelf) chatColors.myBubble else chatColors.otherBubble
    val effectiveBubbleBg = if (isRecalled) {
        bubbleBg.copy(alpha = if (chatColors.isDark) 0.78f else 0.86f)
    } else {
        bubbleBg
    }
    val bubbleFg = if (message.isSelf) chatColors.onMyBubble else chatColors.onOtherBubble
    val isSending = message.isSelf && message.sendStatus == SendStatus.SENDING
    val recallBorderColor = chatColors.mentionAccent.copy(alpha = if (chatColors.isDark) 0.78f else 0.72f)
    val subtleHairlineColor = if (!chatColors.isDark && !isHighlighted && !isRecalled) {
        Color.Black.copy(alpha = 0.06f)
    } else {
        null
    }

    val detectedStickerFlags = remember(message.id) { mutableStateMapOf<Int, Boolean>() }
    val detectedAnimatedFlags = remember(message.id) { mutableStateMapOf<Int, Boolean>() }
    val detectedRatios = remember(message.id) { mutableStateMapOf<Int, Float>() }

    val animatedEmojiEnabled = LocalAnimatedEmojiEnabled.current
    val standaloneFace = remember(displayBody, message.files.size, forwardCard, animatedEmojiEnabled) {
        if (message.files.isEmpty() && forwardCard == null) {
            MessageFormatter.parseStandaloneFaceContent(
                displayBody,
                allowUnicodeEmoji = animatedEmojiEnabled,
            )
        } else {
            null
        }
    }

    val rememberedFileKeys = remember(message.roomId, message.id, message.files) {
        message.files.map { MediaCacheKey.forMessageFile(message.roomId, message.id, it) }
    }

    fun cachedMetaFor(index: Int, file: MessageFile): DecodedMediaMeta? =
        MediaVisualMetaCache.get(
            cacheKey = rememberedFileKeys.getOrNull(index) ?: MediaCacheKey.forMessageFile(message.roomId, message.id, file),
            url = file.url,
        )

    fun isEffectiveSticker(index: Int, file: MessageFile): Boolean =
        detectedStickerFlags[index]
            ?: when {
                MessageVisualClassifier.isDeclaredSticker(file) -> true
                MessageVisualClassifier.isExplicitQqPhoto(file) -> false
                else -> cachedMetaFor(index, file)?.isSticker ?: false
            }

    fun effectiveRatio(index: Int, file: MessageFile): Float? =
        detectedRatios[index]
            ?: if ((file.width ?: 0) > 0 && (file.height ?: 0) > 0) {
                file.width!!.toFloat() / file.height!!.toFloat()
            } else {
                cachedMetaFor(index, file)?.let { m ->
                    if (m.width > 0 && m.height > 0) m.width.toFloat() / m.height.toFloat() else null
                }
            }

    fun effectiveAnimated(index: Int, file: MessageFile): Boolean =
        detectedAnimatedFlags[index]
            ?: cachedMetaFor(index, file)?.isAnimated
            ?: false

    val allImages = message.files.isNotEmpty() && message.files.all { it.isImage }
    val allVideos = message.files.isNotEmpty() && message.files.all { it.isVideo }
    val isRedundantVideoCaption = remember(displayBody, message.files) {
        OutgoingMediaPolicy.isRedundantVideoFileNameContent(displayBody, message.files)
    }
    val allEffectiveStickers = allImages && message.files.indices.all { idx ->
        isEffectiveSticker(idx, message.files[idx])
    }

    val effectiveTextBody = remember(
        message.id,
        message.hikariaMarkdown,
        message.system,
        message.deleted,
        displayBody,
        isRecalled,
    ) {
        MessageMarkdownParser.resolveEffectiveMarkdownBody(
            message = message,
            displayBody = displayBody,
            antiRecallEnabled = isRecalled,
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
        isRecalled,
    ) {
        MessageMarkdownParser.canRenderMessageAsMarkdown(
            message = message,
            displayBody = displayBody,
            richCard = richCard,
            antiRecallEnabled = isRecalled,
        )
    }
    val useMarkdown = isMarkdownCandidate && !showRawMarkdown

    val hasSpecialBubbleContent = forwardCard != null || richCard != null || message.buttonRows.isNotEmpty() || useMarkdown
    val mode = when {
        (displayBody.isBlank() && !hasSpecialBubbleContent && allEffectiveStickers) ||
            (standaloneFace != null && !hasSpecialBubbleContent) ->
            MessageVisualMode.FRAMELESS_STICKER
        displayBody.isBlank() && !hasSpecialBubbleContent && allImages ->
            MessageVisualMode.FRAMELESS_PHOTO
        allVideos && !hasSpecialBubbleContent && (displayBody.isBlank() || isRedundantVideoCaption) ->
            MessageVisualMode.FRAMELESS_VIDEO
        displayBody.isNotBlank() && !hasSpecialBubbleContent && (allImages || allVideos) ->
            MessageVisualMode.MEDIA_WITH_CAPTION
        else -> MessageVisualMode.STANDARD_BUBBLE
    }

    val suppressBubbleInteractions = previewMode || isFocusedForTextSelection
    val primaryColor = MiuixTheme.colorScheme.primary
    val markdownLinkColor = remember(message.isSelf, effectiveBubbleBg, bubbleFg, primaryColor) {
        if (
            message.isSelf &&
            kotlin.math.abs(effectiveBubbleBg.luminance() - primaryColor.luminance()) < 0.16f
        ) {
            bubbleFg
        } else {
            primaryColor
        }
    }
    val bubbleSelectionColors = remember(message.isSelf, effectiveBubbleBg, bubbleFg, primaryColor) {
        val accent = if (
            message.isSelf &&
            kotlin.math.abs(effectiveBubbleBg.luminance() - primaryColor.luminance()) < 0.16f
        ) {
            bubbleFg
        } else {
            primaryColor
        }
        TextSelectionColors(
            handleColor = accent,
            backgroundColor = accent.copy(alpha = 0.30f),
        )
    }

    val currentSuppressBubbleInteractions by rememberUpdatedState(suppressBubbleInteractions)
    val currentMultiSelectMode by rememberUpdatedState(multiSelectMode)
    val currentIsSearchActive by rememberUpdatedState(isSearchActive)
    val currentOnToggleSelect by rememberUpdatedState(onToggleSelect)
    val currentOnLocateInContext by rememberUpdatedState(onLocateInContext)
    val currentOnLongClick by rememberUpdatedState(onLongClick)

    val onPassiveClick: () -> Unit = remember {
        {
            if (!currentSuppressBubbleInteractions) {
                when {
                    currentMultiSelectMode -> currentOnToggleSelect()
                    currentIsSearchActive -> currentOnLocateInContext()
                }
            }
        }
    }
    val onLongPressAction: () -> Unit = remember {
        {
            if (!currentSuppressBubbleInteractions && !currentMultiSelectMode) currentOnLongClick()
        }
    }

    fun onMediaDecoded(index: Int, file: MessageFile, width: Int, height: Int, animated: Boolean) {
        val cacheKey = rememberedFileKeys.getOrNull(index) ?: MediaCacheKey.forMessageFile(message.roomId, message.id, file)
        val existingMeta = MediaVisualMetaCache.get(cacheKey, file.url)
        if (width > 0 && height > 0) {
            val newRatio = width.toFloat() / height.toFloat()
            val oldRatio = effectiveRatio(index, file)
            if (oldRatio == null || kotlin.math.abs(newRatio - oldRatio) > 0.01f) {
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

    when (mode) {
        MessageVisualMode.FRAMELESS_STICKER -> {
            NonInlineSection {
                Column(
                    modifier = modifier.padding(start = tailInsetStart, end = tailInsetEnd),
                    horizontalAlignment = if (message.isSelf) Alignment.End else Alignment.Start,
                ) {
                    senderHeader?.let { header ->
                        FramelessSenderHeader(
                            header = header,
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }
                    resolvedReplyTo?.let { reply ->
                        StandaloneReplyCard(
                            roomId = message.roomId,
                            reply = reply,
                            isSelf = message.isSelf,
                            cacheRevision = cacheRevision,
                            onAutoRenewReplyImage = { if (!previewMode) onAutoRenewReplyImage() },
                            onClick = { if (!previewMode) onJumpToReply(reply.messageId) },
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .then(
                                when {
                                    isHighlighted && !previewMode -> Modifier
                                        .clip(HighlightStickerShape)
                                        .border(2.dp, MiuixTheme.colorScheme.primary, HighlightStickerShape)
                                        .padding(2.dp)
                                    isRecalled -> Modifier
                                        .dashedOutlineBorder(1.5.dp, recallBorderColor, HighlightStickerShape)
                                        .padding(4.dp)
                                    else -> Modifier
                                },
                            ),
                    ) {
                        val context = LocalContext.current
                        val density = LocalDensity.current
                        when (standaloneFace) {
                            is StandaloneFaceContent.SuperEmoji -> {
                                var replayToken by remember(message.id, standaloneFace.faceId, standaloneFace.resultId) {
                                    mutableIntStateOf(0)
                                }
                                val resultLabel = remember(standaloneFace.faceId, standaloneFace.resultId) {
                                    QqFaceCatalog.formatSuperEmojiResultLabel(
                                        standaloneFace.faceId,
                                        standaloneFace.resultId,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(132.dp)
                                        .combinedClickable(
                                            onClick = {
                                                if (!previewMode && !multiSelectMode && !isSearchActive) {
                                                    replayToken += 1
                                                } else {
                                                    onPassiveClick()
                                                }
                                            },
                                            onLongClick = onLongPressAction,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    QqSuperEmojiLottie(
                                        faceId = standaloneFace.faceId,
                                        resultId = standaloneFace.resultId,
                                        label = standaloneFace.label,
                                        replayToken = replayToken,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    if (resultLabel != null) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(start = 4.dp, bottom = 4.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.56f))
                                                .padding(horizontal = 8.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                text = resultLabel,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color.White,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }

                            is StandaloneFaceContent.Faces -> {
                                val size = if (standaloneFace.faces.size == 1) 88.dp else 48.dp
                                val sizePx = with(density) { size.roundToPx().coerceAtLeast(1) }
                                Row(
                                    modifier = Modifier.combinedClickable(
                                        onClick = onPassiveClick,
                                        onLongClick = onLongPressAction,
                                    ),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    standaloneFace.faces.forEach { face ->
                                        val uri = QqFaceCatalog.assetUri(face.id)
                                        val faceReq = remember(context, uri, sizePx) {
                                            uri?.let {
                                                ImageRequest.Builder(context)
                                                    .data(it)
                                                    .size(sizePx, sizePx)
                                                    .scale(Scale.FIT)
                                                    .precision(Precision.INEXACT)
                                                    .crossfade(false)
                                                    .build()
                                            }
                                        }
                                        if (faceReq != null) {
                                            AsyncImage(
                                                model = faceReq,
                                                contentDescription = face.label,
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier.size(size),
                                            )
                                        }
                                    }
                                }
                            }

                            is StandaloneFaceContent.UnicodeEmojis -> {
                                val items = standaloneFace.items
                                val isSingleAnimated = items.size == 1 && items[0].codepoint != null
                                val sizeDp = AnimatedEmojiLayoutPolicy.standaloneEmojiSizeDp(
                                    count = items.size,
                                    isSingleAnimated = isSingleAnimated,
                                ).dp
                                val interactive = !previewMode && !multiSelectMode && !isSearchActive
                                if (items.size == 1) {
                                    val item = items[0]
                                    val cp = item.codepoint
                                    if (cp != null) {
                                        InteractiveAnimatedEmoji(
                                            codepoint = cp,
                                            fallbackEmoji = item.emoji,
                                            sizeDp = sizeDp,
                                            interactive = interactive,
                                            onLongClick = onLongPressAction,
                                            onPassiveClick = onPassiveClick,
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(sizeDp)
                                                .combinedClickable(
                                                    onClick = onPassiveClick,
                                                    onLongClick = onLongPressAction,
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(text = item.emoji, fontSize = 52.sp)
                                        }
                                    }
                                } else {
                                    FlowRow(
                                        modifier = Modifier
                                            .widthIn(max = 264.dp)
                                            .combinedClickable(
                                                onClick = onPassiveClick,
                                                onLongClick = onLongPressAction,
                                            ),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        items.forEach { item ->
                                            val cp = item.codepoint
                                            if (cp != null) {
                                                InteractiveAnimatedEmoji(
                                                    codepoint = cp,
                                                    fallbackEmoji = item.emoji,
                                                    sizeDp = sizeDp,
                                                    interactive = interactive,
                                                    onLongClick = onLongPressAction,
                                                    onPassiveClick = onPassiveClick,
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier.size(sizeDp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(text = item.emoji, fontSize = (sizeDp.value * 0.80f).sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            null -> {
                                val maxStickerDim = if (message.files.size == 1) 148f else 112f
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    message.files.forEachIndexed { idx, file ->
                                        ChatStickerItem(
                                            roomId = message.roomId,
                                            messageId = message.id,
                                            cacheRevision = cacheRevision,
                                            file = file,
                                            ratio = effectiveRatio(idx, file),
                                            maxDimDp = maxStickerDim,
                                            isAnimated = effectiveAnimated(idx, file),
                                            isSending = isSending,
                                            onDecoded = { w, h, anim -> onMediaDecoded(idx, file, w, h, anim) },
                                            onClick = {
                                                if (previewMode) return@ChatStickerItem
                                                when {
                                                    multiSelectMode -> onToggleSelect()
                                                    isSearchActive -> onLocateInContext()
                                                    else -> onPreviewImage(file, true)
                                                }
                                            },
                                            onErrorRetry = { if (!previewMode) onAutoRenewImage() },
                                            onLongClick = onLongPressAction,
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
                            onRetryPending = { if (!previewMode) onRetryPending() },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = timestampInset, bottom = timestampInset),
                        )
                    }
                }
            }
        }

        MessageVisualMode.FRAMELESS_PHOTO -> {
            NonInlineSection {
                Column(
                    modifier = modifier.padding(start = tailInsetStart, end = tailInsetEnd),
                    horizontalAlignment = if (message.isSelf) Alignment.End else Alignment.Start,
                ) {
                    senderHeader?.let { header ->
                        FramelessSenderHeader(
                            header = header,
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }
                    resolvedReplyTo?.let { reply ->
                        StandaloneReplyCard(
                            roomId = message.roomId,
                            reply = reply,
                            isSelf = message.isSelf,
                            cacheRevision = cacheRevision,
                            onAutoRenewReplyImage = { if (!previewMode) onAutoRenewReplyImage() },
                            onClick = { if (!previewMode) onJumpToReply(reply.messageId) },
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
                    val showHighlight = isHighlighted && !previewMode

                    Box(
                        modifier = Modifier
                            .then(
                                if (!showHighlight && isRecalled) {
                                    Modifier.dashedOutlineBorder(1.5.dp, recallBorderColor, mediaShape)
                                } else {
                                    Modifier
                                },
                            )
                            .clip(mediaShape)
                            .then(
                                when {
                                    showHighlight -> Modifier.border(2.dp, MiuixTheme.colorScheme.primary, mediaShape)
                                    !isRecalled -> Modifier.border(
                                        0.5.dp,
                                        MiuixTheme.colorScheme.outline.copy(alpha = 0.16f),
                                        mediaShape,
                                    )
                                    else -> Modifier
                                },
                            ),
                    ) {
                        if (message.files.size == 1) {
                            val file = message.files[0]
                            val ratio = effectiveRatio(0, file)
                            val displaySize = remember(ratio, mediaPreviewScale) {
                                MessageVisualClassifier.computePhotoDisplaySize(
                                    ratio,
                                    previewScale = mediaPreviewScale,
                                )
                            }
                            ChatPhotoItem(
                                roomId = message.roomId,
                                messageId = message.id,
                                cacheRevision = cacheRevision,
                                file = file,
                                targetWidthDp = displaySize.widthDp,
                                targetHeightDp = displaySize.heightDp,
                                isLongImage = displaySize.isLongImage,
                                isAnimated = effectiveAnimated(0, file),
                                isSending = isSending,
                                onDecoded = { w, h, anim -> onMediaDecoded(0, file, w, h, anim) },
                                onClick = {
                                    if (previewMode) return@ChatPhotoItem
                                    when {
                                        multiSelectMode -> onToggleSelect()
                                        isSearchActive -> onLocateInContext()
                                        else -> onPreviewImage(file, isEffectiveSticker(0, file))
                                    }
                                },
                                onErrorRetry = { if (!previewMode) onAutoRenewImage() },
                                onLongClick = onLongPressAction,
                                modifier = Modifier.chatMediaDisplaySize(displaySize.widthDp, displaySize.heightDp),
                            )
                        } else {
                            PhotoAlbumGrid(
                                roomId = message.roomId,
                                messageId = message.id,
                                files = message.files,
                                cacheRevision = cacheRevision,
                                isAnimatedFor = { idx, f -> effectiveAnimated(idx, f) },
                                isSending = isSending,
                                onDecoded = { idx, f, w, h, anim -> onMediaDecoded(idx, f, w, h, anim) },
                                onClickFile = { idx, f ->
                                    if (previewMode) return@PhotoAlbumGrid
                                    when {
                                        multiSelectMode -> onToggleSelect()
                                        isSearchActive -> onLocateInContext()
                                        else -> onPreviewImage(f, isEffectiveSticker(idx, f))
                                    }
                                },
                                onErrorRetry = { if (!previewMode) onAutoRenewImage() },
                                onLongClick = onLongPressAction,
                            )
                        }

                        MediaTimestampPill(
                            message = message,
                            containerAlpha = 0.50f,
                            showSendingSpinner = false,
                            onRetryPending = { if (!previewMode) onRetryPending() },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 6.dp, bottom = 6.dp),
                        )
                    }
                }
            }
        }

        MessageVisualMode.FRAMELESS_VIDEO -> {
            NonInlineSection {
                Column(
                    modifier = modifier.padding(start = tailInsetStart, end = tailInsetEnd),
                    horizontalAlignment = if (message.isSelf) Alignment.End else Alignment.Start,
                ) {
                    senderHeader?.let { header ->
                        FramelessSenderHeader(
                            header = header,
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }
                    resolvedReplyTo?.let { reply ->
                        StandaloneReplyCard(
                            roomId = message.roomId,
                            reply = reply,
                            isSelf = message.isSelf,
                            cacheRevision = cacheRevision,
                            onAutoRenewReplyImage = { if (!previewMode) onAutoRenewReplyImage() },
                            onClick = { if (!previewMode) onJumpToReply(reply.messageId) },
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
                    val showHighlight = isHighlighted && !previewMode

                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalAlignment = if (message.isSelf) Alignment.End else Alignment.Start,
                    ) {
                        message.files.forEachIndexed { idx, file ->
                            val ratio = effectiveRatio(idx, file)
                            val fileKey = remember(message.roomId, message.id, file.fid, file.order, file.url) {
                                MediaCacheKey.forMessageFile(message.roomId, message.id, file)
                            }
                            Box(
                                modifier = Modifier
                                    .then(
                                        if (!showHighlight && isRecalled) {
                                            Modifier.dashedOutlineBorder(1.5.dp, recallBorderColor, mediaShape)
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .clip(mediaShape)
                                    .then(
                                        when {
                                            showHighlight -> Modifier.border(2.dp, MiuixTheme.colorScheme.primary, mediaShape)
                                            !isRecalled -> Modifier.border(
                                                0.5.dp,
                                                MiuixTheme.colorScheme.outline.copy(alpha = 0.16f),
                                                mediaShape,
                                            )
                                            else -> Modifier
                                        },
                                    ),
                            ) {
                                ChatVideoItem(
                                    roomId = message.roomId,
                                    messageId = message.id,
                                    cacheRevision = cacheRevision,
                                    file = file,
                                    initialRatio = ratio,
                                    downloadProgress = fileDownloadProgressFor(fileKey),
                                    stageProgress = if (idx == 0) videoStageProgress else null,
                                    isSending = isSending,
                                    onResolveFileUrl = onResolveFileUrl,
                                    onDecodedMeta = { w, h, durMs ->
                                        onMediaDecoded(idx, file, w, h, false)
                                        if (durMs > 0L && w > 0 && h > 0) {
                                            MediaVisualMetaCache.put(
                                                cacheKey = fileKey,
                                                url = file.url,
                                                meta = DecodedMediaMeta(w, h, isAnimated = false, isSticker = false, durationMs = durMs),
                                            )
                                        }
                                    },
                                    onClick = {
                                        if (suppressBubbleInteractions) return@ChatVideoItem
                                        when {
                                            multiSelectMode -> onToggleSelect()
                                            isSending -> Unit
                                            isSearchActive -> onLocateInContext()
                                            else -> onOpenFile(file)
                                        }
                                    },
                                    onLongClick = onLongPressAction,
                                )
                                if (idx == message.files.lastIndex) {
                                    MediaTimestampPill(
                                        message = message,
                                        containerAlpha = 0.50f,
                                        showSendingSpinner = false,
                                        onRetryPending = { if (!previewMode) onRetryPending() },
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(end = 6.dp, bottom = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        MessageVisualMode.MEDIA_WITH_CAPTION -> {
            NonInlineSection {
                val showHighlight = isHighlighted && !previewMode
                Box(
                    modifier = modifier
                        .then(
                            if (isRecalled && !showHighlight) {
                                Modifier.dashedOutlineBorder(1.5.dp, recallBorderColor, bubbleShape)
                            } else {
                                Modifier
                            },
                        )
                        .clip(bubbleShape)
                        .background(effectiveBubbleBg)
                        .then(
                            when {
                                showHighlight -> Modifier.border(1.5.dp, MiuixTheme.colorScheme.primary, bubbleShape)
                                subtleHairlineColor != null -> Modifier.border(0.6.dp, subtleHairlineColor, bubbleShape)
                                else -> Modifier
                            },
                        )
                        .then(
                            if (!isFocusedForTextSelection) {
                                Modifier.combinedClickable(
                                    onClick = onPassiveClick,
                                    onLongClick = onLongPressAction,
                                )
                            } else {
                                Modifier
                            },
                        ),
                ) {
                val hasHeader = senderHeader != null
                val hasReply = resolvedReplyTo != null
                val hasSticker = message.files.indices.any { idx -> isEffectiveSticker(idx, message.files[idx]) }
                val minMediaCaptionWidthPx = with(LocalDensity.current) {
                    ChatBubbleWidthPolicy.MEDIA_CAPTION_MIN_WIDTH_DP.dp.roundToPx()
                }
                Layout(
                    modifier = Modifier.padding(start = tailInsetStart, end = tailInsetEnd),
                    content = {
                        if (senderHeader != null) {
                            InlineBubbleSenderHeader(
                                header = senderHeader,
                                isDarkBubble = chatColors.isDark,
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
                                    onAutoRenewReplyImage = { if (!previewMode) onAutoRenewReplyImage() },
                                    onClick = { if (!suppressBubbleInteractions) onJumpToReply(resolvedReplyTo.messageId) },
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
                                            ChatStickerItem(
                                                roomId = message.roomId,
                                                messageId = message.id,
                                                cacheRevision = cacheRevision,
                                                file = file,
                                                ratio = ratio,
                                                maxDimDp = 136f,
                                                isAnimated = effectiveAnimated(idx, file),
                                                isSending = isSending,
                                                onDecoded = { w, h, anim -> onMediaDecoded(idx, file, w, h, anim) },
                                                onClick = {
                                                    if (suppressBubbleInteractions) return@ChatStickerItem
                                                    when {
                                                        multiSelectMode -> onToggleSelect()
                                                        isSearchActive -> onLocateInContext()
                                                        else -> onPreviewImage(file, true)
                                                    }
                                                },
                                                onErrorRetry = { if (!previewMode) onAutoRenewImage() },
                                                onLongClick = onLongPressAction,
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
                                            ChatPhotoItem(
                                                roomId = message.roomId,
                                                messageId = message.id,
                                                cacheRevision = cacheRevision,
                                                file = file,
                                                targetWidthDp = displaySize.widthDp,
                                                targetHeightDp = displaySize.heightDp,
                                                isLongImage = displaySize.isLongImage,
                                                isAnimated = effectiveAnimated(idx, file),
                                                isSending = isSending,
                                                onDecoded = { w, h, anim -> onMediaDecoded(idx, file, w, h, anim) },
                                                onClick = {
                                                    if (suppressBubbleInteractions) return@ChatPhotoItem
                                                    when {
                                                        multiSelectMode -> onToggleSelect()
                                                        isSearchActive -> onLocateInContext()
                                                        else -> onPreviewImage(file, false)
                                                    }
                                                },
                                                onErrorRetry = { if (!previewMode) onAutoRenewImage() },
                                                onLongClick = onLongPressAction,
                                                modifier = Modifier
                                                    .chatMediaDisplaySize(displaySize.widthDp, displaySize.heightDp)
                                                    .clip(InlinePhotoClipShape),
                                            )
                                        }
                                    }
                                }
                            } else if (message.files.size == 1 && message.files[0].isVideo) {
                                val file = message.files[0]
                                val ratio = effectiveRatio(0, file)
                                val fileKey = remember(message.roomId, message.id, file.fid, file.order, file.url) {
                                    MediaCacheKey.forMessageFile(message.roomId, message.id, file)
                                }
                                ChatVideoItem(
                                    roomId = message.roomId,
                                    messageId = message.id,
                                    cacheRevision = cacheRevision,
                                    file = file,
                                    initialRatio = ratio,
                                    downloadProgress = fileDownloadProgressFor(fileKey),
                                    stageProgress = videoStageProgress,
                                    isSending = isSending,
                                    onResolveFileUrl = onResolveFileUrl,
                                    onDecodedMeta = { w, h, durMs ->
                                        onMediaDecoded(0, file, w, h, false)
                                        if (durMs > 0L && w > 0 && h > 0) {
                                            MediaVisualMetaCache.put(
                                                cacheKey = fileKey,
                                                url = file.url,
                                                meta = DecodedMediaMeta(w, h, isAnimated = false, isSticker = false, durationMs = durMs),
                                            )
                                        }
                                    },
                                    onClick = {
                                        if (suppressBubbleInteractions) return@ChatVideoItem
                                        when {
                                            multiSelectMode -> onToggleSelect()
                                            isSending -> Unit
                                            isSearchActive -> onLocateInContext()
                                            else -> onOpenFile(file)
                                        }
                                    },
                                    onLongClick = onLongPressAction,
                                )
                            } else if (message.files.size == 1) {
                                val file = message.files[0]
                                val ratio = effectiveRatio(0, file)
                                val displaySize = remember(ratio, mediaPreviewScale) {
                                    MessageVisualClassifier.computePhotoDisplaySize(
                                        ratio,
                                        previewScale = mediaPreviewScale,
                                    )
                                }
                                ChatPhotoItem(
                                    roomId = message.roomId,
                                    messageId = message.id,
                                    cacheRevision = cacheRevision,
                                    file = file,
                                    targetWidthDp = displaySize.widthDp,
                                    targetHeightDp = displaySize.heightDp,
                                    isLongImage = displaySize.isLongImage,
                                    isAnimated = effectiveAnimated(0, file),
                                    isSending = isSending,
                                    onDecoded = { w, h, anim -> onMediaDecoded(0, file, w, h, anim) },
                                    onClick = {
                                        if (suppressBubbleInteractions) return@ChatPhotoItem
                                        when {
                                            multiSelectMode -> onToggleSelect()
                                            isSearchActive -> onLocateInContext()
                                            else -> onPreviewImage(file, false)
                                        }
                                    },
                                    onErrorRetry = { if (!previewMode) onAutoRenewImage() },
                                    onLongClick = onLongPressAction,
                                    modifier = Modifier.chatMediaDisplaySize(displaySize.widthDp, displaySize.heightDp),
                                )
                            } else if (allVideos) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    message.files.forEachIndexed { idx, file ->
                                        val ratio = effectiveRatio(idx, file)
                                        val fileKey = remember(message.roomId, message.id, file.fid, file.order, file.url) {
                                            MediaCacheKey.forMessageFile(message.roomId, message.id, file)
                                        }
                                        ChatVideoItem(
                                            roomId = message.roomId,
                                            messageId = message.id,
                                            cacheRevision = cacheRevision,
                                            file = file,
                                            initialRatio = ratio,
                                            downloadProgress = fileDownloadProgressFor(fileKey),
                                            stageProgress = if (idx == 0) videoStageProgress else null,
                                            isSending = isSending,
                                            onResolveFileUrl = onResolveFileUrl,
                                            onDecodedMeta = { w, h, durMs ->
                                                onMediaDecoded(idx, file, w, h, false)
                                                if (durMs > 0L && w > 0 && h > 0) {
                                                    MediaVisualMetaCache.put(
                                                        cacheKey = fileKey,
                                                        url = file.url,
                                                        meta = DecodedMediaMeta(w, h, isAnimated = false, isSticker = false, durationMs = durMs),
                                                    )
                                                }
                                            },
                                            onClick = {
                                                if (suppressBubbleInteractions) return@ChatVideoItem
                                                when {
                                                    multiSelectMode -> onToggleSelect()
                                                    isSending -> Unit
                                                    isSearchActive -> onLocateInContext()
                                                    else -> onOpenFile(file)
                                                }
                                            },
                                            onLongClick = onLongPressAction,
                                        )
                                    }
                                }
                            } else {
                                PhotoAlbumGrid(
                                    roomId = message.roomId,
                                    messageId = message.id,
                                    files = message.files,
                                    cacheRevision = cacheRevision,
                                    isAnimatedFor = { idx, f -> effectiveAnimated(idx, f) },
                                    isSending = isSending,
                                    onDecoded = { idx, f, w, h, anim -> onMediaDecoded(idx, f, w, h, anim) },
                                    onClickFile = { idx, f ->
                                        if (suppressBubbleInteractions) return@PhotoAlbumGrid
                                        when {
                                            multiSelectMode -> onToggleSelect()
                                            isSearchActive -> onLocateInContext()
                                            else -> onPreviewImage(f, isEffectiveSticker(idx, f))
                                        }
                                    },
                                    onErrorRetry = { if (!previewMode) onAutoRenewImage() },
                                    onLongClick = onLongPressAction,
                                )
                            }
                        }

                        Box(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        ) {
                            BubbleContentWithInlineTimestamp(
                                textContent = { onTextLayout ->
                                    FocusedSelectableTextHost(
                                        enabled = isFocusedForTextSelection && !previewMode,
                                        selectionHost = focusedTextSelectionHost,
                                        selectionKey = "${message.id}_caption",
                                        selectionColors = bubbleSelectionColors,
                                    ) {
                                        RichMessageText(
                                            displayBody = effectiveTextBody,
                                            textColor = bubbleFg,
                                            linksEnabled = !isFocusedForTextSelection,
                                            onTextLayout = onTextLayout,
                                        )
                                    }
                                },
                                timestampContent = {
                                    BubbleTimestampRow(
                                        message = message,
                                        bubbleFg = bubbleFg,
                                        showSendingSpinner = false,
                                        onRetryPending = { if (!suppressBubbleInteractions) onRetryPending() },
                                    )
                                },
                            )
                        }
                    },
                ) { measurables, constraints ->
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
            }
        }

        MessageVisualMode.STANDARD_BUBBLE -> {
            NonInlineSection {
                val showHighlight = isHighlighted && !previewMode
                val showTextBody = remember(effectiveTextBody, displayBody, richCard, message.code) {
                    effectiveTextBody.isNotBlank() &&
                        (richCard == null || !MessageFormatter.isRedundantCardContent(displayBody, richCard, message.code))
                }
                val indexedVisibleFiles = remember(message.files, richCard) {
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
                            isDarkBubble = chatColors.isDark,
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
                                onAutoRenewReplyImage = { if (!previewMode) onAutoRenewReplyImage() },
                                onClick = { if (!suppressBubbleInteractions) onJumpToReply(reply.messageId) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                val attachmentsSlot: (@Composable () -> Unit)? = if (hasAttachmentsContent) {
                    {

                    indexedVisibleFiles.forEachIndexed { visiblePos, (idx, file) ->
                        val bottomGap = if (showTextBody || richCard != null || visiblePos < indexedVisibleFiles.lastIndex) 6.dp else 0.dp
                        when {
                            file.isImage -> {
                                val isSticker = isEffectiveSticker(idx, file)
                                val ratio = effectiveRatio(idx, file)
                                if (isSticker) {
                                    ChatStickerItem(
                                        roomId = message.roomId,
                                        messageId = message.id,
                                        cacheRevision = cacheRevision,
                                        file = file,
                                        ratio = ratio,
                                        maxDimDp = 136f,
                                        isAnimated = effectiveAnimated(idx, file),
                                        isSending = isSending,
                                        onDecoded = { w, h, anim -> onMediaDecoded(idx, file, w, h, anim) },
                                        onClick = {
                                            if (previewMode) return@ChatStickerItem
                                            when {
                                                multiSelectMode -> onToggleSelect()
                                                isSearchActive -> onLocateInContext()
                                                else -> onPreviewImage(file, true)
                                            }
                                        },
                                        onErrorRetry = { if (!previewMode) onAutoRenewImage() },
                                        onLongClick = onLongPressAction,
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
                                    ChatPhotoItem(
                                        roomId = message.roomId,
                                        messageId = message.id,
                                        cacheRevision = cacheRevision,
                                        file = file,
                                        targetWidthDp = displaySize.widthDp,
                                        targetHeightDp = displaySize.heightDp,
                                        isLongImage = displaySize.isLongImage,
                                        isAnimated = effectiveAnimated(idx, file),
                                        isSending = isSending,
                                        onDecoded = { w, h, anim -> onMediaDecoded(idx, file, w, h, anim) },
                                        onClick = {
                                            if (previewMode) return@ChatPhotoItem
                                            when {
                                                multiSelectMode -> onToggleSelect()
                                                isSearchActive -> onLocateInContext()
                                                else -> onPreviewImage(file, false)
                                            }
                                        },
                                        onErrorRetry = { if (!previewMode) onAutoRenewImage() },
                                        onLongClick = onLongPressAction,
                                        modifier = Modifier
                                            .padding(bottom = bottomGap)
                                            .chatMediaDisplaySize(displaySize.widthDp, displaySize.heightDp)
                                            .clip(AttachmentCardShape),
                                    )
                                }
                            }

                            file.isAudio -> {
                                val fileKey = remember(message.roomId, message.id, file.fid, file.order, file.url) {
                                    MediaCacheKey.forMessageFile(message.roomId, message.id, file)
                                }
                                val dlProgress = fileDownloadProgressFor(fileKey)
                                val metaRev = VoiceMetadataCache.revision
                                val cachedVoiceMeta = remember(fileKey, file.url, metaRev) {
                                    VoiceMetadataCache.get(fileKey, file.url)
                                }
                                LaunchedEffect(fileKey, file.url, previewMode) {
                                    if (!previewMode) {
                                        onPrefetchVoice(file)
                                    }
                                }
                                VoiceMessageContent(
                                    message = message,
                                    file = file,
                                    waveform = cachedVoiceMeta?.waveform ?: file.waveform,
                                    durationMs = cachedVoiceMeta?.durationMs ?: 0L,
                                    isPreparing = isVoicePreparing,
                                    isPlaying = isVoicePlaying,
                                    isPaused = isVoicePaused,
                                    progress = voiceProgress,
                                    currentPositionMs = voicePositionMs,
                                    isPlayed = isVoicePlayed,
                                    bubbleBg = effectiveBubbleBg,
                                    fgColor = bubbleFg,
                                    accentColor = MiuixTheme.colorScheme.primary,
                                    downloadProgress = dlProgress,
                                    showInlineTimestamp = isPureVoiceMessage,
                                    inlineTimestampContent = if (isPureVoiceMessage) {
                                        {
                                            BubbleTimestampRow(
                                                message = message,
                                                bubbleFg = bubbleFg,
                                                onRetryPending = { if (!previewMode) onRetryPending() },
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onTogglePlay = {
                                        if (!previewMode) {
                                            if (multiSelectMode) onToggleSelect() else onToggleVoice(file)
                                        }
                                    },
                                    onSeek = { frac ->
                                        if (!previewMode) {
                                            if (multiSelectMode) onToggleSelect() else onSeekVoice(file, frac)
                                        }
                                    },
                                    onPlayButtonPositioned = onVoicePlayButtonPositioned,
                                    modifier = Modifier
                                        .padding(bottom = bottomGap, top = 2.dp),
                                )
                            }

                            file.isVideo -> {
                                val ratio = effectiveRatio(idx, file)
                                val fileKey = remember(message.roomId, message.id, file.fid, file.order, file.url) {
                                    MediaCacheKey.forMessageFile(message.roomId, message.id, file)
                                }
                                Box(modifier = Modifier.padding(bottom = bottomGap)) {
                                    ChatVideoItem(
                                        roomId = message.roomId,
                                        messageId = message.id,
                                        cacheRevision = cacheRevision,
                                        file = file,
                                        initialRatio = ratio,
                                        maxWidthDp = 240f,
                                        maxHeightDp = 280f,
                                        downloadProgress = fileDownloadProgressFor(fileKey),
                                        stageProgress = if (idx == 0) videoStageProgress else null,
                                        isSending = isSending,
                                        onResolveFileUrl = onResolveFileUrl,
                                        onDecodedMeta = { w, h, durMs ->
                                            onMediaDecoded(idx, file, w, h, false)
                                            if (durMs > 0L && w > 0 && h > 0) {
                                                MediaVisualMetaCache.put(
                                                    cacheKey = fileKey,
                                                    url = file.url,
                                                    meta = DecodedMediaMeta(w, h, isAnimated = false, isSticker = false, durationMs = durMs),
                                                )
                                            }
                                        },
                                        onClick = {
                                            if (!previewMode) {
                                                when {
                                                    multiSelectMode -> onToggleSelect()
                                                    isSending -> Unit
                                                    else -> onOpenFile(file)
                                                }
                                            }
                                        },
                                        onLongClick = onLongPressAction,
                                        modifier = Modifier.clip(AttachmentCardShape),
                                    )
                                }
                            }

                            else -> {
                                val fileKey = remember(message.roomId, message.id, file.fid, file.order, file.url) {
                                    MediaCacheKey.forMessageFile(message.roomId, message.id, file)
                                }
                                val dlProgress = fileDownloadProgressFor(fileKey)
                                val uploadProgress = if (isSending && idx == 0) fileUploadProgress else null
                                val isFileFailed = message.isSelf && message.sendStatus == SendStatus.FAILED
                                val fileSizeText = file.size?.takeIf { it > 0L }?.let(::formatMediaBytes)
                                val cacheRevProvider = LocalCacheRevisionProvider.current
                                val cached by remember(fileKey, cacheRevision, cacheRevProvider) {
                                    derivedStateOf {
                                        cacheRevProvider()
                                        isFileCached(file)
                                    }
                                }
                                val subText = when {
                                    isSending && uploadProgress != null && uploadProgress < 0.999f ->
                                        listOfNotNull(fileSizeText, "上传中 ${(uploadProgress * 100).toInt().coerceIn(0, 100)}%").joinToString(" · ")
                                    isSending ->
                                        listOfNotNull(fileSizeText, "发送中…").joinToString(" · ")
                                    isFileFailed ->
                                        listOfNotNull(fileSizeText, "发送失败，点击重试").joinToString(" · ")
                                    dlProgress != null -> "下载中 ${(dlProgress * 100).toInt()}%"
                                    cached -> listOfNotNull(fileSizeText, "已缓存").joinToString(" · ")
                                    else -> listOfNotNull(fileSizeText, "点击下载").joinToString(" · ")
                                }
                                Row(
                                    modifier = Modifier
                                        .widthIn(max = 310.dp)
                                        .fillMaxWidth()
                                        .padding(bottom = if (message.content.isNotBlank()) 6.dp else 0.dp)
                                        .clip(AttachmentCardShape)
                                        .background(bubbleFg.copy(alpha = 0.08f))
                                        .combinedClickable(
                                            onClick = {
                                                if (!previewMode) {
                                                    when {
                                                        multiSelectMode -> onToggleSelect()
                                                        isFileFailed -> onRetryPending()
                                                        !isSending -> onOpenFile(file)
                                                    }
                                                }
                                            },
                                            onLongClick = onLongPressAction,
                                        )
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
                                                tint = MiuixTheme.colorScheme.primary,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = file.name ?: "未知文件",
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
                        }
                    }

                    if (forwardCard != null) {
                        val textOptions = LocalChatTextDisplayOptions.current
                        val hasAt = remember(forwardCard.previewLines) {
                            forwardCard.previewLines.any { MessageFormatter.hasAtMarkup(it) }
                        }
                        val mentionLookup = if (hasAt) LocalMentionDisplayLookup.current else MentionDisplayLookup.Empty
                        val previewLines = remember(forwardCard.previewLines, textOptions, mentionLookup) {
                            forwardCard.previewLines.map { line ->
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
                                .widthIn(max = 320.dp)
                                .fillMaxWidth()
                                .padding(bottom = 4.dp)
                                .clip(AttachmentCardShape)
                                .background(bubbleFg.copy(alpha = 0.08f))
                                .combinedClickable(
                                    onClick = {
                                        if (!previewMode) {
                                            if (multiSelectMode) onToggleSelect() else onOpenForward(forwardCard)
                                        }
                                    },
                                    onLongClick = onLongPressAction,
                                )
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = forwardCard.title,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = bubbleFg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (previewLines.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                previewLines.forEach { plainLine ->
                                    Text(
                                        text = plainLine,
                                        fontSize = 12.sp,
                                        color = bubbleFg.copy(alpha = 0.76f),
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
                                    .background(bubbleFg.copy(alpha = 0.16f)),
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = forwardCard.footer,
                                fontSize = 11.sp,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        }
                    } else if (richCard != null) {
                        RichCardBlock(
                            card = richCard,
                            bubbleFg = bubbleFg,
                            onClick = {
                                if (!previewMode) {
                                    val jumpUrl = richCard.jumpUrl?.takeIf { it.isNotBlank() }
                                    when {
                                        multiSelectMode -> onToggleSelect()
                                        jumpUrl != null -> onOpenCardUrl(jumpUrl)
                                        else -> onViewCardSource()
                                    }
                                }
                            },
                            onLongClick = onLongPressAction,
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
                        modifier = modifier
                            .fillMaxWidth()
                            .then(
                                if (showHighlight) {
                                    Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.5.dp, MiuixTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                                } else {
                                    Modifier
                                },
                            )
                            .then(
                                if (!isFocusedForTextSelection) {
                                    Modifier.combinedClickable(
                                        onClick = onPassiveClick,
                                        onLongClick = onLongPressAction,
                                    )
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
                                MarkdownMessageContent(
                                    content = effectiveTextBody,
                                    textColor = fsBodyColor,
                                    previewMode = previewMode,
                                    focusedForTextSelection = isFocusedForTextSelection,
                                    focusedTextSelectionHost = focusedTextSelectionHost,
                                    selectionKey = "${message.id}_md_fs",
                                    selectionColors = bubbleSelectionColors,
                                    onLinkClick = { url ->
                                        if (!suppressBubbleInteractions) {
                                            if (multiSelectMode) onToggleSelect() else onMarkdownLinkClick(url)
                                        }
                                    },
                                    onImageClick = { url, alt ->
                                        if (!suppressBubbleInteractions) {
                                            when {
                                                multiSelectMode -> onToggleSelect()
                                                isSearchActive -> onLocateInContext()
                                                else -> onPreviewImage(
                                                    MessageFile(
                                                        type = "image/png",
                                                        url = url,
                                                        name = alt.ifBlank { null },
                                                    ),
                                                    false,
                                                )
                                            }
                                        }
                                    },
                                    onLongClick = onLongPressAction,
                                )
                            } else {
                                FocusedSelectableTextHost(
                                    enabled = isFocusedForTextSelection && !previewMode,
                                    selectionHost = focusedTextSelectionHost,
                                    selectionKey = "${message.id}_raw_fs",
                                    selectionColors = bubbleSelectionColors,
                                ) {
                                    RichMessageText(
                                        displayBody = effectiveTextBody,
                                        textColor = fsBodyColor,
                                        linksEnabled = !isFocusedForTextSelection,
                                    )
                                }
                            }
                        }

                        if (hasVisibleButtons) {
                            MessageButtonsBlock(
                                messageId = message.id,
                                rows = message.buttonRows,
                                bubbleFg = fsBodyColor,
                                previewMode = suppressBubbleInteractions,
                                onButtonClick = { btn ->
                                    if (!suppressBubbleInteractions) {
                                        if (multiSelectMode) onToggleSelect() else onButtonClick(btn)
                                    }
                                },
                            )
                        }
                    }
                } else {
                Column(
                    modifier = modifier
                        .then(if (isAiReply) Modifier.fillMaxWidth() else Modifier)
                        .then(
                            if (isRecalled && !showHighlight) {
                                Modifier.dashedOutlineBorder(1.5.dp, recallBorderColor, bubbleShape)
                            } else {
                                Modifier
                            },
                        )
                        .clip(bubbleShape)
                        .background(effectiveBubbleBg)
                        .then(
                            when {
                                showHighlight -> Modifier.border(1.5.dp, MiuixTheme.colorScheme.primary, bubbleShape)
                                subtleHairlineColor != null -> Modifier.border(0.6.dp, subtleHairlineColor, bubbleShape)
                                else -> Modifier
                            },
                        )
                        .then(
                            if (!isFocusedForTextSelection) {
                                Modifier.combinedClickable(
                                    onClick = onPassiveClick,
                                    onLongClick = onLongPressAction,
                                )
                            } else {
                                Modifier
                            },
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
                                FocusedSelectableTextHost(
                                    enabled = isFocusedForTextSelection && !previewMode,
                                    selectionHost = focusedTextSelectionHost,
                                    selectionKey = "${message.id}_inline",
                                    selectionColors = bubbleSelectionColors,
                                ) {
                                    RichMessageText(
                                        displayBody = effectiveTextBody,
                                        textColor = bubbleFg,
                                        linksEnabled = !isFocusedForTextSelection,
                                        onTextLayout = onTextLayout,
                                    )
                                }
                            },
                            timestampContent = {
                                BubbleTimestampRow(
                                    message = message,
                                    bubbleFg = bubbleFg,
                                    showSendingSpinner = !message.files.any { !it.isAudio },
                                    onRetryPending = { if (!suppressBubbleInteractions) onRetryPending() },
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
                                        MarkdownMessageContent(
                                            content = effectiveTextBody,
                                            textColor = bubbleFg,
                                            linkColor = markdownLinkColor,
                                            isOutgoing = message.isSelf,
                                            previewMode = previewMode,
                                            focusedForTextSelection = isFocusedForTextSelection,
                                            focusedTextSelectionHost = focusedTextSelectionHost,
                                            selectionKey = "${message.id}_md",
                                            selectionColors = bubbleSelectionColors,
                                            onLinkClick = { url ->
                                                if (!suppressBubbleInteractions) {
                                                    if (multiSelectMode) onToggleSelect() else onMarkdownLinkClick(url)
                                                }
                                            },
                                            onImageClick = { url, alt ->
                                                if (!suppressBubbleInteractions) {
                                                    when {
                                                        multiSelectMode -> onToggleSelect()
                                                        isSearchActive -> onLocateInContext()
                                                        else -> onPreviewImage(
                                                            MessageFile(
                                                                type = "image/png",
                                                                url = url,
                                                                name = alt.ifBlank { null },
                                                            ),
                                                            false,
                                                        )
                                                    }
                                                }
                                            },
                                            onLongClick = onLongPressAction,
                                        )
                                    } else {
                                        FocusedSelectableTextHost(
                                            enabled = isFocusedForTextSelection && !previewMode,
                                            selectionHost = focusedTextSelectionHost,
                                            selectionKey = "${message.id}_rich",
                                            selectionColors = bubbleSelectionColors,
                                        ) {
                                            RichMessageText(
                                                displayBody = effectiveTextBody,
                                                textColor = bubbleFg,
                                                linksEnabled = !isFocusedForTextSelection,
                                            )
                                        }
                                    }
                                }
                                }
                            }
                        } else {
                            null
                        }
                        val buttonsSlot: (@Composable () -> Unit)? = if (hasVisibleButtons) {
                            {
                                MessageButtonsBlock(
                                    messageId = message.id,
                                    rows = message.buttonRows,
                                    bubbleFg = bubbleFg,
                                    previewMode = suppressBubbleInteractions,
                                    onButtonClick = { btn ->
                                        if (!suppressBubbleInteractions) {
                                            if (multiSelectMode) onToggleSelect() else onButtonClick(btn)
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
                                        onRetryPending = { if (!previewMode) onRetryPending() },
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
    val chatColors = LocalChatColors.current
    val textOptions = LocalChatTextDisplayOptions.current
    val mentionLookup = if (MessageFormatter.hasAtMarkup(reply.content)) {
        LocalMentionDisplayLookup.current
    } else {
        MentionDisplayLookup.Empty
    }
    val cardBg = if (isSelf) chatColors.myBubble.copy(alpha = 0.88f) else chatColors.otherBubble.copy(alpha = 0.88f)
    val fg = if (isSelf) chatColors.onMyBubble else chatColors.onOtherBubble
    val displayInfo = remember(reply, mentionLookup) {
        val effectiveReply = if (!mentionLookup.isEmpty && MessageFormatter.hasAtMarkup(reply.content)) {
            val resolvedContent = MessageFormatter.resolvePlaceholderMentions(reply.content, mentionLookup::resolve)
            if (resolvedContent == reply.content) reply else reply.copy(content = resolvedContent)
        } else {
            reply
        }
        ReplyPreviewFormatter.resolve(effectiveReply)
    }
    val previewText = remember(displayInfo.text, textOptions) {
        MessageTextPostProcessor.processPlainPreviewText(displayInfo.text, textOptions)
    }
    Row(
        modifier = modifier
            .widthIn(min = 120.dp, max = 260.dp)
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
            ReplyThumbnailBox(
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
                color = MiuixTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = previewText,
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
    val chatColors = LocalChatColors.current
    val textOptions = LocalChatTextDisplayOptions.current
    val mentionLookup = if (MessageFormatter.hasAtMarkup(reply.content)) {
        LocalMentionDisplayLookup.current
    } else {
        MentionDisplayLookup.Empty
    }
    val displayInfo = remember(reply, mentionLookup) {
        val effectiveReply = if (!mentionLookup.isEmpty && MessageFormatter.hasAtMarkup(reply.content)) {
            val resolvedContent = MessageFormatter.resolvePlaceholderMentions(reply.content, mentionLookup::resolve)
            if (resolvedContent == reply.content) reply else reply.copy(content = resolvedContent)
        } else {
            reply
        }
        ReplyPreviewFormatter.resolve(effectiveReply)
    }
    val previewText = remember(displayInfo.text, textOptions) {
        MessageTextPostProcessor.processPlainPreviewText(displayInfo.text, textOptions)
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
            ReplyThumbnailBox(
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
                color = MiuixTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = previewText,
                fontSize = 12.sp,
                color = bubbleFg.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun ReplyThumbnailBox(
    roomId: Long,
    replyMessageId: String,
    displayInfo: ReplyDisplayInfo,
    cacheRevision: Int,
    tintColor: Color,
    containerColor: Color,
    onAutoRenewReplyImage: () -> Unit = {},
    size: Dp = 36.dp,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val sizePx = with(density) { size.roundToPx().coerceAtLeast(1) }
    val primaryColor = MiuixTheme.colorScheme.primary

    val cacheRevProvider = LocalCacheRevisionProvider.current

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
                if (file != null) {
                    val cacheKey = remember(roomId, replyMessageId, file.fid, file.order, file.url) {
                        MediaCacheKey.forMessageFile(roomId, replyMessageId, file)
                    }
                    var loadFailed by remember(cacheKey, file.url, cacheRevision) { mutableStateOf(false) }
                    var isLoading by remember(cacheKey, file.url, cacheRevision) { mutableStateOf(false) }
                    LaunchedEffect(loadFailed, cacheRevProvider) {
                        if (!loadFailed) return@LaunchedEffect
                        var skipInitial = true
                        snapshotFlow { cacheRevProvider() }.collect {
                            if (skipInitial) {
                                skipInitial = false
                            } else {
                                loadFailed = false
                            }
                        }
                    }
                    val isLocalUri = file.url.startsWith("content://") || file.url.startsWith("file://")
                    val loadOriginalByDefault = LocalLoadOriginalImagesByDefault.current
                    val useThumbnail = remember(
                        file.url,
                        file.type,
                        file.name,
                        file.width,
                        file.height,
                        file.isFace,
                        displayInfo.isStickerThumbnail,
                        loadOriginalByDefault,
                    ) {
                        !displayInfo.isStickerThumbnail && QqImageUrlPolicy.shouldUseThumbnail(
                            url = file.url,
                            category = MediaCacheKey.categoryForFile(file),
                            mimeType = file.type,
                            fileName = file.name,
                            loadOriginalByDefault = loadOriginalByDefault,
                            width = file.width,
                            height = file.height,
                        )
                    }
                    if (!loadFailed && file.url.isNotBlank()) {
                        val requestData: Any = remember(cacheKey, roomId, replyMessageId, file, isLocalUri, useThumbnail) {
                            if (isLocalUri) {
                                file.url
                            } else {
                                CachedMediaImage(
                                    cacheKey = cacheKey,
                                    roomId = roomId,
                                    messageId = replyMessageId,
                                    category = MediaCacheKey.categoryForFile(file),
                                    url = file.url,
                                    fileName = file.name,
                                    mimeType = file.type,
                                    preferThumbnail = useThumbnail,
                                )
                            }
                        }
                        val imageRequest = remember(context, requestData, sizePx, displayInfo.isStickerThumbnail) {
                            ImageRequest.Builder(context)
                                .data(requestData)
                                .size(sizePx, sizePx)
                                .scale(if (displayInfo.isStickerThumbnail) Scale.FIT else Scale.FILL)
                                .precision(Precision.INEXACT)
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = imageRequest,
                            contentDescription = displayInfo.text,
                            contentScale = if (displayInfo.isStickerThumbnail) ContentScale.Fit else ContentScale.Crop,
                            onLoading = { isLoading = true },
                            onSuccess = { isLoading = false },
                            onError = {
                                isLoading = false
                                loadFailed = true
                                onAutoRenewReplyImage()
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (isLoading) {
                            MediaLoadingSpinner(
                                size = 18.dp,
                                strokeWidth = 2.dp,
                                showBackdrop = false,
                                ringColor = tintColor,
                            )
                        }
                    } else {
                        Icon(
                            imageVector = MiuixIcons.Image,
                            contentDescription = null,
                            tint = tintColor.copy(alpha = 0.72f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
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
                val thumbUrl = displayInfo.thumbnailUrl
                var loadFailed by remember(thumbUrl, cacheRevision) { mutableStateOf(false) }
                var isLoading by remember(thumbUrl, cacheRevision) { mutableStateOf(false) }
                if (!loadFailed && !thumbUrl.isNullOrBlank()) {
                    val imageRequest = remember(context, thumbUrl, sizePx) {
                        ImageRequest.Builder(context)
                            .data(thumbUrl)
                            .size(sizePx, sizePx)
                            .scale(Scale.FIT)
                            .precision(Precision.INEXACT)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = displayInfo.text,
                        contentScale = ContentScale.Fit,
                        onLoading = { isLoading = true },
                        onSuccess = { isLoading = false },
                        onError = {
                            isLoading = false
                            loadFailed = true
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp),
                    )
                    if (isLoading) {
                        MediaLoadingSpinner(
                            size = 18.dp,
                            strokeWidth = 2.dp,
                            showBackdrop = false,
                            ringColor = tintColor,
                        )
                    }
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
                val thumbUrl = displayInfo.thumbnailUrl
                var loadFailed by remember(thumbUrl, cacheRevision) { mutableStateOf(false) }
                var isLoading by remember(thumbUrl, cacheRevision) { mutableStateOf(false) }
                if (!loadFailed && !thumbUrl.isNullOrBlank()) {
                    val imageRequest = remember(context, thumbUrl, sizePx) {
                        ImageRequest.Builder(context)
                            .data(thumbUrl)
                            .size(sizePx, sizePx)
                            .scale(Scale.FILL)
                            .precision(Precision.INEXACT)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = displayInfo.text,
                        contentScale = ContentScale.Crop,
                        onLoading = { isLoading = true },
                        onSuccess = { isLoading = false },
                        onError = {
                            isLoading = false
                            loadFailed = true
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (isLoading) {
                        MediaLoadingSpinner(
                            size = 18.dp,
                            strokeWidth = 2.dp,
                            showBackdrop = false,
                            ringColor = tintColor,
                        )
                    }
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
                val videoFile = displayInfo.thumbnailFile
                val mediaCache = (context.applicationContext as? HikariaApplication)?.mediaCacheManager
                var posterFile by remember(roomId, replyMessageId, videoFile?.fid, videoFile?.url, cacheRevision) {
                    mutableStateOf(
                        if (videoFile != null) {
                            VideoPosterManager.peekCachedPoster(roomId, replyMessageId, videoFile, mediaCache)?.posterFile
                        } else {
                            null
                        },
                    )
                }
                LaunchedEffect(roomId, replyMessageId, videoFile?.fid, videoFile?.url, cacheRevision, posterFile == null, cacheRevProvider) {
                    if (videoFile == null || posterFile != null) return@LaunchedEffect
                    suspend fun probeOnce() {
                        posterFile = VideoPosterManager.ensurePoster(
                            context = context,
                            roomId = roomId,
                            messageId = replyMessageId,
                            file = videoFile,
                            mediaCache = mediaCache,
                        )?.posterFile
                    }
                    probeOnce()
                    if (posterFile == null) {
                        var skipInitial = true
                        snapshotFlow { cacheRevProvider() }.collect {
                            if (skipInitial) {
                                skipInitial = false
                            } else if (posterFile == null) {
                                probeOnce()
                            }
                        }
                    }
                }
                val activePoster = posterFile
                if (activePoster != null) {
                    val posterRequest = remember(context, activePoster, sizePx) {
                        ImageRequest.Builder(context)
                            .data(activePoster)
                            .size(sizePx, sizePx)
                            .scale(Scale.FILL)
                            .precision(Precision.INEXACT)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = posterRequest,
                        contentDescription = displayInfo.text,
                        contentScale = ContentScale.Crop,
                        onError = { posterFile = null },
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.56f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Spacer(
                            modifier = Modifier
                                .size(10.dp)
                                .drawWithCache {
                                    val w = this.size.width
                                    val h = this.size.height
                                    val path = Path().apply {
                                        moveTo(w * 0.28f, h * 0.16f)
                                        lineTo(w * 0.84f, h * 0.5f)
                                        lineTo(w * 0.28f, h * 0.84f)
                                        close()
                                    }
                                    onDrawBehind {
                                        drawPath(path = path, color = Color.White)
                                    }
                                },
                        )
                    }
                } else {
                    val playTint = tintColor.copy(alpha = 0.88f)
                    Spacer(
                        modifier = Modifier
                            .size(18.dp)
                            .drawWithCache {
                                val w = this.size.width
                                val h = this.size.height
                                val left = w * 0.28f
                                val right = w * 0.82f
                                val top = h * 0.18f
                                val bottom = h * 0.82f
                                val path = Path().apply {
                                    moveTo(left, top)
                                    lineTo(right, h * 0.5f)
                                    lineTo(left, bottom)
                                    close()
                                }
                                onDrawBehind {
                                    drawPath(path = path, color = playTint)
                                }
                            },
                    )
                }
            }

            ReplyMediaKind.AUDIO -> {
                Spacer(
                    modifier = Modifier
                        .size(18.dp)
                        .drawWithCache {
                            val w = this.size.width
                            val totalH = this.size.height
                            val barWidth = w * 0.14f
                            val gap = (w - barWidth * 4f) / 3f
                            val radius = CornerRadius(barWidth * 0.5f, barWidth * 0.5f)
                            onDrawBehind {
                                for (i in ReplyAudioBarHeights.indices) {
                                    val h = totalH * ReplyAudioBarHeights[i]
                                    val x = i * (barWidth + gap)
                                    val y = (totalH - h) * 0.5f
                                    drawRoundRect(
                                        color = primaryColor,
                                        topLeft = Offset(x, y),
                                        size = Size(barWidth, h),
                                        cornerRadius = radius,
                                    )
                                }
                            }
                        },
                )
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
        )
    }
}

@Composable
internal fun RichMessageText(
    displayBody: String,
    textColor: Color,
    linksEnabled: Boolean = true,
    onTextLayout: (TextLayoutResult) -> Unit = {},
) {
    val primaryAccent = MiuixTheme.colorScheme.primary
    val textOptions = LocalChatTextDisplayOptions.current
    val animatedEmojiEnabled = LocalAnimatedEmojiEnabled.current
    val segments = remember(displayBody, textOptions, animatedEmojiEnabled) {
        MessageTextPostProcessor.processRichSegments(
            MessageFormatter.tokenizeRichText(
                content = displayBody,
                tokenizeUnicodeEmoji = animatedEmojiEnabled,
            ),
            textOptions,
        )
    }
    val hasPlaceholderMention = remember(segments) {
        segments.any { it is FormattedSegment.Mention && MessageFormatter.isPlaceholderAtDisplay(it.display, it.qq) }
    }
    val mentionLookup = if (hasPlaceholderMention) LocalMentionDisplayLookup.current else MentionDisplayLookup.Empty
    val richText = remember(segments, mentionLookup, primaryAccent, linksEnabled) {
        buildAnnotatedString {
            segments.forEach { seg ->
                when (seg) {
                    is FormattedSegment.Plain -> append(seg.text)
                    is FormattedSegment.Mention -> withStyle(
                        SpanStyle(color = primaryAccent, fontWeight = FontWeight.Medium),
                    ) {
                        val resolvedDisplay = if (mentionLookup.isEmpty) {
                            seg.display
                        } else {
                            MessageFormatter.resolveMentionDisplay(seg.qq, seg.display, mentionLookup::resolve)
                        }
                        append(resolvedDisplay)
                    }
                    is FormattedSegment.Face -> {
                        if (QqFaceCatalog.assetUri(seg.id) != null) {
                            appendInlineContent("face_${seg.id}", "[${seg.label}]")
                        } else {
                            append("[${seg.label}]")
                        }
                    }
                    is FormattedSegment.UnicodeEmoji -> {
                        appendInlineContent("uemoji_${seg.codepoint}", seg.emoji)
                    }
                    is FormattedSegment.Link -> {
                        val linkStyle = SpanStyle(
                            color = primaryAccent,
                            textDecoration = TextDecoration.Underline,
                        )
                        if (linksEnabled) {
                            withLink(
                                LinkAnnotation.Url(
                                    url = seg.url,
                                    styles = TextLinkStyles(linkStyle),
                                ),
                            ) {
                                append(seg.url)
                            }
                        } else {
                            withStyle(linkStyle) {
                                append(seg.url)
                            }
                        }
                    }
                }
            }
        }
    }
    val context = LocalContext.current
    val chatFontSizeSp = LocalChatFontSizeSp.current
    val lineHeightSp = chatFontSizeSp * 1.4f
    val faceSizeSp = lineHeightSp
    val facePx = with(LocalDensity.current) { faceSizeSp.sp.roundToPx().coerceAtLeast(1) }
    val inlineFaces = remember(segments, context, facePx, chatFontSizeSp) {
        buildMap {
            segments.forEach { seg ->
                when (seg) {
                    is FormattedSegment.Face -> {
                        val uri = QqFaceCatalog.assetUri(seg.id) ?: return@forEach
                        val key = "face_${seg.id}"
                        if (!containsKey(key)) {
                            val req = ImageRequest.Builder(context)
                                .data(uri)
                                .size(facePx, facePx)
                                .scale(Scale.FIT)
                                .precision(Precision.INEXACT)
                                .crossfade(false)
                                .build()
                            put(
                                key,
                                InlineTextContent(
                                    Placeholder(
                                        width = faceSizeSp.sp,
                                        height = faceSizeSp.sp,
                                        placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
                                    ),
                                ) {
                                    AsyncImage(
                                        model = req,
                                        contentDescription = seg.label,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                },
                            )
                        }
                    }

                    is FormattedSegment.UnicodeEmoji -> {
                        val key = "uemoji_${seg.codepoint}"
                        if (!containsKey(key)) {
                            put(
                                key,
                                InlineTextContent(
                                    Placeholder(
                                        width = faceSizeSp.sp,
                                        height = faceSizeSp.sp,
                                        placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
                                    ),
                                ) {
                                    AnimatedEmojiLottie(
                                        codepoint = seg.codepoint,
                                        fallbackEmoji = seg.emoji,
                                        fallbackFontSizeSp = chatFontSizeSp,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                },
                            )
                        }
                    }

                    else -> Unit
                }
            }
        }
    }
    val appFontFamily = LocalAppFontFamily.current
    val textStyle = remember(textColor, chatFontSizeSp, lineHeightSp, appFontFamily) {
        TextStyle(
            color = textColor,
            fontSize = chatFontSizeSp.sp,
            lineHeight = lineHeightSp.sp,
            fontFamily = appFontFamily,
        )
    }
    BasicText(
        text = richText,
        style = textStyle,
        inlineContent = inlineFaces,
        onTextLayout = onTextLayout,
    )
}

@Composable
private fun SyncAnimatedDrawablePlayback(drawable: Animatable?) {
    if (drawable == null) return
    val lifecycleOwner = LocalLifecycleOwner.current
    val animationsActive = LocalAnimationsActive.current
    var lifecycleStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> lifecycleStarted = true
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> lifecycleStarted = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val effectiveActive = animationsActive && lifecycleStarted
    LaunchedEffect(drawable, effectiveActive) {
        if (effectiveActive) {
            if (!drawable.isRunning) drawable.start()
        } else {
            if (drawable.isRunning) drawable.stop()
        }
    }
    DisposableEffect(drawable) {
        onDispose {
            if (drawable.isRunning) drawable.stop()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatStickerItem(
    roomId: Long,
    messageId: String,
    cacheRevision: Int,
    file: MessageFile,
    ratio: Float?,
    maxDimDp: Float,
    isAnimated: Boolean = false,
    isSending: Boolean = false,
    onDecoded: (width: Int, height: Int, isAnimated: Boolean) -> Unit,
    onClick: () -> Unit,
    onErrorRetry: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cacheKey = remember(roomId, messageId, file.fid, file.order, file.url) {
        MediaCacheKey.forMessageFile(roomId, messageId, file)
    }
    var loadFailed by remember(cacheKey, file.url) { mutableStateOf(false) }
    var hasDecoded by remember(cacheKey, file.url) { mutableStateOf(false) }
    var isLoading by remember(cacheKey, file.url) { mutableStateOf(false) }
    var animatedDrawable by remember(cacheKey, file.url) { mutableStateOf<Animatable?>(null) }
    var manualRetryNonce by remember(cacheKey, file.url) { mutableIntStateOf(0) }
    var manualOriginalRequested by remember(cacheKey, file.url) { mutableStateOf(false) }
    var downloadingManualOriginal by remember(cacheKey, file.url) { mutableStateOf(false) }
    var originalUpgradeNonce by remember(cacheKey, file.url) { mutableIntStateOf(0) }
    var probeRevision by remember(cacheKey, file.url) { mutableIntStateOf(0) }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val mediaCache = (context.applicationContext as? HikariaApplication)?.mediaCacheManager
    val loadOriginalByDefault = LocalLoadOriginalImagesByDefault.current
    val isOnWifi = LocalIsOnWifiNetwork.current
    val cacheRevProvider = LocalCacheRevisionProvider.current
    LaunchedEffect(mediaCache, cacheKey, file.url) {
        val mgr = mediaCache ?: return@LaunchedEffect
        val alreadyOriginal = mgr.peekHasCachedOriginal(cacheKey, file.url)
        val hasEntry = mgr.peekCachedEntry(cacheKey) != null || mgr.peekCachedEntryByUrl(file.url) != null
        val hasProbe = mgr.peekProbeInfo(file.url) != null
        if (!alreadyOriginal || !hasEntry || !hasProbe) {
            val (discoveredOnDisk, discoveredProbe) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val disk = (!alreadyOriginal && mgr.hasCachedOriginal(cacheKey, file.url)) ||
                    (!hasEntry && (mgr.getCachedEntry(cacheKey) != null || mgr.getCachedEntryByUrl(file.url) != null))
                val probe = !hasProbe && mgr.getProbeInfo(file.url) != null
                disk to probe
            }
            if (discoveredOnDisk) {
                originalUpgradeNonce += 1
            }
            if (discoveredProbe) {
                probeRevision += 1
            }
        }
        if (mgr.peekHasCachedOriginal(cacheKey, file.url)) return@LaunchedEffect
        mgr.observeOriginalCached(cacheKey, file.url).collect {
            originalUpgradeNonce += 1
            loadFailed = false
        }
    }
    LaunchedEffect(mediaCache, file.url) {
        val mgr = mediaCache ?: return@LaunchedEffect
        mgr.observeProbeUpdated(file.url).collect {
            probeRevision += 1
        }
    }
    val hasCachedOriginal = remember(mediaCache, cacheKey, file.url, originalUpgradeNonce) {
        mediaCache?.peekHasCachedOriginal(cacheKey, file.url) == true
    }
    val cachedEntry = remember(mediaCache, cacheKey, file.url, originalUpgradeNonce) {
        mediaCache?.peekCachedEntry(cacheKey) ?: mediaCache?.peekCachedEntryByUrl(file.url)
    }
    val probeInfo = remember(mediaCache, file.url, probeRevision, originalUpgradeNonce) {
        mediaCache?.peekProbeInfo(file.url)
    }
    val probeContentLen = probeInfo?.contentLengthBytes
    val autoDownloadGifMaxBytes = if (manualOriginalRequested || hasCachedOriginal) {
        null
    } else {
        QqImageUrlPolicy.effectiveAutoDownloadGifMaxBytes(
            loadOriginalByDefault = loadOriginalByDefault,
            isOnWifi = isOnWifi,
        )
    }
    val isOversizedUnloadedGif = !hasCachedOriginal &&
        autoDownloadGifMaxBytes != null &&
        probeInfo?.exceedsAutoDownloadGifLimitFor(autoDownloadGifMaxBytes) == true
    val effectiveMime = cachedEntry?.mimeType?.takeIf {
        it.isNotBlank() && it != "application/octet-stream"
    } ?: file.type
    val effectiveFileName = file.name?.takeIf { it.isNotBlank() } ?: cachedEntry?.fileName
    val animatedSyncHint = !isOversizedUnloadedGif && (
        isAnimated ||
            probeInfo?.isGif == true ||
            ImageContainerInspector.isAnimatedMime(effectiveMime) ||
            effectiveFileName?.substringAfterLast('.', "")?.lowercase(Locale.US).let { it == "gif" || it == "apng" }
        )
    SyncAnimatedDrawablePlayback(if (animatedSyncHint) null else animatedDrawable)
    LaunchedEffect(autoDownloadGifMaxBytes) {
        if (autoDownloadGifMaxBytes == null && loadFailed && probeInfo?.isGif == true) {
            loadFailed = false
            manualRetryNonce += 1
        }
    }
    LaunchedEffect(loadFailed, cacheRevProvider) {
        if (!loadFailed) return@LaunchedEffect
        var skipInitial = true
        snapshotFlow { cacheRevProvider() }.collect {
            if (skipInitial) {
                skipInitial = false
            } else {
                loadFailed = false
                manualRetryNonce += 1
            }
        }
    }
    LaunchedEffect(cacheRevision) {
        if (loadFailed && cacheRevision > 0) {
            loadFailed = false
            manualRetryNonce += 1
        }
    }
    val retryGen = maxOf(if (loadFailed) cacheRevision else 0, manualRetryNonce)
    val mediaPreviewScale = LocalChatMediaPreviewScale.current
    val displaySize = remember(ratio, maxDimDp, mediaPreviewScale) {
        MessageVisualClassifier.computeStickerDisplaySize(
            ratio,
            maxDimDp = maxDimDp,
            previewScale = mediaPreviewScale,
        )
    }
    val animatedDecodeHint = animatedSyncHint
    val useThumbnail = isOversizedUnloadedGif && QqImageUrlPolicy.supportsThumbnailVariant(file.url)
    val downloadProgress by if ((isLoading || downloadingManualOriginal) && !loadFailed && mediaCache != null) {
        remember(mediaCache, cacheKey, useThumbnail, hasCachedOriginal, downloadingManualOriginal, retryGen) {
            val progressKey = if (useThumbnail && !hasCachedOriginal && !downloadingManualOriginal) {
                MediaCacheKey.thumbnailKeyFor(cacheKey)
            } else {
                cacheKey
            }
            mediaCache.observeDownloadProgress(progressKey)
        }.collectAsState(initial = null)
    } else {
        remember { mutableStateOf<Float?>(null) }
    }
    val triggerManualOriginalDownload: () -> Unit = {
        val mgr = mediaCache
        if (mgr != null && !downloadingManualOriginal && file.url.isNotBlank()) {
            downloadingManualOriginal = true
            manualOriginalRequested = true
            loadFailed = false
            coroutineScope.launch {
                try {
                    val res = mgr.downloadAndCache(
                        cacheKey = cacheKey,
                        roomId = roomId,
                        messageId = messageId,
                        category = MediaCacheKey.categoryForFile(file),
                        url = file.url,
                        suggestedName = file.name,
                        mimeType = file.type,
                        preferThumbnail = false,
                        autoDownloadGifMaxBytes = null,
                        probeOriginalForGif = false,
                        fileSizeBytes = file.size,
                    )
                    if (res.isSuccess) {
                        val memCache = SingletonImageLoader.get(context).memoryCache
                        memCache?.remove(MemoryCache.Key(MediaCacheKey.thumbnailKeyFor(cacheKey)))
                        memCache?.remove(MemoryCache.Key("${cacheKey}:gifcap${QqImageUrlPolicy.MAX_AUTO_DOWNLOAD_GIF_BYTES}"))
                        memCache?.remove(MemoryCache.Key(cacheKey))
                        originalUpgradeNonce += 1
                        manualRetryNonce += 1
                    } else {
                        manualOriginalRequested = false
                    }
                } finally {
                    downloadingManualOriginal = false
                }
            }
        }
    }

    Box(
        modifier = modifier
            .chatMediaDisplaySize(displaySize.widthDp, displaySize.heightDp)
            .clip(StickerClipShape)
            .background(
                if (loadFailed || file.url.isBlank() || (isLoading && !hasDecoded)) {
                    MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (loadFailed || file.url.isBlank()) 0.55f else 0.35f)
                } else {
                    Color.Transparent
                },
            )
            .combinedClickable(
                onClick = {
                    if (loadFailed && isOversizedUnloadedGif) {
                        triggerManualOriginalDownload()
                    } else if (loadFailed) {
                        loadFailed = false
                        isLoading = true
                        manualRetryNonce += 1
                        onErrorRetry()
                    } else {
                        onClick()
                    }
                },
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (!loadFailed && file.url.isNotBlank()) {
            val density = LocalDensity.current
            val maxDimPx = with(density) {
                maxOf(displaySize.widthDp, displaySize.heightDp).dp.roundToPx().coerceAtLeast(1)
            }
            val isLocalUri = file.url.startsWith("content://") || file.url.startsWith("file://")
            val hasKnownMeta = remember(cacheKey, file.url, file.width, file.height) {
                ((file.width ?: 0) > 0 && (file.height ?: 0) > 0) ||
                    MediaVisualMetaCache.get(cacheKey, file.url) != null
            }
            val requestData: Any = remember(
                cacheKey,
                roomId,
                messageId,
                file.url,
                file.name,
                file.type,
                file.size,
                isLocalUri,
                useThumbnail,
                autoDownloadGifMaxBytes,
            ) {
                if (isLocalUri) {
                    file.url
                } else {
                    CachedMediaImage(
                        cacheKey = cacheKey,
                        roomId = roomId,
                        messageId = messageId,
                        category = MediaCacheKey.categoryForFile(file),
                        url = file.url,
                        fileName = file.name,
                        mimeType = file.type,
                        preferThumbnail = useThumbnail,
                        autoDownloadGifMaxBytes = autoDownloadGifMaxBytes,
                        probeOriginalForGif = false,
                        fileSizeBytes = file.size,
                    )
                }
            }
            val imageRequest = remember(context, requestData, maxDimPx, isLocalUri, hasKnownMeta, retryGen) {
                ImageRequest.Builder(context)
                    .data(requestData)
                    .size(maxDimPx, maxDimPx)
                    .scale(Scale.FIT)
                    .precision(Precision.INEXACT)
                    .transitionFactory(
                        if (!isLocalUri && !hasKnownMeta && !hasDecoded) {
                            StaticOnlyCrossfadeTransitionFactory
                        } else {
                            Transition.Factory.NONE
                        },
                    )
                    .apply {
                        if (retryGen > 0) {
                            memoryCacheKeyExtra("retry", retryGen.toString())
                        }
                    }
                    .build()
            }
            if (animatedDecodeHint) {
                AnimatedMediaImage(
                    request = imageRequest,
                    contentDescription = file.name ?: "表情",
                    contentScale = ContentScale.Fit,
                    onLoading = {
                        isLoading = true
                        animatedDrawable = null
                    },
                    onSuccess = { img, anim ->
                        isLoading = false
                        hasDecoded = true
                        animatedDrawable = null
                        onDecoded(img.width, img.height, anim)
                    },
                    onError = {
                        isLoading = false
                        loadFailed = true
                        animatedDrawable = null
                        if (!isOversizedUnloadedGif) onErrorRetry()
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = file.name ?: "表情",
                    contentScale = ContentScale.Fit,
                    onLoading = {
                        isLoading = true
                        animatedDrawable = null
                    },
                    onSuccess = { state ->
                        isLoading = false
                        hasDecoded = true
                        val img = state.result.image
                        val drawable = (img as? DrawableImage)?.drawable
                        val anim = drawable as? Animatable
                        animatedDrawable = anim
                        onDecoded(img.width, img.height, anim != null)
                    },
                    onError = {
                        isLoading = false
                        loadFailed = true
                        animatedDrawable = null
                        if (!isOversizedUnloadedGif) onErrorRetry()
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (animatedDrawable != null) Modifier.graphicsLayer() else Modifier),
                )
            }
            if (isSending) {
                MediaLoadingSpinner(
                    progress = null,
                    size = 30.dp,
                )
            } else if (downloadingManualOriginal || (isLoading && !hasDecoded)) {
                MediaLoadingSpinner(
                    progress = downloadProgress,
                    size = 30.dp,
                )
            }
            if (isOversizedUnloadedGif && !downloadingManualOriginal) {
                val sizeLabel = probeContentLen?.let { "GIF · ${formatStorageSize(it)}" } ?: "GIF · >5 MB"
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.62f))
                        .clickable(onClick = triggerManualOriginalDownload)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = sizeLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        } else {
            val oversizedLabel = if (loadFailed && isOversizedUnloadedGif) {
                probeContentLen?.let { "GIF ${formatStorageSize(it)}\n点击下载" } ?: "GIF 超过 5 MB\n点击下载"
            } else if (loadFailed) {
                "刷新表情"
            } else {
                "表情"
            }
            MediaErrorPlaceholder(
                label = oversizedLabel,
            )
            if (isSending || downloadingManualOriginal) {
                MediaLoadingSpinner(
                    progress = if (downloadingManualOriginal) downloadProgress else null,
                    size = 30.dp,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatPhotoItem(
    roomId: Long,
    messageId: String,
    cacheRevision: Int,
    file: MessageFile,
    targetWidthDp: Float = 248f,
    targetHeightDp: Float = 320f,
    isLongImage: Boolean,
    isAnimated: Boolean,
    contentScale: ContentScale = ContentScale.Fit,
    isSending: Boolean = false,
    onDecoded: (width: Int, height: Int, isAnimated: Boolean) -> Unit,
    onClick: () -> Unit,
    onErrorRetry: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cacheKey = remember(roomId, messageId, file.fid, file.order, file.url) {
        MediaCacheKey.forMessageFile(roomId, messageId, file)
    }
    var loadFailed by remember(cacheKey, file.url) { mutableStateOf(false) }
    var hasDecoded by remember(cacheKey, file.url) { mutableStateOf(false) }
    var isLoading by remember(cacheKey, file.url) { mutableStateOf(false) }
    var animatedDrawable by remember(cacheKey, file.url) { mutableStateOf<Animatable?>(null) }
    val animatedSyncHint = isAnimated ||
        ImageContainerInspector.isAnimatedMime(file.type) ||
        file.name?.substringAfterLast('.', "")?.lowercase(Locale.US).let { it == "gif" || it == "apng" }
    SyncAnimatedDrawablePlayback(if (animatedSyncHint) null else animatedDrawable)
    var manualRetryNonce by remember(cacheKey, file.url) { mutableIntStateOf(0) }
    val cacheRevProvider = LocalCacheRevisionProvider.current
    LaunchedEffect(loadFailed, cacheRevProvider) {
        if (!loadFailed) return@LaunchedEffect
        var skipInitial = true
        snapshotFlow { cacheRevProvider() }.collect {
            if (skipInitial) {
                skipInitial = false
            } else {
                loadFailed = false
                manualRetryNonce += 1
            }
        }
    }
    LaunchedEffect(cacheRevision) {
        if (loadFailed && cacheRevision > 0) {
            loadFailed = false
            manualRetryNonce += 1
        }
    }
    val retryGen = maxOf(if (loadFailed) cacheRevision else 0, manualRetryNonce)
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val mediaCache = (context.applicationContext as? HikariaApplication)?.mediaCacheManager
    val loadOriginalByDefault = LocalLoadOriginalImagesByDefault.current
    val isOnWifi = LocalIsOnWifiNetwork.current
    var originalUpgradeNonce by remember(cacheKey, file.url) { mutableIntStateOf(0) }
    var probeRevision by remember(cacheKey, file.url) { mutableIntStateOf(0) }
    var manualOriginalRequested by remember(cacheKey, file.url) { mutableStateOf(false) }
    var downloadingManualOriginal by remember(cacheKey, file.url) { mutableStateOf(false) }
    LaunchedEffect(mediaCache, cacheKey, file.url) {
        val mgr = mediaCache ?: return@LaunchedEffect
        val alreadyOriginal = mgr.peekHasCachedOriginal(cacheKey, file.url)
        val hasEntry = mgr.peekCachedEntry(cacheKey) != null || mgr.peekCachedEntryByUrl(file.url) != null
        val hasProbe = mgr.peekProbeInfo(file.url) != null
        if (!alreadyOriginal || !hasEntry || !hasProbe) {
            val (discoveredOnDisk, discoveredProbe) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val disk = (!alreadyOriginal && mgr.hasCachedOriginal(cacheKey, file.url)) ||
                    (!hasEntry && (mgr.getCachedEntry(cacheKey) != null || mgr.getCachedEntryByUrl(file.url) != null))
                val probe = !hasProbe && mgr.getProbeInfo(file.url) != null
                disk to probe
            }
            if (discoveredOnDisk) {
                originalUpgradeNonce += 1
            }
            if (discoveredProbe) {
                probeRevision += 1
            }
        }
        if (mgr.peekHasCachedOriginal(cacheKey, file.url)) return@LaunchedEffect
        mgr.observeOriginalCached(cacheKey, file.url).collect {
            originalUpgradeNonce += 1
            loadFailed = false
        }
    }
    LaunchedEffect(mediaCache, file.url) {
        val mgr = mediaCache ?: return@LaunchedEffect
        mgr.observeProbeUpdated(file.url).collect {
            probeRevision += 1
        }
    }
    val hasCachedOriginal = remember(mediaCache, cacheKey, file.url, originalUpgradeNonce) {
        mediaCache?.peekHasCachedOriginal(cacheKey, file.url) == true
    }
    val cachedEntry = remember(mediaCache, cacheKey, file.url, originalUpgradeNonce) {
        mediaCache?.peekCachedEntry(cacheKey) ?: mediaCache?.peekCachedEntryByUrl(file.url)
    }
    val probeInfo = remember(mediaCache, file.url, probeRevision, originalUpgradeNonce) {
        mediaCache?.peekProbeInfo(file.url)
    }
    val probeContentLen = probeInfo?.contentLengthBytes
    val autoDownloadGifMaxBytes = if (manualOriginalRequested || hasCachedOriginal) {
        null
    } else {
        QqImageUrlPolicy.effectiveAutoDownloadGifMaxBytes(
            loadOriginalByDefault = loadOriginalByDefault,
            isOnWifi = isOnWifi,
        )
    }
    val isOversizedUnloadedGif = !hasCachedOriginal &&
        autoDownloadGifMaxBytes != null &&
        probeInfo?.exceedsAutoDownloadGifLimitFor(autoDownloadGifMaxBytes) == true
    val effectiveMime = cachedEntry?.mimeType?.takeIf {
        it.isNotBlank() && it != "application/octet-stream"
    } ?: file.type
    val effectiveFileName = file.name?.takeIf { it.isNotBlank() } ?: cachedEntry?.fileName
    val animatedDecodeHint = remember(isAnimated, effectiveMime, effectiveFileName, isOversizedUnloadedGif, probeInfo?.isGif) {
        if (isOversizedUnloadedGif) {
            false
        } else {
            val animatedExt = effectiveFileName?.substringAfterLast('.', "")?.lowercase(Locale.US).orEmpty()
            isAnimated ||
                probeInfo?.isGif == true ||
                ImageContainerInspector.isAnimatedMime(effectiveMime) ||
                animatedExt == "gif" ||
                animatedExt == "apng"
        }
    }
    LaunchedEffect(autoDownloadGifMaxBytes) {
        if (autoDownloadGifMaxBytes == null && loadFailed && probeInfo?.isGif == true) {
            loadFailed = false
            manualRetryNonce += 1
        }
    }
    val useThumbnail = remember(
        file.url,
        effectiveMime,
        effectiveFileName,
        file.width,
        file.height,
        file.size,
        file.isFace,
        isAnimated,
        probeInfo?.isGif,
        hasCachedOriginal,
        manualOriginalRequested,
        isOversizedUnloadedGif,
        loadOriginalByDefault,
        autoDownloadGifMaxBytes,
    ) {
        when {
            hasCachedOriginal || manualOriginalRequested -> false
            isOversizedUnloadedGif -> QqImageUrlPolicy.supportsThumbnailVariant(file.url)
            isAnimated || probeInfo?.isGif == true -> false
            else -> QqImageUrlPolicy.shouldUseThumbnail(
                url = file.url,
                category = MediaCacheKey.categoryForFile(file),
                mimeType = effectiveMime,
                fileName = effectiveFileName,
                loadOriginalByDefault = loadOriginalByDefault,
                width = file.width,
                height = file.height,
                fileSizeBytes = file.size,
                maxAutoDownloadGifBytes = autoDownloadGifMaxBytes,
            )
        }
    }
    val probeOriginalForGif = useThumbnail && !isOversizedUnloadedGif
    val downloadProgress by if ((isLoading || downloadingManualOriginal) && !loadFailed && mediaCache != null) {
        remember(mediaCache, cacheKey, useThumbnail, hasCachedOriginal, downloadingManualOriginal, retryGen) {
            val progressKey = if (useThumbnail && !hasCachedOriginal && !downloadingManualOriginal) {
                MediaCacheKey.thumbnailKeyFor(cacheKey)
            } else {
                cacheKey
            }
            mediaCache.observeDownloadProgress(progressKey)
        }.collectAsState(initial = null)
    } else {
        remember { mutableStateOf<Float?>(null) }
    }
    val triggerManualOriginalDownload: () -> Unit = {
        val mgr = mediaCache
        if (mgr != null && !downloadingManualOriginal && file.url.isNotBlank()) {
            downloadingManualOriginal = true
            manualOriginalRequested = true
            loadFailed = false
            coroutineScope.launch {
                try {
                    val res = mgr.downloadAndCache(
                        cacheKey = cacheKey,
                        roomId = roomId,
                        messageId = messageId,
                        category = MediaCacheKey.categoryForFile(file),
                        url = file.url,
                        suggestedName = file.name,
                        mimeType = file.type,
                        preferThumbnail = false,
                        autoDownloadGifMaxBytes = null,
                        probeOriginalForGif = false,
                        fileSizeBytes = file.size,
                    )
                    if (res.isSuccess) {
                        val memCache = SingletonImageLoader.get(context).memoryCache
                        memCache?.remove(MemoryCache.Key(MediaCacheKey.thumbnailKeyFor(cacheKey)))
                        memCache?.remove(MemoryCache.Key("${cacheKey}:gifcap${QqImageUrlPolicy.MAX_AUTO_DOWNLOAD_GIF_BYTES}"))
                        memCache?.remove(MemoryCache.Key(cacheKey))
                        originalUpgradeNonce += 1
                        manualRetryNonce += 1
                    } else {
                        manualOriginalRequested = false
                    }
                } finally {
                    downloadingManualOriginal = false
                }
            }
        }
    }

    Box(
        modifier = modifier
            .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f))
            .combinedClickable(
                onClick = {
                    if (loadFailed && isOversizedUnloadedGif) {
                        triggerManualOriginalDownload()
                    } else if (loadFailed) {
                        loadFailed = false
                        isLoading = true
                        manualRetryNonce += 1
                        onErrorRetry()
                    } else {
                        onClick()
                    }
                },
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (!loadFailed && file.url.isNotBlank()) {
            val density = LocalDensity.current
            val decodeWidthDp = if (animatedDecodeHint) {
                targetWidthDp
            } else if (contentScale == ContentScale.Fit) {
                maxOf(targetWidthDp, 260f)
            } else {
                targetWidthDp
            }
            val decodeHeightDp = if (animatedDecodeHint) {
                targetHeightDp
            } else if (contentScale == ContentScale.Fit) {
                maxOf(targetHeightDp, 310f)
            } else {
                targetHeightDp
            }
            var widthPx = with(density) { decodeWidthDp.dp.roundToPx().coerceAtLeast(1) }
            var heightPx = with(density) { decodeHeightDp.dp.roundToPx().coerceAtLeast(1) }
            val maxEdgePx = if (animatedDecodeHint) MAX_INLINE_ANIMATED_DECODE_PX else MAX_INLINE_STATIC_DECODE_PX
            val longest = maxOf(widthPx, heightPx)
            if (longest > maxEdgePx) {
                val ratio = maxEdgePx.toFloat() / longest.toFloat()
                widthPx = (widthPx * ratio).roundToInt().coerceAtLeast(1)
                heightPx = (heightPx * ratio).roundToInt().coerceAtLeast(1)
            }
            val isLocalUri = file.url.startsWith("content://") || file.url.startsWith("file://")
            val hasKnownMeta = remember(cacheKey, file.url, file.width, file.height) {
                ((file.width ?: 0) > 0 && (file.height ?: 0) > 0) ||
                    MediaVisualMetaCache.get(cacheKey, file.url) != null
            }
            val requestData: Any = remember(
                cacheKey,
                roomId,
                messageId,
                file.url,
                file.name,
                file.type,
                file.size,
                isLocalUri,
                useThumbnail,
                autoDownloadGifMaxBytes,
                probeOriginalForGif,
            ) {
                if (isLocalUri) {
                    file.url
                } else {
                    CachedMediaImage(
                        cacheKey = cacheKey,
                        roomId = roomId,
                        messageId = messageId,
                        category = MediaCacheKey.categoryForFile(file),
                        url = file.url,
                        fileName = file.name,
                        mimeType = file.type,
                        preferThumbnail = useThumbnail,
                        autoDownloadGifMaxBytes = autoDownloadGifMaxBytes,
                        probeOriginalForGif = probeOriginalForGif,
                        fileSizeBytes = file.size,
                    )
                }
            }
            val imageRequest = remember(
                context,
                requestData,
                widthPx,
                heightPx,
                isLocalUri,
                hasKnownMeta,
                isAnimated,
                contentScale,
                retryGen,
            ) {
                ImageRequest.Builder(context)
                    .data(requestData)
                    .size(widthPx, heightPx)
                    .scale(if (contentScale == ContentScale.Fit) Scale.FIT else Scale.FILL)
                    .precision(Precision.INEXACT)
                    .transitionFactory(
                        if (!isLocalUri && !hasKnownMeta && !hasDecoded && !isAnimated) {
                            StaticOnlyCrossfadeTransitionFactory
                        } else {
                            Transition.Factory.NONE
                        },
                    )
                    .apply {
                        if (retryGen > 0) {
                            memoryCacheKeyExtra("retry", retryGen.toString())
                        }
                    }
                    .build()
            }
            if (animatedDecodeHint || isAnimated || animatedDrawable != null) {
                AnimatedMediaImage(
                    request = imageRequest,
                    contentDescription = file.name ?: "图片",
                    contentScale = contentScale,
                    onLoading = {
                        isLoading = true
                        animatedDrawable = null
                    },
                    onSuccess = { img, anim ->
                        isLoading = false
                        hasDecoded = true
                        animatedDrawable = null
                        onDecoded(img.width, img.height, anim)
                    },
                    onError = {
                        isLoading = false
                        loadFailed = true
                        animatedDrawable = null
                        if (!isOversizedUnloadedGif) onErrorRetry()
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = file.name ?: "图片",
                    contentScale = contentScale,
                    onLoading = {
                        isLoading = true
                        animatedDrawable = null
                    },
                    onSuccess = { state ->
                        isLoading = false
                        hasDecoded = true
                        val img = state.result.image
                        val anim = (img as? DrawableImage)?.drawable as? Animatable
                        animatedDrawable = anim
                        onDecoded(img.width, img.height, anim != null)
                    },
                    onError = {
                        isLoading = false
                        loadFailed = true
                        animatedDrawable = null
                        if (!isOversizedUnloadedGif) onErrorRetry()
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (animatedDecodeHint || animatedDrawable != null) Modifier.graphicsLayer() else Modifier),
                )
            }
            if (isSending) {
                MediaLoadingSpinner(
                    progress = null,
                    size = if (contentScale == ContentScale.Crop) 32.dp else 42.dp,
                )
            } else if (downloadingManualOriginal || (isLoading && !hasDecoded)) {
                MediaLoadingSpinner(
                    progress = downloadProgress,
                    size = if (contentScale == ContentScale.Crop) 32.dp else 42.dp,
                )
            }
            val badgeText = when {
                isOversizedUnloadedGif && !downloadingManualOriginal ->
                    probeContentLen?.let { "GIF · ${formatStorageSize(it)}" } ?: "GIF · >5 MB"
                isLongImage && contentScale != ContentScale.Fit -> "长图"
                isAnimated || file.type.equals("image/gif", ignoreCase = true) || probeInfo?.isGif == true -> "GIF"
                else -> null
            }
            if (badgeText != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = if (isOversizedUnloadedGif) 0.62f else 0.50f))
                        .then(
                            if (isOversizedUnloadedGif) {
                                Modifier.clickable(onClick = triggerManualOriginalDownload)
                            } else {
                                Modifier
                            },
                        )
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
            val placeholderLabel = if (loadFailed && isOversizedUnloadedGif) {
                probeContentLen?.let { "GIF ${formatStorageSize(it)}\n点击下载" } ?: "GIF 超过 5 MB\n点击下载"
            } else if (loadFailed) {
                "点击刷新图片"
            } else {
                file.name ?: "图片"
            }
            MediaErrorPlaceholder(
                label = placeholderLabel,
            )
            if (isSending || downloadingManualOriginal) {
                MediaLoadingSpinner(
                    progress = if (downloadingManualOriginal) downloadProgress else null,
                    size = if (contentScale == ContentScale.Crop) 32.dp else 42.dp,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatVideoItem(
    roomId: Long,
    messageId: String,
    cacheRevision: Int,
    file: MessageFile,
    initialRatio: Float?,
    maxWidthDp: Float = 260f,
    maxHeightDp: Float = 320f,
    downloadProgress: Float? = null,
    stageProgress: Pair<String, Float>? = null,
    isSending: Boolean = false,
    onResolveFileUrl: (MessageFile, (String) -> Unit) -> Unit = { _, _ -> },
    onDecodedMeta: (width: Int, height: Int, durationMs: Long) -> Unit = { _, _, _ -> },
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val mediaCache = (context.applicationContext as? HikariaApplication)?.mediaCacheManager
    val cacheKey = remember(roomId, messageId, file.fid, file.order, file.url) {
        MediaCacheKey.forMessageFile(roomId, messageId, file)
    }
    val initialCached = remember(cacheKey, cacheRevision) {
        VideoPosterManager.peekCachedPoster(roomId, messageId, file, mediaCache)
    }
    var posterFile by remember(cacheKey, file.url, cacheRevision) {
        mutableStateOf(initialCached?.posterFile)
    }
    var probedWidth by remember(cacheKey, file.url, cacheRevision) {
        mutableIntStateOf(initialCached?.width ?: (file.width ?: 0))
    }
    var probedHeight by remember(cacheKey, file.url, cacheRevision) {
        mutableIntStateOf(initialCached?.height ?: (file.height ?: 0))
    }
    var probedDurationMs by remember(cacheKey, file.url, cacheRevision) {
        mutableStateOf(
            initialCached?.durationMs?.takeIf { it > 0L }
                ?: ((file.durationSec ?: 0) * 1000L).coerceAtLeast(0L),
        )
    }

    val cacheRevProvider = LocalCacheRevisionProvider.current
    LaunchedEffect(cacheKey, file.url, cacheRevision, posterFile == null || probedWidth <= 0 || probedHeight <= 0, cacheRevProvider) {
        if (posterFile != null && probedWidth > 0 && probedHeight > 0) return@LaunchedEffect
        suspend fun ensureOnce() {
            val meta = VideoPosterManager.ensurePoster(
                context = context,
                roomId = roomId,
                messageId = messageId,
                file = file,
                mediaCache = mediaCache,
                resolveRemoteUrl = {
                    if (file.url.isNotBlank()) {
                        file.url
                    } else {
                        suspendCancellableCoroutine<String?> { cont ->
                            onResolveFileUrl(file) { resolved ->
                                if (cont.isActive) cont.resume(resolved.takeIf { it.isNotBlank() })
                            }
                        }
                    }
                },
            )
            if (meta != null) {
                if (meta.posterFile != null) posterFile = meta.posterFile
                if (meta.width > 0 && meta.height > 0) {
                    probedWidth = meta.width
                    probedHeight = meta.height
                }
                if (meta.durationMs > 0L) {
                    probedDurationMs = meta.durationMs
                }
                if (meta.width > 0 && meta.height > 0) {
                    onDecodedMeta(meta.width, meta.height, meta.durationMs)
                }
            }
        }
        ensureOnce()
        if (posterFile == null) {
            var skipInitial = true
            snapshotFlow { cacheRevProvider() }.collect {
                if (skipInitial) {
                    skipInitial = false
                } else if (posterFile == null) {
                    ensureOnce()
                }
            }
        }
    }

    val effectiveRatio = remember(initialRatio, probedWidth, probedHeight) {
        when {
            probedWidth > 0 && probedHeight > 0 -> probedWidth.toFloat() / probedHeight.toFloat()
            initialRatio != null && initialRatio > 0f -> initialRatio
            else -> null
        }
    }
    val displaySize = remember(effectiveRatio, maxWidthDp, maxHeightDp) {
        MessageVisualClassifier.computeVideoDisplaySize(
            aspectRatio = effectiveRatio,
            maxWidthDp = maxWidthDp,
            maxHeightDp = maxHeightDp,
        )
    }

    val activePoster = posterFile
    val activeProgress: Float? = stageProgress?.second?.takeIf { it >= 0f && it < 0.999f } ?: downloadProgress
    val showSpinner = stageProgress != null || downloadProgress != null || isSending
    val badgeText = remember(stageProgress, downloadProgress, isSending, probedDurationMs, file.size) {
        when {
            stageProgress != null -> {
                if (stageProgress.second in 0f..0.9989f) {
                    "${stageProgress.first} ${(stageProgress.second * 100).toInt().coerceIn(0, 100)}%"
                } else {
                    stageProgress.first
                }
            }
            downloadProgress != null -> "下载中 ${(downloadProgress * 100).toInt().coerceIn(0, 100)}%"
            else -> buildList {
                if (probedDurationMs > 0L) add(OutgoingMediaPolicy.formatDurationClock(probedDurationMs))
                file.size?.takeIf { it > 0L }?.let { add(formatMediaBytes(it)) }
            }.joinToString(" · ").ifBlank { if (isSending) "发送中…" else "视频" }
        }
    }

    Box(
        modifier = modifier
            .size(displaySize.widthDp.dp, displaySize.heightDp.dp)
            .background(VideoPlaceholderBrush)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (activePoster != null) {
            val density = LocalDensity.current
            val wPx = with(density) { displaySize.widthDp.dp.roundToPx().coerceIn(1, MAX_INLINE_STATIC_DECODE_PX) }
            val hPx = with(density) { displaySize.heightDp.dp.roundToPx().coerceIn(1, MAX_INLINE_STATIC_DECODE_PX) }
            val posterRequest = remember(context, activePoster, wPx, hPx) {
                ImageRequest.Builder(context)
                    .data(activePoster)
                    .size(wPx, hPx)
                    .scale(Scale.FILL)
                    .precision(Precision.INEXACT)
                    .crossfade(true)
                    .build()
            }
            AsyncImage(
                model = posterRequest,
                contentDescription = file.name ?: "视频",
                contentScale = ContentScale.Crop,
                onError = { posterFile = null },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Top-left duration / size / progress badge
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(7.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.56f))
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Text(
                text = badgeText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White,
                maxLines = 1,
            )
        }

        // Center play button or loading spinner
        if (showSpinner) {
            MediaLoadingSpinner(
                progress = activeProgress,
                size = 48.dp,
            )
        } else {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.48f)),
                contentAlignment = Alignment.Center,
            ) {
                Spacer(
                    modifier = Modifier
                        .size(20.dp)
                        .drawWithCache {
                            val left = size.width * 0.28f
                            val right = size.width * 0.84f
                            val top = size.height * 0.16f
                            val bottom = size.height * 0.84f
                            val path = Path().apply {
                                moveTo(left, top)
                                lineTo(right, size.height * 0.50f)
                                lineTo(left, bottom)
                                close()
                            }
                            onDrawBehind {
                                drawPath(path = path, color = Color.White)
                            }
                        },
                )
            }
        }
    }
}

@Composable
private fun PhotoAlbumGrid(
    roomId: Long,
    messageId: String,
    files: List<MessageFile>,
    cacheRevision: Int,
    isAnimatedFor: (Int, MessageFile) -> Boolean,
    isSending: Boolean = false,
    onDecoded: (index: Int, file: MessageFile, width: Int, height: Int, isAnimated: Boolean) -> Unit,
    onClickFile: (index: Int, file: MessageFile) -> Unit,
    onErrorRetry: () -> Unit,
    onLongClick: () -> Unit,
) {
    val mediaPreviewScale = LocalChatMediaPreviewScale.current
    val metrics = remember(mediaPreviewScale) {
        MessageVisualClassifier.computeAlbumGridDisplayMetrics(mediaPreviewScale)
    }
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
                    ChatPhotoItem(
                        roomId = roomId,
                        messageId = messageId,
                        cacheRevision = cacheRevision,
                        file = file,
                        targetWidthDp = metrics.gridWidthDp * 0.5f,
                        targetHeightDp = metrics.twoPhotoRowHeightDp,
                        isLongImage = false,
                        isAnimated = isAnimatedFor(idx, file),
                        contentScale = ContentScale.Crop,
                        isSending = isSending,
                        onDecoded = { w, h, anim -> onDecoded(idx, file, w, h, anim) },
                        onClick = { onClickFile(idx, file) },
                        onErrorRetry = onErrorRetry,
                        onLongClick = onLongClick,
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
                ChatPhotoItem(
                    roomId = roomId,
                    messageId = messageId,
                    cacheRevision = cacheRevision,
                    file = topFile,
                    targetWidthDp = metrics.gridWidthDp,
                    targetHeightDp = metrics.topFullRowHeightDp,
                    isLongImage = false,
                    isAnimated = isAnimatedFor(0, topFile),
                    contentScale = ContentScale.Crop,
                    isSending = isSending,
                    onDecoded = { w, h, anim -> onDecoded(0, topFile, w, h, anim) },
                    onClick = { onClickFile(0, topFile) },
                    onErrorRetry = onErrorRetry,
                    onLongClick = onLongClick,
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
                    ChatPhotoItem(
                        roomId = roomId,
                        messageId = messageId,
                        cacheRevision = cacheRevision,
                        file = leftFile,
                        targetWidthDp = metrics.gridWidthDp * 0.5f,
                        targetHeightDp = metrics.pairRowHeightDp,
                        isLongImage = false,
                        isAnimated = isAnimatedFor(leftIdx, leftFile),
                        contentScale = ContentScale.Crop,
                        isSending = isSending,
                        onDecoded = { w, h, anim -> onDecoded(leftIdx, leftFile, w, h, anim) },
                        onClick = { onClickFile(leftIdx, leftFile) },
                        onErrorRetry = onErrorRetry,
                        onLongClick = onLongClick,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    if (rightIdx < files.size) {
                        val rightFile = files[rightIdx]
                        ChatPhotoItem(
                            roomId = roomId,
                            messageId = messageId,
                            cacheRevision = cacheRevision,
                            file = rightFile,
                            targetWidthDp = metrics.gridWidthDp * 0.5f,
                            targetHeightDp = metrics.pairRowHeightDp,
                            isLongImage = false,
                            isAnimated = isAnimatedFor(rightIdx, rightFile),
                            contentScale = ContentScale.Crop,
                            isSending = isSending,
                            onDecoded = { w, h, anim -> onDecoded(rightIdx, rightFile, w, h, anim) },
                            onClick = { onClickFile(rightIdx, rightFile) },
                            onErrorRetry = onErrorRetry,
                            onLongClick = onLongClick,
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
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(10.dp),
    ) {
        Icon(
            imageVector = MiuixIcons.Image,
            contentDescription = null,
            tint = MiuixTheme.colorScheme.primary,
            modifier = Modifier.size(28.dp),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            color = MiuixTheme.colorScheme.onBackgroundVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun formatMediaBytes(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
    else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RichCardBlock(
    card: RichCardInfo,
    bubbleFg: Color,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val iconPx = with(density) { 16.dp.roundToPx().coerceAtLeast(1) }
    val previewPx = with(density) { 60.dp.roundToPx().coerceAtLeast(1) }
    var thumbFailed by remember(card.previewUrl) { mutableStateOf(false) }
    var iconFailed by remember(card.iconUrl) { mutableStateOf(false) }
    val hostHint = remember(card.jumpUrl) {
        card.jumpUrl?.let { raw ->
            runCatching { URI(raw).host?.removePrefix("www.")?.takeIf { it.isNotBlank() } }.getOrNull()
        }
    }

    Column(
        modifier = Modifier
            .widthIn(min = 210.dp, max = 320.dp)
            .fillMaxWidth()
            .padding(bottom = 4.dp)
            .clip(AttachmentCardShape)
            .background(bubbleFg.copy(alpha = 0.08f))
            .border(0.5.dp, bubbleFg.copy(alpha = 0.10f), AttachmentCardShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 11.dp, vertical = 9.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!card.iconUrl.isNullOrBlank() && !iconFailed) {
                val iconReq = remember(context, card.iconUrl, iconPx) {
                    ImageRequest.Builder(context)
                        .data(card.iconUrl)
                        .size(iconPx, iconPx)
                        .scale(Scale.FILL)
                        .precision(Precision.INEXACT)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = iconReq,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onError = { iconFailed = true },
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CardIconShape),
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = card.sourceTag ?: card.appLabel,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (!card.jumpUrl.isNullOrBlank()) "打开 ↗" else "详情",
                fontSize = 11.sp,
                color = bubbleFg.copy(alpha = 0.6f),
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(bubbleFg.copy(alpha = 0.08f)),
        )
        Spacer(modifier = Modifier.height(7.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = card.title,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = bubbleFg,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (card.desc.isNotBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = card.desc,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = bubbleFg.copy(alpha = 0.76f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!hostHint.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = hostHint,
                        fontSize = 11.sp,
                        color = bubbleFg.copy(alpha = 0.52f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!card.previewUrl.isNullOrBlank() && !thumbFailed) {
                val previewReq = remember(context, card.previewUrl, previewPx) {
                    ImageRequest.Builder(context)
                        .data(card.previewUrl)
                        .size(previewPx, previewPx)
                        .scale(Scale.FILL)
                        .precision(Precision.INEXACT)
                        .crossfade(false)
                        .build()
                }
                Spacer(modifier = Modifier.width(10.dp))
                var thumbLoading by remember(card.previewUrl) { mutableStateOf(false) }
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CardThumbShape)
                        .background(bubbleFg.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = previewReq,
                        contentDescription = card.title,
                        contentScale = ContentScale.Crop,
                        onLoading = { thumbLoading = true },
                        onSuccess = { thumbLoading = false },
                        onError = {
                            thumbLoading = false
                            thumbFailed = true
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (thumbLoading) {
                        MediaLoadingSpinner(size = 24.dp, strokeWidth = 2.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageButtonsBlock(
    messageId: String,
    rows: List<List<MessageButton>>,
    bubbleFg: Color,
    previewMode: Boolean,
    onButtonClick: (MessageButton) -> Unit,
) {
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
                            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .border(
                                width = 0.75.dp,
                                color = MiuixTheme.colorScheme.primary.copy(alpha = 0.34f),
                                shape = BotButtonShape,
                            )
                            .clickable(enabled = !previewMode && button.url.isNotBlank()) {
                                visitedKeys[key] = true
                                onButtonClick(button)
                            }
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (isExternal) "$label ↗" else label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (bubbleFg == MiuixTheme.colorScheme.onPrimary) {
                                bubbleFg
                            } else {
                                MiuixTheme.colorScheme.primary
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineBubbleSenderHeader(
    header: BubbleSenderHeader,
    isDarkBubble: Boolean,
    modifier: Modifier = Modifier,
) {
    val nameColor = remember(header.senderId, isDarkBubble) {
        chatSenderNameColor(header.senderId, isDarkBubble)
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
            modifier = Modifier.weight(1f, fill = false),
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
    modifier: Modifier = Modifier,
) {
    val wallpaperStyle = LocalChatWallpaperStyle.current
    val headerScrimColor = wallpaperStyle?.senderHeaderScrimColor ?: Color.Transparent
    val hasHeaderScrim = headerScrimColor.alpha > 0f
    val onDarkSurface = wallpaperStyle?.isDarkBackdrop ?: LocalChatColors.current.isDark
    val senderNameColor = wallpaperStyle?.senderNameColor ?: MiuixTheme.colorScheme.onBackgroundVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.then(
            if (hasHeaderScrim) {
                Modifier
                    .clip(FramelessHeaderScrimShape)
                    .background(headerScrimColor)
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
            modifier = Modifier.weight(1f, fill = false),
        )
        if (header.isMarkdown) {
            Spacer(modifier = Modifier.width(5.dp))
            MarkdownBadgePill(
                backgroundColor = wallpaperStyle?.markdownBadgeBackground
                    ?: MiuixTheme.colorScheme.onBackgroundVariant.copy(alpha = 0.12f),
                textColor = wallpaperStyle?.markdownBadgeTextColor
                    ?: MiuixTheme.colorScheme.onBackgroundVariant,
            )
        }
    }
}
