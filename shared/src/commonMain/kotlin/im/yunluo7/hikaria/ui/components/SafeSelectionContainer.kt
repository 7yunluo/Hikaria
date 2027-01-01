// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import java.lang.reflect.Constructor
import java.lang.reflect.InvocationHandler
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Proxy

/**
 * Pure range-consistency decision for Compose `Selection` instances.
 *
 * In Compose 1.12.0, `SingleSelectionLayout.createSubSelections` normalizes `handlesCrossed`
 * when `start.offset` and `end.offset` disagree with `handlesCrossed`, whereas
 * `MultiSelectionLayout.createSubSelections` (`SelectionLayoutKt.createSubSelections`) returns
 * the raw `Selection` untouched whenever `start.selectableId == end.selectableId`.
 *
 * When dragging across the horizontal boundary of an RTL run (such as Arabic or Hebrew text)
 * inside a multi-text `SelectionContainer`, visual slot order (`startSlot` vs `endSlot`) can
 * disagree with logical character order (`start.offset` vs `end.offset`), producing a
 * subselection whose `handlesCrossed` flag causes `SelectionController.draw` to invoke
 * `MultiParagraph.getPathForRange(start, end)` with `start > end` and crash.
 */
public data class NormalizedSelectionOffsets(
    val startOffset: Int,
    val endOffset: Int,
    val handlesCrossed: Boolean,
    val modified: Boolean,
)

public fun normalizeSelectionOffsetsForDraw(
    startOffset: Int,
    endOffset: Int,
    handlesCrossed: Boolean,
): NormalizedSelectionOffsets {
    val safeStart = startOffset.coerceAtLeast(0)
    val safeEnd = endOffset.coerceAtLeast(0)
    val safeCrossed = when {
        !handlesCrossed && safeStart > safeEnd -> true
        handlesCrossed && safeStart < safeEnd -> false
        else -> handlesCrossed
    }
    val modified = safeStart != startOffset || safeEnd != endOffset || safeCrossed != handlesCrossed
    return NormalizedSelectionOffsets(
        startOffset = safeStart,
        endOffset = safeEnd,
        handlesCrossed = safeCrossed,
        modified = modified,
    )
}

/**
 * Drop-in replacement for Compose [SelectionContainer] that normalizes inverted RTL
 * subselections before `SelectionController.draw` calls `MultiParagraph.getPathForRange`.
 */
@Composable
public fun SafeSelectionContainer(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    SelectionContainer(modifier = modifier) {
        ProvideNormalizedSelectionRegistrar(content)
    }
}

/**
 * Stateful overload of [SafeSelectionContainer] matching [SelectionContainer].
 */
@Composable
public fun SafeSelectionContainer(
    state: SelectionState,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    SelectionContainer(
        state = state,
        modifier = modifier,
    ) {
        ProvideNormalizedSelectionRegistrar(content)
    }
}

@Composable
private fun ProvideNormalizedSelectionRegistrar(
    content: @Composable () -> Unit,
) {
    val bridge = SelectionRegistrarBridge.instance
    if (bridge == null) {
        content()
        return
    }
    val rawRegistrar = bridge.localSelectionRegistrar.current
    if (rawRegistrar == null) {
        content()
        return
    }
    val safeRegistrar = remember(rawRegistrar) {
        bridge.wrapRegistrar(rawRegistrar)
    }
    CompositionLocalProvider(bridge.localSelectionRegistrar provides safeRegistrar) {
        content()
    }
}

internal class SelectionRegistrarBridge private constructor(
    val localSelectionRegistrar: ProvidableCompositionLocal<Any?>,
    private val registrarInterface: Class<*>,
    private val selectionGetStart: Method,
    private val selectionGetEnd: Method,
    private val selectionGetHandlesCrossed: Method,
    private val selectionCopy: Method,
    private val anchorGetDirection: Method,
    private val anchorGetOffset: Method,
    private val anchorGetSelectableId: Method,
    private val anchorCopy: Method,
    private val longObjectMapIsEmpty: Method,
    private val longObjectMapGetSize: Method,
    private val longObjectMapForEach: Method,
    private val mutableLongObjectMapCtor: Constructor<*>,
    private val mutableLongObjectMapSet: Method,
) {
    fun wrapRegistrar(delegate: Any): Any {
        if (!registrarInterface.isInstance(delegate)) return delegate
        if (Proxy.isProxyClass(delegate.javaClass) &&
            Proxy.getInvocationHandler(delegate) is NormalizingRegistrarHandler
        ) {
            return delegate
        }
        return Proxy.newProxyInstance(
            registrarInterface.classLoader,
            arrayOf(registrarInterface),
            NormalizingRegistrarHandler(delegate, this),
        )
    }

    internal fun normalizeSelectionIfNeeded(selection: Any): Any {
        val startAnchor = selectionGetStart.invoke(selection) ?: return selection
        val endAnchor = selectionGetEnd.invoke(selection) ?: return selection
        val startOffset = anchorGetOffset.invoke(startAnchor) as Int
        val endOffset = anchorGetOffset.invoke(endAnchor) as Int
        val handlesCrossed = selectionGetHandlesCrossed.invoke(selection) as Boolean

        val normalized = normalizeSelectionOffsetsForDraw(
            startOffset = startOffset,
            endOffset = endOffset,
            handlesCrossed = handlesCrossed,
        )
        if (!normalized.modified) return selection

        val newStart = if (normalized.startOffset != startOffset) {
            anchorCopy.invoke(
                startAnchor,
                anchorGetDirection.invoke(startAnchor),
                normalized.startOffset,
                anchorGetSelectableId.invoke(startAnchor),
            )
        } else {
            startAnchor
        }
        val newEnd = if (normalized.endOffset != endOffset) {
            anchorCopy.invoke(
                endAnchor,
                anchorGetDirection.invoke(endAnchor),
                normalized.endOffset,
                anchorGetSelectableId.invoke(endAnchor),
            )
        } else {
            endAnchor
        }
        return selectionCopy.invoke(selection, newStart, newEnd, normalized.handlesCrossed) ?: selection
    }

    private fun needsNormalization(selection: Any): Boolean {
        val startAnchor = selectionGetStart.invoke(selection) ?: return false
        val endAnchor = selectionGetEnd.invoke(selection) ?: return false
        val startOffset = anchorGetOffset.invoke(startAnchor) as Int
        val endOffset = anchorGetOffset.invoke(endAnchor) as Int
        val handlesCrossed = selectionGetHandlesCrossed.invoke(selection) as Boolean
        return normalizeSelectionOffsetsForDraw(
            startOffset = startOffset,
            endOffset = endOffset,
            handlesCrossed = handlesCrossed,
        ).modified
    }

    internal fun normalizeSubselectionsMap(rawMap: Any): Any {
        if (longObjectMapIsEmpty.invoke(rawMap) as Boolean) {
            return rawMap
        }
        var anyModified = false
        val inspectFn: Function2<Long, Any?, Unit> = { _, value ->
            if (!anyModified && value != null && needsNormalization(value)) {
                anyModified = true
            }
        }
        longObjectMapForEach.invoke(rawMap, inspectFn)
        if (!anyModified) {
            return rawMap
        }

        val size = (longObjectMapGetSize.invoke(rawMap) as Int).coerceAtLeast(1)
        val normalizedMap = mutableLongObjectMapCtor.newInstance(size)
        val copyFn: Function2<Long, Any?, Unit> = { key, value ->
            val safeValue = if (value != null) normalizeSelectionIfNeeded(value) else null
            mutableLongObjectMapSet.invoke(normalizedMap, key, safeValue)
        }
        longObjectMapForEach.invoke(rawMap, copyFn)
        return normalizedMap
    }

    private class NormalizingRegistrarHandler(
        private val delegate: Any,
        private val bridge: SelectionRegistrarBridge,
    ) : InvocationHandler {
        @Volatile
        private var cachedRawMap: Any? = null

        @Volatile
        private var cachedNormalizedMap: Any? = null

        override fun invoke(proxy: Any, method: Method, args: Array<out Any?>?): Any? {
            if (method.declaringClass == Any::class.java) {
                return when (method.name) {
                    "equals" -> {
                        val other = args?.getOrNull(0)
                        other === proxy || other === delegate || delegate == other
                    }
                    "hashCode" -> delegate.hashCode()
                    "toString" -> delegate.toString()
                    else -> invokeDelegate(method, args)
                }
            }
            if (method.name == "getSubselections" && (args == null || args.isEmpty())) {
                val raw = invokeDelegate(method, args) ?: return null
                if (raw === cachedRawMap) {
                    return cachedNormalizedMap ?: raw
                }
                val normalized = runCatching { bridge.normalizeSubselectionsMap(raw) }.getOrDefault(raw)
                cachedRawMap = raw
                cachedNormalizedMap = normalized
                return normalized
            }
            return invokeDelegate(method, args)
        }

        private fun invokeDelegate(method: Method, args: Array<out Any?>?): Any? {
            return try {
                if (args == null || args.isEmpty()) {
                    method.invoke(delegate)
                } else {
                    method.invoke(delegate, *args)
                }
            } catch (e: InvocationTargetException) {
                throw e.targetException
            }
        }
    }

    companion object {
        val instance: SelectionRegistrarBridge? by lazy {
            runCatching { create() }.getOrNull()
        }

        @Suppress("UNCHECKED_CAST")
        private fun create(): SelectionRegistrarBridge {
            val loader = SelectionState::class.java.classLoader
            val registrarKtClass = Class.forName(
                "androidx.compose.foundation.text.selection.SelectionRegistrarKt",
                false,
                loader,
            )
            val getLocalMethod = registrarKtClass.getMethod("getLocalSelectionRegistrar")
            val local = getLocalMethod.invoke(null) as ProvidableCompositionLocal<Any?>

            val registrarInterface = Class.forName(
                "androidx.compose.foundation.text.selection.SelectionRegistrar",
                false,
                loader,
            )
            val selectionClass = Class.forName(
                "androidx.compose.foundation.text.selection.Selection",
                false,
                loader,
            )
            val anchorClass = Class.forName(
                "androidx.compose.foundation.text.selection.Selection\$AnchorInfo",
                false,
                loader,
            )
            val directionClass = Class.forName(
                "androidx.compose.ui.text.style.ResolvedTextDirection",
                false,
                loader,
            )
            val longObjectMapClass = Class.forName(
                "androidx.collection.LongObjectMap",
                false,
                loader,
            )
            val mutableLongObjectMapClass = Class.forName(
                "androidx.collection.MutableLongObjectMap",
                false,
                loader,
            )

            return SelectionRegistrarBridge(
                localSelectionRegistrar = local,
                registrarInterface = registrarInterface,
                selectionGetStart = selectionClass.getMethod("getStart"),
                selectionGetEnd = selectionClass.getMethod("getEnd"),
                selectionGetHandlesCrossed = selectionClass.getMethod("getHandlesCrossed"),
                selectionCopy = selectionClass.getMethod(
                    "copy",
                    anchorClass,
                    anchorClass,
                    Boolean::class.javaPrimitiveType,
                ),
                anchorGetDirection = anchorClass.getMethod("getDirection"),
                anchorGetOffset = anchorClass.getMethod("getOffset"),
                anchorGetSelectableId = anchorClass.getMethod("getSelectableId"),
                anchorCopy = anchorClass.getMethod(
                    "copy",
                    directionClass,
                    Int::class.javaPrimitiveType,
                    Long::class.javaPrimitiveType,
                ),
                longObjectMapIsEmpty = longObjectMapClass.getMethod("isEmpty"),
                longObjectMapGetSize = longObjectMapClass.getMethod("getSize"),
                longObjectMapForEach = longObjectMapClass.getMethod("forEach", Function2::class.java),
                mutableLongObjectMapCtor = mutableLongObjectMapClass.getConstructor(Int::class.javaPrimitiveType),
                mutableLongObjectMapSet = mutableLongObjectMapClass.getMethod(
                    "set",
                    Long::class.javaPrimitiveType,
                    Any::class.java,
                ),
            )
        }
    }
}
