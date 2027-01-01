// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.ui.text.style.ResolvedTextDirection
import im.yunluo7.hikaria.ui.components.SelectionRegistrarBridge
import im.yunluo7.hikaria.ui.components.normalizeSelectionOffsetsForDraw
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeSelectionContainerTest {

    @Test
    fun orderedSelectionsRemainUnchanged() {
        val forward = normalizeSelectionOffsetsForDraw(startOffset = 1, endOffset = 6, handlesCrossed = false)
        assertFalse(forward.modified)
        assertEquals(1, forward.startOffset)
        assertEquals(6, forward.endOffset)
        assertFalse(forward.handlesCrossed)

        val backward = normalizeSelectionOffsetsForDraw(startOffset = 6, endOffset = 1, handlesCrossed = true)
        assertFalse(backward.modified)
        assertEquals(6, backward.startOffset)
        assertEquals(1, backward.endOffset)
        assertTrue(backward.handlesCrossed)

        val collapsedA = normalizeSelectionOffsetsForDraw(startOffset = 3, endOffset = 3, handlesCrossed = false)
        assertFalse(collapsedA.modified)

        val collapsedB = normalizeSelectionOffsetsForDraw(startOffset = 3, endOffset = 3, handlesCrossed = true)
        assertFalse(collapsedB.modified)
    }

    @Test
    fun invertedRtlCrossedFlagIsFlippedSoDrawRangeIsNonDecreasing() {
        // Reproduces MultiSelectionLayout RTL boundary bug:
        // start=1, end=6, handlesCrossed=true -> SelectionController.draw would call getPathForRange(6, 1)
        val crossedWithAscendingOffsets = normalizeSelectionOffsetsForDraw(
            startOffset = 1,
            endOffset = 6,
            handlesCrossed = true,
        )
        assertTrue(crossedWithAscendingOffsets.modified)
        assertEquals(1, crossedWithAscendingOffsets.startOffset)
        assertEquals(6, crossedWithAscendingOffsets.endOffset)
        assertFalse(crossedWithAscendingOffsets.handlesCrossed)
        val drawStartA = if (!crossedWithAscendingOffsets.handlesCrossed) {
            crossedWithAscendingOffsets.startOffset
        } else {
            crossedWithAscendingOffsets.endOffset
        }
        val drawEndA = if (!crossedWithAscendingOffsets.handlesCrossed) {
            crossedWithAscendingOffsets.endOffset
        } else {
            crossedWithAscendingOffsets.startOffset
        }
        assertEquals(1, drawStartA)
        assertEquals(6, drawEndA)

        // Reverse drag across RTL boundary:
        // start=6, end=1, handlesCrossed=false -> SelectionController.draw would call getPathForRange(6, 1)
        val uncrossedWithDescendingOffsets = normalizeSelectionOffsetsForDraw(
            startOffset = 6,
            endOffset = 1,
            handlesCrossed = false,
        )
        assertTrue(uncrossedWithDescendingOffsets.modified)
        assertEquals(6, uncrossedWithDescendingOffsets.startOffset)
        assertEquals(1, uncrossedWithDescendingOffsets.endOffset)
        assertTrue(uncrossedWithDescendingOffsets.handlesCrossed)
        val drawStartB = if (!uncrossedWithDescendingOffsets.handlesCrossed) {
            uncrossedWithDescendingOffsets.startOffset
        } else {
            uncrossedWithDescendingOffsets.endOffset
        }
        val drawEndB = if (!uncrossedWithDescendingOffsets.handlesCrossed) {
            uncrossedWithDescendingOffsets.endOffset
        } else {
            uncrossedWithDescendingOffsets.startOffset
        }
        assertEquals(1, drawStartB)
        assertEquals(6, drawEndB)
    }

    @Test
    fun negativeOffsetsAreClampedBeforeOrdering() {
        val negativeStart = normalizeSelectionOffsetsForDraw(startOffset = -2, endOffset = 5, handlesCrossed = true)
        assertTrue(negativeStart.modified)
        assertEquals(0, negativeStart.startOffset)
        assertEquals(5, negativeStart.endOffset)
        assertFalse(negativeStart.handlesCrossed)
    }

    @Test
    fun registrarProxyNormalizesLiveComposeSubselectionsAndCachesCleanly() {
        val bridge = SelectionRegistrarBridge.instance
        assertNotNull("SelectionRegistrarBridge should bind to Compose foundation", bridge)
        val nonNullBridge = bridge!!

        val loader = nonNullBridge.localSelectionRegistrar.javaClass.classLoader
        val registrarImplClass = Class.forName(
            "androidx.compose.foundation.text.selection.SelectionRegistrarImpl",
            true,
            loader,
        )
        val selectionClass = Class.forName(
            "androidx.compose.foundation.text.selection.Selection",
            true,
            loader,
        )
        val anchorClass = Class.forName(
            "androidx.compose.foundation.text.selection.Selection\$AnchorInfo",
            true,
            loader,
        )
        val mutableMapClass = Class.forName(
            "androidx.collection.MutableLongObjectMap",
            true,
            loader,
        )
        val longObjectMapClass = Class.forName(
            "androidx.collection.LongObjectMap",
            true,
            loader,
        )

        val anchorCtor = anchorClass.getConstructor(
            ResolvedTextDirection::class.java,
            Int::class.javaPrimitiveType,
            Long::class.javaPrimitiveType,
        )
        val selectionCtor = selectionClass.getConstructor(
            anchorClass,
            anchorClass,
            Boolean::class.javaPrimitiveType,
        )
        val mutableMapCtor = mutableMapClass.getConstructor(Int::class.javaPrimitiveType)
        val mapSet = mutableMapClass.getMethod("set", Long::class.javaPrimitiveType, Any::class.java)
        val mapGet = longObjectMapClass.getMethod("get", Long::class.javaPrimitiveType)
        val setSubselections = registrarImplClass.getMethod("setSubselections", longObjectMapClass)
        val getSubselections = Class.forName(
            "androidx.compose.foundation.text.selection.SelectionRegistrar",
            true,
            loader,
        ).getMethod("getSubselections")
        val getHandlesCrossed = selectionClass.getMethod("getHandlesCrossed")
        val getStart = selectionClass.getMethod("getStart")
        val getEnd = selectionClass.getMethod("getEnd")
        val getOffset = anchorClass.getMethod("getOffset")

        val registrarImpl = registrarImplClass.getConstructor().newInstance()
        val wrapped = nonNullBridge.wrapRegistrar(registrarImpl)
        assertSame(wrapped, nonNullBridge.wrapRegistrar(wrapped))
        assertEquals(registrarImpl.hashCode(), wrapped.hashCode())
        assertTrue(wrapped == registrarImpl)

        // 1. Valid subselection takes zero-copy fast path
        val validSelection = selectionCtor.newInstance(
            anchorCtor.newInstance(ResolvedTextDirection.Rtl, 1, 7L),
            anchorCtor.newInstance(ResolvedTextDirection.Rtl, 6, 7L),
            false,
        )
        val validMap = mutableMapCtor.newInstance(1)
        mapSet.invoke(validMap, 7L, validSelection)
        setSubselections.invoke(registrarImpl, validMap)

        val fromValid = getSubselections.invoke(wrapped)
        assertSame("Valid subselections map should be returned directly without copying", validMap, fromValid)

        // 2. Inverted RTL subselection (start=1, end=6, handlesCrossed=true) is normalized to handlesCrossed=false
        val brokenCrossedSelection = selectionCtor.newInstance(
            anchorCtor.newInstance(ResolvedTextDirection.Rtl, 1, 7L),
            anchorCtor.newInstance(ResolvedTextDirection.Rtl, 6, 7L),
            true,
        )
        val brokenMap1 = mutableMapCtor.newInstance(1)
        mapSet.invoke(brokenMap1, 7L, brokenCrossedSelection)
        setSubselections.invoke(registrarImpl, brokenMap1)

        val fixedMap1 = getSubselections.invoke(wrapped)!!
        assertNotSame(brokenMap1, fixedMap1)
        assertSame("Repeated reads of the same raw map should hit cache", fixedMap1, getSubselections.invoke(wrapped))

        val fixedSel1 = mapGet.invoke(fixedMap1, 7L)!!
        assertEquals(1, getOffset.invoke(getStart.invoke(fixedSel1)))
        assertEquals(6, getOffset.invoke(getEnd.invoke(fixedSel1)))
        assertEquals(false, getHandlesCrossed.invoke(fixedSel1))

        // 3. Reverse inverted RTL subselection (start=6, end=1, handlesCrossed=false) is normalized to handlesCrossed=true
        val brokenUncrossedSelection = selectionCtor.newInstance(
            anchorCtor.newInstance(ResolvedTextDirection.Rtl, 6, 7L),
            anchorCtor.newInstance(ResolvedTextDirection.Rtl, 1, 7L),
            false,
        )
        val brokenMap2 = mutableMapCtor.newInstance(1)
        mapSet.invoke(brokenMap2, 7L, brokenUncrossedSelection)
        setSubselections.invoke(registrarImpl, brokenMap2)

        val fixedMap2 = getSubselections.invoke(wrapped)!!
        val fixedSel2 = mapGet.invoke(fixedMap2, 7L)!!
        assertEquals(6, getOffset.invoke(getStart.invoke(fixedSel2)))
        assertEquals(1, getOffset.invoke(getEnd.invoke(fixedSel2)))
        assertEquals(true, getHandlesCrossed.invoke(fixedSel2))
    }
}
