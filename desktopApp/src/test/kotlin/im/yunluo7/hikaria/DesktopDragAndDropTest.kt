// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.platform.ExternalDropHintKind
import im.yunluo7.hikaria.ui.chat.DesktopDragAndDropController
import im.yunluo7.hikaria.ui.chat.DesktopDragPayload
import im.yunluo7.hikaria.ui.chat.DesktopDragPreviewKind
import im.yunluo7.hikaria.ui.chat.ExternalDragVisualState
import im.yunluo7.hikaria.ui.chat.applyComposerTextInsert
import im.yunluo7.hikaria.ui.chat.findSelectedTextRanges
import im.yunluo7.hikaria.ui.chat.formatDragPreviewLabel
import im.yunluo7.hikaria.ui.chat.isCharOffsetInSelectedRanges
import im.yunluo7.hikaria.ui.chat.isDragThresholdReached
import im.yunluo7.hikaria.ui.chat.isPointInComposerDropZone
import im.yunluo7.hikaria.ui.chat.resolveDragPreviewKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DesktopDragAndDropTest {

    @Test
    fun isDragThresholdReachedChecksEuclideanDistance() {
        val start = Offset(100f, 100f)
        assertFalse(isDragThresholdReached(start, Offset(104f, 104f), thresholdPx = 8f))
        assertTrue(isDragThresholdReached(start, Offset(108f, 100f), thresholdPx = 8f))
        assertTrue(isDragThresholdReached(start, Offset(106f, 106f), thresholdPx = 8f))
    }

    @Test
    fun isPointInComposerDropZoneRespectsExpandedMarginsAndNullBounds() {
        assertFalse(isPointInComposerDropZone(Offset(50f, 50f), composerBounds = null))
        assertFalse(isPointInComposerDropZone(Offset(50f, 50f), composerBounds = Rect.Zero))

        val bounds = Rect(left = 100f, top = 500f, right = 500f, bottom = 580f)
        assertTrue(isPointInComposerDropZone(Offset(300f, 540f), bounds))
        assertTrue(isPointInComposerDropZone(Offset(300f, 480f), bounds, topMarginPx = 24f))
        assertFalse(isPointInComposerDropZone(Offset(300f, 470f), bounds, topMarginPx = 24f))
        assertTrue(isPointInComposerDropZone(Offset(88f, 540f), bounds, horizontalMarginPx = 16f))
        assertFalse(isPointInComposerDropZone(Offset(80f, 540f), bounds, horizontalMarginPx = 16f))
    }

    @Test
    fun findSelectedTextRangesAndCharOffsetMembershipHandleSingleAndRepeatedSubstrings() {
        val full = "hello world, hello hikaria"
        val singleRanges = findSelectedTextRanges(full, "world")
        assertEquals(listOf(6 until 11), singleRanges)
        assertTrue(isCharOffsetInSelectedRanges(6, singleRanges))
        assertTrue(isCharOffsetInSelectedRanges(10, singleRanges))
        assertFalse(isCharOffsetInSelectedRanges(5, singleRanges))
        assertFalse(isCharOffsetInSelectedRanges(11, singleRanges))

        val repeatedRanges = findSelectedTextRanges(full, "hello")
        assertEquals(listOf(0 until 5, 13 until 18), repeatedRanges)
        assertTrue(isCharOffsetInSelectedRanges(2, repeatedRanges))
        assertTrue(isCharOffsetInSelectedRanges(15, repeatedRanges))
        assertFalse(isCharOffsetInSelectedRanges(8, repeatedRanges))
    }

    @Test
    fun applyComposerTextInsertHandlesStartMiddleEndAndSelectionReplacement() {
        assertEquals("abchello" to 3, applyComposerTextInsert("hello", 0, 0, "abc"))
        assertEquals("heabcllo" to 5, applyComposerTextInsert("hello", 2, 2, "abc"))
        assertEquals("helloabc" to 8, applyComposerTextInsert("hello", 5, 5, "abc"))
        assertEquals("heabco" to 5, applyComposerTextInsert("hello", 4, 2, "abc"))
    }

    @Test
    fun dragAndDropControllerLifecycleTracksDropAcceptCancelAndModalBlocking() {
        val controller = DesktopDragAndDropController()
        val dropped = mutableListOf<Pair<DesktopDragPayload, Long?>>()
        controller.onDropPayload = { p, targetRoomId -> dropped.add(p to targetRoomId) }

        val bounds = Rect(left = 100f, top = 500f, right = 400f, bottom = 580f)
        val payload = DesktopDragPayload.Text("dragged text")

        // Cannot start drag before any drop target is ready
        assertNull(controller.beginDrag(payload, Offset(200f, 300f)))

        controller.updateComposerDropTarget(bounds, acceptsDrop = true)
        val id1 = controller.beginDrag(payload, Offset(200f, 300f))
        assertNotNull(id1)
        assertFalse(controller.isPointerOverComposer)

        controller.updateDrag(id1!!, Offset(250f, 540f))
        assertTrue(controller.isPointerOverComposer)
        assertTrue(controller.finishDrag(id1))
        assertNull(controller.activeDrag)
        assertEquals(listOf(payload to null), dropped)

        // Dropping outside composer clears state without invoking callback
        val id2 = controller.beginDrag(payload, Offset(200f, 300f))!!
        assertFalse(controller.finishDrag(id2))
        assertNull(controller.activeDrag)
        assertEquals(1, dropped.size)

        // Canceling drag clears state without invoking callback
        val id3 = controller.beginDrag(payload, Offset(250f, 540f))!!
        assertTrue(controller.isPointerOverComposer)
        controller.cancelDrag(id3)
        assertNull(controller.activeDrag)
        assertEquals(1, dropped.size)

        // Modal blocking cancels active/external drags and prevents new drags
        val id4 = controller.beginDrag(payload, Offset(250f, 540f))!!
        controller.externalDragState = ExternalDragVisualState(ExternalDropHintKind.FILES, Offset(250f, 540f))
        controller.updateModalBlocking(true)
        assertNull(controller.activeDrag)
        assertNull(controller.externalDragState)
        assertFalse(controller.canAcceptInAppDrop)
        assertNull(controller.beginDrag(payload, Offset(250f, 540f)))
        assertFalse(controller.finishDrag(id4))
    }

    @Test
    fun dragAndDropControllerRoomTargetsRouteDropsHighlightAndUnregister() {
        val controller = DesktopDragAndDropController()
        val dropped = mutableListOf<Pair<DesktopDragPayload, Long?>>()
        controller.onDropPayload = { payload, roomId -> dropped.add(payload to roomId) }

        controller.registerRoomDropTarget(
            roomId = 101L,
            roomName = "Design",
            boundsInRoot = Rect(left = 0f, top = 100f, right = 240f, bottom = 160f),
        )
        controller.registerRoomDropTarget(
            roomId = 102L,
            roomName = "Dev",
            boundsInRoot = Rect(left = 0f, top = 170f, right = 240f, bottom = 230f),
        )
        controller.updateComposerDropTarget(
            boundsInRoot = Rect(left = 260f, top = 500f, right = 700f, bottom = 600f),
            acceptsDrop = true,
        )
        assertTrue(controller.hasAnyRoomDropTarget)
        assertTrue(controller.canAcceptInAppDrop)

        val payload = DesktopDragPayload.Text("hello room")
        val id1 = controller.beginDrag(payload, Offset(400f, 300f))!!
        assertNull(controller.hoveredRoomDropTarget)

        controller.updateDrag(id1, Offset(100f, 200f))
        assertEquals(102L, controller.hoveredRoomDropTarget?.roomId)
        assertEquals("Dev", controller.hoveredRoomDropTarget?.roomName)
        assertFalse(controller.isPointerOverComposer)
        assertTrue(controller.finishDrag(id1))
        assertEquals(listOf(payload to 102L), dropped)

        // External drag hovering respects room drop targets and modal blocking
        controller.externalDragState = ExternalDragVisualState(
            hintKind = ExternalDropHintKind.TEXT,
            pointerInRoot = Offset(80f, 130f),
        )
        assertEquals(101L, controller.hoveredRoomDropTarget?.roomId)
        assertFalse(controller.isExternalPointerOverComposer)

        controller.updateModalBlocking(true)
        assertNull(controller.hoveredRoomDropTarget)
        assertNull(controller.resolveRoomDropTargetAt(Offset(80f, 130f)))

        controller.updateModalBlocking(false)
        controller.unregisterRoomDropTarget(102L)
        assertNull(controller.resolveRoomDropTargetAt(Offset(100f, 200f)))
        assertEquals(101L, controller.resolveRoomDropTargetAt(Offset(80f, 130f))?.roomId)
    }

    @Test
    fun dragPreviewKindAndLabelsClassifyVariants() {
        val gifMsg = DesktopDragPayload.MessageImage(
            roomId = 1L,
            messageId = "m1",
            file = MessageFile(type = "image/gif", url = "https://example.com/a.gif"),
            isSticker = false,
            isAnimated = true,
        )
        assertEquals(DesktopDragPreviewKind.GIF, resolveDragPreviewKind(gifMsg))
        assertEquals("GIF 图片", formatDragPreviewLabel(gifMsg))

        val localSticker = DesktopDragPayload.LocalFile(
            file = File("happy.webp"),
            mimeType = "image/webp",
            displayName = "happy.webp",
            isSticker = true,
        )
        assertEquals(DesktopDragPreviewKind.STICKER, resolveDragPreviewKind(localSticker))
        assertEquals("表情", formatDragPreviewLabel(localSticker))
    }
}
