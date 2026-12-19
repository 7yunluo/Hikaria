// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

enum class WindowsRenderBackend(
    val id: String,
    val label: String,
    val hint: String,
) {
    AUTO(
        id = "auto",
        label = "自动（推荐）",
        hint = "活跃虚拟屏或多显卡自动用 OpenGL，否则用 D3D12",
    ),
    OPENGL(
        id = "opengl",
        label = "OpenGL",
        hint = "兼容虚拟显示器与串流副屏",
    ),
    DIRECT3D_NO_VSYNC(
        id = "direct3d_no_vsync",
        label = "Direct3D 12（无垂直同步）",
        hint = "关闭垂直同步，避免副屏卡死",
    ),
    DIRECT3D(
        id = "direct3d",
        label = "Direct3D 12",
        hint = "默认渲染与垂直同步",
    ),
    SOFTWARE(
        id = "software",
        label = "软件渲染",
        hint = "CPU 渲染，仅用于排查驱动问题",
    ),
    ;

    companion object {
        fun fromId(id: String?): WindowsRenderBackend =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: AUTO
    }
}

data class WindowsDisplayAdapterInfo(
    val deviceName: String,
    val adapterName: String,
    val attachedToDesktop: Boolean,
)

data class ResolvedWindowsSkikoRenderConfig(
    val requestedBackend: WindowsRenderBackend,
    val renderApi: String?,
    val vsyncEnabled: Boolean?,
    val effectiveBackendLabel: String,
    val reason: String,
)

@Structure.FieldOrder(
    "cb",
    "DeviceName",
    "DeviceString",
    "StateFlags",
    "DeviceID",
    "DeviceKey",
)
internal class Win32DisplayDeviceW : Structure() {
    @JvmField var cb: Int = 0
    @JvmField var DeviceName: CharArray = CharArray(32)
    @JvmField var DeviceString: CharArray = CharArray(128)
    @JvmField var StateFlags: Int = 0
    @JvmField var DeviceID: CharArray = CharArray(128)
    @JvmField var DeviceKey: CharArray = CharArray(128)

    init {
        cb = size()
    }
}

private interface User32DisplayApi : StdCallLibrary {
    fun EnumDisplayDevicesW(
        lpDevice: Pointer?,
        iDevNum: Int,
        lpDisplayDevice: Win32DisplayDeviceW,
        dwFlags: Int,
    ): Boolean
}

private object LazyUser32DisplayApi {
    val instance: User32DisplayApi by lazy {
        Native.load("user32", User32DisplayApi::class.java, W32APIOptions.UNICODE_OPTIONS)
    }
}

/**
 * Configures Skiko's Windows rendering backend before `SkikoProperties` initializes.
 *
 * On Windows, Skiko 0.150.1 defaults to Direct3D 12 (`Direct3DRedrawer`) with `Present(1, 0)` VSync.
 * When presenting a D3D12 flip-model swap chain onto an indirect/virtual display (e.g. PICO Virtual
 * Display, GameViewer Virtual Display, Parsec/Spacedesk/IddSample) or across distinct display
 * adapters, `IDXGISwapChain3::Present(1, 0)` can spin indefinitely at 100% CPU inside the graphics
 * driver, freezing Compose frame dispatch. Switching to `OPENGL` (`WindowsOpenGLRedrawer`, which
 * uses `wglSwapIntervalEXT(0)` + `DwmFlush()`) or disabling D3D VSync avoids this hang.
 */
object WindowsSkikoRenderGuard {
    internal const val PREF_KEY_WINDOWS_RENDER_BACKEND = "windows_render_backend"
    internal const val PROP_SKIKO_RENDER_API = "skiko.renderApi"
    internal const val PROP_SKIKO_VSYNC_ENABLED = "skiko.vsync.enabled"
    internal const val PROP_SKIKO_GPU_RESOURCE_CACHE_LIMIT = "skiko.gpu.resourceCacheLimit"
    internal const val DEFAULT_WINDOWS_GPU_RESOURCE_CACHE_LIMIT = "256M"
    internal const val ENV_SKIKO_RENDER_API = "SKIKO_RENDER_API"
    internal const val ENV_SKIKO_VSYNC_ENABLED = "SKIKO_VSYNC_ENABLED"

    private const val DISPLAY_DEVICE_ATTACHED_TO_DESKTOP = 0x00000001
    private const val MAX_DISPLAY_ENUM_COUNT = 64

    private val VIRTUAL_DISPLAY_KEYWORDS = listOf(
        "virtual display",
        "indirect display",
        "iddsample",
        "sudd",
        "virtual monitor",
        "parsec",
        "spacedesk",
        "pico virtual",
        "gameviewer",
        "sunshine",
        "apollo virtual",
        "moonlight",
        "displaylink",
        "remote display",
        "microsoft basic display",
        "rdpdd",
        "citrix indirect",
        "luminoncore",
        "amyuni",
        "immersed",
        "meta quest remote",
        "virtual desktop monitor",
    )

    private val configured = AtomicBoolean(false)

    @Volatile
    var lastResolvedConfig: ResolvedWindowsSkikoRenderConfig? = null
        private set

    fun configurePreLaunchSystemProperties(globalPrefsFile: File) {
        if (!WindowsNativeTray.isWindowsOs()) return
        if (!configured.compareAndSet(false, true)) return

        val preferred = readPreferredBackend(globalPrefsFile)
        val adapters = enumerateDisplayAdapters()
        val resolved = resolveConfig(
            preferred = preferred,
            adapters = adapters,
            existingRenderApiProp = System.getProperty(PROP_SKIKO_RENDER_API),
            existingRenderApiEnv = System.getenv(ENV_SKIKO_RENDER_API),
            existingVsyncProp = System.getProperty(PROP_SKIKO_VSYNC_ENABLED),
            existingVsyncEnv = System.getenv(ENV_SKIKO_VSYNC_ENABLED),
        )
        resolved.renderApi?.let { System.setProperty(PROP_SKIKO_RENDER_API, it) }
        resolved.vsyncEnabled?.let { System.setProperty(PROP_SKIKO_VSYNC_ENABLED, it.toString()) }
        resolveDefaultGpuResourceCacheLimit(
            existingProp = System.getProperty(PROP_SKIKO_GPU_RESOURCE_CACHE_LIMIT),
            renderApi = resolved.renderApi,
        )?.let { System.setProperty(PROP_SKIKO_GPU_RESOURCE_CACHE_LIMIT, it) }
        lastResolvedConfig = resolved
    }

    internal fun resolveDefaultGpuResourceCacheLimit(
        existingProp: String?,
        renderApi: String?,
    ): String? {
        if (!existingProp.isNullOrBlank()) return null
        if (renderApi == "SOFTWARE_FAST" || renderApi == "SOFTWARE_COMPAT") return null
        return DEFAULT_WINDOWS_GPU_RESOURCE_CACHE_LIMIT
    }

    internal fun readPreferredBackend(globalPrefsFile: File): WindowsRenderBackend {
        if (!globalPrefsFile.exists() || !globalPrefsFile.isFile) return WindowsRenderBackend.AUTO
        val raw = runCatching { globalPrefsFile.readText(Charsets.UTF_8) }.getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: return WindowsRenderBackend.AUTO
        val id = runCatching { JSONObject(raw).optString(PREF_KEY_WINDOWS_RENDER_BACKEND, "") }.getOrNull()
        return WindowsRenderBackend.fromId(id)
    }

    internal fun isVirtualDisplayAdapterName(adapterName: String): Boolean {
        val normalized = adapterName.trim().lowercase(Locale.ROOT)
        if (normalized.isEmpty()) return false
        return VIRTUAL_DISPLAY_KEYWORDS.any { normalized.contains(it) }
    }

    internal fun detectVirtualOrMultiAdapterHazard(adapters: List<WindowsDisplayAdapterInfo>): String? {
        val attachedVirtual = adapters.firstOrNull {
            it.attachedToDesktop && isVirtualDisplayAdapterName(it.adapterName)
        }
        if (attachedVirtual != null) {
            return "检测到活跃虚拟显示器 ${attachedVirtual.adapterName}"
        }

        val distinctAttachedAdapters = adapters
            .asSequence()
            .filter { it.attachedToDesktop }
            .map { it.adapterName.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .toList()
        if (distinctAttachedAdapters.size > 1) {
            return "检测到多显卡输出"
        }

        return null
    }

    internal fun resolveConfig(
        preferred: WindowsRenderBackend,
        adapters: List<WindowsDisplayAdapterInfo>,
        existingRenderApiProp: String? = null,
        existingRenderApiEnv: String? = null,
        existingVsyncProp: String? = null,
        existingVsyncEnv: String? = null,
    ): ResolvedWindowsSkikoRenderConfig {
        val externalRenderApi = existingRenderApiProp?.trim()?.takeIf { it.isNotEmpty() }
            ?: existingRenderApiEnv?.trim()?.takeIf { it.isNotEmpty() }
        if (externalRenderApi != null) {
            return ResolvedWindowsSkikoRenderConfig(
                requestedBackend = preferred,
                renderApi = null,
                vsyncEnabled = null,
                effectiveBackendLabel = "外部指定 ($externalRenderApi)",
                reason = "由启动参数或环境变量指定",
            )
        }

        val hasExternalVsync = !existingVsyncProp.isNullOrBlank() || !existingVsyncEnv.isNullOrBlank()
        return when (preferred) {
            WindowsRenderBackend.AUTO -> {
                val hazard = detectVirtualOrMultiAdapterHazard(adapters)
                if (hazard != null) {
                    ResolvedWindowsSkikoRenderConfig(
                        requestedBackend = preferred,
                        renderApi = "OPENGL",
                        vsyncEnabled = null,
                        effectiveBackendLabel = "OpenGL（自动）",
                        reason = hazard,
                    )
                } else {
                    ResolvedWindowsSkikoRenderConfig(
                        requestedBackend = preferred,
                        renderApi = null,
                        vsyncEnabled = null,
                        effectiveBackendLabel = "Direct3D 12（自动）",
                        reason = "",
                    )
                }
            }

            WindowsRenderBackend.OPENGL -> ResolvedWindowsSkikoRenderConfig(
                requestedBackend = preferred,
                renderApi = "OPENGL",
                vsyncEnabled = null,
                effectiveBackendLabel = "OpenGL",
                reason = "",
            )

            WindowsRenderBackend.DIRECT3D_NO_VSYNC -> ResolvedWindowsSkikoRenderConfig(
                requestedBackend = preferred,
                renderApi = "DIRECT3D",
                vsyncEnabled = if (hasExternalVsync) null else false,
                effectiveBackendLabel = "Direct3D 12（无垂直同步）",
                reason = "",
            )

            WindowsRenderBackend.DIRECT3D -> ResolvedWindowsSkikoRenderConfig(
                requestedBackend = preferred,
                renderApi = "DIRECT3D",
                vsyncEnabled = if (hasExternalVsync) null else true,
                effectiveBackendLabel = "Direct3D 12",
                reason = "",
            )

            WindowsRenderBackend.SOFTWARE -> ResolvedWindowsSkikoRenderConfig(
                requestedBackend = preferred,
                renderApi = "SOFTWARE_FAST",
                vsyncEnabled = null,
                effectiveBackendLabel = "软件渲染",
                reason = "",
            )
        }
    }

    internal fun enumerateDisplayAdapters(): List<WindowsDisplayAdapterInfo> {
        if (!WindowsNativeTray.isWindowsOs()) return emptyList()
        return runCatching {
            val api = LazyUser32DisplayApi.instance
            val result = ArrayList<WindowsDisplayAdapterInfo>(8)
            for (index in 0 until MAX_DISPLAY_ENUM_COUNT) {
                val device = Win32DisplayDeviceW()
                if (!api.EnumDisplayDevicesW(null, index, device, 0)) break
                val devName = Native.toString(device.DeviceName).trim()
                val adapterName = Native.toString(device.DeviceString).trim()
                val attached = (device.StateFlags and DISPLAY_DEVICE_ATTACHED_TO_DESKTOP) != 0
                if (devName.isNotEmpty() || adapterName.isNotEmpty()) {
                    result.add(
                        WindowsDisplayAdapterInfo(
                            deviceName = devName,
                            adapterName = adapterName,
                            attachedToDesktop = attached,
                        ),
                    )
                }
            }
            result
        }.getOrDefault(emptyList())
    }
}
