// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import org.jetbrains.skia.Canvas
import org.jetbrains.skiko.SkiaLayer
import org.jetbrains.skiko.SkikoRenderDelegate
import java.awt.AWTEvent
import java.awt.Component
import java.awt.Container
import java.awt.Toolkit
import java.awt.event.AWTEventListener
import java.awt.event.ContainerEvent
import java.awt.event.HierarchyEvent
import java.awt.event.WindowEvent
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities

/**
 * Normalizes frame timestamps passed into Compose Desktop scenes so mixed clock epochs
 * cannot produce negative `playTimeNanos` inside animations.
 *
 * In Skiko 0.150.1, `WindowsOpenGLRedrawer`, `LinuxOpenGLRedrawer`, and `AngleRedrawer`
 * pass `System.nanoTime()` (OS uptime) from their frame dispatchers, whereas
 * `renderImmediately()` calls `Redrawer.update$default(...)` which uses elapsed time since
 * process startup. Switching between the two causes huge backward jumps (negative
 * `playTimeNanos`), triggering `AnimationVector cannot contain a NaN` in spring specs.
 */
internal class MonotonicFrameTimeClock(
    private val nanoClock: () -> Long = System::nanoTime,
) {
    private var hasAnchor = false
    private var anchorClockNanos = 0L
    private var anchorFrameNanos = 0L
    private var lastFrameNanos = 0L

    @Synchronized
    fun nextFrameNanoTime(incomingNanoTime: Long): Long {
        val now = nanoClock()
        if (!hasAnchor) {
            hasAnchor = true
            anchorClockNanos = now
            val initial = maxOf(incomingNanoTime.coerceAtLeast(0L), now.coerceAtLeast(0L))
            anchorFrameNanos = initial
            lastFrameNanos = initial
            return initial
        }
        val elapsed = (now - anchorClockNanos).coerceAtLeast(0L)
        val candidate = if (Long.MAX_VALUE - anchorFrameNanos < elapsed) {
            Long.MAX_VALUE
        } else {
            anchorFrameNanos + elapsed
        }
        val monotonic = if (candidate >= lastFrameNanos) candidate else lastFrameNanos
        lastFrameNanos = monotonic
        return monotonic
    }
}

internal class MonotonicFrameTimeRenderDelegate(
    private val delegate: SkikoRenderDelegate,
    private val clock: MonotonicFrameTimeClock = MonotonicFrameTimeClock(),
) : SkikoRenderDelegate {
    override fun onRender(canvas: Canvas, width: Int, height: Int, nanoTime: Long) {
        delegate.onRender(canvas, width, height, clock.nextFrameNanoTime(nanoTime))
    }
}

object SkikoMonotonicFrameTimeGuard {
    private val installed = AtomicBoolean(false)
    private val pendingDeferredRescan = AtomicBoolean(false)

    fun install() {
        if (!installed.compareAndSet(false, true)) return

        runCatching {
            val mask = AWTEvent.CONTAINER_EVENT_MASK or
                AWTEvent.WINDOW_EVENT_MASK or
                AWTEvent.HIERARCHY_EVENT_MASK
            Toolkit.getDefaultToolkit().addAWTEventListener(
                AWTEventListener { event ->
                    val target: Component? = when (event) {
                        is ContainerEvent -> if (event.id == ContainerEvent.COMPONENT_ADDED) event.child else null
                        is WindowEvent -> if (event.id == WindowEvent.WINDOW_OPENED) event.window else null
                        is HierarchyEvent -> {
                            val relevantFlags = HierarchyEvent.DISPLAYABILITY_CHANGED.toLong() or
                                HierarchyEvent.PARENT_CHANGED.toLong()
                            if ((event.changeFlags and relevantFlags) != 0L) {
                                val src = event.source as? Component
                                src?.let { SwingUtilities.getWindowAncestor(it) ?: it }
                            } else {
                                null
                            }
                        }
                        else -> null
                    }
                    if (target != null) {
                        val patched = patchWindowHierarchy(target)
                        if (patched == 0 &&
                            hasUnpatchedSkiaLayer(target) &&
                            pendingDeferredRescan.compareAndSet(false, true)
                        ) {
                            SwingUtilities.invokeLater {
                                try {
                                    patchWindowHierarchy(target)
                                } finally {
                                    pendingDeferredRescan.set(false)
                                }
                            }
                        }
                    }
                },
                mask,
            )
        }
    }

    fun patchWindowHierarchy(root: Component): Int {
        var patchedCount = 0
        traverseComponents(root) { component ->
            if (component is SkiaLayer && patchSkiaLayer(component)) {
                patchedCount += 1
            }
        }
        return patchedCount
    }

    fun patchSkiaLayer(
        layer: SkiaLayer,
        nanoClock: () -> Long = System::nanoTime,
    ): Boolean {
        val current = layer.renderDelegate ?: return false
        val wrapped = wrapRenderDelegate(current, nanoClock)
        if (wrapped === current) return false
        layer.renderDelegate = wrapped
        return true
    }

    internal fun wrapRenderDelegate(
        delegate: SkikoRenderDelegate,
        nanoClock: () -> Long = System::nanoTime,
    ): SkikoRenderDelegate {
        if (delegate is MonotonicFrameTimeRenderDelegate) return delegate
        return MonotonicFrameTimeRenderDelegate(delegate, MonotonicFrameTimeClock(nanoClock))
    }

    private fun hasUnpatchedSkiaLayer(root: Component): Boolean {
        var found = false
        traverseComponents(root) { component ->
            if (!found && component is SkiaLayer) {
                val delegate = component.renderDelegate
                if (delegate == null || delegate !is MonotonicFrameTimeRenderDelegate) {
                    found = true
                }
            }
        }
        return found
    }

    private inline fun traverseComponents(root: Component, visitor: (Component) -> Unit) {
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
