// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sun.jna.Native
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class DesktopTouchBridgeTest {
    @Test
    fun `single finger touch sequence produces Press Move Release with Touch PointerType`() {
        val tracker = TouchPointerTracker()

        val down = tracker.onDown(rawId = 0L, position = Offset(120f, 240f), timeMillis = 1000L)
        assertEquals(PointerEventType.Press, down.eventType)
        assertTrue(down.isFirstDown)
        assertFalse(down.isLastUp)
        assertEquals(1, down.pointers.size)
        assertNotEquals(PointerId(0L), down.pointers[0].id)
        assertEquals(PointerId(toComposeTouchPointerId(0L)), down.pointers[0].id)
        assertEquals(PointerType.Touch, down.pointers[0].type)
        assertTrue(down.pointers[0].pressed)
        assertEquals(Offset(120f, 240f), down.pointers[0].position)

        val move = tracker.onMove(rawId = 0L, position = Offset(125f, 180f), timeMillis = 1016L)
        assertEquals(PointerEventType.Move, move.eventType)
        assertFalse(move.isFirstDown)
        assertEquals(1, move.pointers.size)
        assertTrue(move.pointers[0].pressed)
        assertEquals(Offset(125f, 180f), move.pointers[0].position)

        val up = tracker.onUp(rawId = 0L, position = Offset(126f, 150f), timeMillis = 1032L)
        assertNotNull(up)
        assertEquals(PointerEventType.Release, up!!.eventType)
        assertTrue(up.isLastUp)
        assertEquals(1, up.pointers.size)
        assertFalse(up.pointers[0].pressed)
        assertEquals(Offset(126f, 150f), up.pointers[0].position)
        assertFalse(tracker.isTouchActive())
        assertEquals(0, tracker.activeCount)
    }

    @Test
    fun `multi touch tracks independent contacts and keeps remaining contact pressed on partial release`() {
        val tracker = TouchPointerTracker()

        val firstDown = tracker.onDown(rawId = 1L, position = Offset(100f, 100f), timeMillis = 100L)
        assertTrue(firstDown.isFirstDown)
        assertEquals(1, firstDown.pointers.size)

        val secondDown = tracker.onDown(rawId = 2L, position = Offset(300f, 100f), timeMillis = 110L)
        assertFalse(secondDown.isFirstDown)
        assertEquals(2, secondDown.pointers.size)
        assertTrue(secondDown.pointers.all { it.pressed })

        val firstUp = tracker.onUp(rawId = 1L, position = Offset(110f, 120f), timeMillis = 130L)
        assertNotNull(firstUp)
        assertFalse(firstUp!!.isLastUp)
        assertEquals(2, firstUp.pointers.size)
        val released = firstUp.pointers.first { it.id == PointerId(toComposeTouchPointerId(1L)) }
        val remaining = firstUp.pointers.first { it.id == PointerId(toComposeTouchPointerId(2L)) }
        assertFalse(released.pressed)
        assertTrue(remaining.pressed)
        assertEquals(1, tracker.activeCount)

        val secondUp = tracker.onUp(rawId = 2L, position = Offset(310f, 140f), timeMillis = 150L)
        assertNotNull(secondUp)
        assertTrue(secondUp!!.isLastUp)
        assertEquals(1, secondUp.pointers.size)
        assertFalse(secondUp.pointers[0].pressed)
        assertEquals(0, tracker.activeCount)
    }

    @Test
    fun `move without prior down recovers gracefully as Press`() {
        val tracker = TouchPointerTracker()
        val recovered = tracker.onMove(rawId = 7L, position = Offset(40f, 50f), timeMillis = 500L)
        assertEquals(PointerEventType.Press, recovered.eventType)
        assertTrue(recovered.isFirstDown)
        assertEquals(1, tracker.activeCount)
    }

    @Test
    fun `cancel clears single active contact and releases one contact in multi touch`() {
        val tracker = TouchPointerTracker()
        tracker.onDown(rawId = 1L, position = Offset(10f, 20f), timeMillis = 10L)
        val singleCancel = tracker.onCancel(rawId = 1L, timeMillis = 20L)
        assertEquals(TouchDispatchAction.Cancel, singleCancel)
        assertEquals(0, tracker.activeCount)

        tracker.onDown(rawId = 1L, position = Offset(10f, 20f), timeMillis = 30L)
        tracker.onDown(rawId = 2L, position = Offset(50f, 60f), timeMillis = 35L)
        val partialCancel = tracker.onCancel(rawId = 1L, timeMillis = 40L)
        assertTrue(partialCancel is TouchDispatchAction.PointerEvent)
        val releaseEvent = partialCancel as TouchDispatchAction.PointerEvent
        assertEquals(PointerEventType.Release, releaseEvent.eventType)
        assertEquals(1, tracker.activeCount)
    }

    @Test
    fun `synthetic mouse suppression guards active touch and brief post release window near contact`() {
        val tracker = TouchPointerTracker()
        assertFalse(tracker.shouldSuppressSyntheticMouse(nowMillis = 100L, xPx = 100f, yPx = 100f))

        tracker.onDown(rawId = 1L, position = Offset(200f, 300f), timeMillis = 100L)
        assertTrue(tracker.shouldSuppressSyntheticMouse(nowMillis = 105L, xPx = 0f, yPx = 0f))

        tracker.onUp(rawId = 1L, position = Offset(200f, 300f), timeMillis = 200L)
        assertTrue(tracker.shouldSuppressSyntheticMouse(nowMillis = 250L, xPx = 210f, yPx = 295f))
        assertFalse(tracker.shouldSuppressSyntheticMouse(nowMillis = 250L, xPx = 500f, yPx = 500f))
        assertFalse(tracker.shouldSuppressSyntheticMouse(nowMillis = 400L, xPx = 200f, yPx = 300f))
    }

    @Test
    fun `computeSceneOffsetPx maps native client pixels accurately across HiDPI and virtualized DPI`() {
        // 150% Per-Monitor DPI aware: clientWidth == componentWidth * 1.5
        val perMonitor = computeSceneOffsetPx(
            clientX = 300f,
            clientY = 450f,
            clientWidth = 1500,
            clientHeight = 900,
            componentWidth = 1000,
            componentHeight = 600,
            density = 1.5f,
        )
        assertEquals(300f, perMonitor.x, 0.01f)
        assertEquals(450f, perMonitor.y, 0.01f)

        // DPI virtualized: clientWidth == componentWidth (logical), scaled up to physical scene px
        val virtualized = computeSceneOffsetPx(
            clientX = 200f,
            clientY = 300f,
            clientWidth = 1000,
            clientHeight = 600,
            componentWidth = 1000,
            componentHeight = 600,
            density = 1.5f,
        )
        assertEquals(300f, virtualized.x, 0.01f)
        assertEquals(450f, virtualized.y, 0.01f)

        // Container offset + non-zero scene origin
        val offsetted = computeSceneOffsetPx(
            clientX = 100f,
            clientY = 80f,
            clientWidth = 800,
            clientHeight = 600,
            componentWidth = 800,
            componentHeight = 600,
            density = 2f,
            canvasOffsetInContainerX = 10,
            canvasOffsetInContainerY = 5,
            sceneOriginX = 40f,
            sceneOriginY = 20f,
        )
        assertEquals(180f, offsetted.x, 0.01f)
        assertEquals(150f, offsetted.y, 0.01f)
    }

    @Test
    fun `win32 pointer helpers decode coordinates and classify touch messages accurately`() {
        assertEquals(0x1234, extractWin32PointerId(0xABCD_1234L))

        // Negative screen coordinates on secondary monitor left/above primary display
        val lParam = ((-120 and 0xFFFF) or ((-45 and 0xFFFF) shl 16)).toLong()
        assertEquals(-120, extractSignedLowWord(lParam))
        assertEquals(-45, extractSignedHighWord(lParam))

        assertEquals(
            Win32TouchAction.DOWN,
            classifyWin32PointerMessage(WM_POINTERDOWN, PT_TOUCH, POINTER_FLAG_INCONTACT, wasTrackedAsTouch = false),
        )
        assertEquals(
            Win32TouchAction.MOVE,
            classifyWin32PointerMessage(WM_POINTERUPDATE, PT_TOUCH, POINTER_FLAG_INCONTACT, wasTrackedAsTouch = true),
        )
        assertEquals(
            Win32TouchAction.SWALLOW_ONLY,
            classifyWin32PointerMessage(WM_POINTERUPDATE, PT_TOUCH, 0, wasTrackedAsTouch = false),
        )
        assertEquals(
            Win32TouchAction.UP,
            classifyWin32PointerMessage(WM_POINTERUP, PT_TOUCH, 0, wasTrackedAsTouch = true),
        )
        assertEquals(
            Win32TouchAction.CANCEL,
            classifyWin32PointerMessage(WM_POINTERUP, PT_TOUCH, POINTER_FLAG_CANCELED, wasTrackedAsTouch = true),
        )
        assertEquals(
            Win32TouchAction.CANCEL,
            classifyWin32PointerMessage(WM_POINTERCAPTURECHANGED, 0, 0, wasTrackedAsTouch = true),
        )
        assertEquals(
            Win32TouchAction.SWALLOW_ONLY,
            classifyWin32PointerMessage(WM_POINTERENTER, PT_TOUCH, 0, wasTrackedAsTouch = false),
        )
        assertNull(
            classifyWin32PointerMessage(WM_POINTERDOWN, pointerType = 4, pointerFlags = POINTER_FLAG_INCONTACT, wasTrackedAsTouch = false),
        )
    }

    @Test
    fun `win32 POINTER_INFO structure matches native Win32 ABI size`() {
        val expectedSize = if (Native.POINTER_SIZE == 8) 96 else 80
        assertEquals(expectedSize, Win32PointerInfo().size())
    }

    @Test
    fun `linux XInput2 helpers build touch mask and classify touch event types`() {
        val mask = buildXiTouchEventMask()
        assertEquals(4, mask.size)
        assertEquals(0, mask[0].toInt())
        assertEquals(0, mask[1].toInt())
        assertEquals(0x1C, mask[2].toInt() and 0xFF)
        assertEquals(0, mask[3].toInt())

        assertEquals(NativeTouchAction.DOWN, classifyXiTouchEventType(XI_TOUCH_BEGIN))
        assertEquals(NativeTouchAction.MOVE, classifyXiTouchEventType(XI_TOUCH_UPDATE))
        assertEquals(NativeTouchAction.UP, classifyXiTouchEventType(XI_TOUCH_END))
        assertNull(classifyXiTouchEventType(6))
    }

    @Test
    fun `touch pointer events injected into ComposeScene scroll LazyColumn verticalScroll and horizontalScroll`() {
        val listState = LazyListState()
        val vScrollState = ScrollState(0)
        val hScrollState = ScrollState(0)
        var clickCount = 0

        val scene = ImageComposeScene(
            width = 400,
            height = 600,
            density = Density(1f),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                ) {
                    items(40) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .clickable { clickCount += 1 },
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .verticalScroll(vScrollState),
                ) {
                    repeat(20) {
                        Box(modifier = Modifier.fillMaxWidth().height(40.dp))
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .horizontalScroll(hScrollState),
                ) {
                    repeat(20) {
                        Box(modifier = Modifier.size(width = 80.dp, height = 200.dp))
                    }
                }
            }
        }
        try {
            scene.render(0L)
            val tracker = TouchPointerTracker()

            fun dispatch(action: TouchDispatchAction.PointerEvent) {
                scene.sendPointerEvent(
                    eventType = action.eventType,
                    pointers = action.pointers,
                    buttons = PointerButtons(0),
                    keyboardModifiers = PointerKeyboardModifiers(0),
                    timeMillis = action.timeMillis,
                    nativeEvent = null,
                    button = null,
                )
                scene.render(action.timeMillis * 1_000_000L)
            }

            // 1. Touch tap on stationary list triggers clickable item cleanly
            dispatch(tracker.onDown(rawId = 1L, position = Offset(100f, 100f), timeMillis = 50L))
            dispatch(tracker.onUp(rawId = 1L, position = Offset(100f, 100f), timeMillis = 90L)!!)
            assertEquals("Touch tap should trigger item click", 1, clickCount)

            // 2. Touch drag upward scrolls LazyColumn without triggering item click
            dispatch(tracker.onDown(rawId = 2L, position = Offset(100f, 160f), timeMillis = 200L))
            dispatch(tracker.onMove(rawId = 2L, position = Offset(100f, 120f), timeMillis = 216L))
            dispatch(tracker.onMove(rawId = 2L, position = Offset(100f, 40f), timeMillis = 232L))
            dispatch(tracker.onUp(rawId = 2L, position = Offset(100f, 40f), timeMillis = 248L)!!)

            assertTrue(
                "Expected LazyColumn to scroll on touch drag, got index=${listState.firstVisibleItemIndex} offset=${listState.firstVisibleItemScrollOffset}",
                listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 20,
            )
            assertEquals("Touch drag scroll should not trigger item click", 1, clickCount)

            // 3. Touch drag scrolls Modifier.verticalScroll container
            dispatch(tracker.onDown(rawId = 3L, position = Offset(100f, 360f), timeMillis = 500L))
            dispatch(tracker.onMove(rawId = 3L, position = Offset(100f, 310f), timeMillis = 516L))
            dispatch(tracker.onMove(rawId = 3L, position = Offset(100f, 240f), timeMillis = 532L))
            dispatch(tracker.onUp(rawId = 3L, position = Offset(100f, 240f), timeMillis = 548L)!!)
            assertTrue("Expected verticalScroll container to scroll, got ${vScrollState.value}", vScrollState.value > 20)

            // 4. Touch drag scrolls Modifier.horizontalScroll container
            dispatch(tracker.onDown(rawId = 4L, position = Offset(320f, 500f), timeMillis = 700L))
            dispatch(tracker.onMove(rawId = 4L, position = Offset(260f, 500f), timeMillis = 716L))
            dispatch(tracker.onMove(rawId = 4L, position = Offset(140f, 500f), timeMillis = 732L))
            dispatch(tracker.onUp(rawId = 4L, position = Offset(140f, 500f), timeMillis = 748L)!!)
            assertTrue("Expected horizontalScroll container to scroll, got ${hScrollState.value}", hScrollState.value > 20)
        } finally {
            scene.close()
        }
    }
}
