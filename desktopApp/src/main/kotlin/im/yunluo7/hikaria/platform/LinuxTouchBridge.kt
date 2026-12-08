// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import androidx.compose.ui.input.pointer.PointerType
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLong
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.NativeLongByReference
import org.jetbrains.skiko.SkiaLayer
import java.awt.AWTEvent
import java.awt.Component
import java.awt.Toolkit
import java.awt.event.AWTEventListener
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities

internal const val X11_GENERIC_EVENT = 35
internal const val XI_ALL_MASTER_DEVICES = 1
internal const val XI_TOUCH_BEGIN = 18
internal const val XI_TOUCH_UPDATE = 19
internal const val XI_TOUCH_END = 20
internal const val XI_TOUCH_PENDING_END = 1 shl 16
private const val POLLIN: Short = 0x0001
private const val XEVENT_BUFFER_BYTES = 256

internal fun buildXiTouchEventMask(): ByteArray {
    val mask = ByteArray(4)
    setXiMaskBit(mask, XI_TOUCH_BEGIN)
    setXiMaskBit(mask, XI_TOUCH_UPDATE)
    setXiMaskBit(mask, XI_TOUCH_END)
    return mask
}

private fun setXiMaskBit(mask: ByteArray, eventType: Int) {
    val byteIndex = eventType ushr 3
    if (byteIndex in mask.indices) {
        mask[byteIndex] = (mask[byteIndex].toInt() or (1 shl (eventType and 7))).toByte()
    }
}

internal fun classifyXiTouchEventType(evtype: Int): NativeTouchAction? = when (evtype) {
    XI_TOUCH_BEGIN -> NativeTouchAction.DOWN
    XI_TOUCH_UPDATE -> NativeTouchAction.MOVE
    XI_TOUCH_END -> NativeTouchAction.UP
    else -> null
}

@Structure.FieldOrder("deviceid", "mask_len", "mask")
internal open class XiEventMask : Structure() {
    @JvmField var deviceid: Int = 0
    @JvmField var mask_len: Int = 0
    @JvmField var mask: Pointer? = null
}

@Structure.FieldOrder(
    "type",
    "serial",
    "send_event",
    "display",
    "extension",
    "evtype",
    "cookie",
    "data",
)
internal open class XGenericEventCookieStruct(pointer: Pointer? = null) : Structure(pointer) {
    @JvmField var type: Int = 0
    @JvmField var serial: NativeLong = NativeLong(0)
    @JvmField var send_event: Int = 0
    @JvmField var display: Pointer? = null
    @JvmField var extension: Int = 0
    @JvmField var evtype: Int = 0
    @JvmField var cookie: Int = 0
    @JvmField var data: Pointer? = null
}

@Structure.FieldOrder(
    "type",
    "serial",
    "send_event",
    "display",
    "extension",
    "evtype",
    "time",
    "deviceid",
    "sourceid",
    "detail",
    "root",
    "event",
    "child",
    "root_x",
    "root_y",
    "event_x",
    "event_y",
    "flags",
)
internal open class XiDeviceEventPrefix(pointer: Pointer? = null) : Structure(pointer) {
    @JvmField var type: Int = 0
    @JvmField var serial: NativeLong = NativeLong(0)
    @JvmField var send_event: Int = 0
    @JvmField var display: Pointer? = null
    @JvmField var extension: Int = 0
    @JvmField var evtype: Int = 0
    @JvmField var time: NativeLong = NativeLong(0)
    @JvmField var deviceid: Int = 0
    @JvmField var sourceid: Int = 0
    @JvmField var detail: Int = 0
    @JvmField var root: NativeLong = NativeLong(0)
    @JvmField var event: NativeLong = NativeLong(0)
    @JvmField var child: NativeLong = NativeLong(0)
    @JvmField var root_x: Double = 0.0
    @JvmField var root_y: Double = 0.0
    @JvmField var event_x: Double = 0.0
    @JvmField var event_y: Double = 0.0
    @JvmField var flags: Int = 0
}

@Structure.FieldOrder("fd", "events", "revents")
internal open class PosixPollFd : Structure() {
    @JvmField var fd: Int = 0
    @JvmField var events: Short = 0
    @JvmField var revents: Short = 0
}

private interface LinuxX11Api : Library {
    fun XOpenDisplay(displayName: String?): Pointer?
    fun XCloseDisplay(display: Pointer): Int
    fun XConnectionNumber(display: Pointer): Int
    fun XPending(display: Pointer): Int
    fun XNextEvent(display: Pointer, eventReturn: Pointer): Int
    fun XFlush(display: Pointer): Int
    fun XQueryExtension(
        display: Pointer,
        name: String,
        majorOpcodeReturn: IntByReference,
        firstEventReturn: IntByReference,
        firstErrorReturn: IntByReference,
    ): Int
    fun XGetEventData(display: Pointer, cookie: Pointer): Int
    fun XFreeEventData(display: Pointer, cookie: Pointer)
    fun XGetGeometry(
        display: Pointer,
        drawable: NativeLong,
        rootReturn: NativeLongByReference,
        xReturn: IntByReference,
        yReturn: IntByReference,
        widthReturn: IntByReference,
        heightReturn: IntByReference,
        borderWidthReturn: IntByReference,
        depthReturn: IntByReference,
    ): Int
}

private interface LinuxXi2Api : Library {
    fun XIQueryVersion(display: Pointer, majorVersionInOut: IntByReference, minorVersionInOut: IntByReference): Int
    fun XISelectEvents(display: Pointer, window: NativeLong, masks: XiEventMask, numMasks: Int): Int
}

private interface LinuxLibcPollApi : Library {
    fun poll(fds: PosixPollFd, nfds: NativeLong, timeoutMs: Int): Int
}

/**
 * Linux X11 / XWayland 原生触控桥接：
 * 通过独立的 X11 连接订阅 XInput 2.2 (`XI_TouchBegin/Update/End`) 事件，
 * 将原生触控以 [PointerType.Touch] 注入 ComposeScene，并在触控活动期间屏蔽 X11 模拟核心指针事件。
 */
object LinuxTouchBridge {
    private val installed = AtomicBoolean(false)
    private val pendingRescan = AtomicBoolean(false)
    private val loopStarted = AtomicBoolean(false)

    private val targetsByXid = ConcurrentHashMap<Long, WindowEntry>()
    private val pendingRegistrations = ConcurrentLinkedQueue<WindowEntry>()

    @Volatile
    private var x11Api: LinuxX11Api? = null

    @Volatile
    private var xi2Api: LinuxXi2Api? = null

    @Volatile
    private var libcPollApi: LinuxLibcPollApi? = null

    private class WindowEntry(
        val xid: Long,
        val target: SkiaLayerTouchTarget,
        @Volatile var widthPx: Int = 0,
        @Volatile var heightPx: Int = 0,
    )

    fun install() {
        if (!LinuxSkikoFrameLimiterGuard.isLinuxOs()) return
        if (!installed.compareAndSet(false, true)) return
        if (!loadNativeLibraries()) return

        startEventLoopIfNeeded()

        runCatching {
            val mask = AWTEvent.WINDOW_EVENT_MASK or
                AWTEvent.COMPONENT_EVENT_MASK or
                AWTEvent.HIERARCHY_EVENT_MASK
            Toolkit.getDefaultToolkit().addAWTEventListener(
                AWTEventListener { event ->
                    val source = event.source as? Component ?: return@AWTEventListener
                    val root = SwingUtilities.getWindowAncestor(source) ?: source
                    attachToHierarchy(root)
                },
                mask,
            )
        }
    }

    fun attachToHierarchy(root: Component) {
        if (!LinuxSkikoFrameLimiterGuard.isLinuxOs()) return
        if (x11Api == null || xi2Api == null) return

        var foundUnattached = false
        DesktopTouchBridge.traverseComponents(root) { component ->
            if (component is SkiaLayer) {
                if (!attachSkiaLayer(component)) {
                    foundUnattached = true
                }
            }
        }
        if (foundUnattached && pendingRescan.compareAndSet(false, true)) {
            SwingUtilities.invokeLater {
                try {
                    DesktopTouchBridge.traverseComponents(root) { component ->
                        if (component is SkiaLayer) {
                            attachSkiaLayer(component)
                        }
                    }
                } finally {
                    pendingRescan.set(false)
                }
            }
        }
    }

    private fun attachSkiaLayer(layer: SkiaLayer): Boolean {
        if (!layer.isDisplayable) return false
        val xid = resolveLayerXid(layer)
        if (xid == 0L) return false
        val existing = targetsByXid[xid]
        if (existing != null) {
            existing.target.installSyntheticMouseSuppressor()
            return true
        }
        val target = SkiaLayerTouchTarget(layer)
        target.installSyntheticMouseSuppressor()
        val entry = WindowEntry(xid = xid, target = target)
        if (targetsByXid.putIfAbsent(xid, entry) != null) return true
        pendingRegistrations.add(entry)
        startEventLoopIfNeeded()
        return true
    }

    private fun loadNativeLibraries(): Boolean {
        if (x11Api != null && xi2Api != null) return true
        val x11 = runCatching { Native.load("X11", LinuxX11Api::class.java) }.getOrNull() ?: return false
        val xi2 = runCatching { Native.load("Xi", LinuxXi2Api::class.java) }.getOrNull() ?: return false
        val libc = runCatching { Native.load("c", LinuxLibcPollApi::class.java) }.getOrNull()
        x11Api = x11
        xi2Api = xi2
        libcPollApi = libc
        return true
    }

    private fun startEventLoopIfNeeded() {
        val x11 = x11Api ?: return
        val xi2 = xi2Api ?: return
        if (!loopStarted.compareAndSet(false, true)) return

        val thread = Thread(
            { runEventLoop(x11, xi2, libcPollApi) },
            "Hikaria-Linux-Touch",
        )
        thread.isDaemon = true
        thread.start()
    }

    private fun runEventLoop(
        x11: LinuxX11Api,
        xi2: LinuxXi2Api,
        libcPoll: LinuxLibcPollApi?,
    ) {
        val display = runCatching { x11.XOpenDisplay(null) }.getOrNull() ?: return
        try {
            val opcodeRef = IntByReference(0)
            val firstEventRef = IntByReference(0)
            val firstErrorRef = IntByReference(0)
            val hasXi = x11.XQueryExtension(
                display,
                "XInputExtension",
                opcodeRef,
                firstEventRef,
                firstErrorRef,
            ) != 0
            if (!hasXi) return

            val major = IntByReference(2)
            val minor = IntByReference(2)
            val status = xi2.XIQueryVersion(display, major, minor)
            if (status != 0 || major.value < 2 || (major.value == 2 && minor.value < 2)) {
                return
            }

            val xiOpcode = opcodeRef.value
            val fd = x11.XConnectionNumber(display)
            val pollFd = PosixPollFd().apply {
                this.fd = fd
                this.events = POLLIN
            }
            val eventBuffer = Memory(XEVENT_BUFFER_BYTES.toLong())
            val maskBytes = buildXiTouchEventMask()
            val maskMem = Memory(maskBytes.size.toLong()).apply {
                write(0L, maskBytes, 0, maskBytes.size)
            }
            val xiMask = XiEventMask().apply {
                deviceid = XI_ALL_MASTER_DEVICES
                mask_len = maskBytes.size
                mask = maskMem
                write()
            }

            while (!Thread.currentThread().isInterrupted) {
                drainPendingRegistrations(x11, xi2, display, xiMask)
                cleanupStaleEntries()

                while (x11.XPending(display) > 0) {
                    x11.XNextEvent(display, eventBuffer)
                    val eventType = eventBuffer.getInt(0L)
                    if (eventType != X11_GENERIC_EVENT) continue
                    val cookie = XGenericEventCookieStruct(eventBuffer).apply { read() }
                    if (cookie.extension != xiOpcode) continue
                    if (x11.XGetEventData(display, eventBuffer) == 0) continue
                    try {
                        cookie.read()
                        val dataPtr = cookie.data ?: continue
                        val xiEvent = XiDeviceEventPrefix(dataPtr).apply { read() }
                        handleXiTouchEvent(x11, display, xiEvent)
                    } finally {
                        x11.XFreeEventData(display, eventBuffer)
                    }
                }

                if (libcPoll != null && fd >= 0) {
                    pollFd.revents = 0
                    libcPoll.poll(pollFd, NativeLong(1), 25)
                } else {
                    Thread.sleep(16L)
                }
            }
        } catch (_: Throwable) {
            // 静默降级：X11 连接断开或无触控设备时不影响主界面运行
        } finally {
            runCatching { x11.XCloseDisplay(display) }
        }
    }

    private fun drainPendingRegistrations(
        x11: LinuxX11Api,
        xi2: LinuxXi2Api,
        display: Pointer,
        xiMask: XiEventMask,
    ) {
        var registeredAny = false
        while (true) {
            val entry = pendingRegistrations.poll() ?: break
            if (!entry.target.layer.isDisplayable) {
                targetsByXid.remove(entry.xid, entry)
                continue
            }
            runCatching {
                xi2.XISelectEvents(display, NativeLong(entry.xid), xiMask, 1)
                refreshWindowGeometry(x11, display, entry)
                registeredAny = true
            }
        }
        if (registeredAny) {
            runCatching { x11.XFlush(display) }
        }
    }

    private fun cleanupStaleEntries() {
        val it = targetsByXid.entries.iterator()
        while (it.hasNext()) {
            val (_, entry) = it.next()
            if (!entry.target.layer.isDisplayable) {
                it.remove()
                SwingUtilities.invokeLater { entry.target.reset() }
            }
        }
    }

    private fun handleXiTouchEvent(
        x11: LinuxX11Api,
        display: Pointer,
        xiEvent: XiDeviceEventPrefix,
    ) {
        val action = classifyXiTouchEventType(xiEvent.evtype) ?: return
        val xid = xiEvent.event.toLong()
        val entry = targetsByXid[xid] ?: return
        if (action == NativeTouchAction.DOWN || entry.widthPx <= 0 || entry.heightPx <= 0) {
            refreshWindowGeometry(x11, display, entry)
        }
        entry.target.dispatchOnEdt(
            NativeTouchSample(
                pointerId = xiEvent.detail.toLong() and 0xFFFF_FFFFL,
                action = action,
                clientX = xiEvent.event_x.toFloat(),
                clientY = xiEvent.event_y.toFloat(),
                clientWidth = entry.widthPx,
                clientHeight = entry.heightPx,
                timeMillis = System.currentTimeMillis(),
                pressure = if (action == NativeTouchAction.UP) 0f else 1f,
                pointerType = PointerType.Touch,
            ),
        )
    }

    private fun refreshWindowGeometry(
        x11: LinuxX11Api,
        display: Pointer,
        entry: WindowEntry,
    ) {
        val rootRef = NativeLongByReference()
        val xRef = IntByReference()
        val yRef = IntByReference()
        val wRef = IntByReference()
        val hRef = IntByReference()
        val borderRef = IntByReference()
        val depthRef = IntByReference()
        val ok = runCatching {
            x11.XGetGeometry(
                display,
                NativeLong(entry.xid),
                rootRef,
                xRef,
                yRef,
                wRef,
                hRef,
                borderRef,
                depthRef,
            ) != 0
        }.getOrDefault(false)
        if (ok && wRef.value > 0 && hRef.value > 0) {
            entry.widthPx = wRef.value
            entry.heightPx = hRef.value
        }
    }

    private fun resolveLayerXid(layer: SkiaLayer): Long {
        val contentHandle = runCatching { layer.contentHandle }.getOrDefault(0L)
        if (contentHandle != 0L) return contentHandle
        return runCatching { layer.windowHandle }.getOrDefault(0L)
    }
}
