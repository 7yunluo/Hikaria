// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import org.jetbrains.skia.Canvas
import org.jetbrains.skia.DirectContext
import org.jetbrains.skia.Graphics
import org.jetbrains.skiko.SkiaLayer
import org.jetbrains.skiko.SkikoRenderDelegate
import java.awt.AWTEvent
import java.awt.Component
import java.awt.Container
import java.awt.Frame
import java.awt.Toolkit
import java.awt.event.AWTEventListener
import java.awt.event.ContainerEvent
import java.awt.event.HierarchyEvent
import java.awt.event.WindowEvent
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap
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
    private val layerRef: WeakReference<SkiaLayer>? = null,
) : SkikoRenderDelegate {
    private val pendingGpuPurge = AtomicBoolean(false)
    @Volatile
    private var pendingPurgeFontCache = false

    fun requestGpuPurge(purgeFontCache: Boolean = false) {
        pendingPurgeFontCache = purgeFontCache
        pendingGpuPurge.set(true)
    }

    fun cancelGpuPurge() {
        pendingGpuPurge.set(false)
        pendingPurgeFontCache = false
    }

    internal fun hasPendingGpuPurgeForTest(): Boolean = pendingGpuPurge.get()

    internal fun pendingPurgeFontCacheForTest(): Boolean = pendingPurgeFontCache

    override fun onRender(canvas: Canvas, width: Int, height: Int, nanoTime: Long) {
        delegate.onRender(canvas, width, height, clock.nextFrameNanoTime(nanoTime))
        if (pendingGpuPurge.compareAndSet(true, false)) {
            val purgeFonts = pendingPurgeFontCache
            pendingPurgeFontCache = false
            val layer = layerRef?.get() ?: return
            // Guard against any late-arriving hibernation purge executing on a frame where the
            // host window has already been restored to a visible, un-iconified state.
            if (SkikoMonotonicFrameTimeGuard.isComponentInVisibleActiveWindow(layer)) {
                return
            }
            SkikoMonotonicFrameTimeGuard.purgeGpuContextOnRenderThread(
                layer = layer,
                purgeFontCache = purgeFonts,
            )
        }
    }
}

object SkikoMonotonicFrameTimeGuard {
    private val installed = AtomicBoolean(false)
    private val pendingDeferredRescan = AtomicBoolean(false)
    private val redrawerGetter: Method? by lazy {
        runCatching {
            SkiaLayer::class.java.getMethod("getRedrawer\$skiko").apply { isAccessible = true }
        }.getOrNull()
    }
    private val contextHandlerFieldCache = ConcurrentHashMap<Class<*>, Field>()
    private val missingContextHandlerClasses = ConcurrentHashMap.newKeySet<Class<*>>()
    private val directContextFieldCache = ConcurrentHashMap<Class<*>, Field>()
    private val missingDirectContextClasses = ConcurrentHashMap.newKeySet<Class<*>>()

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
        val wrapped = wrapRenderDelegate(current, nanoClock, WeakReference(layer))
        if (wrapped === current) return false
        layer.renderDelegate = wrapped
        return true
    }

    internal fun wrapRenderDelegate(
        delegate: SkikoRenderDelegate,
        nanoClock: () -> Long = System::nanoTime,
        layerRef: WeakReference<SkiaLayer>? = null,
    ): SkikoRenderDelegate {
        if (delegate is MonotonicFrameTimeRenderDelegate) return delegate
        return MonotonicFrameTimeRenderDelegate(delegate, MonotonicFrameTimeClock(nanoClock), layerRef)
    }

    /**
     * Requests a safe render-thread Skia GPU [DirectContext] resource-cache purge on every
     * [SkiaLayer] under [root]. Never arms or executes a purge while the host window is visible
     * and un-iconified, eliminating active-use and restore-frame CJK glyph / GPU texture stutters.
     */
    fun requestGpuCachePurge(
        root: Component?,
        renderImmediatelyIfDisplayable: Boolean = false,
        requestRedrawIfDisplayable: Boolean = false,
        purgeFontCache: Boolean = false,
    ): Int {
        if (root == null) return 0
        var requested = 0
        val onEdt = runCatching { SwingUtilities.isEventDispatchThread() }.getOrDefault(false)
        traverseComponents(root) { component ->
            if (component is SkiaLayer) {
                if (isComponentInVisibleActiveWindow(component)) return@traverseComponents
                patchSkiaLayer(component)
                val wrapped = component.renderDelegate as? MonotonicFrameTimeRenderDelegate ?: return@traverseComponents
                wrapped.requestGpuPurge(purgeFontCache = purgeFontCache)
                requested += 1
                if (component.isDisplayable && component.width > 0 && component.height > 0) {
                    if (renderImmediatelyIfDisplayable && onEdt) {
                        runCatching { component.renderImmediately() }
                    } else if (requestRedrawIfDisplayable) {
                        runCatching { component.needRedraw() }
                    }
                }
            }
        }
        return requested
    }

    internal fun isComponentInVisibleActiveWindow(component: Component): Boolean {
        val window = runCatching { SwingUtilities.getWindowAncestor(component) }.getOrNull() ?: return false
        if (!window.isVisible) return false
        if (window is Frame && (window.extendedState and Frame.ICONIFIED) != 0) return false
        return true
    }

    /**
     * Cancels any unconsumed GPU cache purge request on [SkiaLayer]s under [root] so a deferred
     * purge from minimize/idle can never fire immediately after the user restores the window.
     */
    fun cancelGpuCachePurge(root: Component?): Int {
        if (root == null) return 0
        var cancelled = 0
        traverseComponents(root) { component ->
            if (component is SkiaLayer) {
                val wrapped = component.renderDelegate as? MonotonicFrameTimeRenderDelegate ?: return@traverseComponents
                wrapped.cancelGpuPurge()
                cancelled += 1
            }
        }
        return cancelled
    }

    /**
     * MUST only be invoked on Skiko's render thread while the layer's GPU context is current
     * (i.e. inside [MonotonicFrameTimeRenderDelegate.onRender]).
     */
    internal fun purgeGpuContextOnRenderThread(
        layer: SkiaLayer,
        purgeFontCache: Boolean = false,
    ): Boolean {
        val ctx = resolveDirectContext(layer)
        var purgedGpu = false
        if (ctx != null && !ctx.isClosed) {
            runCatching {
                val previousLimit = ctx.resourceCacheLimit
                runCatching { ctx.flush() }
                try {
                    ctx.resourceCacheLimit = 0L
                    purgedGpu = true
                } finally {
                    if (previousLimit > 0L) {
                        runCatching { ctx.resourceCacheLimit = previousLimit }
                    }
                }
            }
        }
        runCatching {
            if (purgeFontCache) {
                Graphics.purgeAllCaches()
            } else {
                Graphics.purgeResourceCache()
            }
        }
        return purgedGpu
    }

    private fun resolveDirectContext(layer: SkiaLayer): DirectContext? = runCatching {
        val redrawer = redrawerGetter?.invoke(layer) ?: return@runCatching null
        val handlerField = resolveFieldCached(
            redrawer.javaClass,
            "contextHandler",
            contextHandlerFieldCache,
            missingContextHandlerClasses,
        ) ?: return@runCatching null
        val contextHandler = handlerField.get(redrawer) ?: return@runCatching null
        val contextField = resolveFieldCached(
            contextHandler.javaClass,
            "context",
            directContextFieldCache,
            missingDirectContextClasses,
        ) ?: return@runCatching null
        contextField.get(contextHandler) as? DirectContext
    }.getOrNull()

    private fun resolveFieldCached(
        clazz: Class<*>,
        fieldName: String,
        foundCache: ConcurrentHashMap<Class<*>, Field>,
        missingCache: MutableSet<Class<*>>,
    ): Field? {
        foundCache[clazz]?.let { return it }
        if (clazz in missingCache) return null
        var cur: Class<*>? = clazz
        while (cur != null && cur != Any::class.java) {
            val found = runCatching {
                cur.getDeclaredField(fieldName).apply { isAccessible = true }
            }.getOrNull()
            if (found != null) {
                foundCache[clazz] = found
                return found
            }
            cur = cur.superclass
        }
        missingCache.add(clazz)
        return null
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
