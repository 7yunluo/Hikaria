// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import org.jetbrains.skiko.SkiaLayer
import java.awt.AWTEvent
import java.awt.Component
import java.awt.Container
import java.awt.Toolkit
import java.awt.event.AWTEventListener
import java.lang.reflect.Field
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities

/**
 * Guards Skiko's FrameLimiter `frameMillis` provider against transient invalid refresh rates
 * (for example, `0.0 Hz` from XWayland/RandR producing `Long.MAX_VALUE` ms).
 */
internal class SafeFrameMillisProvider(
    private val delegate: () -> Long,
    private val minMillis: Long = 1L,
    private val maxMillis: Long = 100L,
    private val defaultMillis: Long = 16L,
) : () -> Long {
    @Volatile
    private var lastValidMillis: Long = defaultMillis

    override fun invoke(): Long {
        val raw = runCatching { delegate() }.getOrElse { return lastValidMillis }
        if (raw in minMillis..maxMillis) {
            lastValidMillis = raw
            return raw
        }
        return lastValidMillis
    }
}

/**
 * Patches Skiko's `LinuxOpenGLRedrawer` `FrameLimiter` on Linux so transient `0.0 Hz`
 * refresh-rate reads cannot wedge `FrameLimiter.preciseDelay` in an endless loop.
 */
object LinuxSkikoFrameLimiterGuard {
    private const val LINUX_OPENGL_REDRAWER_CLASS = "org.jetbrains.skiko.redrawer.LinuxOpenGLRedrawer"
    private const val FRAME_LIMITER_CLASS = "org.jetbrains.skiko.FrameLimiter"
    private const val DEFAULT_FALLBACK_FPS = 60.0

    private val installed = AtomicBoolean(false)
    private val pendingDeferredRescan = AtomicBoolean(false)

    fun isLinuxOs(): Boolean {
        val os = System.getProperty("os.name").orEmpty().lowercase(Locale.US)
        return os.contains("linux") || os.contains("nix")
    }

    fun install() {
        if (!isLinuxOs()) return
        if (!installed.compareAndSet(false, true)) return

        runCatching {
            val mask = AWTEvent.WINDOW_EVENT_MASK or
                AWTEvent.COMPONENT_EVENT_MASK or
                AWTEvent.HIERARCHY_EVENT_MASK
            Toolkit.getDefaultToolkit().addAWTEventListener(
                AWTEventListener { event ->
                    val source = event.source as? Component ?: return@AWTEventListener
                    val root = SwingUtilities.getWindowAncestor(source) ?: source
                    val patched = patchWindowHierarchy(root)
                    if (patched == 0 && hasUnpatchedSkiaLayer(root) && pendingDeferredRescan.compareAndSet(false, true)) {
                        SwingUtilities.invokeLater {
                            try {
                                patchWindowHierarchy(root)
                            } finally {
                                pendingDeferredRescan.set(false)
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

    fun patchSkiaLayer(layer: Any): Boolean {
        if (layer !is SkiaLayer) return false
        val redrawer = resolveRedrawer(layer) ?: return false
        return patchRedrawer(redrawer)
    }

    fun patchRedrawer(redrawer: Any): Boolean {
        if (redrawer.javaClass.name != LINUX_OPENGL_REDRAWER_CLASS) return false

        // Best-effort sanitization if Skiko already captured a non-positive/non-finite frameLimit.
        runCatching {
            val frameLimitField = findField(redrawer.javaClass, "frameLimit")
            if (frameLimitField != null) {
                frameLimitField.isAccessible = true
                val currentLimit = frameLimitField.getDouble(redrawer)
                if (!currentLimit.isFinite() || currentLimit <= 0.0) {
                    frameLimitField.setDouble(redrawer, DEFAULT_FALLBACK_FPS)
                }
            }
        }

        val frameLimiter = runCatching {
            val field = findField(redrawer.javaClass, "frameLimiter") ?: return false
            field.isAccessible = true
            field.get(redrawer)
        }.getOrNull() ?: return false

        return patchFrameLimiter(frameLimiter)
    }

    @Suppress("UNCHECKED_CAST")
    fun patchFrameLimiter(frameLimiter: Any): Boolean {
        if (frameLimiter.javaClass.name != FRAME_LIMITER_CLASS) return false
        return runCatching {
            val field = findField(frameLimiter.javaClass, "frameMillis") ?: return@runCatching false
            field.isAccessible = true
            val current = field.get(frameLimiter) as? (() -> Long) ?: return@runCatching false
            if (current is SafeFrameMillisProvider) return@runCatching false
            field.set(frameLimiter, SafeFrameMillisProvider(current))
            true
        }.getOrDefault(false)
    }

    private fun hasUnpatchedSkiaLayer(root: Component): Boolean {
        var found = false
        traverseComponents(root) { component ->
            if (!found && component is SkiaLayer) {
                val redrawer = resolveRedrawer(component)
                if (redrawer == null || isUnpatchedLinuxRedrawer(redrawer)) {
                    found = true
                }
            }
        }
        return found
    }

    private fun isUnpatchedLinuxRedrawer(redrawer: Any): Boolean {
        if (redrawer.javaClass.name != LINUX_OPENGL_REDRAWER_CLASS) return false
        return runCatching {
            val limiterField = findField(redrawer.javaClass, "frameLimiter") ?: return@runCatching false
            limiterField.isAccessible = true
            val limiter = limiterField.get(redrawer) ?: return@runCatching false
            val millisField = findField(limiter.javaClass, "frameMillis") ?: return@runCatching false
            millisField.isAccessible = true
            millisField.get(limiter) !is SafeFrameMillisProvider
        }.getOrDefault(false)
    }

    private fun resolveRedrawer(layer: SkiaLayer): Any? {
        val fromManager = runCatching {
            val managerField = findField(layer.javaClass, "redrawerManager") ?: return@runCatching null
            managerField.isAccessible = true
            val manager = managerField.get(layer) ?: return@runCatching null
            val redrawerField = findField(manager.javaClass, "redrawer") ?: return@runCatching null
            redrawerField.isAccessible = true
            redrawerField.get(manager)
        }.getOrNull()
        if (fromManager != null) return fromManager

        return runCatching {
            val getter = layer.javaClass.methods.firstOrNull { method ->
                method.name == "getRedrawer\$skiko" && method.parameterCount == 0
            } ?: return@runCatching null
            getter.isAccessible = true
            getter.invoke(layer)
        }.getOrNull()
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

    private fun findField(startClass: Class<*>, name: String): Field? {
        var current: Class<*>? = startClass
        while (current != null && current != Any::class.java) {
            runCatching { current.getDeclaredField(name) }.getOrNull()?.let { return it }
            current = current.superclass
        }
        return null
    }
}
