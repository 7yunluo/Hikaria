// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.chat

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.ImageContainerInspector
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.MediaCacheManager
import im.yunluo7.hikaria.model.AtMention
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.platform.DesktopExternalDropCodec
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.platform.DesktopVideoPosterManager
import im.yunluo7.hikaria.platform.ExternalDropHintKind
import im.yunluo7.hikaria.platform.ExternalDropPayload
import im.yunluo7.hikaria.protocol.OutgoingMediaPolicy
import im.yunluo7.hikaria.ui.liquid.GlassPanel
import im.yunluo7.hikaria.ui.media.BundledQqFace
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.DesktopImageLoaderHolder
import im.yunluo7.hikaria.ui.media.LocalMediaCache
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.File
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

@Immutable
data class ComposerTextInsertRequest(
    val seq: Long,
    val text: String,
    val mentions: List<AtMention> = emptyList(),
    val requestFocus: Boolean = true,
    val targetRoomId: Long = 0L,
)

@Immutable
data class RoomDropTargetInfo(
    val roomId: Long,
    val roomName: String,
    val boundsInRoot: Rect,
)

enum class DesktopDragPreviewKind {
    TEXT,
    FACE,
    IMAGE,
    GIF,
    STICKER,
    VIDEO,
    FILE,
}

sealed interface DesktopDragPayload {
    data class Text(
        val text: String,
        val mentions: List<AtMention> = emptyList(),
        val labelOverride: String? = null,
    ) : DesktopDragPayload

    data class FaceToken(
        val token: String,
        val faceIds: List<Int>,
        val displayLabel: String,
    ) : DesktopDragPayload

    data class MessageImage(
        val roomId: Long,
        val messageId: String,
        val file: MessageFile,
        val isSticker: Boolean,
        val isAnimated: Boolean,
    ) : DesktopDragPayload

    data class MessageVideo(
        val roomId: Long,
        val messageId: String,
        val file: MessageFile,
    ) : DesktopDragPayload

    data class MessageAttachmentFile(
        val roomId: Long,
        val messageId: String,
        val file: MessageFile,
    ) : DesktopDragPayload

    data class LocalFile(
        val file: File,
        val mimeType: String,
        val displayName: String? = null,
        val isSticker: Boolean = false,
    ) : DesktopDragPayload

    data class RemoteImage(
        val url: String,
        val thumbnailUrl: String = url,
        val suggestedName: String? = null,
        val isSticker: Boolean = false,
        val cacheKey: String? = null,
    ) : DesktopDragPayload
}

data class ActiveInAppDrag(
    val id: Long,
    val payload: DesktopDragPayload,
    val pointerInRoot: Offset,
)

data class ExternalDragVisualState(
    val hintKind: ExternalDropHintKind,
    val pointerInRoot: Offset?,
)

internal fun isDragThresholdReached(
    start: Offset,
    current: Offset,
    thresholdPx: Float,
): Boolean {
    if (thresholdPx <= 0f) return true
    val dx = current.x - start.x
    val dy = current.y - start.y
    return (dx * dx + dy * dy) >= (thresholdPx * thresholdPx)
}

internal fun isPointInComposerDropZone(
    point: Offset,
    composerBounds: Rect?,
    topMarginPx: Float = 24f,
    horizontalMarginPx: Float = 16f,
    bottomMarginPx: Float = 16f,
): Boolean {
    val bounds = composerBounds ?: return false
    if (bounds.width <= 0f || bounds.height <= 0f) return false
    val expanded = Rect(
        left = bounds.left - horizontalMarginPx,
        top = bounds.top - topMarginPx,
        right = bounds.right + horizontalMarginPx,
        bottom = bounds.bottom + bottomMarginPx,
    )
    return expanded.contains(point)
}

internal fun findSelectedTextRanges(
    fullText: String,
    selectedText: String,
): List<IntRange> {
    if (fullText.isEmpty() || selectedText.isEmpty()) return emptyList()
    val ranges = mutableListOf<IntRange>()
    var searchStart = 0
    while (searchStart <= fullText.length - selectedText.length) {
        val idx = fullText.indexOf(selectedText, startIndex = searchStart)
        if (idx < 0) break
        ranges.add(idx until (idx + selectedText.length))
        searchStart = idx + 1
    }
    return ranges
}

internal fun isCharOffsetInSelectedRanges(
    charOffset: Int,
    ranges: List<IntRange>,
): Boolean = ranges.any { charOffset in it }

internal fun applyComposerTextInsert(
    currentText: String,
    selectionStart: Int,
    selectionEnd: Int,
    insertText: String,
): Pair<String, Int> {
    val start = minOf(selectionStart, selectionEnd).coerceIn(0, currentText.length)
    val end = maxOf(selectionStart, selectionEnd).coerceIn(start, currentText.length)
    val next = currentText.substring(0, start) + insertText + currentText.substring(end)
    return next to (start + insertText.length)
}

internal fun resolveDragPreviewKind(payload: DesktopDragPayload): DesktopDragPreviewKind = when (payload) {
    is DesktopDragPayload.Text -> DesktopDragPreviewKind.TEXT
    is DesktopDragPayload.FaceToken -> DesktopDragPreviewKind.FACE
    is DesktopDragPayload.MessageImage -> when {
        payload.isSticker -> DesktopDragPreviewKind.STICKER
        payload.isAnimated || payload.file.type.equals("image/gif", ignoreCase = true) -> DesktopDragPreviewKind.GIF
        else -> DesktopDragPreviewKind.IMAGE
    }
    is DesktopDragPayload.MessageVideo -> DesktopDragPreviewKind.VIDEO
    is DesktopDragPayload.MessageAttachmentFile -> DesktopDragPreviewKind.FILE
    is DesktopDragPayload.LocalFile -> {
        val (isImage, isVideo) = DesktopExternalDropCodec.classifyPendingAttachmentKind(payload.file, payload.mimeType)
        when {
            payload.isSticker -> DesktopDragPreviewKind.STICKER
            isImage && (payload.mimeType.equals("image/gif", ignoreCase = true) ||
                payload.file.extension.equals("gif", ignoreCase = true)) -> DesktopDragPreviewKind.GIF
            isImage -> DesktopDragPreviewKind.IMAGE
            isVideo -> DesktopDragPreviewKind.VIDEO
            else -> DesktopDragPreviewKind.FILE
        }
    }
    is DesktopDragPayload.RemoteImage -> when {
        payload.isSticker -> DesktopDragPreviewKind.STICKER
        payload.url.contains(".gif", ignoreCase = true) -> DesktopDragPreviewKind.GIF
        else -> DesktopDragPreviewKind.IMAGE
    }
}

internal fun formatDragPreviewLabel(payload: DesktopDragPayload): String = when (payload) {
    is DesktopDragPayload.Text -> {
        payload.labelOverride?.takeIf { it.isNotBlank() }
            ?: payload.text
                .replace('\r', ' ')
                .replace('\n', ' ')
                .trim()
                .let { if (it.length > 26) it.take(26) + "…" else it }
                .ifBlank { "文字" }
    }
    is DesktopDragPayload.FaceToken -> payload.displayLabel.takeIf { it.isNotBlank() } ?: "表情"
    is DesktopDragPayload.MessageImage -> when {
        payload.isSticker -> "表情"
        payload.isAnimated || payload.file.type.equals("image/gif", ignoreCase = true) -> "GIF 图片"
        else -> payload.file.name?.takeIf { it.isNotBlank() } ?: "图片"
    }
    is DesktopDragPayload.MessageVideo -> payload.file.name?.takeIf { it.isNotBlank() } ?: "视频"
    is DesktopDragPayload.MessageAttachmentFile -> payload.file.name?.takeIf { it.isNotBlank() } ?: "文件"
    is DesktopDragPayload.LocalFile -> {
        val name = payload.displayName?.takeIf { it.isNotBlank() } ?: payload.file.name
        val (isImage, isVideo) = DesktopExternalDropCodec.classifyPendingAttachmentKind(payload.file, payload.mimeType)
        when {
            payload.isSticker -> "表情"
            isImage && (payload.mimeType.equals("image/gif", ignoreCase = true) ||
                payload.file.extension.equals("gif", ignoreCase = true)) -> "GIF 图片"
            isImage -> name.ifBlank { "图片" }
            isVideo -> name.ifBlank { "视频" }
            else -> name.ifBlank { "文件" }
        }
    }
    is DesktopDragPayload.RemoteImage -> when {
        payload.isSticker -> "表情"
        payload.url.contains(".gif", ignoreCase = true) -> "GIF 图片"
        else -> payload.suggestedName?.takeIf { it.isNotBlank() } ?: "图片"
    }
}

internal fun externalDropBannerText(kind: ExternalDropHintKind): String = when (kind) {
    ExternalDropHintKind.FILES -> "松开鼠标以添加文件到当前会话"
    ExternalDropHintKind.IMAGE -> "松开鼠标以添加图片到当前会话"
    ExternalDropHintKind.TEXT -> "松开鼠标以插入文字到输入框"
    ExternalDropHintKind.MIXED_OR_GENERIC -> "松开鼠标以添加到当前会话"
}

class DesktopDragAndDropController {
    private var dragSeq = 0L

    var activeDrag by mutableStateOf<ActiveInAppDrag?>(null)
        private set

    var composerDropBoundsInRoot by mutableStateOf<Rect?>(null)
        private set

    var composerAcceptsDrop by mutableStateOf(false)
        private set

    var modalBlockingDrop by mutableStateOf(false)
        private set

    private val roomDropTargets = HashMap<Long, RoomDropTargetInfo>()
    private var roomDropTargetsVersion by mutableIntStateOf(0)

    var hasAnyRoomDropTarget by mutableStateOf(false)
        private set

    var externalDragState by mutableStateOf<ExternalDragVisualState?>(null)

    var onDropPayload: ((DesktopDragPayload, Long?) -> Unit)? = null

    val canAcceptInAppDrop: Boolean
        get() = !modalBlockingDrop &&
            ((composerAcceptsDrop && composerDropBoundsInRoot != null) || hasAnyRoomDropTarget)

    val hoveredRoomDropTarget: RoomDropTargetInfo?
        get() {
            if (modalBlockingDrop) return null
            val ptr = activeDrag?.pointerInRoot ?: externalDragState?.pointerInRoot ?: return null
            // Read version only while a drag is active so scrolling rooms while idle causes zero invalidations
            roomDropTargetsVersion
            return resolveRoomDropTargetAt(ptr)
        }

    val isPointerOverComposer: Boolean
        get() {
            val drag = activeDrag ?: return false
            if (modalBlockingDrop || !composerAcceptsDrop || hoveredRoomDropTarget != null) return false
            return isPointInComposerDropZone(drag.pointerInRoot, composerDropBoundsInRoot)
        }

    val isExternalPointerOverComposer: Boolean
        get() {
            val ptr = externalDragState?.pointerInRoot ?: return false
            if (modalBlockingDrop || !composerAcceptsDrop || hoveredRoomDropTarget != null) return false
            return isPointInComposerDropZone(ptr, composerDropBoundsInRoot)
        }

    fun registerRoomDropTarget(roomId: Long, roomName: String, boundsInRoot: Rect) {
        if (boundsInRoot.width <= 0f || boundsInRoot.height <= 0f) {
            unregisterRoomDropTarget(roomId)
            return
        }
        val prev = roomDropTargets[roomId]
        if (prev != null && prev.roomName == roomName && prev.boundsInRoot == boundsInRoot) {
            return
        }
        roomDropTargets[roomId] = RoomDropTargetInfo(
            roomId = roomId,
            roomName = roomName,
            boundsInRoot = boundsInRoot,
        )
        if (!hasAnyRoomDropTarget) {
            hasAnyRoomDropTarget = true
        }
        if (activeDrag != null || externalDragState != null) {
            roomDropTargetsVersion += 1
        }
    }

    fun unregisterRoomDropTarget(roomId: Long) {
        if (roomDropTargets.remove(roomId) == null) return
        if (roomDropTargets.isEmpty() && hasAnyRoomDropTarget) {
            hasAnyRoomDropTarget = false
        }
        if (activeDrag != null || externalDragState != null) {
            roomDropTargetsVersion += 1
        }
    }

    fun resolveRoomDropTargetAt(pointerInRoot: Offset): RoomDropTargetInfo? {
        if (modalBlockingDrop) return null
        for (target in roomDropTargets.values) {
            if (target.boundsInRoot.contains(pointerInRoot)) return target
        }
        return null
    }

    fun beginDrag(payload: DesktopDragPayload, pointerInRoot: Offset): Long? {
        if (!canAcceptInAppDrop) return null
        val id = ++dragSeq
        activeDrag = ActiveInAppDrag(
            id = id,
            payload = payload,
            pointerInRoot = pointerInRoot,
        )
        return id
    }

    fun updateDrag(id: Long, pointerInRoot: Offset) {
        val current = activeDrag ?: return
        if (current.id == id) {
            activeDrag = current.copy(pointerInRoot = pointerInRoot)
        }
    }

    fun finishDrag(id: Long): Boolean {
        val current = activeDrag ?: return false
        if (current.id != id) return false
        val hoveredRoom = resolveRoomDropTargetAt(current.pointerInRoot)
        if (hoveredRoom != null) {
            activeDrag = null
            onDropPayload?.invoke(current.payload, hoveredRoom.roomId)
            return true
        }
        val overComposer = composerAcceptsDrop && !modalBlockingDrop &&
            isPointInComposerDropZone(current.pointerInRoot, composerDropBoundsInRoot)
        activeDrag = null
        if (overComposer) {
            onDropPayload?.invoke(current.payload, null)
            return true
        }
        return false
    }

    fun cancelDrag(id: Long) {
        if (activeDrag?.id == id) {
            activeDrag = null
        }
    }

    fun clearAll() {
        activeDrag = null
        externalDragState = null
    }

    fun updateComposerDropTarget(boundsInRoot: Rect?, acceptsDrop: Boolean) {
        composerDropBoundsInRoot = boundsInRoot
        composerAcceptsDrop = acceptsDrop
    }

    fun updateModalBlocking(blocked: Boolean) {
        modalBlockingDrop = blocked
        if (blocked) {
            activeDrag = null
            externalDragState = null
        }
    }
}

val LocalDesktopDragController = staticCompositionLocalOf<DesktopDragAndDropController?> { null }

fun Modifier.desktopInAppDraggable(
    enabled: Boolean,
    key: Any? = Unit,
    requireUnconsumedMove: Boolean = true,
    payloadProvider: () -> DesktopDragPayload?,
): Modifier = composed {
    val controller = LocalDesktopDragController.current
    if (!enabled || controller == null) {
        return@composed this
    }
    val coordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val currentPayloadProvider by rememberUpdatedState(payloadProvider)
    val currentRequireUnconsumed by rememberUpdatedState(requireUnconsumedMove)
    val touchSlopPx = with(LocalDensity.current) { 8.dp.toPx() }

    this
        .onGloballyPositioned { coordsRef[0] = it }
        .pointerInput(enabled, key, controller) {
            awaitPointerEventScope {
                while (true) {
                    val downEvent = awaitPointerEvent(PointerEventPass.Initial)
                    if (downEvent.type != PointerEventType.Press) continue
                    if (!downEvent.buttons.isPrimaryPressed || downEvent.buttons.isSecondaryPressed) continue
                    val down = downEvent.changes.firstOrNull { it.pressed && !it.previousPressed } ?: continue
                    if (!controller.canAcceptInAppDrop) continue

                    val pointerId = down.id
                    val startPos = down.position
                    var dragId: Long? = null
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            val attachedCoords = coordsRef[0]?.takeIf { it.isAttached }

                            if (dragId == null) {
                                if (!change.pressed) break
                                if (currentRequireUnconsumed && change.isConsumed) break
                                if (!controller.canAcceptInAppDrop) break
                                if (isDragThresholdReached(startPos, change.position, touchSlopPx)) {
                                    val payload = currentPayloadProvider() ?: break
                                    val rootPos = attachedCoords?.localToRoot(change.position) ?: change.position
                                    val startedId = controller.beginDrag(payload, rootPos) ?: break
                                    dragId = startedId
                                    change.consume()
                                }
                            } else {
                                change.consume()
                                if (!change.pressed || event.type == PointerEventType.Release) {
                                    controller.finishDrag(dragId)
                                    dragId = null
                                    break
                                } else {
                                    val rootPos = attachedCoords?.localToRoot(change.position) ?: change.position
                                    controller.updateDrag(dragId, rootPos)
                                }
                            }
                        }
                    } finally {
                        val activeId = dragId
                        if (activeId != null) {
                            controller.cancelDrag(activeId)
                        }
                    }
                }
            }
        }
}

private fun isLocalOffsetInSelectedText(
    localOffset: Offset,
    textLayout: TextLayoutResult?,
    fullText: String?,
    selectedText: String,
    tolerancePx: Float,
    nodeSize: IntSize,
): Boolean {
    if (textLayout == null || fullText.isNullOrEmpty()) {
        val w = nodeSize.width.toFloat()
        val h = nodeSize.height.toFloat()
        if (w <= 0f || h <= 0f) return false
        return localOffset.x in -tolerancePx..(w + tolerancePx) &&
            localOffset.y in -tolerancePx..(h + tolerancePx)
    }
    val ranges = findSelectedTextRanges(fullText, selectedText)
    if (ranges.isEmpty()) return false

    val charOffset = textLayout.getOffsetForPosition(localOffset)
    if (charOffset in 0 until fullText.length && isCharOffsetInSelectedRanges(charOffset, ranges)) {
        val box = textLayout.getBoundingBox(charOffset)
        if (box.inflate(tolerancePx).contains(localOffset)) {
            return true
        }
    }
    val prevOffset = charOffset - 1
    if (prevOffset in 0 until fullText.length && isCharOffsetInSelectedRanges(prevOffset, ranges)) {
        val box = textLayout.getBoundingBox(prevOffset)
        if (box.inflate(tolerancePx).contains(localOffset)) {
            return true
        }
    }

    val maxLine = textLayout.lineCount - 1
    if (maxLine < 0) return false
    for (range in ranges) {
        val startOffset = range.first.coerceIn(0, fullText.length)
        val endInclusive = range.last.coerceIn(startOffset, fullText.length - 1)
        val startLine = textLayout.getLineForOffset(startOffset).coerceIn(0, maxLine)
        val endLine = textLayout.getLineForOffset(endInclusive).coerceIn(startLine, maxLine)
        for (line in startLine..endLine) {
            val lineTop = textLayout.getLineTop(line) - tolerancePx
            val lineBottom = textLayout.getLineBottom(line) + tolerancePx
            if (localOffset.y < lineTop || localOffset.y > lineBottom) continue
            val lineStart = textLayout.getLineStart(line)
            val lineEnd = textLayout.getLineEnd(line, visibleEnd = true)
            val segStart = maxOf(startOffset, lineStart)
            val segEnd = minOf(endInclusive + 1, lineEnd)
            if (segStart >= segEnd) continue
            val x1 = textLayout.getHorizontalPosition(segStart, usePrimaryDirection = true)
            val x2 = textLayout.getHorizontalPosition(segEnd, usePrimaryDirection = true)
            val left = minOf(x1, x2) - tolerancePx
            val right = maxOf(x1, x2) + tolerancePx
            if (localOffset.x in left..right) return true
        }
    }
    return false
}

fun Modifier.desktopSelectedTextDraggable(
    enabled: Boolean,
    key: Any? = Unit,
    selectionState: SelectionState?,
    textLayoutProvider: () -> TextLayoutResult? = { null },
    fullTextProvider: () -> String? = { null },
): Modifier = composed {
    val controller = LocalDesktopDragController.current
    if (!enabled || selectionState == null || controller == null) {
        return@composed this
    }
    val coordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val currentSelectionState by rememberUpdatedState(selectionState)
    val currentTextLayoutProvider by rememberUpdatedState(textLayoutProvider)
    val currentFullTextProvider by rememberUpdatedState(fullTextProvider)
    val touchSlopPx = with(LocalDensity.current) { 8.dp.toPx() }
    val hitTolerancePx = with(LocalDensity.current) { 6.dp.toPx() }

    this
        .onGloballyPositioned { coordsRef[0] = it }
        .pointerInput(enabled, key, controller, selectionState) {
            awaitPointerEventScope {
                while (true) {
                    val downEvent = awaitPointerEvent(PointerEventPass.Initial)
                    if (downEvent.type != PointerEventType.Press) continue
                    if (!downEvent.buttons.isPrimaryPressed || downEvent.buttons.isSecondaryPressed) continue
                    val down = downEvent.changes.firstOrNull { it.pressed && !it.previousPressed } ?: continue
                    if (down.isConsumed) continue
                    if (!controller.canAcceptInAppDrop) continue

                    val selectedText = extractSelectedText(
                        currentSelectionState.selectedTexts.map { it.text },
                    ) ?: continue

                    val hit = isLocalOffsetInSelectedText(
                        localOffset = down.position,
                        textLayout = currentTextLayoutProvider(),
                        fullText = currentFullTextProvider(),
                        selectedText = selectedText,
                        tolerancePx = hitTolerancePx,
                        nodeSize = size,
                    )
                    if (!hit) continue

                    // Intercept before SelectionContainer so dragging selected text does not reset the selection
                    down.consume()
                    val pointerId = down.id
                    val startPos = down.position
                    var dragId: Long? = null
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            val attachedCoords = coordsRef[0]?.takeIf { it.isAttached }

                            change.consume()
                            if (dragId == null) {
                                if (!change.pressed || event.type == PointerEventType.Release) {
                                    currentSelectionState.clear()
                                    break
                                }
                                if (!controller.canAcceptInAppDrop) break
                                if (isDragThresholdReached(startPos, change.position, touchSlopPx)) {
                                    val rootPos = attachedCoords?.localToRoot(change.position) ?: change.position
                                    val startedId = controller.beginDrag(
                                        payload = DesktopDragPayload.Text(text = selectedText),
                                        pointerInRoot = rootPos,
                                    ) ?: break
                                    dragId = startedId
                                }
                            } else {
                                if (!change.pressed || event.type == PointerEventType.Release) {
                                    controller.finishDrag(dragId)
                                    dragId = null
                                    break
                                } else {
                                    val rootPos = attachedCoords?.localToRoot(change.position) ?: change.position
                                    controller.updateDrag(dragId, rootPos)
                                }
                            }
                        }
                    } finally {
                        val activeId = dragId
                        if (activeId != null) {
                            controller.cancelDrag(activeId)
                        }
                    }
                }
            }
        }
}

private val DragOverlayChipShape = RoundedCornerShape(12.dp)
private val DragThumbBoxShape = RoundedCornerShape(7.dp)
private val DragTextBadgeShape = RoundedCornerShape(6.dp)
private val DragGifBadgeShape = RoundedCornerShape(3.dp)

@Composable
fun DesktopDragOverlay(
    controller: DesktopDragAndDropController,
    modifier: Modifier = Modifier,
) {
    val activePayload by remember(controller) {
        derivedStateOf { controller.activeDrag?.payload }
    }
    val payload = activePayload ?: return
    val hoveredRoom by remember(controller) {
        derivedStateOf { controller.hoveredRoomDropTarget }
    }
    val overComposer by remember(controller) {
        derivedStateOf { controller.isPointerOverComposer }
    }
    val isValidTarget = hoveredRoom != null || overComposer
    val liuli = LocalLiuliPalette.current
    val density = LocalDensity.current
    val mediaCache = LocalMediaCache.current

    BoxWithConstraints(modifier = modifier) {
        val overlayW = with(density) { maxWidth.toPx() }
        val overlayH = with(density) { maxHeight.toPx() }
        val cursorOffsetX = with(density) { 14.dp.toPx() }
        val cursorOffsetY = with(density) { 14.dp.toPx() }
        val edgePad = with(density) { 8.dp.toPx() }
        val chipSizeRef = remember { arrayOf(IntSize.Zero) }

        val borderColor = if (isValidTarget) liuli.brand else liuli.hairline
        val borderWidth = if (isValidTarget) 1.5.dp else 0.75.dp
        val kind = remember(payload) { resolveDragPreviewKind(payload) }
        val previewLabel = remember(payload) { formatDragPreviewLabel(payload) }
        val isTextLike = payload is DesktopDragPayload.Text || payload is DesktopDragPayload.FaceToken

        GlassPanel(
            elevated = true,
            shape = DragOverlayChipShape,
            modifier = Modifier
                .offset {
                    val ptr = controller.activeDrag?.pointerInRoot ?: Offset.Zero
                    val chipSize = chipSizeRef[0]
                    val rawX = ptr.x + cursorOffsetX
                    val rawY = ptr.y + cursorOffsetY
                    val maxX = (overlayW - chipSize.width.toFloat() - edgePad).coerceAtLeast(edgePad)
                    val maxY = (overlayH - chipSize.height.toFloat() - edgePad).coerceAtLeast(edgePad)
                    IntOffset(
                        rawX.coerceIn(edgePad, maxX).roundToInt(),
                        rawY.coerceIn(edgePad, maxY).roundToInt(),
                    )
                }
                .onSizeChanged { chipSizeRef[0] = it }
                .border(borderWidth, borderColor, DragOverlayChipShape),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DragPreviewThumbnail(
                    payload = payload,
                    kind = kind,
                    mediaCache = mediaCache,
                )
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = previewLabel,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = liuli.onGlass,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 200.dp),
                    )
                    Text(
                        text = when {
                            hoveredRoom != null -> "松开添加到「${hoveredRoom!!.roomName}」"
                            overComposer && isTextLike -> "松开插入文字"
                            overComposer -> "松开添加到输入框"
                            else -> "拖到输入框或左侧会话松开"
                        },
                        fontSize = 10.5.sp,
                        fontWeight = if (isValidTarget) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isValidTarget) liuli.brand else liuli.onGlassSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun DragPreviewThumbnail(
    payload: DesktopDragPayload,
    kind: DesktopDragPreviewKind,
    mediaCache: MediaCacheManager?,
) {
    val liuli = LocalLiuliPalette.current
    when (payload) {
        is DesktopDragPayload.FaceToken -> {
            if (payload.faceIds.size == 1) {
                BundledQqFace(
                    faceId = payload.faceIds[0],
                    contentDescription = payload.displayLabel,
                    animated = false,
                    modifier = Modifier.size(28.dp),
                )
            } else {
                ComposerSmileyIcon(
                    tint = liuli.brand,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        is DesktopDragPayload.MessageImage -> {
            DragImageThumbBox(
                cacheKey = MediaCacheKey.forMessageFile(payload.roomId, payload.messageId, payload.file),
                roomId = payload.roomId,
                messageId = payload.messageId,
                category = if (payload.isSticker) MediaCacheCategory.STICKERS else MediaCacheCategory.PHOTOS,
                url = payload.file.url,
                suggestedName = payload.file.name,
                mimeType = payload.file.type,
                badgeText = if (kind == DesktopDragPreviewKind.GIF) "GIF" else null,
            )
        }
        is DesktopDragPayload.RemoteImage -> {
            DragImageThumbBox(
                cacheKey = payload.cacheKey ?: MediaCacheKey.forUrl(payload.thumbnailUrl.ifBlank { payload.url }),
                roomId = 0L,
                messageId = "",
                category = if (payload.isSticker) MediaCacheCategory.STICKERS else MediaCacheCategory.PHOTOS,
                url = payload.thumbnailUrl.ifBlank { payload.url },
                suggestedName = payload.suggestedName,
                mimeType = "",
                badgeText = if (kind == DesktopDragPreviewKind.GIF) "GIF" else null,
            )
        }
        is DesktopDragPayload.LocalFile -> {
            when (kind) {
                DesktopDragPreviewKind.IMAGE,
                DesktopDragPreviewKind.GIF,
                DesktopDragPreviewKind.STICKER,
                -> {
                    DragImageThumbBox(
                        cacheKey = "drag_local_${payload.file.absolutePath.hashCode()}",
                        roomId = 0L,
                        messageId = "",
                        category = if (payload.isSticker) MediaCacheCategory.STICKERS else MediaCacheCategory.PHOTOS,
                        url = "file://${payload.file.absolutePath}",
                        suggestedName = payload.displayName ?: payload.file.name,
                        mimeType = payload.mimeType,
                        badgeText = if (kind == DesktopDragPreviewKind.GIF) "GIF" else null,
                    )
                }
                DesktopDragPreviewKind.VIDEO -> {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(liuli.brand.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        VideoVectorPlayIcon(tint = liuli.brand, modifier = Modifier.size(14.dp))
                    }
                }
                else -> {
                    Icon(
                        imageVector = MiuixIcons.File,
                        contentDescription = null,
                        tint = liuli.brand,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        is DesktopDragPayload.MessageVideo -> {
            val poster = remember(payload.roomId, payload.messageId, payload.file.url) {
                DesktopVideoPosterManager.peekCachedPoster(
                    mediaCache = mediaCache,
                    roomId = payload.roomId,
                    messageId = payload.messageId,
                    file = payload.file,
                )
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(0xFF1A2230)),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = poster?.bitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = payload.file.name ?: "视频",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.56f)),
                    contentAlignment = Alignment.Center,
                ) {
                    VideoVectorPlayIcon(tint = Color.White, modifier = Modifier.size(9.dp))
                }
            }
        }
        is DesktopDragPayload.MessageAttachmentFile -> {
            Icon(
                imageVector = MiuixIcons.File,
                contentDescription = null,
                tint = liuli.brand,
                modifier = Modifier.size(22.dp),
            )
        }
        is DesktopDragPayload.Text -> {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(liuli.brand.copy(alpha = 0.14f))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
            ) {
                Text(
                    text = "文字",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = liuli.brand,
                )
            }
        }
    }
}

@Composable
private fun DragImageThumbBox(
    cacheKey: String,
    roomId: Long,
    messageId: String,
    category: MediaCacheCategory,
    url: String,
    suggestedName: String?,
    mimeType: String,
    badgeText: String? = null,
) {
    val liuli = LocalLiuliPalette.current
    val thumbMaxDimPx = with(LocalDensity.current) { 36.dp.roundToPx() }.coerceIn(48, 144)
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(DragThumbBoxShape)
            .background(liuli.onGlass.copy(alpha = 0.08f)),
        contentAlignment = Alignment.Center,
    ) {
        if (url.isNotBlank()) {
            CachedMediaImage(
                cacheKey = cacheKey,
                roomId = roomId,
                messageId = messageId,
                category = category,
                url = url,
                suggestedName = suggestedName,
                mimeType = mimeType,
                contentScale = ContentScale.Crop,
                animated = false,
                maxDimensionPx = thumbMaxDimPx,
                showLoadingSpinner = false,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (badgeText != null) {
            Text(
                text = badgeText,
                fontSize = 8.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(2.dp)
                    .clip(DragGifBadgeShape)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 3.dp, vertical = 0.5.dp),
            )
        }
    }
}

private fun resolveExistingLocalFileFromUrl(url: String): File? {
    if (!url.startsWith("file://", ignoreCase = true)) return null
    val path = DesktopPlatform.fileUriToPath(url) ?: url.removePrefix("file://")
    return File(path).takeIf { it.exists() && it.isFile && it.length() > 0L }
}

private fun sniffResolvedImageMime(file: File, declaredMime: String?): String {
    val sniffed = ImageContainerInspector.sniffFileMimeType(file)
    if (!sniffed.isNullOrBlank()) return sniffed
    val cleanDeclared = declaredMime?.substringBefore(';')?.trim()?.lowercase(Locale.US)
    if (!cleanDeclared.isNullOrBlank() && cleanDeclared.startsWith("image/")) {
        return cleanDeclared
    }
    val guessed = DesktopPlatform.guessMimeType(file)
    return if (guessed.startsWith("image/")) guessed else "image/png"
}

internal fun applyInAppDragPayloadToComposer(
    payload: DesktopDragPayload,
    store: AppStore,
    targetRoomId: Long,
    pendingAttachments: MutableList<PendingAttachmentItem>,
    scope: CoroutineScope,
    onInsertText: (String, List<AtMention>) -> Unit,
    onFocusComposer: () -> Unit,
) {
    if (store.selectedRoomId != targetRoomId) return

    when (payload) {
        is DesktopDragPayload.Text -> {
            if (payload.text.isNotEmpty()) {
                onInsertText(payload.text, payload.mentions)
                onFocusComposer()
            }
        }
        is DesktopDragPayload.FaceToken -> {
            if (payload.faceIds.size == 1 && payload.token.startsWith("[Face:")) {
                store.recordRecentQqFace(payload.faceIds[0])
            }
            if (payload.token.isNotEmpty()) {
                onInsertText(payload.token, emptyList())
                onFocusComposer()
            }
        }
        is DesktopDragPayload.LocalFile -> {
            if (!payload.file.exists() || !payload.file.isFile) {
                store.emitLocalToast("文件不存在或已被移除")
                return
            }
            val mime = payload.mimeType.takeIf { it.isNotBlank() } ?: DesktopPlatform.guessMimeType(payload.file)
            val (isImage, isVideo) = DesktopExternalDropCodec.classifyPendingAttachmentKind(payload.file, mime)
            pendingAttachments.add(
                PendingAttachmentItem(
                    id = "${payload.file.absolutePath}_${System.nanoTime()}",
                    file = payload.file,
                    mimeType = mime,
                    isImage = isImage,
                    isVideo = isVideo,
                    cleanupTempFile = null,
                    displayName = payload.displayName?.takeIf { it.isNotBlank() },
                ),
            )
            onFocusComposer()
        }
        is DesktopDragPayload.MessageImage -> {
            val mediaCache = store.mediaCache
            scope.launch {
                val resolvedFile = withContext(Dispatchers.IO) {
                    val key = MediaCacheKey.forMessageFile(payload.roomId, payload.messageId, payload.file)
                    val fastFile = resolveExistingLocalFileFromUrl(payload.file.url)
                        ?: mediaCache?.getCachedOriginalFile(key, payload.file.url, touchAccess = true)
                        ?: mediaCache?.getCachedFile(key, touchAccess = true)
                        ?: payload.file.url.takeIf { it.isNotBlank() }?.let {
                            mediaCache?.getCachedFileByUrl(it, touchAccess = true)
                        }
                    if (fastFile != null && fastFile.exists() && fastFile.isFile) {
                        return@withContext fastFile
                    }
                    if (payload.file.url.isBlank() || mediaCache == null) return@withContext null
                    withContext(Dispatchers.Main) {
                        if (store.selectedRoomId == targetRoomId) {
                            store.emitLocalToast("正在准备图片…")
                        }
                    }
                    mediaCache.downloadAndCache(
                        cacheKey = key,
                        roomId = payload.roomId,
                        messageId = payload.messageId,
                        category = if (payload.isSticker) MediaCacheCategory.STICKERS else MediaCacheCategory.PHOTOS,
                        url = payload.file.url,
                        suggestedName = payload.file.name,
                        mimeType = payload.file.type,
                        preferThumbnail = false,
                    ).getOrNull()
                }
                if (store.selectedRoomId != targetRoomId) return@launch
                if (resolvedFile == null || !resolvedFile.exists() || !resolvedFile.isFile) {
                    store.emitLocalToast("无法获取该图片文件")
                    return@launch
                }
                val mime = sniffResolvedImageMime(resolvedFile, payload.file.type)
                pendingAttachments.add(
                    PendingAttachmentItem(
                        id = "${resolvedFile.absolutePath}_${System.nanoTime()}",
                        file = resolvedFile,
                        mimeType = mime,
                        isImage = true,
                        isVideo = false,
                        cleanupTempFile = null,
                        displayName = payload.file.name?.takeIf { it.isNotBlank() },
                    ),
                )
                onFocusComposer()
            }
        }
        is DesktopDragPayload.RemoteImage -> {
            val primaryUrl = payload.url.ifBlank { payload.thumbnailUrl }
            if (primaryUrl.isBlank()) {
                store.emitLocalToast("无法获取该图片地址")
                return
            }
            val mediaCache = store.mediaCache
            scope.launch {
                val (resolvedFile, cleanupTemp) = withContext(Dispatchers.IO) {
                    val fastLocal = resolveExistingLocalFileFromUrl(primaryUrl)
                        ?: resolveExistingLocalFileFromUrl(payload.thumbnailUrl)
                        ?: mediaCache?.getCachedOriginalFile(payload.cacheKey, primaryUrl, touchAccess = true)
                        ?: mediaCache?.getCachedFileByUrl(primaryUrl, touchAccess = true)
                        ?: payload.thumbnailUrl.takeIf { it.isNotBlank() }?.let {
                            mediaCache?.getCachedFileByUrl(it, touchAccess = true)
                        }
                    if (fastLocal != null && fastLocal.exists() && fastLocal.isFile) {
                        return@withContext fastLocal to null
                    }
                    withContext(Dispatchers.Main) {
                        if (store.selectedRoomId == targetRoomId) {
                            store.emitLocalToast("正在准备图片…")
                        }
                    }
                    val cachedDownload = mediaCache?.downloadAndCache(
                        cacheKey = payload.cacheKey ?: MediaCacheKey.forUrl(primaryUrl),
                        roomId = targetRoomId,
                        messageId = "",
                        category = if (payload.isSticker) MediaCacheCategory.STICKERS else MediaCacheCategory.PHOTOS,
                        url = primaryUrl,
                        suggestedName = payload.suggestedName,
                        preferThumbnail = false,
                    )?.getOrNull()
                    if (cachedDownload != null && cachedDownload.exists() && cachedDownload.isFile) {
                        return@withContext cachedDownload to null
                    }
                    val fetched = DesktopImageLoaderHolder.downloadRemoteImageBytes(primaryUrl)
                        ?: return@withContext (null to null)
                    val (bytes, mime) = fetched
                    val ext = DesktopPlatform.extensionForImageMime(mime, bytes)
                    val tmp = runCatching {
                        File.createTempFile("hikaria_drag_", ".$ext").apply { writeBytes(bytes) }
                    }.getOrNull()
                    tmp to tmp
                }
                if (store.selectedRoomId != targetRoomId) {
                    cleanupTemp?.delete()
                    return@launch
                }
                if (resolvedFile == null || !resolvedFile.exists() || !resolvedFile.isFile) {
                    cleanupTemp?.delete()
                    store.emitLocalToast("无法加载该图片")
                    return@launch
                }
                val mime = sniffResolvedImageMime(resolvedFile, null)
                pendingAttachments.add(
                    PendingAttachmentItem(
                        id = "${resolvedFile.absolutePath}_${System.nanoTime()}",
                        file = resolvedFile,
                        mimeType = mime,
                        isImage = true,
                        isVideo = false,
                        cleanupTempFile = cleanupTemp,
                        displayName = payload.suggestedName?.takeIf { it.isNotBlank() },
                    ),
                )
                onFocusComposer()
            }
        }
        is DesktopDragPayload.MessageVideo -> {
            val mediaCache = store.mediaCache
            scope.launch {
                val fastCached = withContext(Dispatchers.IO) {
                    val key = MediaCacheKey.forMessageFile(payload.roomId, payload.messageId, payload.file)
                    resolveExistingLocalFileFromUrl(payload.file.url)
                        ?: mediaCache?.getCachedOriginalFile(key, payload.file.url, touchAccess = true)
                            ?.takeIf { it.exists() && it.length() > 0L }
                }
                val res = if (fastCached != null) {
                    Result.success(fastCached)
                } else {
                    if (store.selectedRoomId == targetRoomId) {
                        store.emitLocalToast("正在准备视频附件…")
                    }
                    withContext(Dispatchers.IO) {
                        store.resolveAndCacheVideoFile(payload.roomId, payload.messageId, payload.file)
                    }
                }
                if (store.selectedRoomId != targetRoomId) return@launch
                res.onSuccess { localFile ->
                    val mime = OutgoingMediaPolicy.normalizeVideoMimeType(
                        payload.file.type,
                        payload.file.name ?: localFile.name,
                    )
                    pendingAttachments.add(
                        PendingAttachmentItem(
                            id = "${localFile.absolutePath}_${System.nanoTime()}",
                            file = localFile,
                            mimeType = mime,
                            isImage = false,
                            isVideo = true,
                            cleanupTempFile = null,
                            displayName = payload.file.name?.takeIf { it.isNotBlank() },
                        ),
                    )
                    onFocusComposer()
                }.onFailure { err ->
                    store.emitLocalToast(err.message ?: "无法加载视频附件")
                }
            }
        }
        is DesktopDragPayload.MessageAttachmentFile -> {
            val cached = resolveCachedMessageFile(store.mediaCache, payload.roomId, payload.messageId, payload.file)
            if (cached != null && cached.exists() && cached.isFile) {
                val mime = payload.file.type.ifBlank { DesktopPlatform.guessMimeType(cached) }
                pendingAttachments.add(
                    PendingAttachmentItem(
                        id = "${cached.absolutePath}_${System.nanoTime()}",
                        file = cached,
                        mimeType = mime,
                        isImage = false,
                        isVideo = false,
                        cleanupTempFile = null,
                        displayName = payload.file.name?.takeIf { it.isNotBlank() },
                    ),
                )
                onFocusComposer()
            } else {
                store.emitLocalToast("正在准备文件附件…")
                store.downloadAndOpenFile(payload.roomId, payload.messageId, payload.file) { localFile, mime ->
                    if (store.selectedRoomId != targetRoomId) return@downloadAndOpenFile
                    val resolvedMime = mime.ifBlank { DesktopPlatform.guessMimeType(localFile) }
                    pendingAttachments.add(
                        PendingAttachmentItem(
                            id = "${localFile.absolutePath}_${System.nanoTime()}",
                            file = localFile,
                            mimeType = resolvedMime,
                            isImage = false,
                            isVideo = false,
                            cleanupTempFile = null,
                            displayName = payload.file.name?.takeIf { it.isNotBlank() },
                        ),
                    )
                    onFocusComposer()
                }
            }
        }
    }
}

internal fun applyExternalDropPayloadToComposer(
    payload: ExternalDropPayload,
    store: AppStore,
    targetRoomId: Long,
    pendingAttachments: MutableList<PendingAttachmentItem>,
    scope: CoroutineScope,
    onInsertText: (String) -> Unit,
    onFocusComposer: () -> Unit,
) {
    if (store.selectedRoomId != targetRoomId) return

    when (payload) {
        is ExternalDropPayload.Files -> {
            payload.files.forEach { f ->
                val mime = DesktopPlatform.guessMimeType(f)
                val (isImage, isVideo) = DesktopExternalDropCodec.classifyPendingAttachmentKind(f, mime)
                pendingAttachments.add(
                    PendingAttachmentItem(
                        id = "${UUID.randomUUID()}_${System.nanoTime()}",
                        file = f,
                        mimeType = mime,
                        isImage = isImage,
                        isVideo = isVideo,
                        cleanupTempFile = null,
                    ),
                )
            }
            if (payload.skippedDirectories > 0) {
                store.emitLocalToast("已跳过 ${payload.skippedDirectories} 个文件夹")
            }
            if (payload.files.isNotEmpty()) {
                onFocusComposer()
            }
        }
        is ExternalDropPayload.DirectoriesOnly -> {
            store.emitLocalToast("暂不支持直接拖入文件夹，请拖入文件夹内的文件")
        }
        is ExternalDropPayload.ImageBytes -> {
            if (payload.bytes.isEmpty()) return
            scope.launch {
                val ext = payload.extension.ifBlank {
                    DesktopPlatform.extensionForImageMime(payload.mimeType, payload.bytes)
                }
                val tmp = withContext(Dispatchers.IO) {
                    runCatching {
                        File.createTempFile("hikaria_drop_", ".$ext").apply {
                            writeBytes(payload.bytes)
                        }
                    }.getOrNull()
                }
                if (tmp == null) {
                    if (store.selectedRoomId == targetRoomId) {
                        store.emitLocalToast("无法保存拖入的图片")
                    }
                    return@launch
                }
                if (store.selectedRoomId != targetRoomId) {
                    tmp.delete()
                    return@launch
                }
                pendingAttachments.add(
                    PendingAttachmentItem(
                        id = "drop_${System.nanoTime()}",
                        file = tmp,
                        mimeType = payload.mimeType,
                        isImage = true,
                        isVideo = false,
                        cleanupTempFile = tmp,
                        displayName = payload.suggestedName?.takeIf { it.isNotBlank() },
                    ),
                )
                onFocusComposer()
            }
        }
        is ExternalDropPayload.RemoteImageUrl -> {
            scope.launch {
                val downloaded = withContext(Dispatchers.IO) {
                    DesktopImageLoaderHolder.downloadRemoteImageBytes(payload.url)
                }
                if (downloaded != null) {
                    val (bytes, mime) = downloaded
                    val ext = DesktopPlatform.extensionForImageMime(mime, bytes)
                    val tmp = withContext(Dispatchers.IO) {
                        runCatching {
                            File.createTempFile("hikaria_drop_", ".$ext").apply {
                                writeBytes(bytes)
                            }
                        }.getOrNull()
                    }
                    if (store.selectedRoomId != targetRoomId) {
                        tmp?.delete()
                        return@launch
                    }
                    if (tmp != null) {
                        pendingAttachments.add(
                            PendingAttachmentItem(
                                id = "drop_${System.nanoTime()}",
                                file = tmp,
                                mimeType = mime,
                                isImage = true,
                                isVideo = false,
                                cleanupTempFile = tmp,
                            ),
                        )
                        onFocusComposer()
                        return@launch
                    }
                }
                if (store.selectedRoomId != targetRoomId) return@launch
                val fallback = payload.fallbackText?.takeIf { it.isNotBlank() }
                if (fallback != null) {
                    onInsertText(fallback)
                    onFocusComposer()
                } else {
                    store.emitLocalToast("无法加载拖入的网络图片")
                }
            }
        }
        is ExternalDropPayload.Text -> {
            if (payload.text.isNotEmpty()) {
                onInsertText(payload.text)
                onFocusComposer()
            }
        }
    }
}
