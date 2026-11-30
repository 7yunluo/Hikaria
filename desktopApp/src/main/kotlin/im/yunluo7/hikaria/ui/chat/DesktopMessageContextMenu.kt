// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.chat

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.canReactToMessage
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.SendStatus
import im.yunluo7.hikaria.protocol.AnimatedEmojiCatalog
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.CloudHistoryPolicy
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.protocol.MessageEssenceState
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.protocol.QqReactionCatalog
import im.yunluo7.hikaria.protocol.ReactionChoice
import im.yunluo7.hikaria.protocol.ReactionPickerCategory
import im.yunluo7.hikaria.protocol.RecallInfoFormatter
import im.yunluo7.hikaria.protocol.StandaloneFaceContent
import im.yunluo7.hikaria.ui.components.DESKTOP_CONTEXT_MENU_SHAPE
import im.yunluo7.hikaria.ui.components.DesktopContextMenuCustomRow
import im.yunluo7.hikaria.ui.components.DesktopContextMenuDivider
import im.yunluo7.hikaria.ui.components.DesktopContextMenuRow
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.media.BundledQqFace
import im.yunluo7.hikaria.ui.media.DesktopAnimatedEmojiView
import im.yunluo7.hikaria.ui.media.loadBundledQqFaceBitmap
import im.yunluo7.hikaria.ui.theme.LocalAnimatedEmojiEnabled
import im.yunluo7.hikaria.ui.theme.LocalChatTextDisplayOptions
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.File
import top.yukonga.miuix.kmp.icon.extended.Filter
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.Forward
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Messages
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Reply
import top.yukonga.miuix.kmp.icon.extended.SelectAll
import top.yukonga.miuix.kmp.icon.extended.Undo
import top.yukonga.miuix.kmp.icon.extended.Unpin
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

data class DesktopMessageMenuAnchor(
    val message: Message,
    val messageBoundsInRoot: Rect,
    val pointerInRoot: Offset,
    val selectedText: String? = null,
    val canSelectAllText: Boolean = false,
    val onSelectAllText: (() -> Unit)? = null,
    val targetAttachmentFile: MessageFile? = null,
)

internal enum class DesktopMessageMenuMode {
    SELECTED_TEXT,
    MESSAGE,
}

internal fun resolveDesktopMessageMenuMode(selectedText: String?): DesktopMessageMenuMode =
    if (!selectedText.isNullOrEmpty()) DesktopMessageMenuMode.SELECTED_TEXT else DesktopMessageMenuMode.MESSAGE

internal fun extractSelectedText(selectedTexts: List<String>): String? =
    selectedTexts
        .takeIf { it.isNotEmpty() }
        ?.joinToString("\n")
        ?.takeIf { it.isNotEmpty() }

internal fun isEntireSelectableTextSelected(
    selectedText: String,
    selectableTexts: List<String>,
): Boolean {
    if (selectedText.isEmpty() || selectableTexts.isEmpty()) return false
    return selectedText == selectableTexts.joinToString("\n")
}

internal fun isPointerInSelectableText(
    pointerInRoot: Offset,
    textBoundsInRoot: Rect?,
    bubbleBoundsInRoot: Rect?,
    tolerancePx: Float,
): Boolean {
    val activeBounds = textBoundsInRoot?.takeIf { it.width > 0f && it.height > 0f }
        ?: bubbleBoundsInRoot?.takeIf { it.width > 0f && it.height > 0f }
        ?: return false
    return activeBounds.inflate(tolerancePx.coerceAtLeast(0f)).contains(pointerInRoot)
}

internal fun MessageFile.isGenericFileAttachment(): Boolean =
    !isImage && !isVideo && !isAudio

internal fun resolveTargetGenericFile(
    message: Message,
    hitAttachmentFile: MessageFile? = null,
): MessageFile? {
    if (message.deleted) return null
    if (hitAttachmentFile != null && hitAttachmentFile.isGenericFileAttachment()) {
        return hitAttachmentFile
    }
    return message.files.firstOrNull { it.isGenericFileAttachment() }
}

internal fun isRedundantFileCopyText(
    copyText: String,
    file: MessageFile,
): Boolean {
    val trimmed = copyText.trim()
    if (trimmed.isEmpty()) return true
    if (trimmed == "[文件]" || trimmed.equals("[File]", ignoreCase = true)) return true
    val fileName = file.name?.trim().orEmpty()
    if (fileName.isNotEmpty()) {
        if (trimmed.equals(fileName, ignoreCase = true)) return true
        if (trimmed.equals("[文件] $fileName", ignoreCase = true)) return true
        if (trimmed.equals("[File] $fileName", ignoreCase = true)) return true
    }
    return false
}

internal fun canCopyFileDownloadLink(
    message: Message,
    file: MessageFile,
): Boolean = file.url.isNotBlank() ||
    !file.fid.isNullOrBlank() ||
    (message.id.isNotBlank() && !message.id.startsWith("pending-"))

internal enum class DesktopGenericFileMenuAction {
    OPEN_OR_DOWNLOAD,
    SAVE_AS,
    REVEAL_IN_FOLDER,
    COPY_FILE_NAME,
    COPY_DOWNLOAD_LINK,
}

internal fun resolveDesktopGenericFileMenuActions(
    message: Message,
    file: MessageFile?,
    isCached: Boolean,
): List<DesktopGenericFileMenuAction> {
    if (message.deleted || file == null || !file.isGenericFileAttachment()) return emptyList()
    return buildList {
        add(DesktopGenericFileMenuAction.OPEN_OR_DOWNLOAD)
        add(DesktopGenericFileMenuAction.SAVE_AS)
        if (isCached) {
            add(DesktopGenericFileMenuAction.REVEAL_IN_FOLDER)
        }
        if (!file.name.isNullOrBlank()) {
            add(DesktopGenericFileMenuAction.COPY_FILE_NAME)
        }
        if (canCopyFileDownloadLink(message, file)) {
            add(DesktopGenericFileMenuAction.COPY_DOWNLOAD_LINK)
        }
    }
}

internal data class DesktopMenuPlacement(
    val reactionX: Int,
    val reactionY: Int,
    val menuX: Int,
    val menuY: Int,
    val reactionAbove: Boolean,
    val menuAbove: Boolean,
)

internal fun computeDesktopMenuPlacement(
    overlayWidth: Int,
    overlayHeight: Int,
    bubbleLeft: Int,
    bubbleTop: Int,
    bubbleRight: Int,
    cursorX: Int,
    cursorY: Int,
    reactionW: Int,
    reactionH: Int,
    menuW: Int,
    menuH: Int,
    isSelf: Boolean,
    sidePadPx: Int,
    marginPx: Int,
    gapPx: Int,
): DesktopMenuPlacement {
    val safeLeft = sidePadPx
    val maxReactionX = (overlayWidth - reactionW - sidePadPx).coerceAtLeast(safeLeft)
    val maxMenuX = (overlayWidth - menuW - sidePadPx).coerceAtLeast(safeLeft)
    val safeTop = marginPx
    val maxMenuY = (overlayHeight - menuH - marginPx).coerceAtLeast(safeTop)
    val maxReactionY = (overlayHeight - reactionH - marginPx).coerceAtLeast(safeTop)

    // 1. 回应胶囊固定在消息上方（靠自己右对齐 / 他人左对齐）
    var reactionX = if (reactionW > 0) {
        (if (isSelf) bubbleRight - reactionW else bubbleLeft).coerceIn(safeLeft, maxReactionX)
    } else {
        safeLeft
    }
    var reactionY = if (reactionH > 0) {
        (bubbleTop - gapPx - reactionH).coerceIn(safeTop, maxReactionY)
    } else {
        safeTop
    }
    var reactionAbove = reactionY < bubbleTop

    // 2. 操作菜单出现在鼠标指针位置（近右边缘或下边缘时自动向左上翻转）
    val rawMenuX = if (cursorX + menuW <= overlayWidth - sidePadPx) cursorX else cursorX - menuW
    val menuX = rawMenuX.coerceIn(safeLeft, maxMenuX)

    var menuAbove = false
    val rawMenuY = if (cursorY + menuH <= overlayHeight - marginPx) {
        menuAbove = false
        cursorY
    } else {
        menuAbove = true
        cursorY - menuH
    }
    var menuY = rawMenuY.coerceIn(safeTop, maxMenuY)

    // 3. 避免操作菜单与上方回应胶囊发生视觉重叠
    if (reactionW > 0 && reactionH > 0) {
        val overlapX = menuX < reactionX + reactionW + 4 && menuX + menuW > reactionX - 4
        val overlapY = menuY < reactionY + reactionH + gapPx && menuY + menuH > reactionY - gapPx
        if (overlapX && overlapY) {
            val belowReactionY = reactionY + reactionH + gapPx
            if (belowReactionY + menuH <= overlayHeight - marginPx) {
                menuY = belowReactionY
                menuAbove = false
            } else {
                val aboveMenuY = menuY - gapPx - reactionH
                if (aboveMenuY >= safeTop) {
                    reactionY = aboveMenuY
                    reactionAbove = true
                }
            }
        }
    }

    return DesktopMenuPlacement(
        reactionX = reactionX,
        reactionY = reactionY,
        menuX = menuX,
        menuY = menuY,
        reactionAbove = reactionAbove,
        menuAbove = menuAbove,
    )
}

internal fun shouldDismissMenuOnBackdropPress(
    hasAnchor: Boolean,
    hasUnconsumedChange: Boolean,
): Boolean = hasAnchor && hasUnconsumedChange

internal fun canMentionMessageSender(
    isGroup: Boolean,
    message: Message,
): Boolean = isGroup &&
    !message.isSelf &&
    !message.system &&
    message.senderId > 0L &&
    message.title?.trim() != "匿名"

internal fun resolveMentionTargetFromMessage(
    message: Message,
    groupMembersById: Map<Long, GroupMember>,
): GroupMember = groupMembersById[message.senderId] ?: GroupMember(
    userId = message.senderId,
    nickname = message.username.trim().ifBlank { message.senderId.toString() },
)

internal data class DesktopExpandedReactionBounds(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

internal fun computeDesktopExpandedReactionBounds(
    overlayWidth: Int,
    overlayHeight: Int,
    anchorReactionX: Int,
    anchorReactionY: Int,
    anchorReactionW: Int,
    anchorReactionH: Int,
    expandedW: Int,
    expandedH: Int,
    isSelf: Boolean,
    sidePadPx: Int,
    marginPx: Int,
): DesktopExpandedReactionBounds {
    val maxW = (overlayWidth - sidePadPx * 2).coerceAtLeast(1)
    val maxH = (overlayHeight - marginPx * 2).coerceAtLeast(1)
    val w = expandedW.coerceIn(1, maxW)
    val h = expandedH.coerceIn(1, maxH)
    val maxX = (overlayWidth - w - sidePadPx).coerceAtLeast(sidePadPx)
    val maxY = (overlayHeight - h - marginPx).coerceAtLeast(marginPx)
    val desiredX = if (isSelf && anchorReactionW > 0) {
        anchorReactionX + anchorReactionW - w
    } else {
        anchorReactionX
    }
    val x = desiredX.coerceIn(sidePadPx, maxX)
    val desiredY = if (anchorReactionY + h <= overlayHeight - marginPx) {
        anchorReactionY
    } else if (anchorReactionH > 0) {
        anchorReactionY + anchorReactionH - h
    } else {
        anchorReactionY
    }
    val y = desiredY.coerceIn(marginPx, maxY)
    return DesktopExpandedReactionBounds(x = x, y = y, width = w, height = h)
}

internal enum class DesktopPendingMessageMenuAction {
    CANCEL_SENDING,
    RETRY_FAILED,
    DELETE_FAILED,
}

internal fun resolveDesktopPendingMessageMenuActions(
    message: Message,
    readOnlyMode: Boolean = false,
): List<DesktopPendingMessageMenuAction> {
    if (readOnlyMode || !message.id.startsWith("pending-")) return emptyList()
    return when (message.sendStatus) {
        SendStatus.SENDING -> listOf(DesktopPendingMessageMenuAction.CANCEL_SENDING)
        SendStatus.FAILED -> listOf(
            DesktopPendingMessageMenuAction.RETRY_FAILED,
            DesktopPendingMessageMenuAction.DELETE_FAILED,
        )
        else -> emptyList()
    }
}

internal fun canShowDesktopMessageReactions(
    isGroup: Boolean,
    message: Message,
    canSetMessageReaction: Boolean = true,
): Boolean = canReactToMessage(
    isGroup = isGroup,
    message = message,
    canSetMessageReaction = canSetMessageReaction,
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun DesktopMessageContextMenu(
    anchor: DesktopMessageMenuAnchor?,
    isGroup: Boolean,
    antiRecallEnabled: Boolean,
    canSetMessageReaction: Boolean = true,
    readOnlyMode: Boolean = false,
    recentReactionKeys: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onReact: (Message, ReactionChoice) -> Unit,
    onReply: (Message) -> Unit,
    onMention: (Message) -> Unit = {},
    onRepeat: (Message) -> Unit,
    onCopy: (Message, String) -> Unit,
    onCopySelectedText: (String) -> Unit = {},
    onCopyImage: (Message) -> Unit,
    onSaveImage: (Message) -> Unit,
    onSaveToLocalStickers: (Message) -> Unit,
    onOpenFile: (Message, MessageFile) -> Unit = { _, _ -> },
    onSaveFileAs: (Message, MessageFile) -> Unit = { _, _ -> },
    onRevealFileInFolder: (Message, MessageFile) -> Unit = { _, _ -> },
    onCopyFileName: (MessageFile) -> Unit = {},
    onCopyFileLink: (Message, MessageFile) -> Unit = { _, _ -> },
    isFileCached: (Message, MessageFile) -> Boolean = { _, _ -> false },
    onPlayVideoInternal: (Message) -> Unit = {},
    onPlayVideoExternal: (Message) -> Unit = {},
    onSaveVideo: (Message) -> Unit = {},
    onRevealVideoInFolder: (Message) -> Unit = {},
    isVideoCached: (Message) -> Boolean = { false },
    onForward: (Message) -> Unit,
    onMultiSelect: (Message) -> Unit,
    onMarkUnreadFrom: (Message) -> Unit,
    onFilterBySender: (Message) -> Unit,
    onViewCardSource: (Message) -> Unit,
    onFetchHistoryFrom: (Message) -> Unit,
    onRecall: (Message) -> Unit,
    onDelete: (Message) -> Unit = {},
    onSetEssence: (Message, Boolean) -> Unit = { _, _ -> },
    onRetryPending: (Message) -> Unit,
    onDeletePending: (Message) -> Unit,
    onCancelPending: (Message) -> Unit = onDeletePending,
    selfRole: GroupRoleRank = GroupRoleRank.MEMBER,
    groupMembersById: Map<Long, GroupMember> = emptyMap(),
    resolveEssenceState: (Message) -> MessageEssenceState = { MessageEssenceState.UNKNOWN },
) {
    var displayedAnchor by remember { mutableStateOf<DesktopMessageMenuAnchor?>(null) }
    var reactionExpanded by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf(ReactionPickerCategory.ALL) }
    val scrimAlpha = remember { Animatable(0f) }
    val reactionProgress = remember { Animatable(0f) }
    val menuProgress = remember { Animatable(0f) }
    val expandedProgress = remember { Animatable(0f) }
    val emojiScales = remember { List(QqReactionCatalog.QUICK_BAR_LIMIT) { Animatable(0f) } }

    LaunchedEffect(anchor) {
        if (anchor != null) {
            val shouldReset = displayedAnchor == null ||
                displayedAnchor?.message?.id != anchor.message.id ||
                displayedAnchor?.selectedText != anchor.selectedText ||
                displayedAnchor?.targetAttachmentFile != anchor.targetAttachmentFile
            displayedAnchor = anchor
            if (shouldReset) {
                reactionExpanded = false
                selectedCategory = ReactionPickerCategory.ALL
                expandedProgress.snapTo(0f)
                scrimAlpha.snapTo(0f)
                reactionProgress.snapTo(0f)
                menuProgress.snapTo(0f)
                emojiScales.forEach { it.snapTo(0.35f) }
            }
            coroutineScope {
                launch { scrimAlpha.animateTo(1f, tween(150)) }
                launch {
                    reactionProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.64f, stiffness = 480f),
                    )
                }
                launch {
                    delay(24L)
                    menuProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.74f, stiffness = 500f),
                    )
                }
                emojiScales.forEachIndexed { idx, anim ->
                    launch {
                        delay(idx * 20L)
                        anim.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.54f, stiffness = 520f),
                        )
                    }
                }
            }
        } else if (displayedAnchor != null) {
            coroutineScope {
                launch { scrimAlpha.animateTo(0f, tween(120)) }
                launch { reactionProgress.animateTo(0f, tween(110)) }
                launch { menuProgress.animateTo(0f, tween(110)) }
                launch { expandedProgress.animateTo(0f, tween(110)) }
                emojiScales.forEach { anim ->
                    launch { anim.animateTo(0f, tween(90)) }
                }
            }
            reactionExpanded = false
            displayedAnchor = null
        }
    }

    LaunchedEffect(reactionExpanded) {
        if (reactionExpanded) {
            expandedProgress.snapTo(0f)
            expandedProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.76f, stiffness = 500f),
            )
        } else {
            expandedProgress.snapTo(0f)
        }
    }

    val currentAnchor = displayedAnchor ?: return
    val msg = currentAnchor.message
    val liuli = LocalLiuliPalette.current
    val density = LocalDensity.current

    val antiRecallPreserved = msg.deleted && antiRecallEnabled && RecallInfoFormatter.hasPreservedContent(msg)
    val textOptions = LocalChatTextDisplayOptions.current
    val copyText = remember(msg.id, msg.content, msg.code, msg.deleted, msg.recallInfo, msg.isMarkdown, textOptions) {
        MessageTextPostProcessor.processPlainPreviewText(
            MessageFormatter.toPlainPreviewText(
                RecallInfoFormatter.sanitizePreservedBody(msg),
                msg.code,
                isMarkdown = msg.isMarkdown,
            ),
            textOptions,
        ).trim()
    }
    val menuMode = resolveDesktopMessageMenuMode(currentAnchor.selectedText)
    val targetGenericFile = remember(msg.id, msg.deleted, msg.files, currentAnchor.targetAttachmentFile) {
        resolveTargetGenericFile(msg, currentAnchor.targetAttachmentFile)
    }
    val targetFileCached = targetGenericFile != null && isFileCached(msg, targetGenericFile)
    val fileActions = remember(msg.id, msg.deleted, targetGenericFile, targetFileCached) {
        resolveDesktopGenericFileMenuActions(msg, targetGenericFile, targetFileCached)
    }
    val hasCopyableText = copyText.isNotEmpty() &&
        (!msg.deleted || antiRecallPreserved) &&
        (targetGenericFile == null || !isRedundantFileCopyText(copyText, targetGenericFile))
    val canSaveImage = remember(msg.id, msg.files) {
        msg.files.any { it.isImage && it.url.isNotBlank() }
    }
    val isStickerMessage = remember(msg.id, msg.files) {
        msg.files.isNotEmpty() && msg.files.all { it.isImage && MessageVisualClassifier.isDeclaredSticker(it) }
    }
    val standaloneSingleFaceId = remember(msg.id, msg.content, msg.deleted, canSaveImage) {
        if (!canSaveImage && !msg.deleted) {
            (MessageFormatter.parseStandaloneFaceContent(msg.content) as? StandaloneFaceContent.Faces)
                ?.faces
                ?.singleOrNull()
                ?.id
        } else {
            null
        }
    }
    val canCopyImage = canSaveImage || standaloneSingleFaceId != null
    val hasVideoFile = remember(msg.id, msg.files, msg.deleted) {
        !msg.deleted && msg.files.any { it.isVideo }
    }
    val canRevealVideo = hasVideoFile && isVideoCached(msg)
    val canRepeat = remember(msg.id, msg.content, msg.code, msg.files, msg.deleted, msg.system) {
        BridgeJsonMapper.canRepeatMessage(msg)
    }
    val pendingActions = remember(msg.id, msg.sendStatus, readOnlyMode) {
        resolveDesktopPendingMessageMenuActions(msg, readOnlyMode)
    }
    val targetRole = remember(msg.senderId, msg.role, groupMembersById) {
        GroupRoleRank.from(groupMembersById[msg.senderId]?.role ?: msg.role)
    }
    val canRecall = GroupManagementPolicy.canRecallMessage(isGroup, msg, selfRole, targetRole)

    val isSelf = msg.isSelf
    val canReact = menuMode == DesktopMessageMenuMode.MESSAGE &&
        !readOnlyMode &&
        canShowDesktopMessageReactions(isGroup, msg, canSetMessageReaction)
    LaunchedEffect(canReact) {
        if (!canReact) {
            reactionExpanded = false
        }
    }
    val reactionPivotX = if (isSelf) 0.88f else 0.12f

    val dir = remember(msg.id) {
        object {
            var reactionAbove = true
            var menuAbove = false
        }
    }
    var lastCollapsedReactionSize by remember(msg.id) { mutableStateOf(IntSize.Zero) }
    val quickChoices = remember(recentReactionKeys) {
        QqReactionCatalog.quickChoices(recentReactionKeys)
    }
    val expandedChoices = remember(selectedCategory, recentReactionKeys) {
        QqReactionCatalog.choicesForCategory(selectedCategory, recentReactionKeys)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = (0.10f * scrimAlpha.value).coerceIn(0f, 0.10f)))
            .onPointerEvent(PointerEventType.Press) { ev ->
                if (shouldDismissMenuOnBackdropPress(anchor != null, ev.changes.any { !it.isConsumed })) {
                    ev.changes.forEach { it.consume() }
                    onDismiss()
                }
            }
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                    if (reactionExpanded) {
                        reactionExpanded = false
                    } else {
                        onDismiss()
                    }
                    true
                } else {
                    false
                }
            },
    ) {
        var overlayBoundsInRoot by remember { mutableStateOf(Rect.Zero) }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    overlayBoundsInRoot = coords.boundsInRoot()
                },
        ) {
            val marginPx = with(density) { 8.dp.roundToPx() }
            val sidePadPx = with(density) { 10.dp.roundToPx() }
            val gapPx = with(density) { 8.dp.roundToPx() }
            val reactionTravelPx = with(density) { 12.dp.toPx() }
            val menuTravelPx = with(density) { 10.dp.toPx() }

            Layout(
                modifier = Modifier.fillMaxSize(),
                content = {
                    if (!canReact) {
                        Box(modifier = Modifier.size(0.dp))
                    } else if (reactionExpanded) {
                        val expandedShape = RoundedCornerShape(18.dp)
                        val maxGridW = (maxWidth - 20.dp).coerceAtLeast(220.dp)
                        val panelWidth = minOf(340.dp, maxGridW)
                        val maxGridH = (maxHeight - 16.dp).coerceAtLeast(180.dp)
                        val panelHeight = minOf(316.dp, maxGridH)
                        Column(
                            modifier = Modifier
                                .width(panelWidth)
                                .height(panelHeight)
                                .graphicsLayer {
                                    val p = expandedProgress.value.coerceIn(0f, 1f)
                                    val scale = 0.86f + 0.14f * p
                                    scaleX = scale
                                    scaleY = scale
                                    alpha = (p * 1.35f).coerceIn(0f, 1f)
                                    transformOrigin = TransformOrigin(reactionPivotX, 0f)
                                }
                                .shadow(16.dp, expandedShape, clip = false)
                                .clip(expandedShape)
                                .background(liuli.dialogSurface)
                                .border(0.6.dp, liuli.hairline, expandedShape)
                                .onPointerEvent(PointerEventType.Press) { ev ->
                                    ev.changes.forEach { it.consume() }
                                }
                                .clickable(
                                    indication = null,
                                    interactionSource = remember { MutableInteractionSource() },
                                    onClick = {},
                                )
                                .padding(top = 8.dp, bottom = 6.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ReactionPickerCategory.entries.forEach { cat ->
                                    val active = selectedCategory == cat
                                    var tabHover by remember(cat) { mutableStateOf(false) }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                when {
                                                    active -> liuli.brand.copy(alpha = 0.22f)
                                                    tabHover -> liuli.hoverOverlay
                                                    else -> Color.Transparent
                                                },
                                            )
                                            .onPointerEvent(PointerEventType.Enter) { tabHover = true }
                                            .onPointerEvent(PointerEventType.Exit) { tabHover = false }
                                            .clickable { selectedCategory = cat }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Text(
                                            text = cat.label,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (active) liuli.brand else liuli.onGlassSecondary,
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.weight(1f))
                                var collapseHover by remember { mutableStateOf(false) }
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(if (collapseHover) liuli.hoverOverlay else liuli.onGlass.copy(alpha = 0.08f))
                                        .onPointerEvent(PointerEventType.Enter) { collapseHover = true }
                                        .onPointerEvent(PointerEventType.Exit) { collapseHover = false }
                                        .clickable { reactionExpanded = false },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    DesktopChevronIcon(
                                        pointUp = true,
                                        tint = liuli.onGlassSecondary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                            val reactionGridState = rememberLazyGridState()
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                            ) {
                                LazyVerticalGrid(
                                    state = reactionGridState,
                                    columns = GridCells.Fixed(8),
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    items(expandedChoices, key = { it.key }) { choice ->
                                        val isActive = msg.reactions.any {
                                            it.id == choice.id && it.type == choice.type && it.isClicked
                                        }
                                        var hovered by remember(choice.key) { mutableStateOf(false) }
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .graphicsLayer {
                                                    val s = if (hovered) 1.14f else 1f
                                                    scaleX = s
                                                    scaleY = s
                                                }
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        isActive -> liuli.brand.copy(alpha = 0.22f)
                                                        hovered -> liuli.hoverOverlay
                                                        else -> Color.Transparent
                                                    },
                                                )
                                                .onPointerEvent(PointerEventType.Enter) { hovered = true }
                                                .onPointerEvent(PointerEventType.Exit) { hovered = false }
                                                .clickable { if (anchor != null) onReact(msg, choice) },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            DesktopReactionChoiceContent(
                                                choice = choice,
                                                faceSizeDp = 24,
                                                emojiSizeSp = 19,
                                                animated = false,
                                            )
                                        }
                                    }
                                }
                                DesktopVerticalScrollbarOverlay(gridState = reactionGridState, compact = true)
                            }
                        }
                    } else {
                        val capsuleShape = RoundedCornerShape(22.dp)
                        Row(
                            modifier = Modifier
                                .graphicsLayer {
                                    val p = reactionProgress.value.coerceAtLeast(0f)
                                    val scale = 0.58f + 0.42f * p
                                    val sign = if (dir.reactionAbove) 1f else -1f
                                    scaleX = scale
                                    scaleY = scale
                                    translationY = (1f - p) * reactionTravelPx * sign
                                    alpha = (p * 1.4f).coerceIn(0f, 1f)
                                    transformOrigin = TransformOrigin(reactionPivotX, if (dir.reactionAbove) 1f else 0f)
                                }
                                .shadow(12.dp, capsuleShape, clip = false)
                                .clip(capsuleShape)
                                .background(liuli.dialogSurface)
                                .border(0.6.dp, liuli.hairline, capsuleShape)
                                .onPointerEvent(PointerEventType.Press) { ev ->
                                    ev.changes.forEach { it.consume() }
                                }
                                .clickable(
                                    indication = null,
                                    interactionSource = remember { MutableInteractionSource() },
                                    onClick = {},
                                )
                                .padding(horizontal = 7.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            quickChoices.forEachIndexed { idx, choice ->
                                val isActive = msg.reactions.any {
                                    it.id == choice.id && it.type == choice.type && it.isClicked
                                }
                                var hovered by remember(choice.key) { mutableStateOf(false) }
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .graphicsLayer {
                                            val ep = emojiScales.getOrNull(idx)?.value?.coerceAtLeast(0f) ?: 1f
                                            scaleX = ep * if (hovered) 1.15f else 1f
                                            scaleY = ep * if (hovered) 1.15f else 1f
                                            alpha = (ep * 1.25f).coerceIn(0f, 1f)
                                        }
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isActive -> liuli.brand.copy(alpha = 0.22f)
                                                hovered -> liuli.hoverOverlay
                                                else -> Color.Transparent
                                            },
                                        )
                                        .onPointerEvent(PointerEventType.Enter) { hovered = true }
                                        .onPointerEvent(PointerEventType.Exit) { hovered = false }
                                        .clickable { if (anchor != null) onReact(msg, choice) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    DesktopReactionChoiceContent(
                                        choice = choice,
                                        faceSizeDp = 22,
                                        emojiSizeSp = 18,
                                        animated = hovered,
                                    )
                                }
                            }
                            var expandHovered by remember { mutableStateOf(false) }
                            val expandScale = emojiScales.lastOrNull()?.value?.coerceAtLeast(0f) ?: 1f
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .graphicsLayer {
                                        scaleX = expandScale * if (expandHovered) 1.10f else 1f
                                        scaleY = expandScale * if (expandHovered) 1.10f else 1f
                                        alpha = (expandScale * 1.25f).coerceIn(0f, 1f)
                                    }
                                    .clip(CircleShape)
                                    .background(
                                        if (expandHovered) {
                                            liuli.onGlass.copy(alpha = 0.16f)
                                        } else {
                                            liuli.onGlass.copy(alpha = 0.09f)
                                        },
                                    )
                                    .onPointerEvent(PointerEventType.Enter) { expandHovered = true }
                                    .onPointerEvent(PointerEventType.Exit) { expandHovered = false }
                                    .clickable {
                                        if (anchor != null) {
                                            selectedCategory = ReactionPickerCategory.ALL
                                            reactionExpanded = true
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                DesktopChevronIcon(
                                    pointUp = false,
                                    tint = liuli.onGlassSecondary,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }

                    val menuShape = DESKTOP_CONTEXT_MENU_SHAPE
                    val dangerColor = MiuixTheme.colorScheme.error
                    Column(
                        modifier = Modifier
                            .width(204.dp)
                            .graphicsLayer {
                                val p = menuProgress.value.coerceAtLeast(0f)
                                val sign = if (dir.menuAbove) 1f else -1f
                                scaleX = 0.84f + 0.16f * p
                                scaleY = 0.68f + 0.32f * p
                                translationY = (1f - p) * menuTravelPx * sign
                                alpha = (p * 1.4f).coerceIn(0f, 1f)
                                transformOrigin = TransformOrigin(0.15f, if (dir.menuAbove) 1f else 0f)
                            }
                            .shadow(16.dp, menuShape, clip = false)
                            .clip(menuShape)
                            .background(liuli.dialogSurface)
                            .border(0.6.dp, liuli.hairline, menuShape)
                            .onPointerEvent(PointerEventType.Press) { ev ->
                                ev.changes.forEach { it.consume() }
                            }
                            .padding(vertical = 4.dp),
                    ) {
                        if (menuMode == DesktopMessageMenuMode.SELECTED_TEXT) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Copy,
                                label = "复制",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = {
                                    if (anchor != null) {
                                        onCopySelectedText(currentAnchor.selectedText.orEmpty())
                                    }
                                },
                            )
                            if (currentAnchor.canSelectAllText && currentAnchor.onSelectAllText != null) {
                                DesktopContextMenuRow(
                                    icon = MiuixIcons.SelectAll,
                                    label = "全选",
                                    textColor = liuli.onGlass,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = {
                                        if (anchor != null) {
                                            currentAnchor.onSelectAllText.invoke()
                                            onDismiss()
                                        }
                                    },
                                )
                            }
                        } else if (msg.system) {
                            if (hasCopyableText) {
                                DesktopContextMenuRow(
                                    icon = MiuixIcons.Copy,
                                    label = "复制",
                                    textColor = liuli.onGlass,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = { if (anchor != null) onCopy(msg, copyText) },
                                )
                            }
                            if (!readOnlyMode) {
                                DesktopContextMenuRow(
                                    icon = MiuixIcons.SelectAll,
                                    label = "多选",
                                    textColor = liuli.onGlass,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = { if (anchor != null) onMultiSelect(msg) },
                                )
                                DesktopContextMenuDivider(liuli.hairline)
                                DesktopContextMenuRow(
                                    icon = MiuixIcons.Delete,
                                    label = "删除",
                                    textColor = dangerColor,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = { if (anchor != null) onDelete(msg) },
                                )
                            }
                        } else {
                            if (targetGenericFile != null && fileActions.isNotEmpty()) {
                                fileActions.forEach { action ->
                                    when (action) {
                                        DesktopGenericFileMenuAction.OPEN_OR_DOWNLOAD -> {
                                            DesktopContextMenuRow(
                                                icon = MiuixIcons.File,
                                                label = if (targetFileCached) "打开文件" else "下载并打开",
                                                textColor = liuli.onGlass,
                                                hoverBg = liuli.hoverOverlay,
                                                onClick = { if (anchor != null) onOpenFile(msg, targetGenericFile) },
                                            )
                                        }
                                        DesktopGenericFileMenuAction.SAVE_AS -> {
                                            DesktopContextMenuRow(
                                                icon = MiuixIcons.Download,
                                                label = "另存为…",
                                                textColor = liuli.onGlass,
                                                hoverBg = liuli.hoverOverlay,
                                                onClick = { if (anchor != null) onSaveFileAs(msg, targetGenericFile) },
                                            )
                                        }
                                        DesktopGenericFileMenuAction.REVEAL_IN_FOLDER -> {
                                            DesktopContextMenuRow(
                                                icon = MiuixIcons.Folder,
                                                label = "在文件夹中显示",
                                                textColor = liuli.onGlass,
                                                hoverBg = liuli.hoverOverlay,
                                                onClick = { if (anchor != null) onRevealFileInFolder(msg, targetGenericFile) },
                                            )
                                        }
                                        DesktopGenericFileMenuAction.COPY_FILE_NAME -> {
                                            DesktopContextMenuRow(
                                                icon = MiuixIcons.Copy,
                                                label = "复制文件名",
                                                textColor = liuli.onGlass,
                                                hoverBg = liuli.hoverOverlay,
                                                onClick = { if (anchor != null) onCopyFileName(targetGenericFile) },
                                            )
                                        }
                                        DesktopGenericFileMenuAction.COPY_DOWNLOAD_LINK -> {
                                            DesktopContextMenuRow(
                                                icon = MiuixIcons.Copy,
                                                label = "复制下载链接",
                                                textColor = liuli.onGlass,
                                                hoverBg = liuli.hoverOverlay,
                                                onClick = { if (anchor != null) onCopyFileLink(msg, targetGenericFile) },
                                            )
                                        }
                                    }
                                }
                                DesktopContextMenuDivider(liuli.hairline)
                            }
                        if (!readOnlyMode && !msg.deleted) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Reply,
                                label = "回复",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onReply(msg) },
                            )
                        }
                        if (!readOnlyMode && canMentionMessageSender(isGroup, msg)) {
                            DesktopContextMenuCustomRow(
                                label = "@TA",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onMention(msg) },
                                iconContent = {
                                    DesktopAtIcon(
                                        tint = liuli.onGlass,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                            )
                        }
                        if (!readOnlyMode && canRepeat) {
                            DesktopContextMenuCustomRow(
                                label = "复读",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onRepeat(msg) },
                                iconContent = {
                                    DesktopPlusOneIcon(
                                        tint = liuli.onGlass,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                            )
                        }
                        if (hasCopyableText) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Copy,
                                label = if (canCopyImage || targetGenericFile != null) "复制文字" else "复制",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onCopy(msg, copyText) },
                            )
                        }
                        if (canCopyImage) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Copy,
                                label = if (isStickerMessage || standaloneSingleFaceId != null) "复制表情" else "复制图片",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onCopyImage(msg) },
                            )
                        }
                        if (canSaveImage) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Download,
                                label = if (isStickerMessage) "保存表情" else "保存图片",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onSaveImage(msg) },
                            )
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Favorites,
                                label = "存到表情库",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onSaveToLocalStickers(msg) },
                            )
                        }
                        if (hasVideoFile) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Forward,
                                label = "内置查看器播放",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onPlayVideoInternal(msg) },
                            )
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Forward,
                                label = "用外部播放器打开",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onPlayVideoExternal(msg) },
                            )
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Download,
                                label = "保存视频",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onSaveVideo(msg) },
                            )
                            if (canRevealVideo) {
                                DesktopContextMenuRow(
                                    icon = MiuixIcons.Info,
                                    label = "在文件夹中显示",
                                    textColor = liuli.onGlass,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = { if (anchor != null) onRevealVideoInFolder(msg) },
                                )
                            }
                        }
                        if (!msg.deleted) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Forward,
                                label = "转发",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onForward(msg) },
                            )
                            if (!readOnlyMode) {
                                DesktopContextMenuRow(
                                    icon = MiuixIcons.SelectAll,
                                    label = "多选",
                                    textColor = liuli.onGlass,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = { if (anchor != null) onMultiSelect(msg) },
                                )
                                DesktopContextMenuRow(
                                    icon = MiuixIcons.Messages,
                                    label = "从此条标为未读",
                                    textColor = liuli.onGlass,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = { if (anchor != null) onMarkUnreadFrom(msg) },
                                )
                            }
                        } else if (!readOnlyMode) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.SelectAll,
                                label = "多选",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onMultiSelect(msg) },
                            )
                        }
                        if (!readOnlyMode && isGroup && msg.senderId > 0L) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Filter,
                                label = "只看TA的发言",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onFilterBySender(msg) },
                            )
                        }
                        if (!readOnlyMode && GroupManagementPolicy.canManageEssence(isGroup, msg, selfRole)) {
                            when (resolveEssenceState(msg)) {
                                MessageEssenceState.ESSENCE -> {
                                    DesktopContextMenuRow(
                                        icon = MiuixIcons.Unpin,
                                        label = "移出精华",
                                        textColor = liuli.onGlass,
                                        hoverBg = liuli.hoverOverlay,
                                        onClick = { if (anchor != null) onSetEssence(msg, false) },
                                    )
                                }
                                MessageEssenceState.NOT_ESSENCE -> {
                                    DesktopContextMenuRow(
                                        icon = MiuixIcons.Favorites,
                                        label = "设为精华",
                                        textColor = liuli.onGlass,
                                        hoverBg = liuli.hoverOverlay,
                                        onClick = { if (anchor != null) onSetEssence(msg, true) },
                                    )
                                }
                                MessageEssenceState.UNKNOWN -> {
                                    DesktopContextMenuRow(
                                        icon = MiuixIcons.Favorites,
                                        label = "设为精华",
                                        textColor = liuli.onGlass,
                                        hoverBg = liuli.hoverOverlay,
                                        onClick = { if (anchor != null) onSetEssence(msg, true) },
                                    )
                                    DesktopContextMenuRow(
                                        icon = MiuixIcons.Unpin,
                                        label = "移出精华",
                                        textColor = liuli.onGlass,
                                        hoverBg = liuli.hoverOverlay,
                                        onClick = { if (anchor != null) onSetEssence(msg, false) },
                                    )
                                }
                            }
                        }
                        if (!msg.code.isNullOrBlank()) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Info,
                                label = "查看卡片源码",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onViewCardSource(msg) },
                            )
                        }
                        if (!readOnlyMode && !msg.deleted && CloudHistoryPolicy.isValidCloudAnchorMessageId(msg.id)) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Refresh,
                                label = "补拉云端历史",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onFetchHistoryFrom(msg) },
                            )
                        }
                        val canDeleteMsg = !readOnlyMode && pendingActions.isEmpty()
                        if (!readOnlyMode && (pendingActions.isNotEmpty() || canRecall || canDeleteMsg)) {
                            DesktopContextMenuDivider(liuli.hairline)
                        }
                        pendingActions.forEach { pendingAction ->
                            when (pendingAction) {
                                DesktopPendingMessageMenuAction.CANCEL_SENDING -> {
                                    DesktopContextMenuRow(
                                        icon = MiuixIcons.Close,
                                        label = "取消发送",
                                        textColor = dangerColor,
                                        hoverBg = liuli.hoverOverlay,
                                        onClick = { if (anchor != null) onCancelPending(msg) },
                                    )
                                }
                                DesktopPendingMessageMenuAction.RETRY_FAILED -> {
                                    DesktopContextMenuRow(
                                        icon = MiuixIcons.Refresh,
                                        label = "重新发送",
                                        textColor = liuli.onGlass,
                                        hoverBg = liuli.hoverOverlay,
                                        onClick = { if (anchor != null) onRetryPending(msg) },
                                    )
                                }
                                DesktopPendingMessageMenuAction.DELETE_FAILED -> {
                                    DesktopContextMenuRow(
                                        icon = MiuixIcons.Delete,
                                        label = "删除失败消息",
                                        textColor = dangerColor,
                                        hoverBg = liuli.hoverOverlay,
                                        onClick = { if (anchor != null) onDeletePending(msg) },
                                    )
                                }
                            }
                        }
                        if (!readOnlyMode && canRecall) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Undo,
                                label = "撤回",
                                textColor = dangerColor,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onRecall(msg) },
                            )
                        }
                        if (canDeleteMsg) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Delete,
                                label = "删除",
                                textColor = dangerColor,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onDelete(msg) },
                            )
                        }
                        }
                    }
                },
            ) { measurables, constraints ->
                val loose = Constraints(
                    minWidth = 0,
                    maxWidth = (constraints.maxWidth - sidePadPx * 2).coerceAtLeast(1),
                    minHeight = 0,
                    maxHeight = constraints.maxHeight,
                )
                val reactionPlaceable = measurables[0].measure(loose)
                val menuPlaceable = measurables[1].measure(loose)

                val hasOverlayBounds = overlayBoundsInRoot.width > 0f && overlayBoundsInRoot.height > 0f
                val originLeft = if (hasOverlayBounds) overlayBoundsInRoot.left else 0f
                val originTop = if (hasOverlayBounds) overlayBoundsInRoot.top else 0f

                val msgBounds = currentAnchor.messageBoundsInRoot
                val bubbleLeft = (msgBounds.left - originLeft).roundToInt()
                val bubbleTop = (msgBounds.top - originTop).roundToInt()
                val bubbleRight = (msgBounds.right - originLeft).roundToInt()
                val cursorX = (currentAnchor.pointerInRoot.x - originLeft).roundToInt()
                val cursorY = (currentAnchor.pointerInRoot.y - originTop).roundToInt()

                val collapsedW = if (!reactionExpanded) reactionPlaceable.width else lastCollapsedReactionSize.width
                val collapsedH = if (!reactionExpanded) reactionPlaceable.height else lastCollapsedReactionSize.height
                if (!reactionExpanded && reactionPlaceable.width > 0 && reactionPlaceable.height > 0) {
                    lastCollapsedReactionSize = IntSize(reactionPlaceable.width, reactionPlaceable.height)
                }

                val placement = computeDesktopMenuPlacement(
                    overlayWidth = constraints.maxWidth,
                    overlayHeight = constraints.maxHeight,
                    bubbleLeft = bubbleLeft,
                    bubbleTop = bubbleTop,
                    bubbleRight = bubbleRight,
                    cursorX = cursorX,
                    cursorY = cursorY,
                    reactionW = collapsedW,
                    reactionH = collapsedH,
                    menuW = menuPlaceable.width,
                    menuH = menuPlaceable.height,
                    isSelf = isSelf,
                    sidePadPx = sidePadPx,
                    marginPx = marginPx,
                    gapPx = gapPx,
                )

                dir.reactionAbove = placement.reactionAbove
                dir.menuAbove = placement.menuAbove

                layout(constraints.maxWidth, constraints.maxHeight) {
                    if (reactionPlaceable.width > 0 && reactionPlaceable.height > 0) {
                        if (reactionExpanded) {
                            val expandedBounds = computeDesktopExpandedReactionBounds(
                                overlayWidth = constraints.maxWidth,
                                overlayHeight = constraints.maxHeight,
                                anchorReactionX = placement.reactionX,
                                anchorReactionY = placement.reactionY,
                                anchorReactionW = collapsedW,
                                anchorReactionH = collapsedH,
                                expandedW = reactionPlaceable.width,
                                expandedH = reactionPlaceable.height,
                                isSelf = isSelf,
                                sidePadPx = sidePadPx,
                                marginPx = marginPx,
                            )
                            reactionPlaceable.placeRelative(expandedBounds.x, expandedBounds.y)
                        } else {
                            reactionPlaceable.placeRelative(placement.reactionX, placement.reactionY)
                        }
                    }
                    if (!reactionExpanded) {
                        menuPlaceable.placeRelative(placement.menuX, placement.menuY)
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopReactionChoiceContent(
    choice: ReactionChoice,
    faceSizeDp: Int,
    emojiSizeSp: Int,
    animated: Boolean,
) {
    val faceId = choice.faceId
    val animatedCodepoint = if (faceId == null && animated && LocalAnimatedEmojiEnabled.current) {
        choice.unicodeEmoji?.let { AnimatedEmojiCatalog.resolveCodepoint(it) }
    } else {
        null
    }
    when {
        faceId != null && loadBundledQqFaceBitmap(faceId) != null -> {
            BundledQqFace(
                faceId = faceId,
                contentDescription = choice.label,
                animated = animated,
                modifier = Modifier.size(faceSizeDp.dp),
            )
        }

        animatedCodepoint != null -> {
            DesktopAnimatedEmojiView(
                codepoint = animatedCodepoint,
                fallbackEmoji = choice.unicodeEmoji ?: choice.displayText,
                fallbackFontSizeSp = emojiSizeSp.toFloat(),
                modifier = Modifier.size(faceSizeDp.dp),
            )
        }

        else -> {
            Text(
                text = choice.unicodeEmoji ?: choice.displayText,
                fontSize = emojiSizeSp.sp,
            )
        }
    }
}

@Composable
private fun DesktopChevronIcon(
    pointUp: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            if (pointUp) {
                moveTo(0.22f * w, 0.62f * h)
                lineTo(0.50f * w, 0.34f * h)
                lineTo(0.78f * w, 0.62f * h)
            } else {
                moveTo(0.22f * w, 0.38f * h)
                lineTo(0.50f * w, 0.66f * h)
                lineTo(0.78f * w, 0.38f * h)
            }
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(
                width = 1.9.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

@Composable
private fun DesktopPlusOneIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.65.dp.toPx()

        drawLine(
            color = tint,
            start = Offset(0.13f * w, 0.52f * h),
            end = Offset(0.47f * w, 0.52f * h),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(0.30f * w, 0.35f * h),
            end = Offset(0.30f * w, 0.69f * h),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )

        drawLine(
            color = tint,
            start = Offset(0.58f * w, 0.34f * h),
            end = Offset(0.74f * w, 0.22f * h),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(0.74f * w, 0.22f * h),
            end = Offset(0.74f * w, 0.78f * h),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(0.59f * w, 0.78f * h),
            end = Offset(0.88f * w, 0.78f * h),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun DesktopAtIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.55.dp.toPx()
        val strokeStyle = Stroke(width = stroke, cap = StrokeCap.Round)

        drawCircle(
            color = tint,
            radius = 4f / 24f * minOf(w, h),
            center = Offset(12f / 24f * w, 12f / 24f * h),
            style = strokeStyle,
        )
        drawLine(
            color = tint,
            start = Offset(16f / 24f * w, 8.5f / 24f * h),
            end = Offset(16f / 24f * w, 13.5f / 24f * h),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawArc(
            color = tint,
            startAngle = 180f,
            sweepAngle = -180f,
            useCenter = false,
            topLeft = Offset(16f / 24f * w, 11f / 24f * h),
            size = Size(5f / 24f * w, 5f / 24f * h),
            style = strokeStyle,
        )
        drawLine(
            color = tint,
            start = Offset(21f / 24f * w, 13.5f / 24f * h),
            end = Offset(21f / 24f * w, 12f / 24f * h),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawArc(
            color = tint,
            startAngle = 0f,
            sweepAngle = -305f,
            useCenter = false,
            topLeft = Offset(3f / 24f * w, 3f / 24f * h),
            size = Size(18f / 24f * w, 18f / 24f * h),
            style = strokeStyle,
        )
    }
}
