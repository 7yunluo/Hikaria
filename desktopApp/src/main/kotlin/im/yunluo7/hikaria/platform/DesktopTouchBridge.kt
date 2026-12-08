// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

@file:OptIn(InternalComposeUiApi::class)

package im.yunluo7.hikaria.platform

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.scene.ComposeScene
import androidx.compose.ui.scene.ComposeScenePointer
import org.jetbrains.skiko.SkiaLayer
import java.awt.Component
import java.awt.Container
import java.awt.Point
import java.awt.event.MouseEvent
import java.awt.event.MouseWheelEvent
import java.lang.reflect.Field
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import javax.swing.JComponent
import javax.swing.SwingUtilities
import kotlin.math.hypot
import kotlin.math.roundToInt

internal const val TOUCH_POINTER_ID_BASE: Long = 1L shl 32
internal const val DEFAULT_SYNTHETIC_MOUSE_SUPPRESS_MS: Long = 120L
internal const val DEFAULT_SYNTHETIC_MOUSE_RADIUS_PX: Float = 96f

internal fun toComposeTouchPointerId(rawPointerId: Long): Long =
    TOUCH_POINTER_ID_BASE + (rawPointerId and 0xFFFF_FFFFL)

internal fun computeSceneOffsetPx(
    clientX: Float,
    clientY: Float,
    clientWidth: Int,
    clientHeight: Int,
    componentWidth: Int,
    componentHeight: Int,
    density: Float,
    canvasOffsetInContainerX: Int = 0,
    canvasOffsetInContainerY: Int = 0,
    sceneOriginX: Float = 0f,
    sceneOriginY: Float = 0f,
): Offset {
    val safeDensity = if (density.isFinite() && density > 0f) density else 1f
    val scaleX = if (clientWidth > 0 && componentWidth > 0) {
        (componentWidth * safeDensity) / clientWidth.toFloat()
    } else {
        1f
    }
    val scaleY = if (clientHeight > 0 && componentHeight > 0) {
        (componentHeight * safeDensity) / clientHeight.toFloat()
    } else {
        1f
    }
    val xPx = clientX * scaleX + canvasOffsetInContainerX * safeDensity - sceneOriginX
    val yPx = clientY * scaleY + canvasOffsetInContainerY * safeDensity - sceneOriginY
    return Offset(xPx, yPx)
}

internal data class TrackedTouchPoint(
    val rawId: Long,
    val composeId: Long,
    val position: Offset,
    val pressure: Float,
    val pointerType: PointerType,
)

internal sealed interface TouchDispatchAction {
    @OptIn(InternalComposeUiApi::class)
    data class PointerEvent(
        val eventType: PointerEventType,
        val pointers: List<ComposeScenePointer>,
        val timeMillis: Long,
        val primaryPosition: Offset,
        val isFirstDown: Boolean = false,
        val isLastUp: Boolean = false,
    ) : TouchDispatchAction

    data object Cancel : TouchDispatchAction
}

/**
 * 跨平台多点触控状态机：
 * 将平台原生触控点（Win32 WM_POINTER / Linux XInput2）转换为 ComposeScene 可直接消费的
 * [PointerType.Touch] / [PointerType.Stylus] 多点指针事件序列。
 */
internal class TouchPointerTracker {
    private val activePointers = LinkedHashMap<Long, TrackedTouchPoint>()
    private var lastTouchEndMillis: Long = 0L
    private var lastTouchPosition: Offset? = null

    val activeCount: Int
        get() = activePointers.size

    fun isTouchActive(): Boolean = activePointers.isNotEmpty()

    @OptIn(InternalComposeUiApi::class)
    fun onDown(
        rawId: Long,
        position: Offset,
        timeMillis: Long,
        pressure: Float = 1f,
        pointerType: PointerType = PointerType.Touch,
    ): TouchDispatchAction.PointerEvent {
        val wasEmpty = activePointers.isEmpty()
        val point = TrackedTouchPoint(
            rawId = rawId,
            composeId = toComposeTouchPointerId(rawId),
            position = position,
            pressure = pressure.coerceIn(0f, 1f),
            pointerType = pointerType,
        )
        activePointers[rawId] = point
        lastTouchPosition = position
        return TouchDispatchAction.PointerEvent(
            eventType = PointerEventType.Press,
            pointers = snapshotActivePointers(),
            timeMillis = timeMillis,
            primaryPosition = position,
            isFirstDown = wasEmpty,
        )
    }

    @OptIn(InternalComposeUiApi::class)
    fun onMove(
        rawId: Long,
        position: Offset,
        timeMillis: Long,
        pressure: Float = 1f,
        pointerType: PointerType = PointerType.Touch,
    ): TouchDispatchAction.PointerEvent {
        val existing = activePointers[rawId]
        if (existing == null) {
            return onDown(
                rawId = rawId,
                position = position,
                timeMillis = timeMillis,
                pressure = pressure,
                pointerType = pointerType,
            )
        }
        val updated = existing.copy(
            position = position,
            pressure = pressure.coerceIn(0f, 1f),
            pointerType = pointerType,
        )
        activePointers[rawId] = updated
        lastTouchPosition = position
        return TouchDispatchAction.PointerEvent(
            eventType = PointerEventType.Move,
            pointers = snapshotActivePointers(),
            timeMillis = timeMillis,
            primaryPosition = position,
        )
    }

    @OptIn(InternalComposeUiApi::class)
    fun onUp(
        rawId: Long,
        position: Offset,
        timeMillis: Long,
        pressure: Float = 0f,
        pointerType: PointerType = PointerType.Touch,
    ): TouchDispatchAction.PointerEvent? {
        val existing = activePointers[rawId] ?: return null
        val releasedPoint = existing.copy(
            position = position,
            pressure = pressure.coerceIn(0f, 1f),
            pointerType = pointerType,
        )
        val snapshot = ArrayList<ComposeScenePointer>(activePointers.size)
        for ((id, point) in activePointers) {
            if (id == rawId) {
                snapshot.add(releasedPoint.toScenePointer(pressed = false))
            } else {
                snapshot.add(point.toScenePointer(pressed = true))
            }
        }
        activePointers.remove(rawId)
        lastTouchPosition = position
        if (activePointers.isEmpty()) {
            lastTouchEndMillis = timeMillis
        }
        return TouchDispatchAction.PointerEvent(
            eventType = PointerEventType.Release,
            pointers = snapshot,
            timeMillis = timeMillis,
            primaryPosition = position,
            isLastUp = activePointers.isEmpty(),
        )
    }

    @OptIn(InternalComposeUiApi::class)
    fun onCancel(
        rawId: Long? = null,
        timeMillis: Long = 0L,
    ): TouchDispatchAction? {
        if (activePointers.isEmpty()) return null
        if (rawId == null || activePointers.size <= 1) {
            activePointers.clear()
            if (timeMillis > 0L) {
                lastTouchEndMillis = timeMillis
            }
            return TouchDispatchAction.Cancel
        }
        val removed = activePointers[rawId] ?: return null
        return onUp(
            rawId = rawId,
            position = removed.position,
            timeMillis = timeMillis,
            pressure = 0f,
            pointerType = removed.pointerType,
        )
    }

    fun shouldSuppressSyntheticMouse(
        nowMillis: Long,
        xPx: Float,
        yPx: Float,
        suppressWindowMs: Long = DEFAULT_SYNTHETIC_MOUSE_SUPPRESS_MS,
        radiusPx: Float = DEFAULT_SYNTHETIC_MOUSE_RADIUS_PX,
    ): Boolean {
        if (activePointers.isNotEmpty()) return true
        if (lastTouchEndMillis <= 0L) return false
        val elapsed = nowMillis - lastTouchEndMillis
        if (elapsed !in 0L..suppressWindowMs) return false
        val lastPos = lastTouchPosition ?: return true
        return hypot((xPx - lastPos.x).toDouble(), (yPx - lastPos.y).toDouble()) <= radiusPx.toDouble()
    }

    fun reset() {
        activePointers.clear()
        lastTouchEndMillis = 0L
        lastTouchPosition = null
    }

    @OptIn(InternalComposeUiApi::class)
    private fun snapshotActivePointers(): List<ComposeScenePointer> =
        activePointers.values.map { it.toScenePointer(pressed = true) }

    @OptIn(InternalComposeUiApi::class)
    private fun TrackedTouchPoint.toScenePointer(pressed: Boolean): ComposeScenePointer =
        ComposeScenePointer(
            id = PointerId(composeId),
            position = position,
            pressed = pressed,
            type = pointerType,
            pressure = if (pressed) pressure else 0f,
        )
}

internal enum class NativeTouchAction {
    DOWN,
    MOVE,
    UP,
    CANCEL,
}

internal data class NativeTouchSample(
    val pointerId: Long,
    val action: NativeTouchAction,
    val clientX: Float,
    val clientY: Float,
    val clientWidth: Int,
    val clientHeight: Int,
    val timeMillis: Long,
    val pressure: Float = 1f,
    val pointerType: PointerType = PointerType.Touch,
)

/**
 * 将单个 [SkiaLayer] 与其底层 `ComposeSceneMediator` / [ComposeScene] 绑定，
 * 负责在 EDT 上把原生触控采样以真正的 [PointerType.Touch] 投递进 Compose 场景树。
 */
internal class SkiaLayerTouchTarget(
    val layer: SkiaLayer,
) {
    private val tracker = TouchPointerTracker()
    private var outsidePopupConsumed = false
    private var originalEventListener: Any? = null
    private var originalOnMouseEventMethod: Method? = null
    private var suppressorInstalled = false

    fun dispatchOnEdt(sample: NativeTouchSample) {
        if (SwingUtilities.isEventDispatchThread()) {
            dispatchInternal(sample)
        } else {
            SwingUtilities.invokeLater { dispatchInternal(sample) }
        }
    }

    fun installSyntheticMouseSuppressor() {
        if (suppressorInstalled) return
        val mediator = resolveMediator(layer) ?: return
        val field = findField(mediator.javaClass, "eventListener") ?: return
        runCatching {
            field.isAccessible = true
            val current = field.get(mediator) ?: return@runCatching
            val listenerInterface = field.type
            if (!listenerInterface.isInterface) return@runCatching
            if (Proxy.isProxyClass(current.javaClass)) {
                val handler = Proxy.getInvocationHandler(current)
                if (handler is TouchSuppressingInvocationHandler) {
                    originalEventListener = handler.delegate
                    originalOnMouseEventMethod = resolveOnMouseEventMethod(listenerInterface)
                    suppressorInstalled = true
                    return@runCatching
                }
            }
            val onMouseEventMethod = resolveOnMouseEventMethod(listenerInterface) ?: return@runCatching
            originalEventListener = current
            originalOnMouseEventMethod = onMouseEventMethod
            val proxy = Proxy.newProxyInstance(
                listenerInterface.classLoader,
                arrayOf(listenerInterface),
                TouchSuppressingInvocationHandler(
                    delegate = current,
                    shouldSuppressMouse = { event ->
                        val density = resolveDensity(layer)
                        val xPx = event.x * density
                        val yPx = event.y * density
                        tracker.shouldSuppressSyntheticMouse(
                            nowMillis = event.getWhen().takeIf { it > 0L } ?: System.currentTimeMillis(),
                            xPx = xPx,
                            yPx = yPx,
                        )
                    },
                ),
            )
            field.set(mediator, proxy)
            suppressorInstalled = true
        }
    }

    fun reset() {
        tracker.reset()
        outsidePopupConsumed = false
    }

    @OptIn(InternalComposeUiApi::class)
    private fun dispatchInternal(sample: NativeTouchSample) {
        if (!layer.isDisplayable || !layer.isShowing) {
            tracker.reset()
            outsidePopupConsumed = false
            return
        }
        val mediator = resolveMediator(layer) ?: return
        if (isMediatorDisposed(mediator)) {
            tracker.reset()
            outsidePopupConsumed = false
            return
        }
        val scene = resolveScene(mediator) ?: return
        val canvas = layer.canvas
        val container = resolveContainer(mediator)
        val density = resolveDensity(layer)
        val canvasOffset = if (container != null) {
            runCatching { SwingUtilities.convertPoint(canvas, Point(0, 0), container) }.getOrNull() ?: Point(0, 0)
        } else {
            Point(0, 0)
        }
        val sceneOrigin = resolveSceneBounds(mediator)?.topLeft ?: Offset.Zero
        val scenePosition = computeSceneOffsetPx(
            clientX = sample.clientX,
            clientY = sample.clientY,
            clientWidth = sample.clientWidth,
            clientHeight = sample.clientHeight,
            componentWidth = canvas.width.takeIf { it > 0 } ?: layer.width,
            componentHeight = canvas.height.takeIf { it > 0 } ?: layer.height,
            density = density,
            canvasOffsetInContainerX = canvasOffset.x,
            canvasOffsetInContainerY = canvasOffset.y,
            sceneOriginX = sceneOrigin.x,
            sceneOriginY = sceneOrigin.y,
        )

        val action: TouchDispatchAction? = when (sample.action) {
            NativeTouchAction.DOWN -> tracker.onDown(
                rawId = sample.pointerId,
                position = scenePosition,
                timeMillis = sample.timeMillis,
                pressure = sample.pressure,
                pointerType = sample.pointerType,
            )

            NativeTouchAction.MOVE -> tracker.onMove(
                rawId = sample.pointerId,
                position = scenePosition,
                timeMillis = sample.timeMillis,
                pressure = sample.pressure,
                pointerType = sample.pointerType,
            )

            NativeTouchAction.UP -> tracker.onUp(
                rawId = sample.pointerId,
                position = scenePosition,
                timeMillis = sample.timeMillis,
                pressure = 0f,
                pointerType = sample.pointerType,
            )

            NativeTouchAction.CANCEL -> tracker.onCancel(
                rawId = sample.pointerId,
                timeMillis = sample.timeMillis,
            )
        }

        when (action) {
            null -> Unit
            is TouchDispatchAction.Cancel -> {
                outsidePopupConsumed = false
                runCatching { scene.cancelPointerInput() }
            }

            is TouchDispatchAction.PointerEvent -> {
                if (action.isFirstDown) {
                    outsidePopupConsumed = false
                    val synthetic = buildSyntheticAwtMouseEvent(
                        component = canvas,
                        id = MouseEvent.MOUSE_PRESSED,
                        timeMillis = action.timeMillis,
                        scenePosition = action.primaryPosition,
                        density = density,
                        canvasOffset = canvasOffset,
                        sceneOrigin = sceneOrigin,
                    )
                    if (invokeFilterOnMouseEvent(mediator, synthetic)) {
                        outsidePopupConsumed = true
                        return
                    }
                    if (canvas.isFocusable && !canvas.isFocusOwner) {
                        runCatching { canvas.requestFocusInWindow() }
                    }
                } else if (outsidePopupConsumed) {
                    if (action.isLastUp) {
                        val synthetic = buildSyntheticAwtMouseEvent(
                            component = canvas,
                            id = MouseEvent.MOUSE_RELEASED,
                            timeMillis = action.timeMillis,
                            scenePosition = action.primaryPosition,
                            density = density,
                            canvasOffset = canvasOffset,
                            sceneOrigin = sceneOrigin,
                        )
                        invokeFilterOnMouseEvent(mediator, synthetic)
                        outsidePopupConsumed = false
                    }
                    return
                }

                runCatching {
                    scene.sendPointerEvent(
                        eventType = action.eventType,
                        pointers = action.pointers,
                        buttons = PointerButtons(0),
                        keyboardModifiers = PointerKeyboardModifiers(0),
                        timeMillis = action.timeMillis,
                        nativeEvent = null,
                        button = null,
                    )
                }
            }
        }
    }

    private fun buildSyntheticAwtMouseEvent(
        component: Component,
        id: Int,
        timeMillis: Long,
        scenePosition: Offset,
        density: Float,
        canvasOffset: Point,
        sceneOrigin: Offset,
    ): MouseEvent {
        val safeDensity = if (density.isFinite() && density > 0f) density else 1f
        val awtX = ((scenePosition.x + sceneOrigin.x) / safeDensity - canvasOffset.x).roundToInt()
        val awtY = ((scenePosition.y + sceneOrigin.y) / safeDensity - canvasOffset.y).roundToInt()
        val modifiers = if (id == MouseEvent.MOUSE_PRESSED) MouseEvent.BUTTON1_DOWN_MASK else 0
        return MouseEvent(
            component,
            id,
            timeMillis,
            modifiers,
            awtX,
            awtY,
            1,
            false,
            MouseEvent.BUTTON1,
        )
    }

    private fun invokeFilterOnMouseEvent(mediator: Any, event: MouseEvent): Boolean {
        val (listener, method) = resolveFilterEventListener(mediator) ?: return false
        return runCatching {
            method.invoke(listener, event) as? Boolean ?: false
        }.getOrDefault(false)
    }

    private fun resolveFilterEventListener(mediator: Any): Pair<Any, Method>? {
        val cachedListener = originalEventListener
        val cachedMethod = originalOnMouseEventMethod
        if (cachedListener != null && cachedMethod != null) {
            return cachedListener to cachedMethod
        }
        val field = findField(mediator.javaClass, "eventListener") ?: return null
        return runCatching {
            field.isAccessible = true
            val raw = field.get(mediator) ?: return@runCatching null
            val target = if (Proxy.isProxyClass(raw.javaClass)) {
                (Proxy.getInvocationHandler(raw) as? TouchSuppressingInvocationHandler)?.delegate ?: raw
            } else {
                raw
            }
            val method = resolveOnMouseEventMethod(field.type) ?: resolveOnMouseEventMethod(target.javaClass)
                ?: return@runCatching null
            originalEventListener = target
            originalOnMouseEventMethod = method
            target to method
        }.getOrNull()
    }

    private fun resolveOnMouseEventMethod(type: Class<*>): Method? = runCatching {
        type.getMethod("onMouseEvent", MouseEvent::class.java).apply { isAccessible = true }
    }.getOrNull()

    private class TouchSuppressingInvocationHandler(
        val delegate: Any,
        private val shouldSuppressMouse: (MouseEvent) -> Boolean,
    ) : InvocationHandler {
        override fun invoke(proxy: Any, method: Method, args: Array<out Any?>?): Any? {
            if (method.name == "onMouseEvent" && args != null && args.size == 1) {
                val event = args[0] as? MouseEvent
                if (event != null && event !is MouseWheelEvent && shouldSuppressMouse(event)) {
                    return true
                }
            }
            return if (args == null) {
                method.invoke(delegate)
            } else {
                method.invoke(delegate, *args)
            }
        }
    }

    companion object {
        private const val COMPOSE_SCENE_MEDIATOR_CLASS = "androidx.compose.ui.scene.ComposeSceneMediator"

        internal fun resolveMediator(layer: SkiaLayer): Any? {
            var current: Any? = layer.renderDelegate
            var depth = 0
            while (current != null && depth < 8) {
                if (current.javaClass.name == COMPOSE_SCENE_MEDIATOR_CLASS) {
                    return current
                }
                val decoratedField = findField(current.javaClass, "decorated") ?: break
                current = runCatching {
                    decoratedField.isAccessible = true
                    decoratedField.get(current)
                }.getOrNull()
                depth += 1
            }
            return null
        }

        private fun isMediatorDisposed(mediator: Any): Boolean {
            val field = findField(mediator.javaClass, "isDisposed") ?: return false
            return runCatching {
                field.isAccessible = true
                field.getBoolean(mediator)
            }.getOrDefault(false)
        }

        private fun resolveScene(mediator: Any): ComposeScene? {
            val getter: Method? = runCatching {
                mediator.javaClass.getDeclaredMethod("getScene").apply { isAccessible = true }
            }.getOrNull()
            if (getter != null) {
                return runCatching { getter.invoke(mediator) as? ComposeScene }.getOrNull()
            }
            val delegateField = findField(mediator.javaClass, "scene\$delegate") ?: return null
            return runCatching {
                delegateField.isAccessible = true
                val lazyObj = delegateField.get(mediator) as? Lazy<*>
                lazyObj?.value as? ComposeScene
            }.getOrNull()
        }

        private fun resolveContainer(mediator: Any): JComponent? {
            val field = findField(mediator.javaClass, "container") ?: return null
            return runCatching {
                field.isAccessible = true
                field.get(mediator) as? JComponent
            }.getOrNull()
        }

        private fun resolveSceneBounds(mediator: Any): Rect? {
            val field = findField(mediator.javaClass, "sceneBoundsInPx") ?: return null
            return runCatching {
                field.isAccessible = true
                field.get(mediator) as? Rect
            }.getOrNull()
        }

        private fun resolveDensity(layer: SkiaLayer): Float {
            val contentScale = runCatching { layer.contentScale }.getOrDefault(1f)
            if (contentScale.isFinite() && contentScale > 0f) return contentScale
            val gcScale = runCatching {
                layer.graphicsConfiguration?.defaultTransform?.scaleX?.toFloat()
            }.getOrNull()
            if (gcScale != null && gcScale.isFinite() && gcScale > 0f) return gcScale
            return 1f
        }

        internal fun findField(startClass: Class<*>, name: String): Field? {
            var current: Class<*>? = startClass
            while (current != null && current != Any::class.java) {
                runCatching { current.getDeclaredField(name) }.getOrNull()?.let { return it }
                current = current.superclass
            }
            return null
        }
    }
}

/**
 * 桌面端全局原生触控桥接入口。
 * - Windows：拦截 Win32 `WM_POINTER*` 触控消息并直接注入 ComposeScene（抑制系统鼠标模拟）。
 * - Linux：通过 XInput2 (`XI_TouchBegin/Update/End`) 接收原生触控并抑制核心指针重复模拟。
 */
object DesktopTouchBridge {
    fun install() {
        when {
            WindowsNativeTray.isWindowsOs() -> WindowsTouchBridge.install()
            LinuxSkikoFrameLimiterGuard.isLinuxOs() -> LinuxTouchBridge.install()
        }
    }

    fun attachToWindow(root: Component) {
        when {
            WindowsNativeTray.isWindowsOs() -> WindowsTouchBridge.attachToHierarchy(root)
            LinuxSkikoFrameLimiterGuard.isLinuxOs() -> LinuxTouchBridge.attachToHierarchy(root)
        }
    }

    internal inline fun traverseComponents(root: Component, visitor: (Component) -> Unit) {
        val queue = ArrayDeque<Component>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            visitor(current)
            if (current is Container) {
                val children = runCatching {
                    synchronized(current.treeLock) {
                        current.components.toList()
                    }
                }.getOrDefault(emptyList())
                for (child in children) {
                    queue.add(child)
                }
            }
        }
    }
}
